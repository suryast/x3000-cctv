package android.os;

import java.io.File;

public class Environment {
    public static File card;

    public static File getExternalStorageDirectory() { return card; }
}
