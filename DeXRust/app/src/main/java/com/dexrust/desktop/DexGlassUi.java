package com.dexrust.desktop;

import android.content.Context;
import android.graphics.drawable.*;
import android.media.AudioManager;
import android.view.*;
import android.widget.*;

/**
 * Piezas visuales del escritorio: superficies esmeriladas, teselas, deslizadores y tarjetas.
 * Paleta tomada del DeX del Galaxy S25 Ultra (One UI 7): grafito azulado, hilos de luz blancos
 * y el azul característico de Samsung como color de acento.
 */
final class DexGlassUi {
    static final int ACCENT = 0xFF4D8DFF;          // azul One UI 7
    static final int ACCENT_DEEP = 0xFF1F5FE0;
    static final int SURFACE = 0xB0191F2A;         // panel de grafito azulado
    static final int HAIRLINE = 0x33BFD4F0;

    static int dp(Context c, int v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    static GradientDrawable round(Context c, int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(c, radius));
        return g;
    }

    /** Fondo de panel esmerilado oscuro con reflejo superior, como el DeX del S25 Ultra. */
    static GradientDrawable panel(Context c, int radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xC41D2534, SURFACE, 0xB00F141D});
        g.setCornerRadius(dp(c, radius));
        g.setStroke(dp(c, 1), HAIRLINE);
        return g;
    }

    static GradientDrawable glass(Context c, int radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0x40A9CCF5, 0x24304A6E, 0x3316202F});
        g.setCornerRadius(dp(c, radius));
        g.setStroke(dp(c, 1), 0x2AD8E8FF);
        return g;
    }

    /** Pastilla del cajón/tareas: gris muy suave que se ilumina al pulsar. */
    static GradientDrawable chip(Context c, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x1FFFFFFF);
        g.setCornerRadius(dp(c, radius));
        g.setStroke(dp(c, 1), 0x1FFFFFFF);
        return g;
    }

    /** Botón circular de la barra de título de una ventana. */
    static Drawable windowButton(Context c) {
        return ripple(c, 0x33FFFFFF, 50);
    }

    static RippleDrawable ripple(Context c, int color, int radius) {
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(color),
                null, round(c, 0xFFFFFFFF, radius));
    }

    /** Tesela del panel rápido: ovalada, azul cuando está activa. */
    static StateListDrawable toggle(Context c) {
        StateListDrawable s = new StateListDrawable();
        GradientDrawable on = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{ACCENT, ACCENT_DEEP});
        on.setCornerRadius(dp(c, 40));
        on.setStroke(dp(c, 1), 0x4DFFFFFF);
        s.addState(new int[]{android.R.attr.state_selected}, on);
        s.addState(new int[]{}, glass(c, 40));
        return s;
    }

    /** Deslizador tipo One UI 7: pista gruesa y pastilla de relleno con degradado. */
    static void slider(SeekBar bar) {
        Context c = bar.getContext();
        GradientDrawable fill = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
                new int[]{ACCENT, 0xFF66A6FF});
        fill.setCornerRadius(dp(c, 20));
        ClipDrawable clip = new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL);
        LayerDrawable l = new LayerDrawable(new Drawable[]{round(c, 0x33FFFFFF, 20), clip});
        l.setId(0, android.R.id.background);
        l.setId(1, android.R.id.progress);
        bar.setProgressTintList(null);
        bar.setThumbTintList(null);
        bar.setProgressDrawable(l);
        bar.setMinimumHeight(dp(c, 26));
        bar.setMaxHeight(dp(c, 26));
        GradientDrawable thumb = round(c, 0xFFFFFFFF, 20);
        thumb.setSize(dp(c, 22), dp(c, 22));
        bar.setThumb(thumb);
        View card = (View) bar.getParent();
        card.setBackground(glass(c, 26));
    }

    /** Tarjeta multimedia: controla el reproductor que esté activo. */
    static View media(Context c) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setPadding(dp(c, 12), dp(c, 10), dp(c, 12), dp(c, 10));
        box.setBackground(glass(c, 26));
        TextView title = new TextView(c);
        title.setText("Reproducción");
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(12);
        box.addView(title);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        String[] glyphs = {"⏮", "⏯", "⏭"};
        int[] keys = {KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT};
        for (int i = 0; i < 3; i++) {
            final int key = keys[i];
            TextView b = new TextView(c);
            b.setText(glyphs[i]);
            b.setTextSize(22);
            b.setTextColor(0xFFFFFFFF);
            b.setGravity(Gravity.CENTER);
            b.setBackground(windowButton(c));
            b.setOnClickListener(v -> {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
                am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
                pop(v, 0);
            });
            row.addView(b, new LinearLayout.LayoutParams(dp(c, 60), dp(c, 42)));
        }
        box.addView(row);
        return box;
    }

    /** Entra con resorte: escala y desplazamiento con rebote corto, opacidad más rápida. */
    static void pop(View v, long delay) {
        if (v == null) return;
        v.animate().cancel();
        DexSpring.stop(v);
        v.setAlpha(0f);
        v.setScaleX(0.82f);
        v.setScaleY(0.82f);
        v.setTranslationY(dp(v.getContext(), 22));
        DexSpring.after(delay, () -> {
            DexSpring.alpha(v, 1f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
            DexSpring.scale(v, 1f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
            DexSpring.translationY(v, 0f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
        });
    }

    static void cascade(ViewGroup g) { cascade(g, 34L); }

    static void cascade(ViewGroup g, long stepMillis) {
        if (g == null) return;
        int n = Math.min(g.getChildCount(), 18);
        for (int i = 0; i < n; i++) pop(g.getChildAt(i), i * stepMillis);
    }
}
