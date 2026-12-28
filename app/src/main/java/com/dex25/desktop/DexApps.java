package com.dex25.desktop;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Catálogo de apps instaladas, leído con APIs del marco (sin dependencias de AndroidX). */
final class DexApps {

    static final class App {
        final String pkg;
        final String label;
        final Drawable icon;
        final String activity;

        App(String pkg, String label, Drawable icon, String activity) {
            this.pkg = pkg;
            this.label = label;
            this.icon = icon;
            this.activity = activity;
        }
    }

    private DexApps() {}

    static List<App> load(Context c) {
        List<App> out = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        Intent probe = new Intent(Intent.ACTION_MAIN, null);
        probe.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> found = pm.queryIntentActivities(probe, 0);
        Locale locale = Locale.getDefault();
        for (ResolveInfo info : found) {
            if (info.activityInfo == null) continue;
            if (c.getPackageName().equals(info.activityInfo.packageName)) continue;
            String label = info.loadLabel(pm).toString();
            out.add(new App(info.activityInfo.packageName, label, info.loadIcon(pm),
                    info.activityInfo.name));
        }
        out.sort((a, b) -> a.label.toLowerCase(locale).compareTo(b.label.toLowerCase(locale)));
        return out;
    }

    static Intent launch(Context c, App app) {
        if (app == null) return null;
        Intent direct = c.getPackageManager().getLaunchIntentForPackage(app.pkg);
        if (direct != null) {
            direct.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            return direct;
        }
        Intent explicit = new Intent(Intent.ACTION_MAIN);
        explicit.addCategory(Intent.CATEGORY_LAUNCHER);
        explicit.setClassName(app.pkg, app.activity);
        explicit.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return explicit;
    }
}
