package com.dexrust.desktop;

import android.app.Activity;
import android.graphics.Point;

/** Cambia la resolución real. Requiere WRITE_SECURE_SETTINGS. */
final class RealResolution {
    private static Object wm() throws Exception {
        return Class.forName("android.view.WindowManagerGlobal").getMethod("getWindowManagerService").invoke(null);
    }

    private static void call(String name, Class<?>[] types, Object... args) throws Exception {
        Class.forName("android.view.IWindowManager").getMethod(name, types).invoke(wm(), args);
    }

    /** width = lado corto en píxeles (720, 1080, 1440); 0 restaura la de fábrica. */
    static void apply(Activity a, int width) throws Exception {
        int userId = android.os.Process.myUid() / 100000;
        if (width == 0) {
            call("clearForcedDisplaySize", new Class<?>[]{int.class}, 0);
            call("clearForcedDisplayDensityForUser", new Class<?>[]{int.class, int.class}, 0, userId);
            return;
        }
        Point p = new Point();
        a.getWindowManager().getDefaultDisplay().getRealSize(p);
        int shortSide = Math.min(p.x, p.y), longSide = Math.max(p.x, p.y);
        int height = Math.round(width * (float) longSide / shortSide);
        // Densidad fija: a más resolución, todo se ve más pequeño.
        int dpi = android.util.DisplayMetrics.DENSITY_DEVICE_STABLE;
        call("setForcedDisplaySize", new Class<?>[]{int.class, int.class, int.class}, 0, width, height);
        call("setForcedDisplayDensityForUser", new Class<?>[]{int.class, int.class, int.class}, 0, dpi, userId);
    }
}
