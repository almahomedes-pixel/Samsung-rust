package com.dexrust.desktop;

import android.view.Choreographer;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;

/**
 * Motor de resortes (muelles físicos) para el escritorio DeX.
 *
 * One UI 7 no anima con duraciones fijas: cada superficie se asienta con un resorte que
 * conserva su velocidad cuando se interrumpe a mitad de camino. Por eso abrir y cerrar un
 * panel repetido nunca "rebota" ni se corta: el movimiento continúa desde donde estaba.
 *
 * Implementación sin dependencias (Choreographer + integración semi-implícita), compatible
 * con API 29 y con la escala de animación del sistema (movimiento reducido).
 */
final class DexSpring {

    // Propiedades animables
    static final int ALPHA = 0, TRANSLATION_X = 1, TRANSLATION_Y = 2, SCALE_X = 3, SCALE_Y = 4,
            X = 5, Y = 6, ROTATION = 7, WIDTH = 8, HEIGHT = 9, ELEVATION = 10;

    // Ajustes estilo One UI: asentado suave, sin rebote excesivo
    static final float GLIDE_K = 205f, GLIDE_Z = 1.0f;   // desplazamientos largos, sin rebote
    static final float SETTLE_K = 340f, SETTLE_Z = 0.92f; // valor por defecto
    static final float BOUNCY_K = 420f, BOUNCY_Z = 0.72f; // rebote corto (iconos, tarjetas)
    static final float SNAP_K = 560f, SNAP_Z = 1.0f;      // respuesta inmediata (cierre, presión)
    static final float DRAG_K = 520f, DRAG_Z = 0.88f;     // soltar un arrastre

    private static final ArrayList<Spring> LIVE = new ArrayList<>();
    private static boolean ticking;
    private static long lastFrame;
    private static float animScale = -1f;

    private DexSpring() {}

