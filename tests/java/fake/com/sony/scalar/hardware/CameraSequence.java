package com.sony.scalar.hardware;

import java.util.HashMap;
import java.util.LinkedList;
import java.util.Map;

/** Fake preview sequence: hands out the frames a test queued. */
public class CameraSequence {
    public static final LinkedList<Object> queue = new LinkedList<Object>();
    public static boolean refuseStop;
    public static CameraSequence last;
    public final Map<String, Integer> options = new HashMap<String, Integer>();
    public boolean running;
    public boolean released;

    public static class Options {
        /** One option the fake camera spells its own way, and one it rejects. */
        public static final String PREVIEW_FRAME_WIDTH = "width";
        public static final String PREVIEW_FRAME_HEIGHT = "height";
        final Map<String, Integer> values = new HashMap<String, Integer>();

        public void setOption(String key, int value) {
            if (key.equals("JPEG_COMPRESS_MAX_SIZE")) throw new IllegalArgumentException("made-up bad option");
            values.put(key, value);
        }
    }

    public static CameraSequence open(CameraEx camera) { return last = new CameraSequence(); }

    public void startPreviewSequence(Options o) {
        options.putAll(o.values);
        running = true;
    }

    /** Each queued item is a frame, or a RuntimeException to throw. */
    public DeviceMemory[] getPreviewSequenceFrames(int count) {
        Object next = queue.poll();
        if (next instanceof RuntimeException) throw (RuntimeException) next;
        return next == null ? null : new DeviceMemory[] {(DeviceMemory) next};
    }

    public void stopPreviewSequence() {
        running = false;
        if (refuseStop) throw new RuntimeException("made-up stop fault");
    }

    public void release() { released = true; }
}
