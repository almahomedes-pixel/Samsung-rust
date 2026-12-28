package com.dex25.desktop;

import android.content.Context;
import android.provider.Settings;
import android.view.Choreographer;
import android.view.View;

/**
 * Movimiento de resorte, interruptible. One UI no anima con duraciones fijas: la superficie sigue
 * desde donde está y con la velocidad que llevaba, así que interrumpir a mitad no produce salto.
 *
 * Integración por subpasos fijos (1/240 s) para que el resultado no dependa de la tasa de refresco
 * del móvil. Si el usuario tiene las animaciones apagadas, se escribe el valor final de una vez.
 */
final class Spring {

    interface Channel {
        float get();
        void set(float value);
    }

    static float globalScale = 1f;

    private Spring() {}

    static void init(Context c) {
        try {
            float s = Settings.Global.getFloat(c.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            globalScale = s < 0f ? 1f : (s > 3f ? 3f : s);
        } catch (Exception ignored) {
            globalScale = 1f;
        }
    }

    static boolean motionAllowed() { return globalScale > 0.02f; }

    // Presets: (rigidez, amortiguación). Cerrar es siempre más seco que abrir.
    static final float GLIDE_K = 190f, GLIDE_Z = 0.98f;
    static final float SETTLE_K = 260f, SETTLE_Z = 0.86f;
    static final float BOUNCY_K = 330f, BOUNCY_Z = 0.62f;
    static final float SNAP_K = 520f, SNAP_Z = 1.0f;

    static void to(View v, Channel channel, float target, float k, float z) {
        to(v, new Channel[]{channel}, new float[]{target}, k, z, new float[]{0f});
    }

    /**
     * En lugar de setTag(int, ...) con un id inventado (puede chocar con los R.id del propio
     * recurso y el framework lo rechaza si el package id es < 2) se guarda el muelle en un mapa
     * débil: una vista, un muelle activo; si se lanza otro, el anterior se cancela y hereda su
     * velocidad, que es justo lo que hace que la animación se sienta continua.
     */
    private static final java.util.WeakHashMap<View, Motion> RUNNING = new java.util.WeakHashMap<>();

    static void to(View v, Channel[] channels, float[] targets, float k, float z, float[] velocity) {
        if (v == null || channels.length == 0) return;
        Motion previous = RUNNING.remove(v);
        float[] start = velocity != null ? velocity.clone() : new float[channels.length];
        if (previous != null) {
            previous.cancel();
            // sin velocidad explícita se conserva la que llevaba el muelle interrumpido
            if (velocity == null) start = previous.velocities();
        }
        if (!motionAllowed()) {
            for (int i = 0; i < channels.length; i++) channels[i].set(targets[i]);
            return;
        }
        Motion m = new Motion(v, channels, targets, k, z, start);
        RUNNING.put(v, m);
        Choreographer.getInstance().postFrameCallback(m);
    }

    static void stop(View v) {
        Motion m = RUNNING.remove(v);
        if (m != null) m.cancel();
    }

    static boolean isMoving(View v) {
        Motion m = RUNNING.get(v);
        return m != null && m.alive;
    }

    static void after(long millis, Runnable r) {
        Choreographer.getInstance().postFrameCallbackDelayed(
                new Choreographer.FrameCallback() {
                    @Override public void doFrame(long frameTimeNanos) { r.run(); }
                }, millis);
    }

    // --------------------------------------------------------- canales habituales

    static void alpha(final View v, float to) {
        to(v, new Channel() {
            @Override public float get() { return v.getAlpha(); }
            @Override public void set(float value) { v.setAlpha(value); }
        }, to, SETTLE_K, SETTLE_Z);
    }

    static void translationY(final View v, float to, float k, float z, float velocity) {
        to(v, new Channel[]{new Channel() {
            @Override public float get() { return v.getTranslationY(); }
            @Override public void set(float value) { v.setTranslationY(value); }
        }}, new float[]{to}, k, z, new float[]{velocity});
    }

    static void scale(final View v, float to) {
        if (v == null) return;
        to(v, new Channel() {
            @Override public float get() { return v.getScaleX(); }
            @Override public void set(float value) { v.setScaleX(value); v.setScaleY(value); }
        }, to, BOUNCY_K, BOUNCY_Z);
    }

    /** Un pequeño golpe de escala: sirve para confirmar un toque sin esperar a una animación larga. */
    static void pop(View v) {
        if (v == null || !motionAllowed()) return;
        v.setScaleX(0.86f);
        v.setScaleY(0.86f);
        scale(v, 1f);
    }

    // ---------------------------------------------------------------- integrador

    private static final class Motion implements Choreographer.FrameCallback {
        private final View view;
        private final Channel[] channels;
        private final float[] pos, vel, target;
        private final float k, z;
        boolean alive = true;
        private long last;

        Motion(View view, Channel[] channels, float[] target, float k, float z, float[] velocity) {
            this.view = view;
            this.channels = channels;
            this.target = target;
            this.k = k;
            this.z = z;
            this.pos = new float[channels.length];
            this.vel = new float[channels.length];
            for (int i = 0; i < channels.length; i++) {
                pos[i] = channels[i].get();
                vel[i] = i < velocity.length ? velocity[i] : 0f;
            }
        }

        void cancel() { alive = false; }

        float[] velocities() { return vel.clone(); }

        @Override public void doFrame(long frameTimeNanos) {
            if (!alive) return;
            if (last == 0L) last = frameTimeNanos;
            float elapsed = Math.min(0.05f, (frameTimeNanos - last) / 1_000_000_000f) * globalScale;
            last = frameTimeNanos;

            final float step = 1f / 240f;
            int whole = (int) (elapsed / step);
            float rest = elapsed - whole * step;
            for (int s = 0; s <= whole; s++) integrate(s == whole ? rest : step);

            boolean settled = true;
            for (int i = 0; i < channels.length; i++) {
                channels[i].set(pos[i]);
                if (Math.abs(pos[i] - target[i]) > 0.4f || Math.abs(vel[i]) > 8f) settled = false;
            }
            if (settled) {
                for (int i = 0; i < channels.length; i++) channels[i].set(target[i]);
                alive = false;
                if (RUNNING.get(view) == this) RUNNING.remove(view);
                return;
            }
            Choreographer.getInstance().postFrameCallback(this);
        }

        private void integrate(float dt) {
            if (dt <= 0f) return;
            float c = 2f * z * (float) Math.sqrt(k);
            for (int i = 0; i < pos.length; i++) {
                float accel = -k * (pos[i] - target[i]) - c * vel[i];
                vel[i] += accel * dt;
                pos[i] += vel[i] * dt;
            }
        }
    }
}
