package com.dex25.desktop;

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
 * Cristal esmerilado sin {@code RenderEffect}: esa API llega en Android 12, así que se hace como se
 * hacía antes —se fotografía el escritorio muy reducido con filtrado bilineal (un bilineal repetido
 * es una gaussiana barata) y cada superficie dibuja el recorte que le toca, con su tinte, su reflejo
 * cenital y su pelo de luz—.
 *
 * La captura la hace el escritorio al cambiar de estado (abrir panel, cerrar ventana, volver de
 * Ajustes), no en cada cuadro: en un móvil de 2018 capturar por cuadro costaría fotogramas.
 */
final class Glass {

    /** Grafito azulado del DeX oscuro. */
    private static final int TINT = 0x101823;
    private static final Paint BLIT = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);

    private static Bitmap backdrop;
    private static int capturedWidth, capturedHeight;

    private Glass() {}

    static boolean ready() {
        return backdrop != null && !backdrop.isRecycled() && capturedWidth > 0 && capturedHeight > 0;
    }

    static void release() {
        if (backdrop != null && !backdrop.isRecycled()) backdrop.recycle();
        backdrop = null;
        capturedWidth = capturedHeight = 0;
    }

    /** Vuelve a fotografiar el escritorio a baja resolución y lo deja suavizado. */
    static void capture(View root) {
        if (root == null) return;
        int w = root.getWidth(), h = root.getHeight();
        if (w <= 0 || h <= 0) return;
        int sw = Math.max(32, w / 6), sh = Math.max(32, h / 6);
        Bitmap first = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(first);
        c.drawColor(0xFF070B14);
        c.save();
        c.scale(sw / (float) w, sh / (float) h);
        try {
            root.draw(c);
        } catch (Exception ignored) {
            // Una vista sin medir o un TextureView pueden negarse: se conserva lo que ya se pintó.
        }
        c.restore();
        Bitmap small = Bitmap.createScaledBitmap(first, Math.max(16, sw / 3), Math.max(16, sh / 3), true);
        if (small != first) first.recycle();
        Bitmap old = backdrop;
        backdrop = small;
        capturedWidth = w;
        capturedHeight = h;
        if (old != null && old != small && !old.isRecycled()) old.recycle();
    }

    /**
     * Fondo de vidrio para una superficie.
     *
     * @param opacity  0 = cristal claro, 100 = panel casi opaco.
     * @param radius   radio de esquina en píxeles (además recorta el contenido por Outline).
     * @param dim      0 = normal, 1 = velo oscuro (recientes).
     */
    static Drawable of(View host, int opacity, float radius, float dim) {
        return new Fill(host, Math.max(0, Math.min(100, opacity)), radius, Math.max(0f, Math.min(1f, dim)));
    }

    // ----------------------------------------------------------------------- interno

    private static final class Fill extends Drawable {
        private final WeakReference<View> host;
        private final int opacity;
        private final float radius;
        private final float dim;
        private final float density;
        private final Path clip = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int[] where = new int[2];
        private final Rect src = new Rect();
        private final Rect dst = new Rect();
        private int master = 255;

        Fill(View host, int opacity, float radius, float dim) {
            this.host = new WeakReference<>(host);
            this.opacity = opacity;
            this.radius = radius;
            this.dim = dim;
            this.density = host.getResources().getDisplayMetrics().density;
        }

        /** El porcentaje de Ajustes se traduce a alfa de tinte: claro como el DeX, cerrado si se pide. */
        private int tintColor() {
            int a = Math.round(0x5A + (0xD8 - 0x5A) * opacity / 100f + dim * 0x20);
            a = Math.min(246, a) * master / 255;
            return (a << 24) | TINT;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width(), h = b.height();
            if (w <= 0 || h <= 0) return;

            clip.reset();
            clip.addRoundRect(b.left, b.top, b.right, b.bottom, radius, radius, Path.Direction.CW);
            int layer = canvas.saveLayer(null, null);
            canvas.clipPath(clip);

            View view = host.get();
            Bitmap bg = backdrop;
            if (view != null && bg != null && !bg.isRecycled() && capturedWidth > 0 && capturedHeight > 0) {
                view.getLocationInWindow(where);
                float kx = bg.getWidth() / (float) capturedWidth;
                float ky = bg.getHeight() / (float) capturedHeight;
                int sl = clamp(Math.round((b.left + where[0]) * kx), 0, bg.getWidth() - 1);
                int st = clamp(Math.round((b.top + where[1]) * ky), 0, bg.getHeight() - 1);
                int sr = clamp(Math.round((b.right + where[0]) * kx), sl + 2, bg.getWidth());
                int sb = clamp(Math.round((b.bottom + where[1]) * ky), st + 2, bg.getHeight());
                src.set(sl, st, sr, sb);
                dst.set(b.left, b.top, b.right, b.bottom);
                canvas.drawBitmap(bg, src, dst, BLIT);
            } else {
                paint.setShader(null);
                paint.setColor(0xC4131B28);
                canvas.drawRect(b, paint);
            }

            paint.setShader(null);
            paint.setColor(tintColor());
            canvas.drawRect(b, paint);

            if (dim > 0f) {
                paint.setColor(Color.argb((int) (dim * 140 * master / 255f), 2, 5, 11));
                canvas.drawRect(b, paint);
            }

            // Reflejo cenital: en One UI la luz entra por arriba del panel.
            paint.setShader(new LinearGradient(b.left, b.top, b.left, b.top + Math.max(1f, h * 0.42f),
                    Color.argb(46 * master / 255, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP));
            canvas.drawRect(b, paint);

            // Pelo de luz, más luminoso arriba que abajo, como el vidrio real.
            paint.setShader(new LinearGradient(b.left, b.top, b.left, b.bottom,
                    Color.argb(120 * master / 255, 234, 243, 255),
                    Color.argb(30 * master / 255, 234, 243, 255), Shader.TileMode.CLAMP));
            float stroke = Math.max(1f, density);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            canvas.drawRoundRect(b.left + stroke, b.top + stroke, b.right - stroke, b.bottom - stroke,
                    radius, radius, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);

            canvas.restoreToCount(layer);
        }

        private static int clamp(int value, int lo, int hi) {
            return value < lo ? lo : (value > hi ? hi : value);
        }

        /** Hace que el contenido del panel se recorte en las esquinas redondeadas. */
        @Override public void getOutline(Outline outline) {
            outline.setRoundRect(getBounds(), radius);
        }

        @Override public void setAlpha(int alpha) {
            master = Math.max(0, Math.min(255, alpha));
            invalidateSelf();
        }

        @Override public int getAlpha() { return master; }

        @Override public void setColorFilter(android.graphics.ColorFilter cf) { paint.setColorFilter(cf); }

        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
