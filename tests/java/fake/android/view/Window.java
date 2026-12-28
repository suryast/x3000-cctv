package android.view;

public class Window {
    private WindowManager.LayoutParams params = new WindowManager.LayoutParams();

    public WindowManager.LayoutParams getAttributes() { return params; }
    public void setAttributes(WindowManager.LayoutParams p) { params = p; }
}
