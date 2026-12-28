package com.dexrust.desktop;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

import java.lang.ref.WeakReference;

/**
 * Cristal esmerilado de verdad para Android 10.
 *
 * El DeX del Galaxy S25 Ultra debe su aspecto a que cada panel muestra el escritorio
 * DESENFOCADO que tiene detrás, no un rectángulo pintado. Android 10 no tiene la API
 * RenderEffect (llega en Android 12), así que se hace como se hacía antes de que existiera:
 * se captura el fondo, se reduce por etapas con filtrado bilineal —eso es una aproximación
 * barata a un desenfoque gaussiano— y cada panel dibuja el recorte que le toca, con su tinte,
 * su brillo superior y su pelo de luz.
 *
 * La captura ocurre una vez por cambio de estado (al abrir un panel, al mover o cerrar una
 * ventana, al cambiar el fondo), no por cuadro: por eso no cuesta rendimiento ni traba la
 * animación, y se evitan los rectángulos oscuros que producía el tinte opaco anterior.
 */
final class DexBlur {

    /** Fondo capturado y suavizado, en coordenadas de la ventana. */
    private static Bitmap backdrop;
    private static int capturedWidth, capturedHeight;

    private static final Paint BLIT = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private static final int BASE_TINT = 0x101722;   // grafito azulado del DeX oscuro

    private DexBlur() {}

    // ------------------------------------------------------------------ captura

    static boolean ready() {
        return backdrop != null && !backdrop.isRecycled() && capturedWidth > 0 && capturedHeight > 0;
    }

    /** Vuelve a fotografiar el escritorio y lo deja listo como fondo de los paneles. */
    static void capture(View root) {
        if (root == null) return;
        int w = root.getWidth(), h = root.getHeight();
        if (w <= 0 || h <= 0) return;
        int sw = Math.max(24, w / 6), sh = Math.max(24, h / 6);
        Bitmap full = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(full);
        c.drawColor(0xFF070B12);
        c.save();
        c.scale(sw / (float) w, sh / (float) h);
        try {
            root.draw(c);
        } catch (Exception ignored) {
            // Un TextureView de video o una vista sin medir pueden negarse: se guarda el fondo parcial.
        }
        c.restore();
        Bitmap tiny = Bitmap.createScaledBitmap(full, Math.max(12, sw / 3), Math.max(12, sh / 3), true);
        if (tiny != full) full.recycle();
        Bitmap old = backdrop;
        backdrop = tiny;
        capturedWidth = w;
        capturedHeight = h;
        if (old != null && old != tiny && !old.isRecycled()) old.recycle();
    }

    static void release() {
        if (backdrop != null && !backdrop.isRecycled()) backdrop.recycle();
        backdrop = null;
        capturedWidth = capturedHeight = 0;
    }

    // ---------------------------------------------------------------------- API

    /**
     * Fondo de vidrio para un panel.
     *
     * @param opacityPct 0 = cristal claro (deja ver el escritorio), 100 = panel casi sólido.
     * @param radiusDp   radio de esquina; además recorta el contenido del panel.
     * @param dim        0 = panel normal, 1 = velo oscuro (vista de recientes).
     */
    static Drawable glass(View host, int opacityPct, float radiusDp, float dim) {
        return new GlassDrawable(host, clamp(opacityPct), dp(host, radiusDp), clamp01(dim));
    }

    private static int clamp(int v) { return v < 0 ? 0 : (v > 100 ? 100 : v); }
    private static float clamp01(float v) { return v < 0f ? 0f : (v > 1f ? 1f : v); }
    private static float dp(View v, float value) { return value * v.getResources().getDisplayMetrics().density; }

    // ------------------------------------------------------------------- interno

    private static final class GlassDrawable extends Drawable {
        private final WeakReference<View> ref;
        private final int opacity;
        private final float radius;
        private final float dim;
        private final Path clip = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] where = new int[2];
        private final Rect src = new Rect();
        private final Rect dst = new Rect();
        private final float density;
        private int masterAlpha = 255;

        GlassDrawable(View host, int opacity, float radius, float dim) {
            this.ref = new WeakReference<>(host);
            this.opacity = opacity;
            this.radius = radius;
            this.dim = dim;
            this.density = host.getResources().getDisplayMetrics().density;
        }

        /** Tinte más o menos cerrado según la opacidad elegida en Ajustes. */
        private int tintColor() {
            int a = Math.round(0x5A + (0xD8 - 0x5A) * opacity / 100f + dim * 0x20);
            a = Math.min(245, a) * masterAlpha / 255;
            return (a << 24) | BASE_TINT;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;

            clip.reset();
            clip.addRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, Path.Direction.CW);
            int layer = canvas.saveLayer(null, null);
            canvas.clipPath(clip);

            View host = ref.get();
            Bitmap bg = backdrop;
            boolean glass = host != null && bg != null && !bg.isRecycled()
                    && capturedWidth > 0 && capturedHeight > 0;
            if (glass) {
                // Recorte exacto del escritorio que hay detrás de este panel.
                host.getLocationInWindow(where);
                float kx = bg.getWidth() / (float) capturedWidth;
                float ky = bg.getHeight() / (float) capturedHeight;
                int sl = clampi(Math.round((b.left + where[0]) * kx), 0, bg.getWidth() - 1);
                int st = clampi(Math.round((b.top + where[1]) * ky), 0, bg.getHeight() - 1);
                int sr = clampi(Math.round((b.right + where[0]) * kx), sl + 2, bg.getWidth());
                int sb = clampi(Math.round((b.bottom + where[1]) * ky), st + 2, bg.getHeight());
                src.set(sl, st, sr, sb);
                dst.set(b.left, b.top, b.right, b.bottom);
                canvas.drawBitmap(bg, src, dst, BLIT);
            }

            paint.setShader(null);
            paint.setColor(tintColor());
            canvas.drawRect(b, paint);

            if (dim > 0f) {
                paint.setColor(Color.argb((int) (dim * 130 * masterAlpha / 255f), 3, 6, 12));
                canvas.drawRect(b, paint);
            }

            // Reflejo cenital: en One UI la luz entra por arriba del panel.
            paint.setShader(new LinearGradient(b.left, b.top, b.left, b.top + Math.max(1f, h * 0.42f),
                    Color.argb(44 * masterAlpha / 255, 255, 255, 255), Color.TRANSPARENT,
                    Shader.TileMode.CLAMP));
            canvas.drawRect(b, paint);

            // Pelo de luz: más luminoso arriba que abajo, como el vidrio real.
            paint.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    Color.argb(116 * masterAlpha / 255, 233, 243, 255),
                    Color.argb(30 * masterAlpha / 255, 233, 243, 255),
                    Shader.TileMode.CLAMP));
            float st2 = Math.max(1f, density);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(st2);
            canvas.drawRoundRect(b.left + st2, b.top + st2, b.right - st2, b.bottom - st2, radius, radius, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);

            canvas.restoreToCount(layer);
        }

        private static int clampi(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }

        /** Con esto el contenido del panel se recorta en las esquinas redondeadas. */
        @Override public void getOutline(Outline outline) {
            outline.setRoundRect(getBounds(), radius);
        }

        @Override public void setAlpha(int alpha) {
            masterAlpha = alpha < 0 ? 0 : (alpha > 255 ? 255 : alpha);
            invalidateSelf();
        }

        @Override public int getAlpha() { return masterAlpha; }

        @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
