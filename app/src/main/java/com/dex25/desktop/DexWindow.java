package com.dex25.desktop;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Ventana del escritorio, con la estructura del DeX de One UI 7: icono de la app a la izquierda —de ahí
 * sale el menú Ajustar a la izquierda / derecha / pantalla completa, no son botones sueltos en el
 * título— y a la derecha fijar, minimizar, pantalla completa y cerrar. El marco es sólido y sólo la
 * barra de título es de vidrio, igual que en el original.
 */
final class DexWindow extends FrameLayout {

    interface Host {
        void onWindowFocus(DexWindow w);
        void onWindowClose(DexWindow w);
        void onWindowMinimize(DexWindow w);
        void onWindowSettled();
        void onLaunch(String pkg);
        float dp(float value);
        int canvasWidth();
        int canvasHeight();
        boolean glassOn();
    }

    final int id;
    final DexApps.App app;
    boolean maximized;
    boolean pinned;
    private float[] restore;

    private final Host host;
    private final LinearLayout titleBar;
    private final FrameLayout content;
    private final TextView titleLabel;
    private final ImageButton pinButton;

    DexWindow(Context c, Host host, int id, DexApps.App app) {
        super(c);
        this.host = host;
        this.id = id;
        this.app = app;
        float d = host.dp(1f);

        setClickable(true);
        setClipToOutline(true);
        setBackground(frame(d));
        setLayoutParams(new FrameLayout.LayoutParams((int) host.dp(430), (int) host.dp(300)));

        LinearLayout stack = new LinearLayout(c);
        stack.setOrientation(LinearLayout.VERTICAL);
        addView(stack, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        titleBar = new LinearLayout(c);
        titleBar.setOrientation(LinearLayout.HORIZONTAL);
        titleBar.setGravity(Gravity.CENTER_VERTICAL);
        titleBar.setPadding((int) host.dp(8), 0, (int) host.dp(6), 0);
        stack.addView(titleBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) host.dp(42)));

        ImageButton icon = new ImageButton(c);
        icon.setBackgroundResource(R.drawable.dex_hot);
        icon.setImageDrawable(app.icon);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setPadding((int) host.dp(3), (int) host.dp(3), (int) host.dp(3), (int) host.dp(3));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams((int) host.dp(26), (int) host.dp(26));
        iconLp.rightMargin = (int) host.dp(7);
        icon.setLayoutParams(iconLp);
        icon.setContentDescription("Opciones de la ventana");
        icon.setOnClickListener(v -> showWindowMenu());
        titleBar.addView(icon);

