package home.cctv.test;

import android.view.SurfaceHolder;

/**
 * The camera picture, as the app sees it. Video is loaded by name only when a
 * viewer asks, so a fault in it cannot stop the app from opening.
 */
public abstract class Source {
    public volatile long received;

    public abstract void start(SurfaceHolder holder);

    public abstract void stop();

    /** Waits for a frame newer than {@code seen}; null if none arrives in time. */
    public abstract Frame next(long seen) throws InterruptedException;

    public static class Frame {
        public final long number;
        public final byte[] jpeg;

        public Frame(long number, byte[] jpeg) {
            this.number = number;
            this.jpeg = jpeg;
        }
    }
}
