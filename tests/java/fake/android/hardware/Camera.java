package android.hardware;

import android.view.SurfaceHolder;

public class Camera {
    public static class Parameters {
        public final java.util.Map<String, Boolean> flips = new java.util.HashMap<String, Boolean>();
    }

    public boolean previewing;
    public Parameters parameters = new Parameters();

    public void setPreviewDisplay(SurfaceHolder holder) throws java.io.IOException { }
    public void startPreview() { previewing = true; }
    public void stopPreview() { previewing = false; }
    public Parameters getParameters() { return parameters; }
    public void setParameters(Parameters p) { parameters = p; }
}
