package com.dexrust.desktop;

import android.app.Presentation;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * El escritorio de DeXRust en una pantalla externa (HDMI o USB-C).
 *
 * Es lo más cerca que puede llegar una app de terceros en Android 10: {@link Presentation} pinta
 * en el monitor conectado mientras el teléfono sigue libre, que es justamente el comportamiento
 * que tiene Samsung DeX por dentro. La diferencia con el DeX oficial es que aquí las ventanas son
 * las de DeXRust: un launchero no puede dibujar otras apps del sistema en otra pantalla.
 *
 * El cristal esmerilado de {@link DexBlur} no se usa: su mapa de fondo se capturó en las
 * coordenadas de la pantalla del teléfono. Aquí las superficies se resuelven con degradados.
 */
final class DesktopPresentation extends Presentation {

    /** El activity reacciona cuando se toca una ventana desde el monitor. */
    interface Listener {
        void onExternalWindowPicked(int windowId);
    }

    private LinearLayout windowRow;
    private TextView emptyHint;
    private Listener listener;

    /** Etiquetas e ids pendientes: {@link #show() puede llegar antes de que el activity las tenga. */
    private final List<String> pendingLabels = new ArrayList<>();
    private final List<Integer> pendingIds = new ArrayList<>();

    DesktopPresentation(Context outerContext, Display display, Listener cb) {
        super(outerContext, display);
        this.listener = cb;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        float density = getResources().getDisplayMetrics().density;

        FrameLayout root = new FrameLayout(getContext());
        root.setBackground(buildWallpaper());

        // ------- reloj y fecha grandes, a la izquierda, como el fondo vacío del DeX real -------
        LinearLayout clockBlock = new LinearLayout(getContext());
        clockBlock.setOrientation(LinearLayout.VERTICAL);
        TextClock time = new TextClock(getContext());
        time.setFormat12Hour("h:mm");
        time.setFormat24Hour("HH:mm");
        time.setTextSize(TypedValue.COMPLEX_UNIT_SP, 74f);
        time.setTextColor(0xFFF3F8FF);
        time.setShadowLayer(18f * density, 0f, 2f, 0x66000000);
        TextClock date = new TextClock(getContext());
        date.setFormat12Hour("EEEE d 'de' MMMM");
        date.setFormat24Hour("EEEE d 'de' MMMM");
        date.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f);
        date.setTextColor(0xFFB9CBE4);
        clockBlock.addView(time, wrap(Wrap.MATCH, Wrap.WRAP));
        clockBlock.addView(date, wrap(Wrap.MATCH, Wrap.WRAP));

        FrameLayout.LayoutParams clockLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        clockLp.gravity = Gravity.START | Gravity.CENTER_VERTICAL;
        clockLp.leftMargin = (int) (54f * density);
        root.addView(clockBlock, clockLp);

        // ------- etiqueta de sesión arriba a la derecha -------
        TextView session = new TextView(getContext());
        session.setText("DEXRUST · PANTALLA EXTERNA");
        session.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        session.setTextColor(0xFF9FB6D4);
        session.setBackground(soft(density, 0x40182030, 999));
        session.setPadding((int) (12f * density), (int) (6f * density), (int) (12f * density), (int) (6f * density));
        FrameLayout.LayoutParams sessionLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        sessionLp.gravity = Gravity.END | Gravity.TOP;
        sessionLp.topMargin = (int) (22f * density);
        sessionLp.rightMargin = (int) (28f * density);
        root.addView(session, sessionLp);

        // ------- barra inferior con las ventanas abiertas -------
        windowRow = new LinearLayout(getContext());
        windowRow.setOrientation(LinearLayout.HORIZONTAL);
        windowRow.setGravity(Gravity.CENTER_VERTICAL);
        windowRow.setPadding((int) (18f * density), 0, (int) (18f * density), 0);
        windowRow.setBackground(soft(density, 0x8C131B28, 999));

        emptyHint = new TextView(getContext());
        emptyHint.setText("Sin ventanas en el escritorio. Abrí una desde el teléfono para verla aquí.");
        emptyHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        emptyHint.setTextColor(0xFFA9BCD6);
        windowRow.addView(emptyHint, wrap(Wrap.MATCH, Wrap.WRAP));

