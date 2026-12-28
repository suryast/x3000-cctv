package home.cctv.test;

import android.hardware.Camera;
import android.os.Handler;
import android.view.SurfaceHolder;

import com.sony.scalar.hardware.CameraEx;
import com.sony.scalar.hardware.CameraSequence;
import com.sony.scalar.hardware.DeviceMemory;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;

/**
 * Keeps the newest live view picture as a JPEG. The camera does not call
 * Android's preview callback, so the pictures come from Sony's preview sequence,
 * already compressed by the camera. All camera calls are on the main thread.
 */
public class Video extends Source implements Runnable {
    private static final int PERIOD_MS = 66;

    private final Notes log;
    private final Handler handler = new Handler();
    private CameraEx cameraEx;
    private Camera camera;
    private CameraSequence sequence;
    private boolean told;
    private String trouble = "";
    private byte[] jpeg;
    private long number;

    public Video(Notes log) {
        this.log = log;
    }

    public void start(SurfaceHolder holder) {
        String step = "open";
        try {
            cameraEx = open();
            step = "getNormalCamera";
            camera = cameraEx.getNormalCamera();
            step = "setPreviewDisplay";
            camera.setPreviewDisplay(holder);
            step = "startPreview";
            camera.startPreview();
            step = "flip";
            turn();
            step = "open sequence";
            sequence = CameraSequence.open(cameraEx);
            step = "options";
            CameraSequence.Options o = new CameraSequence.Options();
            listOptions();
            set(o, "PREVIEW_FRAME_MAX_NUM", 1);
            set(o, "PREVIEW_FRAME_WIDTH", 640);
            set(o, "PREVIEW_FRAME_HEIGHT", 360);
            set(o, "PREVIEW_FRAME_RATE", 15000);
            set(o, "PREVIEW_FRAME_FORMAT", 0x100);
            set(o, "JPEG_COMPRESS_RATE_DENOM", 15);
            set(o, "JPEG_COMPRESS_MAX_SIZE", 100);
            step = "startPreviewSequence";
            sequence.startPreviewSequence(o);
            log.note("preview sequence started");
            handler.postDelayed(this, PERIOD_MS);
        } catch (Throwable e) {
            fail(step, e);
        }
    }

    /** Movie mode first, as the streaming project does, then plain. */
    private CameraEx open() {
        try {
            CameraEx.OpenOptions o = new CameraEx.OpenOptions();
            o.setPreview(true);
            o.setInheritSetting(true);
            o.setRecordingMode(1);
            o.setMovieMode(1);
            CameraEx c = CameraEx.open(0, o);
            log.note("camera opened in movie mode");
            return c;
        } catch (Throwable e) {
            log.note("movie mode: " + e);
            CameraEx c = CameraEx.open(0, null);
            log.note("camera opened in plain mode");
            return c;
        }
    }

    /** The camera starts with both flips on, which gave an upside down picture. */
    private void turn() {
        try {
            CameraEx.ParametersModifier now = cameraEx.createParametersModifier(camera.getParameters());
            log.note("flip was up-down " + now.isFlip("flip-up-down") + ", left-right " + now.isFlip("flip-left-right"));
            Camera.Parameters p = cameraEx.createEmptyParameters();
            CameraEx.ParametersModifier m = cameraEx.createParametersModifier(p);
            m.setFlip("flip-up-down", false);
            m.setFlip("flip-left-right", false);
            camera.setParameters(p);
        } catch (Throwable e) {
            log.note("flip: " + e);
        }
    }

    private void listOptions() {
        StringBuilder b = new StringBuilder("option names:");
        for (Field f : CameraSequence.Options.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers())) continue;
            try {
                b.append(' ').append(f.getName()).append('=').append(f.get(null));
            } catch (IllegalAccessException e) {
                b.append(' ').append(f.getName());
            }
        }
        log.note(b.toString());
    }

    /** Uses the camera's own spelling of an option when it declares one. */
    private void set(CameraSequence.Options o, String name, int value) {
        String key = name;
        try {
            key = (String) CameraSequence.Options.class.getField(name).get(null);
        } catch (Exception e) {
            // Not declared: the name itself is the key.
        }
        try {
            o.setOption(key, value);
        } catch (Throwable e) {
            log.note("option " + name + ": " + e);
        }
    }

    /** Reads one picture, then asks to be run again. */
    public void run() {
        if (sequence == null) return;
        DeviceMemory[] frames = null;
        try {
            frames = sequence.getPreviewSequenceFrames(1);
            if (frames != null && frames.length > 0 && frames[0] != null) take(frames[0]);
        } catch (Throwable e) {
            complain("read picture: " + cause(e));
        } finally {
            if (frames != null) {
                for (DeviceMemory f : frames) {
                    if (f == null) continue;
                    try {
                        f.getClass().getMethod("release").invoke(f);
                    } catch (Throwable e) {
                        complain("release picture: " + cause(e));
                    }
                }
            }
        }
        handler.postDelayed(this, PERIOD_MS);
    }

    private void take(DeviceMemory frame) throws Exception {
        int size = (Integer) frame.getClass().getMethod("getSize").invoke(frame);
        byte[] data = new byte[size];
        frame.getClass().getMethod("read", byte[].class).invoke(frame, (Object) data);
        received++;
        if (!told) {
            told = true;
            StringBuilder b = new StringBuilder("first picture: " + frame.getClass().getName() + " " + size + " bytes, starts");
            for (int i = 0; i < 8 && i < size; i++) b.append(String.format(" %02x", data[i] & 255));
            log.note(b.toString());
        }
        if (size < 4 || (data[0] & 255) != 0xff || (data[1] & 255) != 0xd8) {
            complain("picture is not a JPEG");
            return;
        }
        int end = size;
        for (int i = 2; i + 1 < size; i++) {
            if ((data[i] & 255) == 0xff && (data[i + 1] & 255) == 0xd9) {
                end = i + 2;
                break;
            }
        }
        byte[] out = new byte[end];
        System.arraycopy(data, 0, out, 0, end);
        synchronized (this) {
            jpeg = out;
            number++;
            notifyAll();
        }
    }

    private static Throwable cause(Throwable e) {
        return e instanceof java.lang.reflect.InvocationTargetException ? e.getCause() : e;
    }

    /** Notes a repeating fault once. */
    private void complain(String what) {
        if (!what.equals(trouble)) log.note(what);
        trouble = what;
    }

    private void fail(String step, Throwable e) {
        StackTraceElement[] at = e.getStackTrace();
        log.note("camera failed at " + step + ": " + e + (at.length > 0 ? " in " + at[0] : ""));
    }

    public void stop() {
        handler.removeCallbacks(this);
        try {
            if (sequence != null) {
                sequence.stopPreviewSequence();
                sequence.release();
            }
        } catch (Throwable e) {
            log.note("sequence close: " + e);
        }
        sequence = null;
        try {
            if (camera != null) camera.stopPreview();
            if (cameraEx != null) cameraEx.release();
        } catch (Throwable e) {
            log.note("camera close: " + e);
        }
        camera = null;
        cameraEx = null;
    }

    /** Waits for a picture newer than {@code seen}; null if none arrives in time. */
    public synchronized Frame next(long seen) throws InterruptedException {
        if (number <= seen || jpeg == null) wait(5000);
        return number <= seen || jpeg == null ? null : new Frame(number, jpeg);
    }
}
