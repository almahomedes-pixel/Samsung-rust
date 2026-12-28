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
 * Ventana del escritorio DeX, calcada de las capturas reales (One UI 7):
 *
 * [icono][⌄]                                        [—][⤢][⛶][✕]
 *
 * A la izquierda el icono de la app y, pegada, la chevrola que abre el menú (Ajustar a la
 * izquierda/derecha, pantalla completa, centrar, fijar, cerrar). A la derecha los cuatro controles
 * del original: minimizar, maximizar, pantalla completa y cerrar dentro de un anillo. No hay título
 * escrito en la barra: el DeX real tampoco lo pone, la app se reconoce por el icono.
 *
 * La barra es plana y opaca (#2B2C30), la ventana casi cuadrada (radio 4dp): el DeX no usa esquinas
 * de 16dp ni bordes de color. Pantalla completa oculta la barra de título y deja una pastilla con los
 * dos controles necesarios para salir.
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
    boolean fullscreen;
    private float[] restore;

    private final Host host;
    private final LinearLayout titleBar;
    private final LinearLayout cornerBar;
    private final View pinLine;
    private final FrameLayout content;

    DexWindow(Context c, Host host, int id, DexApps.App app) {
        super(c);
        this.host = host;
        this.id = id;
        this.app = app;
        float d = host.dp(1f);

        setClickable(true);
        setBackground(frame(d));
        setClipToOutline(true);
        setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        int winW = (int) Math.min(host.dp(430), Math.max(host.dp(240), host.canvasWidth() - host.dp(30)));
        int winH = (int) Math.min(host.dp(300), Math.max(host.dp(220), host.canvasHeight() - host.dp(46)));
        setLayoutParams(new FrameLayout.LayoutParams(winW, winH));

        LinearLayout stack = new LinearLayout(c);
        stack.setOrientation(LinearLayout.VERTICAL);
        addView(stack, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // --- barra de título: icono + chevrola a la izquierda, cuatro controles a la derecha
        titleBar = new LinearLayout(c);
        titleBar.setOrientation(LinearLayout.HORIZONTAL);
        titleBar.setGravity(Gravity.CENTER_VERTICAL);
        titleBar.setPadding((int) host.dp(6), 0, (int) host.dp(8), 0);
        stack.addView(titleBar, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, (int) host.dp(38)));

        ImageButton icon = new ImageButton(c);
        icon.setBackgroundResource(R.drawable.dex_nav);
        icon.setImageDrawable(app.icon);
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        icon.setPadding((int) host.dp(2), (int) host.dp(2), (int) host.dp(2), (int) host.dp(2));
        icon.setContentDescription("Opciones de la ventana de " + app.label);
        icon.setOnClickListener(v -> showWindowMenu());
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                (int) host.dp(28), (int) host.dp(28));
        iconLp.rightMargin = (int) host.dp(2);
        titleBar.addView(icon, iconLp);

        ImageButton chevron = button(R.drawable.ic_dex_chevron, 20, "Menú de la ventana",
                v -> showWindowMenu());
        titleBar.addView(chevron);

        TextView gap = new TextView(c);
        titleBar.addView(gap, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        titleBar.addView(button(R.drawable.ic_dex_min, 30, "Minimizar", v -> host.onWindowMinimize(this)));
        titleBar.addView(button(R.drawable.ic_dex_max, 30, "Maximizar", v -> toggleMaximize()));
        titleBar.addView(button(R.drawable.ic_dex_full, 30, "Pantalla completa",
                v -> setFullscreen(!fullscreen)));
        titleBar.addView(close(c));

        pinLine = new View(c);
        pinLine.setBackgroundColor(0xFF4D8DFF);
        pinLine.setVisibility(GONE);
        stack.addView(pinLine, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, (int) d)));

        content = new FrameLayout(c);
        content.setPadding((int) host.dp(14), (int) host.dp(14), (int) host.dp(14), (int) host.dp(14));
        stack.addView(content, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        content.addView(buildPage(c), new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // Pastilla que sustituye la barra cuando la ventana va a pantalla completa.
        cornerBar = new LinearLayout(c);
        cornerBar.setOrientation(LinearLayout.HORIZONTAL);
        cornerBar.setGravity(Gravity.CENTER_VERTICAL);
        cornerBar.setBackgroundResource(R.drawable.dex_panel_dark);
        cornerBar.setPadding((int) host.dp(4), 0, (int) host.dp(4), 0);
        cornerBar.setVisibility(GONE);
        cornerBar.setElevation(host.dp(6));
        FrameLayout.LayoutParams cornerLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) host.dp(34), Gravity.TOP | Gravity.END);
        cornerLp.topMargin = (int) host.dp(6);
        cornerLp.rightMargin = (int) host.dp(6);
        cornerBar.setLayoutParams(cornerLp);
        cornerBar.addView(button(R.drawable.ic_dex_full, 26, "Salir de pantalla completa",
                v -> setFullscreen(false)));
        cornerBar.addView(button(R.drawable.ic_dex_close, 26, "Cerrar", v -> host.onWindowClose(this)));
        addView(cornerBar);

        View handle = new View(c);
        handle.setBackground(handleGrip(d));
        handle.setOnTouchListener(new ResizeTouch());
        FrameLayout.LayoutParams handleLp = new FrameLayout.LayoutParams(
                (int) host.dp(20), (int) host.dp(20), Gravity.BOTTOM | Gravity.END);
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
        page.addView(big, new LinearLayout.LayoutParams((int) host.dp(58), (int) host.dp(58)));

        TextView name = new TextView(c);
        name.setText(app.label);
        name.setTextColor(0xFFF1F3F6);
        name.setTextSize(16f);
        name.setTypeface(null, Typeface.BOLD);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = (int) host.dp(12);
        page.addView(name, nameLp);

        TextView note = new TextView(c);
        note.setText("Un lanzador no puede dibujar la interfaz de otra app dentro de su propia ventana: "
                + "Android no se lo permite a procesos de terceros. Esto es lo que sí se puede: la ficha "
                + "de la ventana y el botón para abrirla de verdad.");
        note.setTextColor(0xFF9AA4B4);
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
                (int) host.dp(198), (int) host.dp(44));
        openLp.topMargin = (int) host.dp(16);
        open.setOnClickListener(v -> host.onLaunch(app.pkg));
        page.addView(open, openLp);

        return page;
    }

    private ImageButton button(int iconRes, int size, String desc, View.OnClickListener onClick) {
        ImageButton b = new ImageButton(getContext());
        b.setBackgroundResource(R.drawable.dex_nav);
        b.setImageResource(iconRes);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setPadding((int) host.dp(size * 0.26f), (int) host.dp(size * 0.26f),
                (int) host.dp(size * 0.26f), (int) host.dp(size * 0.26f));
        b.setContentDescription(desc);
        b.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                (int) host.dp(size), (int) host.dp(size));
        b.setLayoutParams(lp);
        return b;
    }

    /** Cerrar, que en el DeX va dentro de un anillo. */
    private ImageButton close(Context c) {
        ImageButton b = button(R.drawable.ic_dex_close, 30, "Cerrar ventana",
                v -> host.onWindowClose(this));
        b.setBackgroundResource(R.drawable.dex_close_ring);
        LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) b.getLayoutParams();
        lp.leftMargin = (int) host.dp(4);
        return b;
    }

    private static GradientDrawable frame(float density) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF1F2023);
        g.setCornerRadius(4 * density);
        g.setStroke(Math.max(1, (int) (density * 0.7f)), 0x40000000);
        return g;
    }

    private static GradientDrawable handleGrip(float density) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(0x33FFFFFF);
        g.setCornerRadius(7 * density);
        return g;
    }

    /**
     * Barra plana como la del DeX: más clara la ventana enfocada, más oscura las demás. El vidrio es
     * opcional (Ajustes) porque el original no desenfoca detrás del título.
     */
    void applyChrome(boolean focused) {
        if (host.glassOn() && Glass.ready()) {
            Drawable glass = Glass.of(titleBar, focused ? 22 : 40, 0f, focused ? 0f : 0.25f);
            glass.setAlpha(focused ? 255 : 200);
            titleBar.setBackground(glass);
        } else {
            titleBar.setBackgroundColor(focused ? 0xFF2B2C30 : 0xFF232428);
        }
        pinLine.setVisibility(pinned ? VISIBLE : GONE);
        ((GradientDrawable) getBackground()).setStroke(
                Math.max(1, (int) host.dp(0.7f)), focused ? 0x66000000 : 0x40000000);
    }

    // --------------------------------------------------------------------------- acciones

    void showWindowMenu() {
        String[] items = {"Ajustar a la izquierda", "Ajustar a la derecha", "Pantalla completa",
                "Centrar en el escritorio", pinned ? "Quitar de delante" : "Fijar delante de las demás",
                "Cerrar ventana"};
        android.app.AlertDialog menu = new android.app.AlertDialog.Builder(getContext(),
                android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(app.label)
                .setItems(items, (dialog, which) -> {
                    switch (which) {
                        case 0: snap(true); break;
                        case 1: snap(false); break;
                        case 2: setFullscreen(!fullscreen); break;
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
        applyChrome(true);
        host.onWindowFocus(this);
    }

    /** PANTALLA COMPLETA del DeX: ocupa el lienzo y esconde la barra de título. */
    void setFullscreen(boolean on) {
        fullscreen = on;
        if (on) {
            if (!maximized) restore = new float[]{getX(), getY(), getWidth(), getHeight()};
            maximized = true;
            ViewGroup.LayoutParams lp = getLayoutParams();
            lp.width = host.canvasWidth();
            lp.height = host.canvasHeight();
            setLayoutParams(lp);
            setX(0f);
            setY(0f);
            titleBar.setVisibility(GONE);
            cornerBar.setVisibility(VISIBLE);
            cornerBar.setAlpha(0f);
            Spring.alpha(cornerBar, 1f);
        } else {
            if (restore != null) {
                ViewGroup.LayoutParams lp = getLayoutParams();
                lp.width = (int) restore[2];
                lp.height = (int) restore[3];
                setLayoutParams(lp);
                setX(restore[0]);
                setY(restore[1]);
                maximized = false;
            }
            cornerBar.setVisibility(GONE);
            titleBar.setVisibility(VISIBLE);
            Spring.alpha(titleBar, 1f);
        }
        applyChrome(true);
        host.onWindowSettled();
    }

    void toggleMaximize() {
        fullscreen = false;
        cornerBar.setVisibility(GONE);
        titleBar.setVisibility(VISIBLE);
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
        fullscreen = false;
        titleBar.setVisibility(VISIBLE);
        cornerBar.setVisibility(GONE);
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

    /** Arrastre por la barra de título con inercia heredada al soltar; doble toque = maximizar. */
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
                            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                                if (e.getEventTime() - lastTap < 320) toggleMaximize();
                                lastTap = e.getEventTime();
                            }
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
                            Math.max(host.dp(240), startW + (e.getRawX() - startX)));
                    lp.height = (int) Math.min(host.canvasHeight() - getY(),
                            Math.max(host.dp(190), startH + (e.getRawY() - startY)));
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
