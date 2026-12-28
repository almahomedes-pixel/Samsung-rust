package com.dexrust.desktop;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;

public class DexPrefsManager {
    private static final String PREFS = "dexrust_prefs";
    private static final String KEY_ORDER = "shortcut_order";
    private static final String KEY_FOLDERS = "saf_folders";

    public static void saveShortcutOrder(Context ctx, List<String> labels) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        sp.edit().putString(KEY_ORDER, String.join("||", labels)).apply();
    }

    public static List<String> loadShortcutOrder(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_ORDER, "");
        List<String> res = new ArrayList<>();
        if (raw != null && !raw.isEmpty()) {
            for (String s : raw.split(java.util.regex.Pattern.quote("||"))) {
                if (!s.trim().isEmpty()) res.add(s.trim());
            }
        }
        return res;
    }

    public static void saveFolderUri(Context ctx, String uri) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<String> list = loadFolderUris(ctx);
        if (!list.contains(uri)) {
            list.add(uri);
            sp.edit().putString(KEY_FOLDERS, String.join("||", list)).apply();
        }
    }

    public static List<String> loadFolderUris(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = sp.getString(KEY_FOLDERS, "");
        List<String> res = new ArrayList<>();
        if (raw != null && !raw.isEmpty()) {
            for (String s : raw.split(java.util.regex.Pattern.quote("||"))) {
                if (!s.trim().isEmpty()) res.add(s.trim());
            }
        }
        return res;
    }
}
