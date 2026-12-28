package home.cctv.test;

import android.net.wifi.WifiConfiguration;
import android.os.Environment;
import android.os.Handler;
import android.view.SurfaceView;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.sony.scalar.hardware.CameraEx;
import com.sony.scalar.hardware.CameraSequence;
import com.sony.scalar.hardware.DeviceMemory;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.Socket;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;

/** The app's web server and Wi-Fi handling, on this machine's port 8080. */
final class AppTest {
    private static final String PASSWORD = "made-up: password \u00e9";
    private static final String LOGIN = "viewer:" + PASSWORD;
    private static MainActivity app;

    private static String basic(String pair) throws Exception {
        return "Authorization: Basic " + java.util.Base64.getEncoder().encodeToString(pair.getBytes("UTF-8"));
    }

    private static MainActivity create(File folder, boolean withAssets) {
        Handler.reset();
        CameraSequence.queue.clear();
        CameraSequence.refuseStop = false;
        CameraEx.refuseOpen = CameraEx.refuseMovieMode = CameraEx.refuseFlip = CameraEx.refuseRelease = false;
        SurfaceView.last = null;
        Environment.card = folder;
        MainActivity a = new MainActivity();
        a.folder = folder;
        if (withAssets) {
            a.assets.put("wifi.txt", "Made-up Network\nmade-up password\n");
            a.assets.put("login.txt", LOGIN + "\n");
        }
        a.onCreate(null);
        return a;
    }

    /**
     * Closes the app and waits until port 8080 is free again. The app's own
     * close returns a moment before the port is released, and on Linux the next
     * test's request could still reach the app being closed. Also run after each
     * test, so that a failed one does not leave its server behind.
     */
    static void close() throws Exception {
        if (app == null) return;
        app.onPause();
        for (long end = System.currentTimeMillis() + 5000; ; Thread.sleep(5)) {
            try {
                new java.net.ServerSocket(8080).close();
                return;
            } catch (IOException stillListening) {
                if (System.currentTimeMillis() > end) throw stillListening;
            }
        }
    }

    private static File temporary() throws IOException {
        return Files.createTempDirectory("cctv-test").toFile();
    }

    private static Socket send(String head, byte[] body) throws Exception {
        for (int tries = 0; ; tries++) {
            try {
                Socket s = new Socket("127.0.0.1", 8080);
                s.setSoTimeout(10000);
                s.getOutputStream().write((head + "\r\n\r\n").getBytes("US-ASCII"));
                s.getOutputStream().write(body);
                return s;
            } catch (IOException e) {
                if (tries > 100) throw e;
                Thread.sleep(20);
            }
        }
    }

    private static String get(String head, byte[] body) throws Exception {
        try (Socket s = send(head, body)) {
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            InputStream in = s.getInputStream();
            byte[] buffer = new byte[4096];
            try {
                for (int n = in.read(buffer); n > 0; n = in.read(buffer)) all.write(buffer, 0, n);
            } catch (java.net.SocketException reset) {
                // The app closed with part of the request unread.
            }
            return all.toString("ISO-8859-1");
        }
    }

    private static String get(String path) throws Exception {
        return get("GET " + path + " HTTP/1.0\r\n" + basic(LOGIN), new byte[0]);
    }

    private static void waitForPosted() throws InterruptedException {
        for (int i = 0; i < 200; i++) {
            synchronized (Handler.posted) {
                if (!Handler.posted.isEmpty()) return;
            }
            Thread.sleep(10);
        }
    }

    static void joinsOnlyASavedNetworkAndShowsItsAddress() throws Exception {
        app = create(temporary(), true);
        app.wifiManager.refuseEnable = true;
        app.onResume();
        Check.equal("APO/NO", app.broadcasts.get(0).extra, "auto power off held");
        for (int i = 0; i < 6; i++) {
            Handler.runPosted();
            Handler.runDelayed();
        }
        Check.contains(TextView.last.text, "Wi-Fi starting");
        Check.that(app.wifiManager.enableCalls > 1, "asks for Wi-Fi again");

        WifiConfiguration other = new WifiConfiguration();
        other.SSID = "\"Someone else\"";
        WifiConfiguration saved = new WifiConfiguration();
        saved.SSID = "\"Made-up Network\"";
        saved.networkId = 4;
        app.wifiManager.networks = new ArrayList<WifiConfiguration>(Arrays.asList(other, saved));
        app.wifiManager.enabled = true;
        for (int i = 0; i < 12; i++) Handler.runDelayed();
        Check.contains(TextView.last.text, "Joining Made-up Network");
        Check.that(app.wifiManager.reconnects >= 2, "reconnects again while waiting");

        app.wifiManager.ip = 192 | 0 << 8 | 2 << 16 | 7 << 24;  // a documentation address
        Handler.runDelayed();
        Check.equal("Mini CCTV\n192.0.2.7:8080", TextView.last.text, "screen");
        Check.contains(get("/log"), "using the camera's saved network");
        close();
        Check.equal("APO/NORMAL", app.broadcasts.get(app.broadcasts.size() - 1).extra, "auto power off back");
    }

    static void saysWhenTheNetworkIsNotSaved() throws Exception {
        app = create(temporary(), true);
        app.onResume();
        Handler.runPosted();
        Check.contains(get("/log"), "no saved network for Made-up Network");
        close();
    }

