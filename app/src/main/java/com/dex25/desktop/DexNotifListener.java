package com.dex25.desktop;

import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/**
 * Colecciona las notificaciones reales del sistema para el panel del escritorio. Requiere que el
 * usuario dé permiso en Ajustes → Notificaciones → Acceso de notificación → DeX; sin permiso el
 * panel se muestra vacío (no se inventan notificaciones).
 */
public class DexNotifListener extends NotificationListenerService {

    private static final List<String[]> ITEMS = new ArrayList<>();
    private static Runnable onUpdate;

    public static synchronized List<String[]> snapshot() { return new ArrayList<>(ITEMS); }

    public static synchronized void clearAll() { ITEMS.clear(); }

    static void setOnUpdate(Runnable r) { onUpdate = r; }

    @Override public void onListenerConnected() {
        syncAll();
    }

    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        put(sbn);
        notifyUi();
    }

    @Override public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null) return;
        String key = sbn.getKey();
        synchronized (ITEMS) {
            for (int i = ITEMS.size() - 1; i >= 0; i--) {
                if (key != null && key.equals(ITEMS.get(i)[0])) ITEMS.remove(i);
            }
        }
        notifyUi();
    }

    private void syncAll() {
        StatusBarNotification[] active = getActiveNotifications();
        synchronized (ITEMS) {
            ITEMS.clear();
            if (active != null) for (StatusBarNotification sbn : active) put(sbn);
        }
        notifyUi();
    }

    private void put(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        String title = n == null || n.extras == null ? sbn.getPackageName()
                : String.valueOf(n.extras.getCharSequence(Notification.EXTRA_TITLE, sbn.getPackageName()));
        String text = n == null || n.extras == null ? ""
                : String.valueOf(n.extras.getCharSequence(Notification.EXTRA_TEXT, ""));
        synchronized (ITEMS) {
            for (int i = ITEMS.size() - 1; i >= 0; i--) {
                if (sbn.getKey() != null && sbn.getKey().equals(ITEMS.get(i)[0])) ITEMS.remove(i);
            }
            ITEMS.add(0, new String[]{sbn.getKey(), sbn.getPackageName(), title, text});
            while (ITEMS.size() > 24) ITEMS.remove(ITEMS.size() - 1);
        }
    }

    private void notifyUi() {
        Runnable r;
        synchronized (DexNotifListener.class) { r = onUpdate; }
        if (r != null) r.run();
    }
}
