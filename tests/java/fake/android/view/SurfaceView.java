package android.view;

import android.content.Context;

public class SurfaceView extends View {
    public static SurfaceView last;
    public SurfaceHolder.Callback callback;

    private final SurfaceHolder holder = new SurfaceHolder() {
        public void setType(int type) { }
        public void addCallback(Callback c) { callback = c; }
    };

    public SurfaceView(Context context) { last = this; }

    public SurfaceHolder getHolder() { return holder; }
}
