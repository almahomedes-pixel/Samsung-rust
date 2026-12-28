package com.dexrust.desktop;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;

import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Movimiento del escritorio: las ventanas y los paneles nacen del punto tocado y vuelven a él,
 * pero todo con resortes (DexSpring) en lugar de duraciones fijas, como hace One UI 7.
 *
 * Cada superficie tiene su propia firma de movimiento, igual que el DeX del S25 Ultra:
 * el cajón de apps sube desde la barra, el panel rápido se desliza desde la esquina del reloj,
 * las notificaciones entran desde el borde derecho y los recientes se acercan desde el centro.
 */
final class DexAnim {
    private static final Set<View> closing = Collections.newSetFromMap(new WeakHashMap<>());
    static float touchX, touchY;

    // Modos de entrada
    private static final int POP = 0, RISE = 1, SLIDE_END = 2, ZOOM = 3, WINDOW = 4;

    static void touch(float x, float y) { touchX = x; touchY = y; }

    /**
     * Retroalimentación táctil de un icono: se hunde al pulsar y vuelve con un rebote corto.
     * No consume el evento, así que el click y el long-click siguen funcionando.
     */
    static void icon(View v, boolean spin) {
        if (v == null) return;
        v.setOnTouchListener((view, e) -> {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) {
                view.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                DexSpring.scale(view, 0.86f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
                DexSpring.translationY(view, -dp(view, 1.5f), DexSpring.SNAP_K, DexSpring.SNAP_Z);
            } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                DexSpring.scale(view, 1f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
                DexSpring.translationY(view, 0f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
                if (spin && a == MotionEvent.ACTION_UP) {
                    DexSpring.rotation(view, view.getRotation() + 180f);
                }
            }
            return false;
        });
    }

    /** Pulso corto al activar algo (teselas del panel rápido, fichas de resolución). */
    static void pulse(View v) {
        if (v == null) return;
        DexSpring.scale(v, 0.93f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.after(90L, () -> DexSpring.scale(v, 1f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z));
    }

    static boolean isOpen(View v) {
        return v != null && v.getVisibility() == View.VISIBLE && !closing.contains(v);
    }

    static void show(View v) { show(v, null); }

    static void show(View v, Runnable end) {
        if (v == null) { if (end != null) end.run(); return; }
        if (isOpen(v)) { if (end != null) end.run(); return; }
        v.animate().cancel();
        DexSpring.stop(v);
        closing.remove(v);
        int mode = modeFor(v);
        float x = touchX, y = touchY;
        if (mode == RISE) {
            v.setAlpha(0f);
            v.setScaleX(0.97f);
            v.setScaleY(0.97f);
            v.setTranslationY(dp(v, 26));
        } else if (mode == SLIDE_END) {
            v.setAlpha(0f);
            v.setScaleX(0.98f);
            v.setScaleY(0.98f);
            v.setTranslationX(dp(v, 34));
            v.setTranslationY(0f);
        } else if (mode == ZOOM) {
            v.setAlpha(0f);
            v.setScaleX(0.9f);
            v.setScaleY(0.9f);
            v.setTranslationY(dp(v, 10));
        } else if (mode == WINDOW) {
            v.setAlpha(0f);
            v.setScaleX(0.88f);
            v.setScaleY(0.88f);
            v.setTranslationY(0f);
        } else {
            v.setAlpha(0f);
            v.setTranslationY(dp(v, 18));
            v.setScaleX(0.94f);
            v.setScaleY(0.94f);
        }
        if (mode != SLIDE_END) v.setTranslationX(0f);
        v.setVisibility(View.VISIBLE);
        v.setPivotX(v.getWidth() / 2f);
        v.setPivotY(v.getHeight() / 2f);
        v.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                v.getViewTreeObserver().removeOnPreDrawListener(this);
                if (closing.contains(v)) return true;
                if (mode == POP || mode == WINDOW) {
                    pivot(v, x, y);
                } else {
                    // Los paneles de borde crecen desde su propio centro, no desde el dedo.
                    v.setPivotX(v.getWidth() / 2f);
                    v.setPivotY(v.getHeight() / 2f);
                }
                // La opacidad va más rápida que la geometría: la superficie "aparece" y luego se asienta.
                DexSpring.alpha(v, 1f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
                switch (mode) {
                    case RISE:
                        DexSpring.scale(v, 1f, DexSpring.SETTLE_K, 0.82f);
                        DexSpring.translationY(v, 0f, DexSpring.SETTLE_K, 0.8f);
                        break;
                    case SLIDE_END:
                        DexSpring.scale(v, 1f, DexSpring.SETTLE_K, 0.9f);
                        DexSpring.translationX(v, 0f, DexSpring.GLIDE_K, DexSpring.GLIDE_Z);
                        break;
                    case ZOOM:
                        DexSpring.scale(v, 1f, DexSpring.GLIDE_K, 0.86f);
                        DexSpring.translationY(v, 0f, DexSpring.GLIDE_K, DexSpring.GLIDE_Z);
                        break;
                    case WINDOW:
                        DexSpring.scale(v, 1f, DexSpring.SETTLE_K, 0.78f);
                        break;
                    default:
                        DexSpring.scale(v, 1f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
                        DexSpring.translationY(v, 0f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
                        break;
                }
                if (mode == RISE || mode == ZOOM) staggerChildren(v);
                if (end != null) DexSpring.after(420L, end);
                return true;
            }
        });
        v.invalidate();
    }

    static void hideNow(View v) {
        if (v == null) return;
        v.animate().cancel();
        DexSpring.stop(v);
        closing.remove(v);
        reset(v);
        v.setTranslationY(0f);
        v.setTranslationX(0f);
        v.setVisibility(View.GONE);
    }

    static void hide(View v) { hide(v, touchX, touchY, null); }

    static void hide(View v, Runnable end) { hide(v, touchX, touchY, end); }

    static void hide(View v, float x, float y, Runnable end) {
        if (v == null) { if (end != null) end.run(); return; }
        if (!isOpen(v)) {
            if (v.getVisibility() != View.VISIBLE && end != null) end.run();
            return;
        }
        v.animate().cancel();
        DexSpring.stop(v);
        closing.add(v);
        reset(v);
        int mode = modeFor(v);
        if (mode != RISE && mode != SLIDE_END) pivot(v, x, y);
        // Cerrar siempre es más corto que abrir: el gesto de salida debe sentirse instantáneo.
        DexSpring.alpha(v, 0f, DexSpring.SNAP_K * 1.15f, 1f);
        if (mode == SLIDE_END) {
            DexSpring.translationX(v, dp(v, 26), DexSpring.SNAP_K, DexSpring.SNAP_Z);
            DexSpring.scale(v, 0.985f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        } else if (mode == RISE) {
            DexSpring.translationY(v, dp(v, 20), DexSpring.SNAP_K, DexSpring.SNAP_Z);
            DexSpring.scale(v, 0.96f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        } else {
            DexSpring.translationY(v, -dp(v, 10), DexSpring.SNAP_K, DexSpring.SNAP_Z);
            DexSpring.scale(v, 0.95f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        }
        DexSpring.after(200L, () -> {
            if (!closing.contains(v)) return;
            v.setVisibility(View.GONE);
            closing.remove(v);
            reset(v);
            v.setTranslationY(0f);
            v.setTranslationX(0f);
            if (end != null) end.run();
        });
    }

    /** Aparición escalonada: cada hijo entra unos milisegundos después, con resorte. */
    static void staggerChildren(View root) {
        if (!(root instanceof android.view.ViewGroup)) return;
        android.view.ViewGroup g = (android.view.ViewGroup) root;
        int n = Math.min(g.getChildCount(), 14);
        for (int i = 0; i < n; i++) reveal(g.getChildAt(i), i * 26L);
    }

    static void reveal(View child, long delay) { DexSpring.reveal(child, delay); }

    /** Saltito del icono de la barra cuando su ventana cambia de estado. */
    static void nudge(View v) {
        if (v == null) return;
        DexSpring.scale(v, 1.12f, DexSpring.BOUNCY_K, 0.55f);
        DexSpring.after(110L, () -> DexSpring.scale(v, 1f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z));
    }

    private static int modeFor(View v) {
        int id = v.getId();
        if (id == R.id.dex_app_drawer_modal) return RISE;
        if (id == R.id.dex_recents_overlay) return ZOOM;
        if (id == R.id.dex_notifications_tray) return SLIDE_END;
        if (id == R.id.dex_quick_settings_tray) return RISE;
        if (id == R.id.dex_win_titlebar || id == R.id.dex_win_content) return WINDOW;
        if (v.findViewById(R.id.dex_win_titlebar) != null) return WINDOW; // marco de ventana
        return POP;
    }

    private static void pivot(View v, float x, float y) {
        int[] o = new int[2];
        v.getLocationOnScreen(o);
        float px = x - o[0], py = y - o[1];
        if (px < -1f || py < -1f || px > v.getWidth() + 1f || py > v.getHeight() + 1f) {
            // Si el origen está muy lejos (ventanas minimizadas), pivotar desde abajo al centro.
            v.setPivotX(v.getWidth() / 2f);
            v.setPivotY(v.getHeight());
            return;
        }
        v.setPivotX(px);
        v.setPivotY(py);
    }

    private static void reset(View v) {
        v.setScaleX(1f);
        v.setScaleY(1f);
        v.setAlpha(1f);
    }

    private static float dp(View v, float value) {
        return value * v.getResources().getDisplayMetrics().density;
    }
}
