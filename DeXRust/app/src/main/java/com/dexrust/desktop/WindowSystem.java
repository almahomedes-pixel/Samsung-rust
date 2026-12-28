package com.dexrust.desktop;

import android.app.Activity;
import android.app.ActivityOptions;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.provider.Settings;
import android.view.View;

/** Apps reales en ventanas freeform de Android 10. */
final class WindowSystem {
    static final int FLOAT = 0, FULL = 1, LEFT = 2, RIGHT = 3;
    private static final int WINDOWING_MODE_FREEFORM = 5;

    static boolean freeformAvailable(Activity a) {
        return a.getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT)
                || Settings.Global.getInt(a.getContentResolver(), "enable_freeform_support", 0) == 1;
    }

    /** Rect en coordenadas de pantalla dentro del lienzo del escritorio. */
    static Rect bounds(View canvas, int mode, int cascade) {
        int[] o = new int[2];
        canvas.getLocationOnScreen(o);
        int w = canvas.getWidth(), h = canvas.getHeight();
        Rect r = new Rect(0, 0, w, h);
        if (mode == LEFT) r.right = w / 2;
        else if (mode == RIGHT) r.left = w / 2;
        else if (mode == FLOAT) {
            int step = (cascade % 6) * 40;
            r.set(0, 0, w * 3 / 5, h * 3 / 4);
            r.offset(Math.min(48 + step, w - r.width()), Math.min(32 + step, h - r.height()));
        }
        r.offset(o[0], o[1]);
        return r;
    }

    static boolean launch(Activity a, String pkg, Rect bounds) {
        Intent i = a.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return false;
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ActivityOptions opts = ActivityOptions.makeBasic();
        opts.setLaunchBounds(bounds);
        try {
            ActivityOptions.class.getMethod("setLaunchWindowingMode", int.class)
                    .invoke(opts, WINDOWING_MODE_FREEFORM);
            a.startActivity(i, opts.toBundle());
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
