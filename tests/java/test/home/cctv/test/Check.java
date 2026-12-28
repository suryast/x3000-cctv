package home.cctv.test;

/** The few assertions these tests need, so that no test library is downloaded. */
final class Check {
    static void that(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    static void equal(Object want, Object got, String what) {
        if (!want.equals(got)) throw new AssertionError(what + ": wanted " + want + ", got " + got);
    }

    static void contains(String text, String part) {
        if (!text.contains(part)) throw new AssertionError("missing \"" + part + "\" in:\n" + text);
    }
}
