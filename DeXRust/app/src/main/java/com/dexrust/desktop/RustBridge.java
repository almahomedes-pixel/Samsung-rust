package com.dexrust.desktop;

public class RustBridge {
    static {
        System.loadLibrary("dexrust_core");
    }

    public static native void nativeSetDisplayProfile(String label, int width, int height, int dpi, float scaleFactor);
    public static native int nativeOpenWindow(String packageName, String title);
    public static native void nativeUpdateWindowBounds(int id, int x, int y, int width, int height);
    public static native void nativeSnapWindow(int id, int modeCode);
    public static native void nativeFocusWindow(int id);
    public static native void nativeCloseWindow(int id);
    public static native void nativeSetWorkspace(int ws);
    public static native int nativeGetWorkspace();
    public static native void nativePushNotification(String app, String title, String body);
    public static native void nativeClearNotifications();
    public static native String nativeGetNotificationsJson();
    public static native void nativeUpdateToggles(int wifi, int bt, int dnd, int brightness, int volume, String ime, int wallpaperIdx);
    public static native String nativeGetWindowsJson();
    public static native void nativeSetClipboardPreview(String text);
    public static native String nativeGetClipboardPreview();
    public static native void nativeSetMouseLocked(int locked);
    public static native int nativeIsMouseLocked();
    public static native void nativeClampWindowsToCanvas(int canvasWidth, int canvasHeight);
}