        titleLabel = new TextView(c);
        titleLabel.setText(app.label);
        titleLabel.setTextColor(0xFFF2F6FC);
        titleLabel.setTextSize(13f);
        titleLabel.setMaxLines(1);
        titleLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleLabel.setTypeface(null, Typeface.BOLD);
        titleBar.addView(titleLabel, new LinearLayout.LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        pinButton = button(R.drawable.ic_dex_pin, "Fijar delante de las demás", v -> togglePin());
        titleBar.addView(pinButton);
        titleBar.addView(button(R.drawable.ic_dex_min, "Minimizar", v -> host.onWindowMinimize(this)));
        titleBar.addView(button(R.drawable.ic_dex_max, "Pantalla completa", v -> toggleMaximize()));
        titleBar.addView(button(R.drawable.ic_dex_close, "Cerrar", v -> host.onWindowClose(this)));

        View hair = new View(c);
        hair.setBackgroundColor(0x1ACFE2FF);
        stack.addView(hair, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, (int) d)));

        content = new FrameLayout(c);
        content.setPadding((int) host.dp(14), (int) host.dp(14), (int) host.dp(14), (int) host.dp(14));
        stack.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        content.addView(buildPage(c), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        View handle = new View(c);
        handle.setBackground(handleGrip(d));
        handle.setOnTouchListener(new ResizeTouch());
        FrameLayout.LayoutParams handleLp = new FrameLayout.LayoutParams(
                (int) host.dp(22), (int) host.dp(22), Gravity.BOTTOM | Gravity.END);
        addView(handle, handleLp);

        enableTitleDrag();
        applyChrome(true);
        setOnClickListener(v -> host.onWindowFocus(this));
    }

    // ------------------------------------------------------------------------- contenido

    private View buildPage(Context c) {
        LinearLayout page = new LinearLayout(c);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER);

        ImageView big = new ImageView(c);
        big.setImageDrawable(app.icon);
        int size = (int) host.dp(62);
        page.addView(big, new LinearLayout.LayoutParams(size, size));

        TextView name = new TextView(c);
        name.setText(app.label);
        name.setTextColor(0xFFEFF4FB);
        name.setTextSize(17f);
        name.setTypeface(null, Typeface.BOLD);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = (int) host.dp(12);
        page.addView(name, nameLp);

        TextView note = new TextView(c);
        note.setText("Un lanzador no puede dibujar dentro de su ventana la interfaz de otra app: "
                + "Android no se lo permite a procesos de terceros. Aquí está la ficha de la ventana y "
                + "el botón para abrirla de verdad.");
        note.setTextColor(0xFF9FB2CC);
        note.setTextSize(12f);
        note.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = (int) host.dp(10);
        page.addView(note, noteLp);

        TextView open = new TextView(c);
        open.setText("Abrir " + app.label);
        open.setTextColor(0xFFFFFFFF);
        open.setTextSize(13f);
        open.setGravity(Gravity.CENTER);
        open.setBackgroundResource(R.drawable.dex_button);
        open.setPadding((int) host.dp(18), 0, (int) host.dp(18), 0);
        LinearLayout.LayoutParams openLp = new LinearLayout.LayoutParams(
                (int) host.dp(200), (int) host.dp(44));
        openLp.topMargin = (int) host.dp(16);
        open.setOnClickListener(v -> host.onLaunch(app.pkg));
        page.addView(open, openLp);

        return page;
    }

    private ImageButton button(int iconRes, String desc, View.OnClickListener onClick) {
        ImageButton b = new ImageButton(getContext());
        b.setBackgroundResource(R.drawable.dex_hot);
        b.setImageResource(iconRes);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setPadding((int) host.dp(7), (int) host.dp(7), (int) host.dp(7), (int) host.dp(7));
        b.setContentDescription(desc);
        b.setOnClickListener(onClick);
        return b;
    }

    // ------------------------------------------------------------------------------ chrome

    private static GradientDrawable frame(float density) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF1B2434, 0xFF121926});
        g.setCornerRadius(16 * density);
        g.setStroke(Math.max(1, (int) density), 0x33BFD4F0);
        return g;
    }

    private static GradientDrawable handleGrip(float density) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x3FFFFFFF);
        g.setCornerRadius(7 * density);
        return g;
    }

    /** Barra de título de vidrio, o degradado opaco si el cristal está apagado o no hay foto. */
    void applyChrome(boolean focused) {
        if (host.glassOn() && Glass.ready()) {
            Drawable glass = Glass.of(titleBar, focused ? 24 : 38, 0f, focused ? 0f : 0.22f);
            glass.setAlpha(focused ? 255 : 205);
            titleBar.setBackground(glass);
        } else {
            GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    focused ? new int[]{0xF0243148, 0xEC18202F} : new int[]{0xE61B2434, 0xE0121926});
            titleBar.setBackground(g);
        }
        titleBar.setClipToOutline(true);
        titleBar.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        pinButton.setAlpha(pinned ? 1f : 0.62f);
    }

    // --------------------------------------------------------------------------- acciones

    void showWindowMenu() {
        String[] items = {"Ajustar a la izquierda", "Ajustar a la derecha", "Pantalla completa",
                "Centrar en el escritorio", pinned ? "Quitar de arriba" : "Fijar delante de las demás",
                "Cerrar ventana"};
        android.app.AlertDialog menu = new android.app.AlertDialog.Builder(getContext(),
                android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(items, (dialog, which) -> {
                    switch (which) {
                        case 0: snap(true); break;
                        case 1: snap(false); break;
                        case 2: toggleMaximize(); break;
                        case 3: center(); break;
                        case 4: togglePin(); break;
                        case 5: host.onWindowClose(this); break;
                        default: break;
                    }
                })
                .setNegativeButton("Cancelar", null)
                .create();
        menu.show();
    }

    void togglePin() {
        pinned = !pinned;
        Spring.pop(pinButton);
        host.onWindowFocus(this);
        applyChrome(true);
    }

    void toggleMaximize() {
        if (maximized && restore != null) {
            maximized = false;
            ViewGroup.LayoutParams lp = getLayoutParams();
            lp.width = (int) restore[2];
            lp.height = (int) restore[3];
            setLayoutParams(lp);
            setX(restore[0]);
            setY(restore[1]);
        } else {
            restore = new float[]{getX(), getY(), getWidth(), getHeight()};
            maximized = true;
            ViewGroup.LayoutParams lp = getLayoutParams();
            lp.width = host.canvasWidth();
            lp.height = host.canvasHeight();
            setLayoutParams(lp);
            setX(0f);
            setY(0f);
        }
        applyChrome(true);
        host.onWindowSettled();
    }

    void snap(boolean left) {
        restore = new float[]{getX(), getY(), getWidth(), getHeight()};
        maximized = false;
        int w = Math.max(220, host.canvasWidth() / 2);
        ViewGroup.LayoutParams lp = getLayoutParams();
        lp.width = w;
        lp.height = host.canvasHeight();
        setLayoutParams(lp);
        setX(left ? 0f : w);
        setY(0f);
        host.onWindowSettled();
    }

    void center() {
        restore = new float[]{getX(), getY(), getWidth(), getHeight()};
        maximized = false;
        setX(Math.max(0f, (host.canvasWidth() - getWidth()) / 2f));
        setY(Math.max(0f, (host.canvasHeight() - getHeight()) / 2.4f));
        host.onWindowSettled();
    }

    /** Arrastre por la barra de título con inercia heredada al soltar: se interrumpe sin salto. */
    private void enableTitleDrag() {
        titleBar.setOnTouchListener(new OnTouchListener() {
            float offX, offY, lastX, lastY, downX, downY, vx, vy;
            long lastMove, lastTap;
            boolean dragging;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        host.onWindowFocus(DexWindow.this);
                        offX = e.getRawX() - getX();
                        offY = e.getRawY() - getY();
                        downX = lastX = e.getRawX();
                        downY = lastY = e.getRawY();
                        vx = vy = 0f;
                        lastMove = e.getEventTime();
                        dragging = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (maximized) return true;
                        if (!dragging && (Math.abs(e.getRawX() - downX) > host.dp(6)
                                || Math.abs(e.getRawY() - downY) > host.dp(6))) {
                            dragging = true;
                            Spring.stop(DexWindow.this);
                        }
                        if (dragging) {
                            long dt = Math.max(1L, e.getEventTime() - lastMove);
                            vx = 0.7f * vx + 0.3f * ((e.getRawX() - lastX) * 1000f / dt);
                            vy = 0.7f * vy + 0.3f * ((e.getRawY() - lastY) * 1000f / dt);
                            lastX = e.getRawX();
                            lastY = e.getRawY();
                            lastMove = e.getEventTime();
                            setX(clampX(e.getRawX() - offX));
                            setY(clampY(e.getRawY() - offY));
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        if (!dragging) {
                            if (e.getActionMasked() == MotionEvent.ACTION_UP
                                    && e.getEventTime() - lastTap < 320) toggleMaximize();
                            lastTap = e.getEventTime();
                            return true;
                        }
                        float landX = clampX(getX() + vx * 0.11f);
                        float landY = clampY(getY() + vy * 0.11f);
                        Spring.to(DexWindow.this, new Spring.Channel[]{
                                new Spring.Channel() {
                                    @Override public float get() { return getX(); }
                                    @Override public void set(float value) { setX(value); }
                                },
                                new Spring.Channel() {
                                    @Override public float get() { return getY(); }
                                    @Override public void set(float value) { setY(value); }
                                }},
                                new float[]{landX, landY}, Spring.SETTLE_K, 0.92f, new float[]{vx, vy});
                        host.onWindowSettled();
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    private final class ResizeTouch implements OnTouchListener {
        float startX, startY, startW, startH;

        @Override public boolean onTouch(View v, MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    startX = e.getRawX();
                    startY = e.getRawY();
                    startW = getWidth();
                    startH = getHeight();
                    host.onWindowFocus(DexWindow.this);
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (maximized) return true;
                    ViewGroup.LayoutParams lp = getLayoutParams();
                    lp.width = (int) Math.min(host.canvasWidth() - getX(),
                            Math.max(host.dp(260), startW + (e.getRawX() - startX)));
                    lp.height = (int) Math.min(host.canvasHeight() - getY(),
                            Math.max(host.dp(200), startH + (e.getRawY() - startY)));
                    setLayoutParams(lp);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    restore = new float[]{getX(), getY(), getWidth(), getHeight()};
                    host.onWindowSettled();
                    return true;
                default:
                    return false;
            }
        }
    }

    private float clampX(float x) {
        return Math.max(-getWidth() * 0.5f, Math.min(host.canvasWidth() - getWidth() * 0.5f, x));
    }

    private float clampY(float y) {
        return Math.max(0f, Math.min(Math.max(0f, host.canvasHeight() - getHeight() * 0.4f), y));
    }

    @Override protected void onDetachedFromWindow() {
        Spring.stop(this);
        super.onDetachedFromWindow();
    }
}
