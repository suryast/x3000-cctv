package home.cctv.test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;

/** Runs every static no-argument method of the test classes, except close(). */
public final class RunTests {
    public static void main(String[] args) throws Exception {
        int run = 0;
        int failed = 0;
        for (Class<?> group : new Class<?>[] {VideoTest.class, AppTest.class}) {
            for (Method m : group.getDeclaredMethods()) {
                if (!Modifier.isStatic(m.getModifiers()) || Modifier.isPrivate(m.getModifiers())
                        || m.getParameterTypes().length != 0 || m.getReturnType() != void.class
                        || m.getName().equals("close")) continue;
                run++;
                try {
                    m.invoke(null);
                    System.out.println("ok   " + group.getSimpleName() + "." + m.getName());
                } catch (InvocationTargetException e) {
                    failed++;
                    System.out.println("FAIL " + group.getSimpleName() + "." + m.getName());
                    e.getCause().printStackTrace(System.out);
                } finally {
                    AppTest.close();
                }
            }
        }
        System.out.println(run + " Java tests, " + failed + " failed");
        System.exit(failed == 0 && run > 0 ? 0 : 1);
    }
}
