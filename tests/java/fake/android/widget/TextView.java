package android.widget;

import android.content.Context;
import android.view.View;

public class TextView extends View {
    public static TextView last;
    public String text = "";

    public TextView(Context context) { last = this; }

    public void setTextSize(float size) { }
    public void setText(CharSequence t) { text = t.toString(); }
}