    static void servesTheViewAndTheStream() throws Exception {
        File folder = temporary();
        app = create(folder, true);
        app.onResume();
        Check.contains(get("/"), "<img src=/stream");
        waitForPosted();
        Handler.runPosted();
        Check.that(SurfaceView.last != null, "a viewer starts the camera");
        SurfaceView.last.callback.surfaceCreated(null);
        SurfaceView.last.callback.surfaceChanged(null, 0, 1, 1);
        CameraSequence.queue.add(new DeviceMemory(new byte[] {(byte) 0xff, (byte) 0xd8, 'h', 'i', (byte) 0xff, (byte) 0xd9}));
        Handler.runDelayed();
        String stream = get("/stream");
        Check.contains(stream, "multipart/x-mixed-replace; boundary=frame");
        Check.contains(stream, "Content-Length: 6\r\n\r\n");
        Check.contains(get("/log"), "preview frames 1");
        Check.contains(new String(Files.readAllBytes(new File(folder, "CCTVTEST.TXT").toPath()), "UTF-8"),
                "starting the camera");
        SurfaceView.last.callback.surfaceDestroyed(null);
        Check.that(CameraEx.last.released, "camera released with the screen");
        close();
        Check.equal(1, FrameLayout.last.children.size(), "surface removed");
    }

    static void givesUpOnAStreamWhenTheCameraDoesNotStart() throws Exception {
        app = create(temporary(), true);
        app.onResume();
        String stream = get("/stream");
        Check.that(!stream.contains("--frame"), "no pictures");
        close();
    }

    private static void refused(String path, String header) throws Exception {
        String reply = get("GET " + path + " HTTP/1.0" + (header == null ? "" : "\r\n" + header), new byte[0]);
        Check.contains(reply, "401 Unauthorized");
        Check.contains(reply, "WWW-Authenticate: Basic realm=");
        Check.that(!reply.contains("uptime") && !reply.contains("<img") && !reply.contains("--frame"),
                "nothing served on " + path);
    }

    static void refusesAMissingOrWrongPassword() throws Exception {
        app = create(temporary(), true);
        app.onResume();
        Handler.runPosted();
        Handler.posted.clear();
        for (String path : new String[] {"/", "/stream", "/log", "/anything"}) {
            refused(path, null);
            refused(path, basic("viewer:wrong"));
        }
        refused("/", basic(LOGIN + "x"));
        refused("/", basic("someone:" + PASSWORD));
        refused("/", basic("viewer:"));
        refused("/", basic(PASSWORD));
        refused("/", "Authorization: Bearer " + PASSWORD);
        refused("/", "Authorization: Basic !!!!a");
        Check.that(Handler.posted.isEmpty(), "a refused viewer does not start the camera");
        String log = get("/log");
        Check.contains(log, "uptime");
        Check.that(!log.contains("made-up: password") && !log.contains("made-up password"), "passwords not logged");
        Check.contains(get("GET /log HTTP/1.0\r\n" + basic(LOGIN).replace("Authorization: Basic", "authorization: basic"),
                new byte[0]), "uptime");
        close();
    }

    static void refusesEverythingWhenBuiltWithoutAPassword() throws Exception {
        for (String built : new String[] {null, "", "viewer:", ":secret", "no-colon"}) {
            app = create(temporary(), false);
            if (built != null) app.assets.put("login.txt", built);
            app.onCreate(null);
            app.onResume();
            refused("/log", basic(built == null ? "viewer:" : built));
            close();
        }
    }

    static void takesNoCodeOverTheNetwork() throws Exception {
        app = create(temporary(), true);
        app.onResume();
        String reply = get("POST /code HTTP/1.0\r\nContent-Length: 3\r\nX-Key: made-up-key\r\n"
                + basic(LOGIN), "dex".getBytes("US-ASCII"));
        Check.that(!reply.contains("loaded"), "nothing loaded");
        Check.that(!new File(app.folder, "code").exists(), "nothing saved");
        close();
    }

    static void aMalformedRequestDoesNotCrashTheApp() throws Exception {
        File folder = temporary();
        app = create(folder, true);
        app.onResume();
        get("GET / HTTP/1.0\r\nContent-Length: lots", new byte[0]);
        Thread.sleep(300);  // a crash is written after the connection closes
        Check.that(!new File(folder, "crash.txt").exists(), "no crash");
        Check.contains(get("/log"), "Mini CCTV");
        close();
    }

    static void recordsACrashAndShowsItNextTime() throws Exception {
        File folder = temporary();
        final boolean[] passedOn = {false};
        Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            public void uncaughtException(Thread t, Throwable e) {
                passedOn[0] = true;
            }
        });
        try {
            create(folder, true);
            Thread.getDefaultUncaughtExceptionHandler()
                    .uncaughtException(Thread.currentThread(), new IllegalStateException("made-up crash"));
            Check.that(passedOn[0], "passed to Android");
            app = create(folder, false);
            app.assets.put("login.txt", LOGIN);
            app.onCreate(null);
            app.onResume();
            String log = get("/log");
            Check.contains(log, "last crash:");
            Check.contains(log, "made-up crash");
            Check.contains(log, "no wifi.txt");
            close();
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before);
        }
    }
}
