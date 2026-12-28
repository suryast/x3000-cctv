package com.sony.scalar.hardware;

/** Fake frame. The app reaches these methods by reflection, as on the camera. */
public class DeviceMemory {
    private final byte[] data;
    public boolean released;

    public DeviceMemory(byte[] data) { this.data = data; }

    public int getSize() { return data.length; }
    public void read(byte[] into) { System.arraycopy(data, 0, into, 0, into.length); }
    public void release() { released = true; }
}
