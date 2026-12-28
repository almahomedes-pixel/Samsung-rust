package com.dex25.desktop;

import android.app.Activity;
import android.app.NotificationManager;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Escritorio DeX para la pantalla del teléfono, escrito desde cero: sin AndroidX, sin JNI y sin
 * dependencias del árbol anterior. Estructura copiada del DeX de One UI 7 (el del S25 Ultra):
 *
 * [Apps][Buscar] | [Recientes][Inicio][Atrás] | iconos de apps abiertas | campana, captura, ajustes
 * rápidos, batería, reloj, tira de "mostrar escritorio".
 *
 * El cajón es a pantalla completa con el buscador abajo; las notificaciones y el panel rápido van
 * separados (esquina superior izquierda y derecha, como One UI 7); las ventanas llevan el icono de la
 * app como menú y fijar/minimizar/pantalla completa/cerrar a la derecha.
 */
public class DesktopActivity extends Activity implements DexWindow.Host {

    private FrameLayout root;
    private FrameLayout canvas;
    private LinearLayout bar, runningRow, drawerHeader;
    private ScrollView drawerScroll;
    private GridLayout appGrid;
    private EditText appSearch;
    private TextView clock, battery, drawerCount, drawerStamp;
    private LinearLayout drawer, notifPanel, quickPanel, recentsPanel;
    private LinearLayout notifList;
    private TextView notifEmpty;

    private final List<DexWindow> windows = new ArrayList<>();
    private final List<DexApps.App> apps = new ArrayList<>();
    private final List<View> runningPills = new ArrayList<>();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private DexWindow focused;
    private int nextId = 1;
    private boolean appsLoaded;
    private String lastClock = "";

