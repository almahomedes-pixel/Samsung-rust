package com.dexrust.desktop;

import android.app.Activity;
import android.view.Display;
import android.view.WindowManager;

/** Pide a Android la tasa de refresco más alta de la pantalla (90/120 Hz si existe). */
final class DisplayHz {
    static Display.Mode best(Activity a) {
        Display display = a.getWindowManager().getDefaultDisplay();
        Display.Mode now = display.getMode(), best = now;
        for (Display.Mode m : display.getSupportedModes()) {
            if (m.getPhysicalWidth() == now.getPhysicalWidth()
                    && m.getPhysicalHeight() == now.getPhysicalHeight()
                    && m.getRefreshRate() > best.getRefreshRate()) best = m;
        }
        return best;
    }

    static void useHighest(Activity a) {
        WindowManager.LayoutParams lp = a.getWindow().getAttributes();
        lp.preferredDisplayModeId = best(a).getModeId();
        a.getWindow().setAttributes(lp);
    }
}