    /**
     * Lee la escala de animación del sistema (Ajustes -> Animaciones). ValueAnimator
     * .getDurationScale() es API oculta, así que se toma el valor público de Settings.Global.
     * Hay que llamarlo una vez al crear la actividad; sin eso se asume animación normal.
     */
    static void init(android.content.Context c) {
        if (c == null) return;
        try {
            animScale = android.provider.Settings.Global.getFloat(
                    c.getContentResolver(), android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        } catch (Exception ignored) {
            animScale = 1f;
        }
    }

    /** True si el usuario no desactivó las animaciones en Ajustes de Android. */
    static boolean motionAllowed() {
        if (animScale < 0f) animScale = 1f;
        return animScale > 0.01f;
    }

    // ---------------------------------------------------------------------------------- API

    static void alpha(View v, float target) { alpha(v, target, SETTLE_K, SETTLE_Z); }

    static void alpha(View v, float target, float k, float z) { start(v, ALPHA, target, k, z, 0f, null); }

    static void alpha(View v, float target, Runnable end) { start(v, ALPHA, target, SETTLE_K, SETTLE_Z, 0f, end); }

    static void translationY(View v, float target) { start(v, TRANSLATION_Y, target, SETTLE_K, SETTLE_Z, 0f, null); }

    static void translationY(View v, float target, float k, float z) { start(v, TRANSLATION_Y, target, k, z, 0f, null); }

    static void translationY(View v, float target, float k, float z, float velocity) { start(v, TRANSLATION_Y, target, k, z, velocity, null); }

    static void translationX(View v, float target) { start(v, TRANSLATION_X, target, SETTLE_K, SETTLE_Z, 0f, null); }

    static void translationX(View v, float target, float k, float z) { start(v, TRANSLATION_X, target, k, z, 0f, null); }

    static void scale(View v, float target) { scale(v, target, SETTLE_K, SETTLE_Z); }

    static void scale(View v, float target, float k, float z) {
        start(v, SCALE_X, target, k, z, 0f, null);
        start(v, SCALE_Y, target, k, z, 0f, null);
    }

    static void scale(View v, float target, float k, float z, Runnable end) {
        start(v, SCALE_X, target, k, z, 0f, null);
        start(v, SCALE_Y, target, k, z, 0f, end);
    }

    static void x(View v, float target) { start(v, X, target, SETTLE_K, SETTLE_Z, 0f, null); }

    static void x(View v, float target, float k, float z, float velocity) {
        start(v, X, target, k, z, velocity, null);
    }

    static void y(View v, float target) { start(v, Y, target, SETTLE_K, SETTLE_Z, 0f, null); }

    static void y(View v, float target, float k, float z, float velocity) {
        start(v, Y, target, k, z, velocity, null);
    }

    /** Mueve la vista a su posición final con inercia heredada del arrastre. */
    static void moveTo(View v, float targetX, float targetY, float vx, float vy) {
        moveTo(v, targetX, targetY, vx, vy, null);
    }

    static void moveTo(View v, float targetX, float targetY, float vx, float vy, Runnable end) {
        start(v, X, targetX, DRAG_K, DRAG_Z, vx, null);
        start(v, Y, targetY, DRAG_K, DRAG_Z, vy, end);
    }

    static void rotation(View v, float target) { start(v, ROTATION, target, BOUNCY_K, BOUNCY_Z, 0f, null); }

    /** Aparición escalonada: sube, se agranda y se revela con rebote corto. */
    static void reveal(View v, long delayMillis) {
        if (v == null) return;
        float density = v.getResources().getDisplayMetrics().density;
        stop(v);
        v.setAlpha(0f);
        v.setTranslationY(16f * density);
        v.setScaleX(0.94f);
        v.setScaleY(0.94f);
        after(delayMillis, () -> {
            alpha(v, 1f, SETTLE_K, SETTLE_Z);
            translationY(v, 0f, BOUNCY_K, BOUNCY_Z);
            scale(v, 1f, BOUNCY_K, BOUNCY_Z);
        });
    }

    static void elevation(View v, float target) { start(v, ELEVATION, target, SETTLE_K, SETTLE_Z, 0f, null); }

    /** Redimensiona de verdad (layout), no con escala: el contenido reflow como en DeX. */
    static void size(View v, int w, int h) { size(v, w, h, null); }

    static void size(View v, int w, int h, Runnable end) {
        start(v, WIDTH, w, GLIDE_K, GLIDE_Z, 0f, null);
        start(v, HEIGHT, h, GLIDE_K, GLIDE_Z, 0f, end);
    }

    /** Reposiciona y redimensiona una ventana al mismo tiempo. */
    static void bounds(View v, float px, float py, int w, int h) { bounds(v, px, py, w, h, null); }

    static void bounds(View v, float px, float py, int w, int h, Runnable end) {
        start(v, X, px, GLIDE_K, GLIDE_Z, 0f, null);
        start(v, Y, py, GLIDE_K, GLIDE_Z, 0f, null);
        start(v, WIDTH, w, GLIDE_K, GLIDE_Z, 0f, null);
        start(v, HEIGHT, h, GLIDE_K, GLIDE_Z, 0f, end);
    }

    /** Congela todos los resortes de una vista (útil antes de mostrarla de nuevo). */
    static void stop(View v) {
        if (v == null) return;
        for (int i = LIVE.size() - 1; i >= 0; i--) {
            if (LIVE.get(i).view == v) LIVE.remove(i);
        }
    }

    static boolean isMoving(View v) {
        for (Spring s : LIVE) if (s.view == v) return true;
        return false;
    }

    static void after(long millis, Runnable r) {
        Handler_.post(millis, r);
    }

    // ---------------------------------------------------------------------------- internals

    private static float value(View v, int prop) {
        switch (prop) {
            case ALPHA: return v.getAlpha();
            case TRANSLATION_X: return v.getTranslationX();
            case TRANSLATION_Y: return v.getTranslationY();
            case SCALE_X: return v.getScaleX();
            case SCALE_Y: return v.getScaleY();
            case X: return v.getX();
            case Y: return v.getY();
            case ROTATION: return v.getRotation();
            case ELEVATION: return v.getElevation();
            case WIDTH: return Math.max(1, v.getWidth() > 0 ? v.getWidth() : layoutWidth(v));
            case HEIGHT: return Math.max(1, v.getHeight() > 0 ? v.getHeight() : layoutHeight(v));
        }
        return 0f;
    }

    private static int layoutWidth(View v) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        return lp == null ? 1 : Math.max(1, lp.width);
    }

    private static int layoutHeight(View v) {
        ViewGroup.LayoutParams lp = v.getLayoutParams();
        return lp == null ? 1 : Math.max(1, lp.height);
    }

    private static void start(View v, int prop, float target, float k, float z, float velocity, Runnable end) {
        if (v == null) { if (end != null) end.run(); return; }
        Spring s = find(v, prop);
        if (!motionAllowed()) {          // "Sin animaciones" en Ajustes del sistema
            if (s != null) LIVE.remove(s);
            if (velocity != 0f) set(v, prop, target);
            applyRaw(v, prop, target);
            if (prop == ALPHA && target <= 0.01f) v.setVisibility(View.GONE);
            if (end != null) end.run();
            return;
        }
        if (s == null) {
            s = new Spring(v, prop, value(v, prop));
            LIVE.add(s);
        }
        s.stiffness = k;
        s.damping = z;
        s.target = target;
        if (velocity != 0f) s.velocity = velocity;
        s.onEnd = end;
        schedule();
    }

    private static Spring find(View v, int prop) {
        for (Spring s : LIVE) if (s.view == v && s.prop == prop) return s;
        return null;
    }

    private static void schedule() {
        if (ticking) return;
        ticking = true;
        lastFrame = 0L;
        Choreographer.getInstance().postFrameCallback(ticker);
    }

    private static final int MAX_WAIT_FRAMES = 150; // ~2,5 s a 60 fps esperando el enganche

