package android.os;

import java.util.ArrayList;
import java.util.List;

/** Fake main thread: a test decides when posted and delayed work runs. */
public class Handler {
    public static final List<Runnable> posted = new ArrayList<Runnable>();
    public static final List<Runnable> delayed = new ArrayList<Runnable>();

    public boolean post(Runnable r) {
        synchronized (posted) { posted.add(r); }
        return true;
    }

    public boolean postDelayed(Runnable r, long ms) {
        synchronized (posted) { delayed.add(r); }
        return true;
    }

    public void removeCallbacks(Runnable r) {
        synchronized (posted) {
            while (posted.remove(r)) { }
            while (delayed.remove(r)) { }
        }
    }

    public static void runPosted() { drain(posted); }
    public static void runDelayed() { drain(delayed); }

    private static void drain(List<Runnable> queue) {
        List<Runnable> now;
        synchronized (posted) {
            now = new ArrayList<Runnable>(queue);
            queue.clear();
        }
        for (Runnable r : now) r.run();
    }

    public static void reset() {
        synchronized (posted) {
            posted.clear();
            delayed.clear();
        }
    }
}
