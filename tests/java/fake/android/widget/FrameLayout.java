package android.widget;

import android.content.Context;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

public class FrameLayout extends View {
    public static FrameLayout last;
    public final List<View> children = new ArrayList<View>();

    public FrameLayout(Context context) { last = this; }

    public void addView(View v) { children.add(v); }
    public void addView(View v, int at) { children.add(at, v); }
    public void removeView(View v) { children.remove(v); }
}
