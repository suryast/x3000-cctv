package com.sony.scalar.hardware;

/** Compile-time stand-in for the camera's own class. Not packed into the app. */
public class CameraEx {
    public static class OpenOptions {
        public void setPreview(boolean b) { }
        public void setInheritSetting(boolean b) { }
        public void setRecordingMode(int i) { }
        public void setMovieMode(int i) { }
    }
    public static class ParametersModifier {
        public boolean isFlip(String direction) { throw new RuntimeException("stub"); }
        public void setFlip(String direction, boolean on) { }
    }
    public android.hardware.Camera.Parameters createEmptyParameters() { throw new RuntimeException("stub"); }
    public ParametersModifier createParametersModifier(android.hardware.Camera.Parameters p) { throw new RuntimeException("stub"); }
    public static CameraEx open(int id, OpenOptions o) { throw new RuntimeException("stub"); }
    public android.hardware.Camera getNormalCamera() { throw new RuntimeException("stub"); }
    public void release() { throw new RuntimeException("stub"); }
}
