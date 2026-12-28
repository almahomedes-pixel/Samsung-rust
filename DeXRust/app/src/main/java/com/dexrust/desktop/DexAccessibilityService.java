package com.dexrust.desktop;

import android.accessibilityservice.AccessibilityService;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

/** Atajos globales: Alt+Q atrás, Alt+H escritorio, Alt+R recientes. Detecta qué ventanas siguen abiertas. */
public class DexAccessibilityService extends AccessibilityService {
    private static DexAccessibilityService instance;
    static Runnable onWindowsChanged;

    @Override protected void onServiceConnected() { instance = this; }
    @Override public void onDestroy() { instance = null; super.onDestroy(); }

    @Override public void onAccessibilityEvent(AccessibilityEvent e) {
        if (onWindowsChanged != null) onWindowsChanged.run();
    }

    static java.util.Set<String> visiblePackages() {
        java.util.Set<String> out = new java.util.HashSet<>();
        if (instance == null) return out;
        for (android.view.accessibility.AccessibilityWindowInfo w : instance.getWindows()) {
            android.view.accessibility.AccessibilityNodeInfo root = w.getRoot();
            if (root != null && root.getPackageName() != null) out.add(root.getPackageName().toString());
        }
        return out;
    }

    static boolean showRecents() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_RECENTS);
    }

    /** Atrás e inicio: los pedía DesktopActivity pero no estaban declarados. */
    static boolean performBack() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_BACK);
    }

    static boolean performHome() {
        return instance != null && instance.performGlobalAction(GLOBAL_ACTION_HOME);
    }
    @Override public void onInterrupt() {}

    @Override
    protected boolean onKeyEvent(KeyEvent e) {
        if (!e.isAltPressed()) return false;
        int action;
        switch (e.getKeyCode()) {
            case KeyEvent.KEYCODE_Q: action = GLOBAL_ACTION_BACK; break;
            case KeyEvent.KEYCODE_H: action = GLOBAL_ACTION_HOME; break;
            case KeyEvent.KEYCODE_R: action = GLOBAL_ACTION_RECENTS; break;
            default: return false;
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) performGlobalAction(action);
        return true;
    }
}
