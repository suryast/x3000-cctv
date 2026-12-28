package com.sony.scalar.hardware;

import android.hardware.Camera;

/** Fake camera. Tests set the failure switches and read what was called. */
public class CameraEx {
    public static boolean refuseMovieMode;
    public static boolean refuseOpen;
    public static boolean refuseFlip;
    public static boolean refuseRelease;
    public static CameraEx last;
    public final Camera camera = new Camera();
    public boolean released;

    public static class OpenOptions {
        public void setPreview(boolean b) { }
        public void setInheritSetting(boolean b) { }
        public void setRecordingMode(int i) { }
        public void setMovieMode(int i) { }
    }

    public static class ParametersModifier {
        private final Camera.Parameters p;

        ParametersModifier(Camera.Parameters p) { this.p = p; }

        public boolean isFlip(String direction) {
            if (refuseFlip) throw new RuntimeException("made-up flip fault");
            Boolean on = p.flips.get(direction);
            return on == null || on;
        }

        public void setFlip(String direction, boolean on) { p.flips.put(direction, on); }
    }

    public static CameraEx open(int id, OpenOptions o) {
        if (refuseOpen) throw new RuntimeException("made-up open fault");
        if (o != null && refuseMovieMode) throw new RuntimeException("made-up movie mode fault");
        return last = new CameraEx();
    }

    public Camera getNormalCamera() { return camera; }
    public Camera.Parameters createEmptyParameters() { return new Camera.Parameters(); }
    public ParametersModifier createParametersModifier(Camera.Parameters p) { return new ParametersModifier(p); }

    public void release() {
        released = true;
        if (refuseRelease) throw new RuntimeException("made-up release fault");
    }
}
