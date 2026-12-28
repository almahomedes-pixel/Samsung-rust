package com.dexrust.desktop;

import android.app.Notification;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.ArrayList;
import java.util.List;

public class DexNotificationListenerService extends NotificationListenerService {
    public static class LiveNotif {
        public final String key;
        public final String pkg;
        public final String title;
        public final String text;
        public LiveNotif(String key, String pkg, String title, String text) {
            this.key = key; this.pkg = pkg; this.title = title; this.text = text;
        }
    }

    private static volatile DexNotificationListenerService instance;

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        instance = this;
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        instance = null;
    }

    public static boolean isEnabled(Context context) {
        String flat = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        if (flat == null) return false;
        ComponentName cn = new ComponentName(context, DexNotificationListenerService.class);
        return flat.contains(cn.flattenToString()) || flat.contains(cn.getPackageName());
    }

    public static void requestPermission(Context context) {
        Intent intent = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    public static List<LiveNotif> getActiveNotificationsSafe() {
        List<LiveNotif> out = new ArrayList<>();
        DexNotificationListenerService svc = instance;
        if (svc == null) return out;
        try {
            StatusBarNotification[] list = svc.getActiveNotifications();
            if (list == null) return out;
            for (StatusBarNotification sbn : list) {
                Notification n = sbn.getNotification();
                Bundle extras = n != null ? n.extras : null;
                CharSequence title = extras != null ? extras.getCharSequence(Notification.EXTRA_TITLE) : null;
                CharSequence text = extras != null ? extras.getCharSequence(Notification.EXTRA_TEXT) : null;
                out.add(new LiveNotif(
                    sbn.getKey(),
                    sbn.getPackageName(),
                    title != null ? title.toString() : sbn.getPackageName(),
                    text != null ? text.toString() : ""
                ));
            }
        } catch (SecurityException ignored) {
        }
        return out;
    }

    public static boolean dismissNotification(String key) {
        DexNotificationListenerService svc = instance;
        if (svc == null || key == null) return false;
        try {
            svc.cancelNotification(key);
            return true;
        } catch (SecurityException ignored) {
            return false;
        }
    }
}
