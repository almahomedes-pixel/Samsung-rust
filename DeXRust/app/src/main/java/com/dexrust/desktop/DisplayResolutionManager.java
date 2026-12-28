package com.dexrust.desktop;

import android.app.Activity;
import android.content.Context;
import android.hardware.display.DisplayManager;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.WindowManager;
import java.util.Arrays;
import java.util.List;

/**
 * Gestiona el lienzo virtual DeX y la escala interna sobre la pantalla real del dispositivo
 * (ej. Galaxy S9 SM-G9600, Android 10). NO muta DisplayMetrics.density ni anuncia panel 4K físico.
 */
public class DisplayResolutionManager {
    public static class ResolutionPreset {
        public final String label;
        public final int virtualWidth, virtualHeight, referenceDpi;
        public final float virtualScale;
        public final boolean virtualCanvasOnly;

        public ResolutionPreset(String label, int virtualWidth, int virtualHeight, int referenceDpi, float virtualScale, boolean virtualCanvasOnly) {
            this.label = label;
            this.virtualWidth = virtualWidth;
            this.virtualHeight = virtualHeight;
            this.referenceDpi = referenceDpi;
            this.virtualScale = virtualScale;
            this.virtualCanvasOnly = virtualCanvasOnly;
        }
    }

    public static final List<ResolutionPreset> PRESETS = Arrays.asList(
        new ResolutionPreset("HD+ Virtual (1600x900)", 1600, 900, 160, 0.85f, true),
        new ResolutionPreset("FHD Virtual (1920x1080)", 1920, 1080, 213, 1.00f, true),
        new ResolutionPreset("QHD Virtual (2560x1440)", 2560, 1440, 260, 1.15f, true),
        new ResolutionPreset("4K Lienzo (3840x2160)", 3840, 2160, 320, 1.25f, true)
    );

    public static int getRealDisplayWidth(Context context) {
        DisplayMetrics dm = new DisplayMetrics();
        WindowManager wm = (WindowManager) context.getSystemService(Context.WINDOW_SERVICE);
        if (wm != null && wm.getDefaultDisplay() != null) {
            wm.getDefaultDisplay().getRealMetrics(dm);
            return Math.max(dm.widthPixels, dm.heightPixels);
        }
        return 1920;
    }

    public static ResolutionPreset detectBestHardwarePreset(Context context) {
        DisplayManager dm = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
        int maxW = getRealDisplayWidth(context);
        if (dm != null) {
            for (Display d : dm.getDisplays()) {
                if (d.getDisplayId() != Display.DEFAULT_DISPLAY) {
                    DisplayMetrics out = new DisplayMetrics();
                    d.getRealMetrics(out);
                    maxW = Math.max(maxW, Math.max(out.widthPixels, out.heightPixels));
                }
            }
        }
        if (maxW >= 2560) return PRESETS.get(2); // QHD Virtual para paneles WQHD+ (como S9)
        if (maxW >= 1920) return PRESETS.get(1); // FHD Virtual
        return PRESETS.get(0);
    }

    public static void applyPreset(Activity activity, ResolutionPreset preset) {
        DisplayMetrics real = new DisplayMetrics();
        activity.getWindowManager().getDefaultDisplay().getRealMetrics(real);
        RustBridge.nativeSetDisplayProfile(
            preset.label,
            preset.virtualWidth,
            preset.virtualHeight,
            real.densityDpi > 0 ? real.densityDpi : preset.referenceDpi,
            preset.virtualScale
        );
    }
}