    // --------------------------------------------------------------------- ciclo de vida

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Spring.init(this);
        buildUi();
        immersive();
        tickClock();
        DexNotifListener.setOnUpdate(() -> ui.post(this::refreshNotifications));
        root.postDelayed(backdropJob, 320L);
    }

    @Override protected void onResume() {
        super.onResume();
        Spring.init(this);
        refreshSystemState();
        renderQuick();
        refreshNotifications();
        applyChrome();
        root.postDelayed(backdropJob, 240L);
    }

    @Override protected void onDestroy() {
        Glass.release();
        super.onDestroy();
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        fitPanels();
        root.postDelayed(backdropJob, 260L);
    }

    /** Como lanzador, Atrás nunca cierra el escritorio: cierra paneles y, si nada abierto, no hace nada. */
    @Override public void onBackPressed() {
        if (isOpen(drawer) || isOpen(notifPanel) || isOpen(quickPanel) || isOpen(recentsPanel)) {
            closePanels();
            return;
        }
        if (focused != null && focused.getVisibility() == View.VISIBLE) {
            minimizeWindow(focused);
            return;
        }
        // Nada que cerrar: el escritorio se queda en pantalla.
    }

    // ----------------------------------------------------------------------------- maqueta

    private void buildUi() {
        float d = dp(1f);
        root = new FrameLayout(this);
        root.setBackground(wallpaper(d));
        setContentView(root);

        canvas = new FrameLayout(this);
        canvas.setClipChildren(false);
        canvas.setClipToPadding(false);
        root.addView(canvas, matchMatchAboveBar());
        canvas.setOnClickListener(v -> closePanels());

        buildDrawer();
        buildQuick();
        buildNotif();
        buildRecents();
        buildBar();
        buildEdges();
        fitPanels();
    }

    private FrameLayout.LayoutParams matchMatchAboveBar() {
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.bottomMargin = (int) dp(66);
        return lp;
    }

    private void buildBar() {
        bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setClipChildren(false);
        bar.setClipToPadding(false);
        bar.setPadding((int) dp(8), 0, (int) dp(10), 0);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) dp(58));
        lp.gravity = Gravity.BOTTOM;
        lp.leftMargin = (int) dp(10);
        lp.rightMargin = (int) dp(10);
        lp.bottomMargin = (int) dp(7);
        bar.setLayoutParams(lp);
        bar.setElevation(dp(16));
        root.addView(bar);

        bar.addView(square(R.drawable.ic_dex_apps, "Aplicaciones", v -> toggleDrawer()));
        bar.addView(square(R.drawable.ic_dex_search, "Buscar apps y archivos", v -> {
            toggleDrawer();
            if (appSearch != null) appSearch.requestFocus();
        }));
        bar.addView(sep());
        bar.addView(small(R.drawable.ic_dex_recents, "Apps recientes", v -> toggleRecents()));
        bar.addView(small(R.drawable.ic_dex_home, "Inicio", v -> {
            closePanels();
            for (DexWindow w : new ArrayList<>(windows)) minimizeWindow(w);
        }));
        bar.addView(small(R.drawable.ic_dex_back, "Atrás", v -> {
            if (!DexA11y.back()) onBackPressed();
        }));
        bar.addView(sep());

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipChildren(false);
        scroll.setClipToPadding(false);
        runningRow = new LinearLayout(this);
        runningRow.setOrientation(LinearLayout.HORIZONTAL);
        runningRow.setGravity(Gravity.CENTER_VERTICAL);
        runningRow.setClipChildren(false);
        runningRow.setClipToPadding(false);
        scroll.addView(runningRow, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        bar.addView(scroll, weight(1f));
        bar.addView(sep());

        bar.addView(small(R.drawable.ic_dex_bell, "Notificaciones", v -> toggleNotif()));
        bar.addView(small(R.drawable.ic_dex_camera, "Captura de pantalla", v -> {
            if (!DexA11y.screenshot()) toast("Activa el servicio DeX en Accesibilidad para capturar");
        }));
        bar.addView(small(R.drawable.ic_dex_qsettings, "Panel rápido", v -> toggleQuick()));

        battery = new TextView(this);
        battery.setTextSize(11f);
        battery.setTextColor(0xFF9FB2CC);
        battery.setPadding((int) dp(6), 0, (int) dp(2), 0);
        bar.addView(battery, wrap());

        clock = new TextView(this);
        clock.setTextSize(12f);
        clock.setTypeface(null, android.graphics.Typeface.BOLD);
        clock.setTextColor(0xFFF2F6FC);
        clock.setGravity(Gravity.CENTER);
        clock.setLineSpacing(dp(-2), 0.86f);
        clock.setPadding((int) dp(8), 0, (int) dp(6), 0);
        clock.setBackgroundResource(R.drawable.dex_hot);
        LinearLayout.LayoutParams clockLp = wrap();
        clockLp.height = (int) dp(40);
        bar.addView(clock, clockLp);
        clock.setOnClickListener(v -> toggleNotif());

        View strip = new View(this);
        strip.setBackgroundResource(R.drawable.dex_strip);
        strip.setOnClickListener(v -> {
            closePanels();
            for (DexWindow w : new ArrayList<>(windows)) minimizeWindow(w);
        });
        LinearLayout.LayoutParams stripLp = new LinearLayout.LayoutParams((int) dp(13), (int) dp(36));
        stripLp.leftMargin = (int) dp(7);
        bar.addView(strip, stripLp);
    }

    private void buildDrawer() {
        drawer = new LinearLayout(this);
        drawer.setOrientation(LinearLayout.VERTICAL);
        drawer.setPadding((int) dp(16), (int) dp(14), (int) dp(16), (int) dp(12));
        drawer.setElevation(dp(28));
        drawer.setVisibility(View.GONE);
        drawer.setClickable(true);
        root.addView(drawer, matchMatchAboveBar());

        drawerHeader = new LinearLayout(this);
        drawerHeader.setOrientation(LinearLayout.HORIZONTAL);
        drawerHeader.setGravity(Gravity.CENTER_VERTICAL);
        drawer.addView(drawerHeader, wrapMatch());

        TextView title = new TextView(this);
        title.setText("Aplicaciones");
        title.setTextSize(17f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(0xFFF2F6FC);
        LinearLayout.LayoutParams titleLp = wrap();
        titleLp.weight = 1f;
        drawerHeader.addView(title, titleLp);

        drawerStamp = new TextView(this);
        drawerStamp.setTextSize(10f);
        drawerStamp.setTextColor(0xFF7E93B4);
        drawerStamp.setPadding(0, 0, (int) dp(10), 0);
        drawerStamp.setText("DeX · " + versionName());
        drawerHeader.addView(drawerStamp, wrap());

        drawerCount = new TextView(this);
        drawerCount.setTextSize(10f);
        drawerCount.setTextColor(0xFF7E93B4);
        drawerCount.setPadding(0, 0, (int) dp(10), 0);
        drawerHeader.addView(drawerCount, wrap());

        drawerHeader.addView(small(R.drawable.ic_dex_power, "Salir de DeX", v -> {
            closePanels();
            for (DexWindow w : new ArrayList<>(windows)) closeWindow(w);
            ui.postDelayed(() -> DexA11y.home(), 220L);
        }));

        drawerScroll = new ScrollView(this);
        drawerScroll.setClipToPadding(false);
        drawerScroll.setVerticalScrollBarEnabled(true);
        appGrid = new GridLayout(this);
        appGrid.setAlignmentMode(GridLayout.ALIGN_MARGINS);
        appGrid.setUseDefaultMargins(true);
        drawerScroll.addView(appGrid, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = (int) dp(10);
        drawer.addView(drawerScroll, scrollLp);

        // El buscador del cajón del DeX va ABAJO, no arriba.
        appSearch = new EditText(this);
        appSearch.setHint("Buscar en apps y archivos");
        appSearch.setTextSize(13f);
        appSearch.setSingleLine(true);
        appSearch.setTextColor(0xFFFFFFFF);
        appSearch.setHintTextColor(0xFF93A4BC);
        appSearch.setPadding((int) dp(16), 0, (int) dp(16), 0);
        appSearch.setBackgroundResource(R.drawable.dex_search);
        LinearLayout.LayoutParams searchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) dp(46));
        searchLp.topMargin = (int) dp(10);
        appSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { renderGrid(s.toString().trim()); }
        });
        drawer.addView(appSearch, searchLp);
    }

    private void buildQuick() {
        quickPanel = new LinearLayout(this);
        quickPanel.setOrientation(LinearLayout.VERTICAL);
        quickPanel.setPadding((int) dp(14), (int) dp(14), (int) dp(14), (int) dp(14));
        quickPanel.setElevation(dp(22));
        quickPanel.setVisibility(View.GONE);
        quickPanel.setClickable(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.bottomMargin = (int) dp(74);
        lp.rightMargin = (int) dp(10);
        quickPanel.setLayoutParams(lp);
        root.addView(quickPanel);
    }

    private void buildNotif() {
        notifPanel = new LinearLayout(this);
        notifPanel.setOrientation(LinearLayout.VERTICAL);
        notifPanel.setPadding((int) dp(14), (int) dp(12), (int) dp(14), (int) dp(12));
        notifPanel.setElevation(dp(22));
        notifPanel.setVisibility(View.GONE);
        notifPanel.setClickable(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.END;
        lp.bottomMargin = (int) dp(74);
        lp.rightMargin = (int) dp(10);
        notifPanel.setLayoutParams(lp);
        root.addView(notifPanel);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        notifPanel.addView(head, wrapMatch());
        TextView t = new TextView(this);
        t.setText("Notificaciones");
        t.setTextSize(14f);
        t.setTypeface(null, android.graphics.Typeface.BOLD);
        t.setTextColor(0xFFF2F6FC);
        LinearLayout.LayoutParams tLp = wrap();
        tLp.weight = 1f;
        head.addView(t, tLp);
        head.addView(chip("Borrar todo", v -> {
            DexNotifListener.clearAll();
            refreshNotifications();
        }));

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        notifList = new LinearLayout(this);
        notifList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(notifList, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.topMargin = (int) dp(10);
        notifPanel.addView(scroll, scrollLp);

        notifEmpty = new TextView(this);
        notifEmpty.setTextSize(12f);
        notifEmpty.setTextColor(0xFF93A4BC);
        notifList.addView(notifEmpty, wrapMatch());
    }

    private void buildRecents() {
        recentsPanel = new LinearLayout(this);
        recentsPanel.setOrientation(LinearLayout.VERTICAL);
        recentsPanel.setGravity(Gravity.CENTER);
        recentsPanel.setPadding((int) dp(16), (int) dp(16), (int) dp(16), (int) dp(16));
        recentsPanel.setElevation(dp(24));
        recentsPanel.setVisibility(View.GONE);
        recentsPanel.setClickable(true);
        root.addView(recentsPanel, matchMatchAboveBar());
    }

    private void buildEdges() {
        // One UI 7 separa los dos paneles: esquina superior izquierda = notificaciones, derecha = rápido.
        View left = new View(this);
        left.setBackgroundResource(R.drawable.dex_edge_hint);
        FrameLayout.LayoutParams llp = new FrameLayout.LayoutParams((int) dp(210), (int) dp(26));
        llp.gravity = Gravity.TOP | Gravity.START;
        left.setLayoutParams(llp);
        left.setElevation(dp(34));
        root.addView(left);
        edge(left, () -> { refreshNotifications(); toggleNotif(); });

        View right = new View(this);
        right.setBackgroundResource(R.drawable.dex_edge_hint);
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams((int) dp(210), (int) dp(26));
        rlp.gravity = Gravity.TOP | Gravity.END;
        right.setLayoutParams(rlp);
        right.setElevation(dp(34));
        root.addView(right);
        edge(right, () -> { refreshSystemState(); renderQuick(); toggleQuick(); });
    }

    /** Deslizar hacia abajo desde la tira: abre su panel. Un toque solo, no. */
    private void edge(View strip, final Runnable action) {
        strip.setOnTouchListener(new View.OnTouchListener() {
            float downY;
            boolean fired;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        fired = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!fired && e.getRawY() - downY > dp(26)) {
                            fired = true;
                            action.run();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        fired = false;
                        return true;
                    default:
                        return false;
                }
            }
        });
    }

    // --------------------------------------------------------------------------- la barra

    private ImageButton square(int icon, String desc, View.OnClickListener onClick) {
        ImageButton b = new ImageButton(this);
        b.setBackgroundResource(R.drawable.dex_plate);
        b.setImageResource(icon);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setPadding((int) dp(9), (int) dp(9), (int) dp(9), (int) dp(9));
        b.setContentDescription(desc);
        b.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) dp(42), (int) dp(42));
        b.setLayoutParams(lp);
        return b;
    }

    private ImageButton small(int icon, String desc, View.OnClickListener onClick) {
        ImageButton b = new ImageButton(this);
        b.setBackgroundResource(R.drawable.dex_hot);
        b.setImageResource(icon);
        b.setScaleType(ImageView.ScaleType.FIT_CENTER);
        b.setPadding((int) dp(7), (int) dp(7), (int) dp(7), (int) dp(7));
        b.setContentDescription(desc);
        b.setOnClickListener(onClick);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) dp(34), (int) dp(34));
        lp.leftMargin = (int) dp(2);
        b.setLayoutParams(lp);
        return b;
    }

    private TextView chip(String label, View.OnClickListener onClick) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(11f);
        t.setTextColor(0xFFDCE7F7);
        t.setGravity(Gravity.CENTER);
        t.setBackgroundResource(R.drawable.dex_button);
        t.setPadding((int) dp(12), 0, (int) dp(12), 0);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) dp(32));
        t.setLayoutParams(lp);
        t.setOnClickListener(onClick);
        return t;
    }

    private View sep() {
        View v = new View(this);
        v.setBackgroundColor(0x24CFE2FF);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) Math.max(1, dp(1)), (int) dp(26));
        lp.leftMargin = (int) dp(7);
        lp.rightMargin = (int) dp(7);
        v.setLayoutParams(lp);
        return v;
    }

    private LinearLayout.LayoutParams weight(float w) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT);
        lp.weight = w;
        return lp;
    }

    private LinearLayout.LayoutParams wrap() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private LinearLayout.LayoutParams wrapMatch() {
        return new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    private FrameLayout.LayoutParams panelMatch() {
        return new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
    }

    // ----------------------------------------------------------------------------- ventanas

    private void openApp(DexApps.App app) {
        if (pref("launch_direct", false)) {
            launch(app.pkg);
            return;
        }
        DexWindow w = new DexWindow(this, this, nextId++, app);
        canvas.addView(w);
        float offset = dp(22) * (windows.size() % 5);
        w.setX(dp(24) + offset);
        w.setY(dp(30) + offset);
        windows.add(w);
        focusWindow(w);
        addPill(w);
        w.setScaleX(0.9f);
        w.setScaleY(0.9f);
        w.setAlpha(0f);
        Spring.to(w, new Spring.Channel[]{
                new Spring.Channel() {
                    @Override public float get() { return w.getAlpha(); }
                    @Override public void set(float value) { w.setAlpha(value); }
                },
                new Spring.Channel() {
                    @Override public float get() { return w.getScaleX(); }
                    @Override public void set(float value) { w.setScaleX(value); w.setScaleY(value); }
                }},
                new float[]{1f, 1f}, Spring.BOUNCY_K, 0.74f, null);
        closePanels();
        captureBackdrop();
    }

    private void addPill(final DexWindow w) {
        final ImageButton pill = new ImageButton(this);
        pill.setBackgroundResource(R.drawable.dex_hot);
        pill.setImageDrawable(w.app.icon);
        pill.setScaleType(ImageView.ScaleType.FIT_CENTER);
        pill.setPadding((int) dp(6), (int) dp(6), (int) dp(6), (int) dp(6));
        pill.setContentDescription(w.app.label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) dp(44), (int) dp(44));
        lp.leftMargin = (int) dp(3);
        pill.setLayoutParams(lp);
        pill.setOnClickListener(v -> {
            if (w.getVisibility() != View.VISIBLE || w.getAlpha() < 0.5f) {
                w.setVisibility(View.VISIBLE);
                Spring.alpha(w, 1f);
                Spring.scale(w, 1f);
            }
            focusWindow(w);
        });
        pill.setOnLongClickListener(v -> { closeWindow(w); return true; });
        runningRow.addView(pill);
        runningPills.add(pill);
        pill.setScaleX(0.6f);
        pill.setScaleY(0.6f);
        pill.setAlpha(0f);
        Spring.to(pill, new Spring.Channel[]{
                new Spring.Channel() {
                    @Override public float get() { return pill.getAlpha(); }
                    @Override public void set(float value) { pill.setAlpha(value); }
                },
                new Spring.Channel() {
                    @Override public float get() { return pill.getScaleX(); }
                    @Override public void set(float value) { pill.setScaleX(value); pill.setScaleY(value); }
                }},
                new float[]{1f, 1f}, Spring.BOUNCY_K, 0.68f, null);
    }

    private void focusWindow(DexWindow target) {
        focused = target;
        float z = 12f;
        for (DexWindow w : windows) {
            boolean active = w == target;
            w.setZ(active ? (w.pinned ? 44f : 12f) : (w.pinned ? 30f : 4f));
            if (active) z = w.getZ();
            w.applyChrome(active);
        }
        for (int i = 0; i < windows.size(); i++) {
            View pill = i < runningPills.size() ? runningPills.get(i) : null;
            if (pill == null) continue;
            pill.setSelected(windows.get(i) == target);
            pill.setAlpha(windows.get(i) == target ? 1f : 0.62f);
            pill.setBackgroundResource(windows.get(i) == target
                    ? R.drawable.dex_hot_on : R.drawable.dex_hot);
        }
    }

    private void minimizeWindow(DexWindow w) {
        if (w == null || w.getVisibility() != View.VISIBLE) return;
        Spring.to(w, new Spring.Channel[]{
                new Spring.Channel() {
                    @Override public float get() { return w.getAlpha(); }
                    @Override public void set(float value) { w.setAlpha(value); }
                },
                new Spring.Channel() {
                    @Override public float get() { return w.getScaleX(); }
                    @Override public void set(float value) { w.setScaleX(value); w.setScaleY(value); }
                },
                new Spring.Channel() {
                    @Override public float get() { return w.getTranslationY(); }
                    @Override public void set(float value) { w.setTranslationY(value); }
                }},
                new float[]{0f, 0.72f, dp(40)}, Spring.SNAP_K, Spring.SNAP_Z, null);
        ui.postDelayed(() -> {
            if (w.getAlpha() < 0.05f) w.setVisibility(View.INVISIBLE);
        }, 260L);
        captureLater();
    }

    private void closeWindow(DexWindow w) {
        if (w == null) return;
        int i = windows.indexOf(w);
        if (i >= 0 && i < runningPills.size()) {
            final View pill = runningPills.get(i);
            runningPills.remove(pill);
            runningRow.removeView(pill);
        }
        windows.remove(w);
        if (focused == w) focused = windows.isEmpty() ? null : windows.get(windows.size() - 1);
        Spring.to(w, new Spring.Channel[]{
                new Spring.Channel() {
                    @Override public float get() { return w.getAlpha(); }
                    @Override public void set(float value) { w.setAlpha(value); }
                },
                new Spring.Channel() {
                    @Override public float get() { return w.getScaleX(); }
                    @Override public void set(float value) { w.setScaleX(value); w.setScaleY(value); }
                }},
                new float[]{0f, 0.82f}, Spring.SNAP_K, Spring.SNAP_Z, null);
        ui.postDelayed(() -> canvas.removeView(w), 240L);
        captureLater();
    }

    private void launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            toast("La app no se puede abrir desde aquí");
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Exception x) {
            toast("No se pudo abrir: " + pkg);
        }
    }

    // ---------------------------------------------------------------------- paneles y estado

    private void toggleDrawer() {
        boolean show = !isOpen(drawer);
        closePanels();
        if (!show) return;
        ensureApps();
        drawer.setVisibility(View.VISIBLE);
        animatePanelIn(drawer);
        renderGrid(appSearch == null ? "" : appSearch.getText().toString().trim());
        captureBackdrop();
    }

    private void toggleNotif() {
        boolean show = !isOpen(notifPanel);
        closePanels();
        if (!show) return;
        notifPanel.setVisibility(View.VISIBLE);
        animatePanelIn(notifPanel);
        captureBackdrop();
    }

    private void toggleQuick() {
        boolean show = !isOpen(quickPanel);
        closePanels();
        if (!show) return;
        quickPanel.setVisibility(View.VISIBLE);
        animatePanelIn(quickPanel);
        captureBackdrop();
    }

    private void toggleRecents() {
        boolean show = !isOpen(recentsPanel);
        closePanels();
        if (!show) return;
        renderRecents();
        recentsPanel.setVisibility(View.VISIBLE);
        recentsPanel.setBackgroundColor(0x5905080F);
        animatePanelIn(recentsPanel);
        captureBackdrop();
    }

    private void animatePanelIn(View v) {
        if (!Spring.motionAllowed()) {
            v.setAlpha(1f);
            v.setTranslationY(0f);
            return;
        }
        v.setAlpha(0f);
        v.setTranslationY(dp(26));
        Spring.to(v, new Spring.Channel[]{
                new Spring.Channel() {
                    @Override public float get() { return v.getAlpha(); }
                    @Override public void set(float value) { v.setAlpha(value); }
                },
                new Spring.Channel() {
                    @Override public float get() { return v.getTranslationY(); }
                    @Override public void set(float value) { v.setTranslationY(value); }
                }},
                new float[]{1f, 0f}, Spring.SETTLE_K, 0.82f, null);
    }

    private void closePanels() {
        for (View v : new View[]{drawer, notifPanel, quickPanel, recentsPanel}) {
            if (isOpen(v)) {
                Spring.to(v, new Spring.Channel[]{
                        new Spring.Channel() {
                            @Override public float get() { return v.getAlpha(); }
                            @Override public void set(float value) { v.setAlpha(value); }
                        },
                        new Spring.Channel() {
                            @Override public float get() { return v.getTranslationY(); }
                            @Override public void set(float value) { v.setTranslationY(value); }
                        }},
                        new float[]{0f, dp(18)}, Spring.SNAP_K, Spring.SNAP_Z, null);
                final View target = v;
                ui.postDelayed(() -> {
                    if (target.getAlpha() < 0.08f) target.setVisibility(View.GONE);
                }, 200L);
            }
        }
    }

    private void renderRecents() {
        recentsPanel.removeAllViews();
        TextView head = new TextView(this);
        head.setText(windows.isEmpty() ? "Sin ventanas abiertas" : windows.size() + " ventanas abiertas");
        head.setTextSize(13f);
        head.setTextColor(0xFFB9CBE4);
        head.setGravity(Gravity.CENTER);
        recentsPanel.addView(head, wrapMatch());
        if (windows.isEmpty()) return;

        HorizontalScrollView scroll = new HorizontalScrollView(this);
        scroll.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        scroll.addView(row, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.topMargin = (int) dp(14);
        recentsPanel.addView(scroll, scrollLp);

        for (final DexWindow w : windows) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(R.drawable.dex_card);
            card.setPadding((int) dp(12), (int) dp(12), (int) dp(12), (int) dp(12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) dp(184), (int) dp(128));
            lp.rightMargin = (int) dp(10);
            card.setLayoutParams(lp);

            ImageView ic = new ImageView(this);
            ic.setImageDrawable(w.app.icon);
            LinearLayout.LayoutParams icLp = new LinearLayout.LayoutParams((int) dp(34), (int) dp(34));
            icLp.bottomMargin = (int) dp(8);
            card.addView(ic, icLp);

            TextView name = new TextView(this);
            name.setText(w.app.label);
            name.setTextSize(13f);
            name.setMaxLines(1);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setTextColor(0xFFF2F6FC);
            card.addView(name, wrapMatch());

            card.setOnClickListener(v -> {
                closePanels();
                w.setVisibility(View.VISIBLE);
                Spring.alpha(w, 1f);
                Spring.scale(w, 1f);
                focusWindow(w);
            });
            TextView close = chip("Cerrar", v -> closeWindow(w));
            LinearLayout.LayoutParams closeLp = wrap();
            closeLp.topMargin = (int) dp(10);
            card.addView(close, closeLp);
            row.addView(card);
            card.setScaleX(0.92f);
            card.setScaleY(0.92f);
            Spring.scale(card, 1f);
        }

        TextView closeAll = chip("Cerrar todas", v -> {
            for (DexWindow w : new ArrayList<>(windows)) closeWindow(w);
            closePanels();
        });
        LinearLayout.LayoutParams capLp = wrap();
        capLp.topMargin = (int) dp(16);
        closeAll.setGravity(Gravity.CENTER);
        recentsPanel.addView(closeAll, capLp);
    }

    private void refreshNotifications() {
        if (notifList == null) return;
        List<String[]> items = DexNotifListener.snapshot();
        notifList.removeAllViews();
        notifList.addView(notifEmpty, wrapMatch());
        if (items.isEmpty()) {
            boolean granted = notificationAccessOn();
            notifEmpty.setText(granted
                    ? "Sin notificaciones ahora mismo."
                    : "Da permiso en Ajustes → Notificaciones → Acceso de notificación → DeX para verlas aquí.");
            return;
        }
        notifEmpty.setText("");
        for (String[] n : items) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            row.setBackgroundResource(R.drawable.dex_card);
            row.setPadding((int) dp(12), (int) dp(10), (int) dp(12), (int) dp(10));
            LinearLayout.LayoutParams lp = wrapMatch();
            lp.topMargin = (int) dp(7);
            row.setLayoutParams(lp);

            TextView app = new TextView(this);
            app.setText(n[1]);
            app.setTextSize(10f);
            app.setTextColor(0xFF8FA6C6);
            row.addView(app, wrapMatch());

            TextView head = new TextView(this);
            head.setText(n[2]);
            head.setTextSize(13f);
            head.setTypeface(null, android.graphics.Typeface.BOLD);
            head.setTextColor(0xFFF2F6FC);
            head.setMaxLines(1);
            head.setEllipsize(android.text.TextUtils.TruncateAt.END);
            row.addView(head, wrapMatch());

            if (n[3] != null && n[3].length() > 0 && !"null".equals(n[3])) {
                TextView body = new TextView(this);
                body.setText(n[3]);
                body.setTextSize(12f);
                body.setTextColor(0xFFB6C6DC);
                body.setMaxLines(2);
                body.setEllipsize(android.text.TextUtils.TruncateAt.END);
                row.addView(body, wrapMatch());
            }
            final String pkg = n[1];
            row.setOnClickListener(v -> launch(pkg));
            notifList.addView(row);
        }
    }

    private void renderQuick() {
        quickPanel.removeAllViews();
        float d = dp(1f);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        quickPanel.addView(head, wrapMatch());
        LinearLayout.LayoutParams titleLp = wrap();
        titleLp.weight = 1f;
        TextView title = new TextView(this);
        title.setText("Panel rápido");
        title.setTextSize(14f);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        title.setTextColor(0xFFF2F6FC);
        head.addView(title, titleLp);
        head.addView(chip("Ajustes", v -> {
            try {
                startActivity(new Intent(this, SettingsActivity.class));
            } catch (Exception ignored) {
            }
        }));
        head.addView(chip("Salir", v -> {
            closePanels();
            finish();
        }));

        GridLayout tiles = new GridLayout(this);
        tiles.setColumnCount(4);
        tiles.setUseDefaultMargins(true);
        LinearLayout.LayoutParams tilesLp = wrapMatch();
        tilesLp.topMargin = (int) dp(12);
        quickPanel.addView(tiles, tilesLp);

        tiles.addView(tile(R.drawable.ic_dex_wifi, "Wi-Fi", wifiOn, v -> {
            WifiManager wm = wifi();
            if (wm != null) wm.setWifiEnabled(!wifiOn);
            wifiOn = !wifiOn;
            renderQuick();
        }));
        tiles.addView(tile(R.drawable.ic_dex_bt, "Bluetooth", btOn, v -> {
            BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
            if (ba != null) {
                if (btOn) ba.disable();
                else ba.enable();
            }
            btOn = !btOn;
            renderQuick();
        }));
        tiles.addView(tile(R.drawable.ic_dex_dnd, "No molestar", dndOn, v -> {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null && nm.isNotificationPolicyAccessGranted()) {
                nm.setInterruptionFilter(dndOn
                        ? NotificationManager.INTERRUPTION_FILTER_ALL
                        : NotificationManager.INTERRUPTION_FILTER_NONE);
            } else {
                toast("Da acceso a No molestar en Ajustes de Android");
            }
            dndOn = !dndOn;
            renderQuick();
        }));
        tiles.addView(tile(R.drawable.ic_dex_light, "Rotación", rotationOn, v -> {
            try {
                Settings.System.putInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION,
                        rotationOn ? 0 : 1);
            } catch (Exception ignored) {
                toast("Falta permiso de escribir ajustes");
            }
            rotationOn = !rotationOn;
            renderQuick();
        }));

        quickPanel.addView(slider("☀", value -> {
            brightness = value;
            try {
                Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS,
                        (int) (255 * value / 100f));
            } catch (Exception ignored) {
            }
        }, brightness));
        quickPanel.addView(slider("♪", value -> {
            volume = value;
            AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
            if (am != null) {
                int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
                am.setStreamVolume(AudioManager.STREAM_MUSIC, (int) (max * value / 100f), 0);
            }
        }, volume));

        TextView androidSettings = chip("Ajustes de Android", v -> {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) {
            }
        });
        LinearLayout.LayoutParams setLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, (int) dp(38));
        setLp.topMargin = (int) dp(12);
        setLp.gravity = Gravity.CENTER_HORIZONTAL;
        quickPanel.addView(androidSettings, setLp);
    }

    private LinearLayout tile(int icon, String label, boolean on, View.OnClickListener onClick) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundResource(on ? R.drawable.dex_tile_on : R.drawable.dex_tile_off);
        box.setPadding((int) dp(6), (int) dp(8), (int) dp(6), (int) dp(8));
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
        lp.width = (int) dp(78);
        lp.height = (int) dp(64);
        lp.setMargins((int) (dp(1f) * 3), (int) dp(3), (int) (dp(1f) * 3), (int) dp(3));
        box.setLayoutParams(lp);

        ImageView ic = new ImageView(this);
        ic.setImageResource(icon);
        ic.setColorFilter(on ? 0xFFFFFFFF : 0xFF9FB2CC);
        box.addView(ic, new LinearLayout.LayoutParams((int) dp(22), (int) dp(22)));

        TextView t = new TextView(this);
        t.setText(label);
        t.setTextSize(10f);
        t.setMaxLines(1);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setTextColor(on ? 0xFFFFFFFF : 0xFF9FB2CC);
        LinearLayout.LayoutParams tLp = wrap();
        tLp.topMargin = (int) dp(4);
        box.addView(t, tLp);
        box.setOnClickListener(onClick);
        return box;
    }

    private LinearLayout slider(String glyph, final SeekListener listener, int value) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.dex_card);
        row.setPadding((int) dp(14), 0, (int) dp(10), 0);
        LinearLayout.LayoutParams lp = wrapMatch();
        lp.topMargin = (int) dp(10);
        row.setLayoutParams(lp);

        TextView g = new TextView(this);
        g.setText(glyph);
        g.setTextSize(17f);
        g.setTextColor(0xFFF2F6FC);
        row.addView(g, wrap());

        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(value);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) listener.onValue(p);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { captureLater(); }
        });
        LinearLayout.LayoutParams sbLp = new LinearLayout.LayoutParams(0, (int) dp(46), 1f);
        row.addView(sb, sbLp);
        return row;
    }

    private interface SeekListener { void onValue(int value); }

    // --------------------------------------------------------------------- cajón y medidas

    private void ensureApps() {
        if (appsLoaded) return;
        appsLoaded = true;
        ui.postDelayed(() -> {
            apps.addAll(DexApps.load(this));
            drawerCount.setText(apps.size() + " apps");
            renderGrid("");
        }, 40L);
    }

    private void renderGrid(String query) {
        if (appGrid == null) return;
        appGrid.removeAllViews();
        String needle = query == null ? "" : query.toLowerCase(Locale.ROOT);
        int shown = 0;
        for (DexApps.App app : apps) {
            if (!needle.isEmpty() && !app.label.toLowerCase(Locale.ROOT).contains(needle)) continue;
            final DexApps.App target = app;
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setBackgroundResource(R.drawable.dex_hot);
            cell.setPadding((int) dp(4), (int) dp(6), (int) dp(4), (int) dp(6));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = (int) dp(84);
            lp.height = (int) dp(92);
            cell.setLayoutParams(lp);

            FrameLayout plate = new FrameLayout(this);
            plate.setBackgroundResource(R.drawable.dex_icon_plate);
            plate.setPadding((int) dp(5), (int) dp(5), (int) dp(5), (int) dp(5));
            ImageView ic = new ImageView(this);
            ic.setImageDrawable(app.icon);
            plate.addView(ic, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            cell.addView(plate, new LinearLayout.LayoutParams((int) dp(52), (int) dp(52)));

            TextView label = new TextView(this);
            label.setText(app.label);
            label.setTextSize(11f);
            label.setMaxLines(1);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setGravity(Gravity.CENTER);
            label.setTextColor(0xFFEAF1FA);
            LinearLayout.LayoutParams labelLp = wrap();
            labelLp.topMargin = (int) dp(4);
            cell.addView(label, labelLp);

            cell.setOnClickListener(v -> {
                Spring.pop(v);
                openApp(target);
            });
            appGrid.addView(cell);
            if (shown++ > 220) break;
        }
    }

    private void fitPanels() {
        int screenW = Math.max(240, getResources().getConfiguration().screenWidthDp);
        int screenH = Math.max(360, getResources().getConfiguration().screenHeightDp);
        appGrid.setColumnCount(Math.max(4, Math.min(9, (screenW - 48) / 90)));
        int panelW = Math.min(screenW - 24, 392);
        int panelH = Math.min(screenH - 170, 348);
        for (LinearLayout panel : new LinearLayout[]{notifPanel, quickPanel}) {
            if (panel == null) continue;
            ViewGroup.LayoutParams lp = panel.getLayoutParams();
            if (lp instanceof FrameLayout.LayoutParams) {
                ((FrameLayout.LayoutParams) lp).width = panelW;
                lp.height = panel == notifPanel
                        ? Math.min(panelH, (int) dp(280)) : ViewGroup.LayoutParams.WRAP_CONTENT;
                panel.setLayoutParams(lp);
            }
        }
    }

    // ------------------------------------------------------------------------- fondo y vidrio

    private final Runnable backdropJob = this::captureBackdrop;

    private void captureLater() {
        ui.removeCallbacks(backdropJob);
        ui.postDelayed(backdropJob, 240L);
    }

    /** Photograph the desktop without its own glass panels, or every refresh would darken them. */
    private void captureBackdrop() {
        if (root == null || root.getWidth() <= 0) return;
        View[] quiet = {drawer, notifPanel, quickPanel, recentsPanel};
        int[] previous = new int[quiet.length];
        for (int i = 0; i < quiet.length; i++) {
            if (quiet[i] != null) {
                previous[i] = quiet[i].getVisibility();
                quiet[i].setVisibility(View.INVISIBLE);
            }
        }
        Glass.capture(root);
        for (int i = 0; i < quiet.length; i++) {
            if (quiet[i] != null) quiet[i].setVisibility(previous[i]);
        }
        applyChrome();
    }

    private void applyChrome() {
        boolean glass = glassOn();
        float radius = dp(26);
        // El porcentaje de Ajustes sí llega a la pantalla: antes se sobrescribía y no hacía nada.
        int opacity = getSharedPreferences("dex25", MODE_PRIVATE).getInt("opacity", 34);
        for (LinearLayout panel : new LinearLayout[]{drawer, notifPanel, quickPanel}) {
            if (panel == null) continue;
            panel.setBackground(glass
                    ? Glass.of(panel, opacity, radius, 0f) : opaquePanel(radius));
            panel.setClipToOutline(true);
            panel.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        }
        if (recentsPanel != null) {
            recentsPanel.setBackground(glass ? Glass.of(recentsPanel, 46, 0f, 0.55f) : opaquePanel(0f));
        }
        if (bar != null) {
            bar.setBackground(glass ? Glass.of(bar, 30, dp(22), 0f) : opaquePanel(dp(22)));
            bar.setClipToOutline(true);
            bar.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
        }
        for (DexWindow w : windows) w.applyChrome(w == focused);
    }

    private GradientDrawable opaquePanel(float radius) {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xC81D2534, 0xB40F141D});
        g.setCornerRadius(radius);
        g.setStroke(Math.max(1, (int) dp(1f)), 0x33BFD4F0);
        return g;
    }

    private Drawable wallpaper(float density) {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF16223A, 0xFF070B14});
        GradientDrawable haloA = new GradientDrawable();
        haloA.setShape(GradientDrawable.RADIAL_GRADIENT);
        haloA.setGradientRadius(0.72f);
        haloA.setGradientCenter(0.26f, 0.32f);
        haloA.setColor(0x334D8DFF);
        GradientDrawable haloB = new GradientDrawable();
        haloB.setShape(GradientDrawable.RADIAL_GRADIENT);
        haloB.setGradientRadius(0.55f);
        haloB.setGradientCenter(0.80f, 0.74f);
        haloB.setColor(0x2A1F5FE0);
        return new android.graphics.drawable.LayerDrawable(new Drawable[]{base, haloA, haloB});
    }

    // -------------------------------------------------------------------------------- varios

    private void tickClock() {
        Runnable r = new Runnable() {
            @Override public void run() {
                String now = new SimpleDateFormat("HH:mm\nEEE d MMM", Locale.getDefault()).format(new Date());
                if (!now.equals(lastClock)) {
                    lastClock = now;
                    if (clock != null) {
                        clock.setText(now);
                        if (Spring.motionAllowed()) {
                            Spring.stop(clock);
                            clock.setAlpha(0.3f);
                            Spring.alpha(clock, 1f);
                        }
                    }
                }
                updateBattery();
                ui.postDelayed(this, 15_000L);
            }
        };
        ui.postDelayed(r, 400L);
    }

    private void updateBattery() {
        android.os.BatteryManager bm = (android.os.BatteryManager) getSystemService(BATTERY_SERVICE);
        if (bm == null || battery == null) return;
        int pct = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
        battery.setText(pct + "%");
    }

    private boolean wifiOn, btOn, dndOn, rotationOn;
    private int brightness = 60, volume = 50;

    private void refreshSystemState() {
        WifiManager wm = wifi();
        if (wm != null) wifiOn = wm.isWifiEnabled();
        BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
        if (ba != null) btOn = ba.isEnabled();
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (nm != null) dndOn = nm.isNotificationPolicyAccessGranted()
                && nm.getCurrentInterruptionFilter() != NotificationManager.INTERRUPTION_FILTER_ALL;
        try {
            rotationOn = Settings.System.getInt(getContentResolver(),
                    Settings.System.ACCELEROMETER_ROTATION, 0) == 1;
            brightness = Settings.System.getInt(getContentResolver(),
                    Settings.System.SCREEN_BRIGHTNESS, 128) * 100 / 255;
        } catch (Exception ignored) {
        }
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am != null) {
            int max = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            volume = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max;
        }
    }

    private WifiManager wifi() {
        return (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
    }

    private boolean notificationAccessOn() {
        String listeners = Settings.Secure.getString(getContentResolver(),
                "enabled_notification_listeners");
        return listeners != null && listeners.contains(getPackageName());
    }

    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private boolean isOpen(View v) {
        return v != null && v.getVisibility() == View.VISIBLE && v.getAlpha() > 0.05f;
    }

    private boolean pref(String key, boolean fallback) {
        return getSharedPreferences("dex25", MODE_PRIVATE).getBoolean(key, fallback);
    }

    @Override public boolean glassOn() {
        return getSharedPreferences("dex25", MODE_PRIVATE).getBoolean("glass_on", true);
    }

    @Override public float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    @Override public int canvasWidth() {
        return canvas == null || canvas.getWidth() <= 0
                ? getResources().getDisplayMetrics().widthPixels : canvas.getWidth();
    }

    @Override public int canvasHeight() {
        return canvas == null || canvas.getHeight() <= 0
                ? getResources().getDisplayMetrics().heightPixels : canvas.getHeight();
    }

    @Override public void onWindowFocus(DexWindow w) {
        focusWindow(w);
    }

    @Override public void onWindowClose(DexWindow w) {
        closeWindow(w);
    }

    @Override public void onWindowMinimize(DexWindow w) {
        minimizeWindow(w);
    }

    @Override public void onWindowSettled() {
        captureLater();
    }

    @Override public void onLaunch(String pkg) {
        launch(pkg);
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (PackageManager.NameNotFoundException e) {
            return "1.0";
        }
    }

    private void toast(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show();
    }
}