    /** Lleva el resorte a su valor final, lo retira de la lista y avisa al callback. */
    private static void finish(int liveIndex, Spring s, boolean timedOut) { // timedOut: se rindió la espera
        View v = s.view;
        if (v != null) applyRaw(v, s.prop, s.target);
        Runnable end = s.onEnd;
        s.onEnd = null;
        if (liveIndex >= 0 && liveIndex < LIVE.size() && LIVE.get(liveIndex) == s) LIVE.remove(liveIndex);
        else LIVE.remove(s);
        if (v != null && s.prop == ALPHA && s.target <= 0.01f) v.setVisibility(View.GONE);
        if (end != null) end.run();
    }

    private static final Choreographer.FrameCallback ticker = new Choreographer.FrameCallback() {
        @Override public void doFrame(long frameTimeNanos) {
            int n = LIVE.size();
            if (n == 0) { ticking = false; return; }
            if (scratch.length < n) scratch = new Spring[Math.max(8, n * 2)];
            for (int i = 0; i < n; i++) scratch[i] = LIVE.get(i);
            if (lastFrame == 0L) lastFrame = frameTimeNanos;
            float dt = (frameTimeNanos - lastFrame) / 1_000_000_000f;
            lastFrame = frameTimeNanos;
            if (dt > 0.05f) dt = 0.05f;      // una pausa larga no debe explotar la integración
            if (dt <= 0f) dt = 1f / 60f;
            for (int i = 0; i < n; i++) {
                Spring s = scratch[i];
                scratch[i] = null;            // no retener vistas
                int index = LIVE.indexOf(s); // pudo cancelarse desde un callback
                if (index < 0) continue;
                View v = s.view;
                if (v == null) { LIVE.remove(index); continue; }
                if (!v.isAttachedToWindow()) {
                    // Android engancha la jerarquía a la ventana después de onCreate, así que
                    // un resorte nacido ahí (intro del escritorio, rejilla de apps) aún no puede
                    // aplicarse. Se congela y espera: borrarlo dejaría la vista en alpha 0,
                    // que es exactamente el escritorio negro que se veía tras la animación.
                    if (++s.detached > MAX_WAIT_FRAMES) finish(index, s, true);
                    continue;
                }
                s.detached = 0;
                integrate(s, dt);
                applyRaw(v, s.prop, s.value);
                if (Math.abs(s.target - s.value) < s.epsilon() && Math.abs(s.velocity) < 12f) {
                    finish(index, s, false);
                }
            }
            if (LIVE.isEmpty()) { ticking = false; return; }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };
    private static Spring[] scratch = new Spring[8];

    /** Integración por sub-pasos: misma respuesta a 60, 90 o 120 Hz. */
    private static void integrate(Spring s, float dt) {
        float remaining = dt;
        while (remaining > 0f) {
            float h = Math.min(remaining, 1f / 240f);
            remaining -= h;
            float omega = (float) Math.sqrt(s.stiffness);
            float accel = -s.stiffness * (s.value - s.target) - (2f * s.damping * omega) * s.velocity;
            s.velocity += accel * h;
            s.value += s.velocity * h;
        }
    }

    private static void set(View v, int prop, float value) { applyRaw(v, prop, value); }

    private static void applyRaw(View v, int prop, float value) {
        switch (prop) {
            case ALPHA: v.setAlpha(value); break;
            case TRANSLATION_X: v.setTranslationX(value); break;
            case TRANSLATION_Y: v.setTranslationY(value); break;
            case SCALE_X: v.setScaleX(value); break;
            case SCALE_Y: v.setScaleY(value); break;
            case X: v.setX(value); break;
            case Y: v.setY(value); break;
            case ROTATION: v.setRotation(value); break;
            case ELEVATION: v.setElevation(value); break;
            case WIDTH: {
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp != null && lp.width != (int) value) { lp.width = Math.max(1, (int) value); v.requestLayout(); }
                break;
            }
            case HEIGHT: {
                ViewGroup.LayoutParams lp = v.getLayoutParams();
                if (lp != null && lp.height != (int) value) { lp.height = Math.max(1, (int) value); v.requestLayout(); }
                break;
            }
        }
    }

    private static final class Spring {
        final View view;
        final int prop;
        float value, target, velocity, stiffness, damping;
        int detached;          // cuadros esperando a que la vista se enganche a la ventana
        Runnable onEnd;

        Spring(View view, int prop, float value) {
            this.view = view;
            this.prop = prop;
            this.value = value;
            this.target = value;
            this.stiffness = SETTLE_K;
            this.damping = SETTLE_Z;
        }

        /** Umbral de reposo adaptado a la unidad de cada propiedad. */
        float epsilon() {
            switch (prop) {
                case ALPHA: return 0.006f;
                case SCALE_X: case SCALE_Y: return 0.0015f;
                case ROTATION: return 0.15f;
                default: return 0.35f;
            }
        }
    }

    /** Handler mínimo para retrasos sin crear objetos nuevos en cada animación. */
    private static final class Handler_ {
        private static final android.os.Handler MAIN = new android.os.Handler(android.os.Looper.getMainLooper());

        static void post(long millis, Runnable r) {
            if (r == null) return;
            if (millis <= 0 || !motionAllowed()) MAIN.post(r); else MAIN.postDelayed(r, millis);
        }
    }
}
