package android.app;

import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.view.View;
import android.view.Window;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Fake: assets, files and broadcasts that a test sets up and reads. */
public class Activity extends Context {
    public final Map<String, String> assets = new HashMap<String, String>();
    public final List<Intent> broadcasts = new ArrayList<Intent>();
    public final WifiManager wifiManager = new WifiManager();
    public File folder;
    private final Window window = new Window();

    protected void onCreate(Bundle state) { }
    protected void onResume() { }
    protected void onPause() { }

    public Window getWindow() { return window; }
    public void setContentView(View v) { }
    public Object getSystemService(String name) { return wifiManager; }
    public void sendBroadcast(Intent i) { broadcasts.add(i); }

    public AssetManager getAssets() {
        return new AssetManager(assets);
    }

    public static class AssetManager {
        private final Map<String, String> assets;

        AssetManager(Map<String, String> assets) { this.assets = assets; }

        public InputStream open(String name) throws IOException {
            String text = assets.get(name);
            if (text == null) throw new FileNotFoundException(name);
            return new ByteArrayInputStream(text.getBytes("UTF-8"));
        }
    }

    public FileOutputStream openFileOutput(String name, int mode) throws FileNotFoundException {
        return new FileOutputStream(new File(folder, name));
    }

    public FileInputStream openFileInput(String name) throws FileNotFoundException {
        return new FileInputStream(new File(folder, name));
    }

    public File getDir(String name, int mode) {
        File dir = new File(folder, name);
        dir.mkdirs();
        return dir;
    }

    public ClassLoader getClassLoader() { return getClass().getClassLoader(); }
}
