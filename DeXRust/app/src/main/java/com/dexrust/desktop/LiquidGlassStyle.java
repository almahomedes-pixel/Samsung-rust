package com.dexrust.desktop;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.View;

/**
 * Superficies esmeriladas del escritorio, renderizadas con primitivas compatibles con Android 10.
 * Tonos del DeX del Galaxy S25 Ultra: grafito azulado translúcido, reflejo superior y un pelo de luz.
 */
public final class LiquidGlassStyle {
    private LiquidGlassStyle() {}
    public static final String PREFS = "dex_wall";
    public static final String KEY_ENABLED = "liquid_glass_enabled";
    public static final String KEY_QUICK = "glass_quick_opacity";
    public static final String KEY_RECENTS = "glass_recents_opacity";
    public static final String KEY_CLOCK = "glass_clock_opacity";
    public static final String KEY_APPS = "glass_apps_opacity";
    public static final String KEY_NOTIFICATIONS = "glass_notifications_opacity";

    /** Color base de la superficie, arriba más claro que abajo (luz cenital de One UI). */
    private static final int TOP = 0xFF232C3D;
    private static final int BOTTOM = 0xFF11161F;

    private static int argb(int alpha, int color) { return (Math.max(0, Math.min(255, alpha)) << 24) | (color & 0x00FFFFFF); }

    public static GradientDrawable panel(int opacity, boolean enabled, float density) {
        int p = enabled ? Math.max(0, Math.min(100, opacity)) : 100;
        int top = Math.round(0x4A + (0xF4 - 0x4A) * p / 100f);
        int bottom = Math.round(0x38 + (0xEC - 0x38) * p / 100f);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{argb(top, TOP), argb(bottom, BOTTOM)});
        d.setCornerRadius(24f * density);
        d.setStroke((int) Math.max(1f, density), enabled ? 0x30CFE2FF : 0x18FFFFFF);
        return d;
    }

    public static GradientDrawable chip(int opacity, boolean enabled, float density) {
        int p = enabled ? Math.max(0, Math.min(100, opacity)) : 100;
        int a = Math.round(0x14 + (0x52 - 0x14) * p / 100f);
        GradientDrawable d = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{argb(a, 0xFFFFFFFF), argb(Math.max(8, a - 10), Color.WHITE)});
        d.setCornerRadius(18f * density);
        d.setStroke((int) Math.max(1f, density), 0x24DCEBFF);
        return d;
    }

    public static void apply(View v, int opacity, boolean enabled, int elevationDp, float density) {
        if (v == null) return;
        v.setBackground(panel(opacity, enabled, density));
        v.setElevation(elevationDp * density);
        v.setClipToOutline(true);
    }
}