        FrameLayout.LayoutParams rowLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, (int) (78f * density));
        rowLp.gravity = Gravity.BOTTOM;
        rowLp.leftMargin = (int) (26f * density);
        rowLp.rightMargin = (int) (26f * density);
        rowLp.bottomMargin = (int) (20f * density);
        root.addView(windowRow, rowLp);

        setContentView(root);
        if (!pendingLabels.isEmpty()) setWindows(pendingLabels, pendingIds);
        root.setAlpha(0f);
        root.animate().alpha(1f).setDuration(320L).start();
    }

    /** Refresca la lista de ventanas del monitor. Se puede llamar antes de crear la vista. */
    void setWindows(List<String> labels, List<Integer> ids) {
        pendingLabels.clear();
        pendingIds.clear();
        if (labels != null && ids != null) {
            for (int i = 0; i < Math.min(labels.size(), ids.size()); i++) {
                pendingLabels.add(labels.get(i));
                pendingIds.add(ids.get(i));
            }
        }
        if (windowRow == null) return;                       // todavía no corrió onCreate
        final float density = getResources().getDisplayMetrics().density;
        windowRow.removeAllViews();
        if (pendingLabels.isEmpty()) {
            windowRow.addView(emptyHint, wrap(Wrap.MATCH, Wrap.WRAP));
            return;
        }
        for (int i = 0; i < pendingLabels.size(); i++) {
            final int winId = pendingIds.get(i);
            TextView card = new TextView(getContext());
            card.setText(pendingLabels.get(i));
            card.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            card.setTextColor(0xFFEFF5FF);
            card.setMaxLines(1);
            card.setEllipsize(android.text.TextUtils.TruncateAt.END);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(soft(density, i == pendingLabels.size() - 1 ? 0x593E6FBF : 0x40212C42, 16));
            card.setPadding((int) (16f * density), 0, (int) (16f * density), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    (int) (214f * density), (int) (48f * density));
            lp.leftMargin = i == 0 ? 0 : (int) (10f * density);
            card.setLayoutParams(lp);
            card.setOnClickListener(v -> {
                Listener l = listener;
                if (l != null) l.onExternalWindowPicked(winId);
            });
            windowRow.addView(card);
        }
    }

    // ------------------------------------------------------------------ dibujo

    /** Nebulosa azul oscura del DeX, en tres capas: base, dos halos radiales y viñeta. */
    private Drawable buildWallpaper() {
        // setColor() sustituye el degradado por un color plano: la base se deja como viene.
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF121A28, 0xFF080C14});

        GradientDrawable haloA = new GradientDrawable();
        haloA.setShape(GradientDrawable.RADIAL_GRADIENT);
        haloA.setGradientRadius(0.62f);
        haloA.setGradientCenter(0.24f, 0.30f);
        haloA.setColor(0x2E4D8DFF);

        GradientDrawable haloB = new GradientDrawable();
        haloB.setShape(GradientDrawable.RADIAL_GRADIENT);
        haloB.setGradientRadius(0.48f);
        haloB.setGradientCenter(0.78f, 0.72f);
        haloB.setColor(0x261F5FE0);

        return new LayerDrawable(new Drawable[]{base, haloA, haloB});
    }

    private GradientDrawable soft(float density, int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp >= 900 ? 9999f : radiusDp * density);
        g.setStroke(Math.max(1, (int) (density)), 0x2E9FC8FF);
        return g;
    }

    // ------------------------------------------------------------- layout mínimo

    private enum Wrap { MATCH, WRAP }

    private static LinearLayout.LayoutParams wrap(Wrap width, Wrap height) {
        return new LinearLayout.LayoutParams(
                width == Wrap.MATCH ? LinearLayout.LayoutParams.MATCH_PARENT : LinearLayout.LayoutParams.WRAP_CONTENT,
                height == Wrap.MATCH ? LinearLayout.LayoutParams.MATCH_PARENT : LinearLayout.LayoutParams.WRAP_CONTENT);
    }
}
