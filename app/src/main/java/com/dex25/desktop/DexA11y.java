package com.dex25.desktop;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/**
 * Puente para que los botones Atrás / Inicio / Recientes de la barra del escritorio manden sobre
 * CUALQUIER app. Sin este servicio activado (Ajustes del sistema → Accesibilidad → DeX) un launcher
 * no puede controlar la navegación de procesos ajenos: no es un capricho del diseño, es Android.
 */
public class DexA11y extends AccessibilityService {

    private static DexA11y service;

    /** onServiceConnected() no recibe argumentos: es void sin parámetros. */
    @Override public void onServiceConnected() {
        service = this;
        super.onServiceConnected();
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override public void onInterrupt() { }

    /** onDestroy() viene de Service y devuelve void, no boolean. */
    @Override public void onDestroy() {
        service = null;
        super.onDestroy();
    }

    static boolean enabled() { return service != null; }

    static boolean back() { return service != null && service.performGlobalAction(GLOBAL_ACTION_BACK); }

    static boolean home() { return service != null && service.performGlobalAction(GLOBAL_ACTION_HOME); }

    static boolean recents() { return service != null && service.performGlobalAction(GLOBAL_ACTION_RECENTS); }

    /** GLOBAL_ACTION_TAKE_SCREENSHOT existe desde API 28: es la única captura posible sin MediaProjection. */
    static boolean screenshot() {
        return service != null && service.performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT);
    }
}
