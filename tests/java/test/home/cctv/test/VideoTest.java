package home.cctv.test;

import android.os.Handler;

import com.sony.scalar.hardware.CameraEx;
import com.sony.scalar.hardware.CameraSequence;
import com.sony.scalar.hardware.DeviceMemory;

import java.util.Arrays;

final class VideoTest {
    private static final StringBuilder log = new StringBuilder();

    private static Video fresh() {
        log.setLength(0);
        Handler.reset();
        CameraSequence.queue.clear();
        CameraSequence.refuseStop = false;
        CameraSequence.last = null;
        CameraEx.refuseOpen = CameraEx.refuseMovieMode = CameraEx.refuseFlip = CameraEx.refuseRelease = false;
        return new Video(new Notes() {
            public void note(String line) {
                log.append(line).append('\n');
            }
        });
    }

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (byte) values[i];
        return out;
    }

    static void startsTheCameraTheRightWayUp() {
        Video v = fresh();
        v.start(null);
        Check.contains(log.toString(), "preview sequence started");
        Check.equal(false, CameraEx.last.camera.parameters.flips.get("flip-up-down"), "up-down flip");
        Check.equal(false, CameraEx.last.camera.parameters.flips.get("flip-left-right"), "left-right flip");
        Check.equal(640, CameraSequence.last.options.get("width"), "width, under the camera's own name");
        Check.equal(360, CameraSequence.last.options.get("height"), "height");
        Check.contains(log.toString(), "option JPEG_COMPRESS_MAX_SIZE");
        v.stop();
        Check.that(CameraSequence.last.released && !CameraSequence.last.running, "sequence closed");
        Check.that(CameraEx.last.released && !CameraEx.last.camera.previewing, "camera closed");
        Check.that(Handler.delayed.isEmpty(), "no more reads queued");
        v.run();
        v.stop();
    }

    static void cutsAPictureAtItsEndAndReleasesIt() throws Exception {
        Video v = fresh();
        v.start(null);
        DeviceMemory frame = new DeviceMemory(bytes(0xff, 0xd8, 1, 2, 0xff, 0xd9, 0, 0));
        CameraSequence.queue.add(frame);
        Handler.runDelayed();
        Source.Frame got = v.next(0);
        Check.that(Arrays.equals(bytes(0xff, 0xd8, 1, 2, 0xff, 0xd9), got.jpeg), "padding removed");
        Check.equal(1L, got.number, "number");
        Check.equal(1L, v.received, "count");
        Check.that(frame.released, "frame released");
        CameraSequence.queue.add(new DeviceMemory(bytes(0xff, 0xd8, 3, 4)));
        Handler.runDelayed();
        Check.equal(4, v.next(1).jpeg.length, "a picture with no end marker is kept whole");
    }

    static void refusesWhatIsNotAPictureAndNotesAFaultOnce() throws Exception {
        Video v = fresh();
        v.start(null);
        CameraSequence.queue.add(new DeviceMemory(bytes(1, 2, 3, 4)));
        CameraSequence.queue.add(new DeviceMemory(bytes(1)));
        CameraSequence.queue.add(new RuntimeException("made-up read fault"));
        CameraSequence.queue.add(new RuntimeException("made-up read fault"));
        for (int i = 0; i < 4; i++) Handler.runDelayed();
        Check.contains(log.toString(), "picture is not a JPEG");
        Check.equal(log.indexOf("made-up read fault"), log.lastIndexOf("made-up read fault"), "noted once");
        Check.that(v.next(0) == null, "no picture to serve, after waiting");
    }

    static void fallsBackToPlainModeAndReportsFaults() {
        Video v = fresh();
        CameraEx.refuseMovieMode = CameraEx.refuseFlip = true;
        v.start(null);
        Check.contains(log.toString(), "camera opened in plain mode");
        Check.contains(log.toString(), "flip: ");
        CameraSequence.refuseStop = true;
        CameraEx.refuseRelease = true;
        v.stop();
        Check.contains(log.toString(), "sequence close: ");
        Check.contains(log.toString(), "camera close: ");
        v = fresh();
        CameraEx.refuseOpen = true;
        v.start(null);
        Check.contains(log.toString(), "camera failed at open");
    }
}
