package home.cctv.test;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiConfiguration;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.SystemClock;
import android.util.Base64;
import android.view.Gravity;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.view.WindowManager;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/** Joins the home Wi-Fi and serves the camera on port 8080, behind a password. */
public class MainActivity extends Activity implements SurfaceHolder.Callback, Notes {
    private final Handler handler = new Handler();
    private final StringBuilder log = new StringBuilder();
    private final long started = SystemClock.elapsedRealtime();
    private WifiManager wifi;
    private TextView view;
    private SurfaceHolder holder;
    private SurfaceView surface;
    private FrameLayout layout;
    private boolean running;
    private boolean haveSurface;
    private Source video;
    private ServerSocket server;
    private String ssid;
    private String password;
    private String login;
    private String last = "";
    private int netId = -1;
    private int tries;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.gravity = Gravity.TOP | Gravity.LEFT;
        lp.width = 100;
        lp.height = 80;
        getWindow().setAttributes(lp);
        view = new TextView(this);
        view.setTextSize(9);
        layout = new FrameLayout(this);
        layout.addView(view);
        setContentView(layout);
        recordCrashes();
        wifi = (WifiManager) getSystemService(Context.WIFI_SERVICE);
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("wifi.txt"), "UTF-8"));
            ssid = r.readLine();
            password = r.readLine();
            r.close();
        } catch (IOException e) {
            note("no wifi.txt: " + e);
        }
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(getAssets().open("login.txt"), "UTF-8"));
            login = r.readLine();
            r.close();
        } catch (IOException e) {
            note("no login.txt: every request is refused");
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        autoPowerOff(false);
        wifi.setWifiEnabled(true);
        running = true;
        serve();
        handler.post(watch);
    }

    @Override
    protected void onPause() {
        super.onPause();
        running = false;
        stopVideo();
        if (surface != null) {
            layout.removeView(surface);
            surface = null;
        }
        handler.removeCallbacks(watch);
        autoPowerOff(true);
        try {
            if (server != null) server.close();
        } catch (IOException e) {
            note("close: " + e);
        }
    }

    /** Opens the camera the first time a viewer asks, so a fault there can be seen. */
    private final Runnable startVideo = new Runnable() {
        public void run() {
            if (surface != null || !running) return;
            note("starting the camera");
            try {
                video = (Source) Class.forName("home.cctv.test.Video")
                        .getConstructor(Notes.class).newInstance(MainActivity.this);
            } catch (Throwable e) {
                note("camera code did not load: " + e + " " + e.getCause());
                return;
            }
            surface = new SurfaceView(MainActivity.this);
            surface.getHolder().setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS);
            surface.getHolder().addCallback(MainActivity.this);
            layout.addView(surface, 0);
        }
    };

    /** Writes a fatal error to the app's own folder and the card before the app closes. */
    private void recordCrashes() {
        final Thread.UncaughtExceptionHandler old = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                StringWriter trace = new StringWriter();
                e.printStackTrace(new PrintWriter(trace));
                note("CRASH " + trace);
                try {
                    FileOutputStream f = openFileOutput("crash.txt", 0);
                    f.write(trace.toString().getBytes("UTF-8"));
                    f.close();
                } catch (IOException ignored) {
                    // Nothing left to report it with.
                }
                old.uncaughtException(t, e);
            }
        });
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(openFileInput("crash.txt"), "UTF-8"));
            note("last crash:");
            for (String line = r.readLine(); line != null; line = r.readLine()) note(line);
            r.close();
        } catch (IOException e) {
            // No earlier crash.
        }
    }

    public void surfaceCreated(SurfaceHolder h) {
        holder = h;
        haveSurface = true;
        if (running && video != null) video.start(h);
    }

    public void surfaceChanged(SurfaceHolder h, int format, int width, int height) { }

    public void surfaceDestroyed(SurfaceHolder h) {
        haveSurface = false;
        stopVideo();
    }

    private void stopVideo() {
        if (video != null) video.stop();
    }

    /** Sony's switch for the camera's auto power off timer. */
    private void autoPowerOff(boolean on) {
        Intent i = new Intent("com.android.server.DAConnectionManagerService.apo");
        i.putExtra("apo_info", on ? "APO/NORMAL" : "APO/NO");
        sendBroadcast(i);
    }

    private final Runnable watch = new Runnable() {
        public void run() {
            int ip = wifi.getConnectionInfo() == null ? 0 : wifi.getConnectionInfo().getIpAddress();
            String now;
            if (!wifi.isWifiEnabled()) {
                now = "Wi-Fi starting";
                if (++tries % 5 == 0) wifi.setWifiEnabled(true);
            } else if (ip == 0) {
                now = "Joining " + ssid;
                if (netId < 0) join();
                else if (++tries % 10 == 0) wifi.reconnect();
            } else {
                now = String.format("%d.%d.%d.%d:8080", ip & 255, (ip >> 8) & 255, (ip >> 16) & 255, ip >>> 24);
            }
            if (!now.equals(last)) {
                last = now;
                note(now);
                view.setText("Mini CCTV\n" + now);
            }
            handler.postDelayed(this, 2000);
        }
    };

    /**
     * The camera keeps its Wi-Fi network in the same file Android uses, and Live
     * needs it there. Rewriting that file made the camera lose the network, so
     * a saved network is only reconnected, and nothing is ever saved or removed.
     */
    private void join() {
        if (ssid == null) return;
        if (wifi.getConfiguredNetworks() != null) {
            for (WifiConfiguration c : wifi.getConfiguredNetworks()) {
                if (("\"" + ssid + "\"").equals(c.SSID)) {
                    netId = c.networkId;
                    note("using the camera's saved network");
                    wifi.reconnect();
                    return;
                }
            }
        }
        note("no saved network for " + ssid + ": set it over USB");
        netId = Integer.MAX_VALUE;
    }

    public synchronized void note(String line) {
        String entry = (SystemClock.elapsedRealtime() - started) / 1000 + "s " + line + "\n";
        if (log.length() < 60000) log.append(entry);
        try {
            FileWriter w = new FileWriter(new File(Environment.getExternalStorageDirectory(), "CCTVTEST.TXT"), true);
            w.write(entry);
            w.close();
        } catch (IOException e) {
            // No card: the status page still has the log.
        }
    }

    private void serve() {
        new Thread() {
            public void run() {
                try {
                    server = new ServerSocket(8080);
                    while (true) {
                        final Socket s = server.accept();
                        new Thread() {
                            public void run() {
                                answer(s);
                            }
                        }.start();
                    }
                } catch (IOException e) {
                    note("server stopped: " + e);
                }
            }
        }.start();
    }

    /** "/" is the live view, "/stream" the video, anything else the log. */
    private void answer(Socket s) {
        try {
            try {
                s.setSoTimeout(5000);
                DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
                String request = in.readLine();
                String line = in.readLine();
                String authorization = null;
                while (line != null && line.length() > 0) {
                    if (line.regionMatches(true, 0, "authorization:", 0, 14)) authorization = line.substring(14).trim();
                    line = in.readLine();
                }
                String path = request == null || request.split(" ").length < 2 ? "" : request.split(" ")[1];
                OutputStream o = s.getOutputStream();
                if (!allowed(authorization)) {
                    o.write(("HTTP/1.0 401 Unauthorized\r\n"
                            + "WWW-Authenticate: Basic realm=\"Mini CCTV\", charset=\"UTF-8\"\r\n"
                            + "Content-Type: text/plain\r\n\r\nPassword needed.\n").getBytes("US-ASCII"));
                    return;
                }
                if (path.equals("/stream") || path.equals("/")) {
                    handler.post(startVideo);
                }
                if (path.equals("/stream")) {
                    stream(o);
                } else if (path.equals("/")) {
                    reply(o, "text/html", "<!doctype html><title>Mini CCTV</title>"
                            + "<body style=\"margin:0;background:#000\"><img src=/stream style=\"width:100%\">");
                } else {
                    String body;
                    synchronized (this) {
                        body = "Mini CCTV\nuptime " + (SystemClock.elapsedRealtime() - started) / 1000
                                + "s\npreview frames " + (video == null ? 0 : video.received) + "\n" + log;
                    }
                    reply(o, "text/plain", body);
                }
            } finally {
                s.close();
            }
        } catch (IOException e) {
            // The viewer went away.
        } catch (InterruptedException e) {
            note("stream interrupted");
        }
    }

    /** HTTP Basic auth with the name:password line built into the app. */
    private boolean allowed(String authorization) throws IOException {
        if (login == null || login.indexOf(':') < 1 || login.endsWith(":")) return false;
        if (authorization == null || !authorization.regionMatches(true, 0, "basic ", 0, 6)) return false;
        String pair;
        try {
            pair = new String(Base64.decode(authorization.substring(6).trim(), Base64.DEFAULT), "UTF-8");
        } catch (IllegalArgumentException e) {
            return false;
        }
        return same(pair, login);
    }

    /** Compares without giving away, by the time taken, how much was right. */
    private static boolean same(String given, String wanted) throws IOException {
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            byte[] a = sha.digest(given.getBytes("UTF-8"));
            byte[] b = sha.digest(wanted.getBytes("UTF-8"));
            int difference = 0;
            for (int i = 0; i < a.length; i++) difference |= a[i] ^ b[i];
            return difference == 0;
        } catch (NoSuchAlgorithmException e) {
            throw new IOException("no SHA-256");
        }
    }

    private void reply(OutputStream o, String type, String body) throws IOException {
        o.write(("HTTP/1.0 200 OK\r\nContent-Type: " + type + "\r\n\r\n" + body).getBytes("UTF-8"));
    }

    private void stream(OutputStream o) throws IOException, InterruptedException {
        o.write("HTTP/1.0 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=frame\r\n\r\n".getBytes("US-ASCII"));
        long seen = 0;
        int waited = 0;
        while (!server.isClosed()) {
            Source source = video;
            if (source == null) {
                Thread.sleep(500);
                if (++waited > 10) return;
                continue;
            }
            Source.Frame f = source.next(seen);
            if (f == null) return;
            seen = f.number;
            o.write(("--frame\r\nContent-Type: image/jpeg\r\nContent-Length: " + f.jpeg.length + "\r\n\r\n").getBytes("US-ASCII"));
            o.write(f.jpeg);
            o.write("\r\n".getBytes("US-ASCII"));
        }
    }
}
