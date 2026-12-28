package com.sony.scalar.hardware;

/** Compile-time stand-in for the camera's own class. Not packed into the app. */
public class CameraSequence {
    public static class Options {
        public void setOption(String key, int value) { }
    }
    public static CameraSequence open(CameraEx camera) { throw new RuntimeException("stub"); }
    public void startPreviewSequence(Options o) { throw new RuntimeException("stub"); }
    public DeviceMemory[] getPreviewSequenceFrames(int count) { throw new RuntimeException("stub"); }
    public void stopPreviewSequence() { throw new RuntimeException("stub"); }
    public void release() { throw new RuntimeException("stub"); }
}
