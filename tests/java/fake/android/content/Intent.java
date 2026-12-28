package android.content;

public class Intent {
    public final String action;
    public String extra;

    public Intent(String action) { this.action = action; }

    public Intent putExtra(String name, String value) {
        extra = value;
        return this;
    }
}
