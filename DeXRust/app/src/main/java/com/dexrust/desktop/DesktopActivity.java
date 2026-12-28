package com.dexrust.desktop;

import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.hardware.camera2.CameraManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.AudioManager;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.DocumentsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;
import java.io.OutputStream;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class DesktopActivity extends Activity {
    private static final int REQ_OPEN_FOLDER = 4001;
    private static final int REQ_AI_IMAGE = 6101;
    private static final int REQ_AI_FILE = 6102;
    private View aiPanel;
    private LinearLayout aiMessages;
    private EditText aiComposer;
    private TextView aiStatus;
    private final ExecutorService aiExecutor = Executors.newSingleThreadExecutor();
    private static final String AI_PREFS = "dexrust_ai";
    private static final String AI_ENDPOINT = "chat_endpoint";
    private static final int[] WALLPAPERS = {0xFF081122, 0xFF101935, 0xFF0D232A};
    private static final String[] IME_LANGS = {"ES", "EN", "PT"};

    private android.widget.RelativeLayout rootLayout;        // Wallpaper() exige ViewGroup
    private FrameLayout desktopCanvas;
    private LinearLayout taskbarAppsContainer, shortcutsContainer, recentsList;
    private View appDrawerModal, quickSettingsTray, notificationTray, contextMenu, recentsOverlay;
    private GridLayout appGrid;
    private EditText appSearchInput;
    private TextView trayClock, trayResolutionBadge, trayIme, notifContent, txtClipboardPreview;
    private SeekBar seekBrightness, seekVolume;
    private Button btnWifi, btnBt, btnDnd, btnWs1, btnWs2;
    private GridLayout quickTilesGrid;
    private final String[] quickTileNames = {"Wi-Fi", "Bluetooth", "No molestar", "Linterna", "Rotación", "Modo avión", "Ubicación", "Ahorro de batería"};
    private final String[] quickTileKeys = {"wifi", "bluetooth", "dnd", "flashlight", "rotation", "airplane", "location", "battery"};
    private final java.util.Set<String> defaultQuickTiles = new java.util.LinkedHashSet<>(java.util.Arrays.asList("wifi", "bluetooth", "dnd", "flashlight", "rotation", "airplane"));
    private boolean flashlightOn = false;
    private final Map<String, View> quickTileViews = new HashMap<>();

    private final Map<Integer, View> activeWindowViews = new HashMap<>();
    private final Map<Integer, View> activeTaskbarPills = new HashMap<>();
    private final Map<Integer, String> windowTitles = new HashMap<>();
    private final Map<Integer, String> windowPackages = new HashMap<>();
    private final Map<Integer, Integer> windowWorkspaces = new HashMap<>();
    private final List<ResolveInfo> installedApps = new ArrayList<>();

    private int currentPresetIndex = 2;
    private int wallpaperIdx = 0;
    private int imeIdx = 0;
    private boolean wifiOn = false, btOn = false, dndOn = false, mouseLocked = false;
    private int brightness = 85, volume = 65;
    private final Handler clockHandler = new Handler(Looper.getMainLooper());
    private ClipboardManager clipboardManager;
    private final ClipboardManager.OnPrimaryClipChangedListener clipListener = this::syncSystemClipboardToDex;
    private final Handler revertHandler = new Handler(Looper.getMainLooper());
    private boolean askedWriteSettings = false;
    private static final int REQ_FLASHLIGHT_CAMERA = 5201;

    /** Sin permiso ADB, la resolución se simula reduciendo la densidad: todo se ve más pequeño. */
    @Override
    protected void attachBaseContext(Context base) {
        int target = base.getSharedPreferences("dex_ui", MODE_PRIVATE).getInt("res", 0);
        if (target > 1080) {
            android.content.res.Configuration c =
                    new android.content.res.Configuration(base.getResources().getConfiguration());
            float f = 1080f / target;
            c.densityDpi = Math.round(c.densityDpi * f);
            c.screenWidthDp = Math.round(c.screenWidthDp / f);
            c.screenHeightDp = Math.round(c.screenHeightDp / f);
            c.smallestScreenWidthDp = Math.round(c.smallestScreenWidthDp / f);
            base = base.createConfigurationContext(c);
        }
        super.attachBaseContext(base);
    }

    private final Runnable syncBar = this::removeClosedApps;
    private final java.util.Set<String> seenApps = new java.util.HashSet<>();

    /** Quita de la barra las apps cuya ventana se cerró. Necesita Accesibilidad. */
    private void removeClosedApps() {
        java.util.Set<String> visible = DexAccessibilityService.visiblePackages();
        if (!visible.contains(getPackageName())) return;
        for (String pkg : new ArrayList<>(freeformPills.keySet())) {
            if (visible.contains(pkg)) seenApps.add(pkg);
            else if (seenApps.remove(pkg)) taskbarAppsContainer.removeView(freeformPills.remove(pkg));
        }
    }

    /**
     * Animación de apertura igual que en el DeX del S25 Ultra: una tarjeta con esquinas de 18dp
     * crece desde el dedo hasta el tamaño de la ventana mientras el icono viaja al centro.
     * Con resortes, el despegue es rápido y el asentamiento suave; si se vuelve a tocar, la
     * animación anterior continúa desde su velocidad en vez de saltar.
     */
    private void animateLaunch(String pkg, android.graphics.Rect r, Runnable launch) {
        int[] o = new int[2];
        desktopCanvas.getLocationOnScreen(o);
        int size = dp(46);
        float startX = DexAnim.touchX - o[0], startY = DexAnim.touchY - o[1];
        float left = r.left - o[0], top = r.top - o[1];

        View card = new View(this);
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xF21B2434);
        bg.setCornerRadius(dp(18));
        bg.setStroke(dp(1), 0x33CFE2FF);
        card.setBackground(bg);
        card.setElevation(dp(16));
        desktopCanvas.addView(card, new FrameLayout.LayoutParams(r.width(), r.height()));
        card.setZ(30f);
        card.setPivotX(0f);
        card.setPivotY(0f);
        card.setX(startX - size / 2f);
        card.setY(startY - size / 2f);
        card.setScaleX(size / (float) r.width());
        card.setScaleY(size / (float) r.height());
        card.setAlpha(0f);

        ImageView icon = new ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
        desktopCanvas.addView(icon, new FrameLayout.LayoutParams(size, size));
        icon.setZ(31f);
        icon.setX(startX - size / 2f);
        icon.setY(startY - size / 2f);
        icon.setAlpha(0f);

        DexSpring.alpha(card, 1f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.alpha(icon, 1f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.scale(card, 1f, DexSpring.GLIDE_K * 1.35f, 0.86f);
        DexSpring.moveTo(card, left, top, 0f, 0f);
        // El icono llega un poco antes y se frena con rebote mínimo, como el lanzador real.
        DexSpring.moveTo(icon, left + (r.width() - size) / 2f, top + (r.height() - size) / 2f, 0f, 0f);
        DexSpring.scale(icon, 1.18f, DexSpring.BOUNCY_K, 0.68f);
        // La app se lanza durante el vuelo: la ventana real aparece debajo de la tarjeta.
        DexSpring.after(170L, launch);
        DexSpring.after(560L, () -> {
            DexSpring.alpha(card, 0f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
            DexSpring.alpha(icon, 0f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
            DexSpring.scale(icon, 0.9f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
        });
        DexSpring.after(880L, () -> {
            desktopCanvas.removeView(card);
            desktopCanvas.removeView(icon);
        });
    }

    private void toggleAiPanel() {
        if (aiPanel != null && aiPanel.getVisibility() == View.VISIBLE) {
            DexSpring.stop(aiPanel);
            DexSpring.alpha(aiPanel, 0f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
            DexSpring.translationY(aiPanel, dp(14), DexSpring.SNAP_K, DexSpring.SNAP_Z);
            DexSpring.scale(aiPanel, 0.97f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
            return;
        }
        if (aiPanel == null) createAiPanel();
        DexSpring.stop(aiPanel);
        aiPanel.setVisibility(View.VISIBLE);
        aiPanel.setAlpha(0f);
        aiPanel.setTranslationY(dp(22));
        aiPanel.setScaleX(0.96f);
        aiPanel.setScaleY(0.96f);
        DexSpring.alpha(aiPanel, 1f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.translationY(aiPanel, 0f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
        DexSpring.scale(aiPanel, 1f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
        if (aiPanel instanceof android.view.ViewGroup) DexGlassUi.cascade((android.view.ViewGroup) aiPanel, 40L);
    }

    private void createAiPanel() {
        android.widget.RelativeLayout host = (android.widget.RelativeLayout) rootLayout;
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(14), dp(12), dp(14), dp(12));
        panel.setElevation(dp(28));
        android.graphics.drawable.GradientDrawable glass = new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xF02B3448, 0xE91B2232});
        glass.setCornerRadius(dp(24));
        glass.setStroke(dp(1), 0x55FFFFFF);
        panel.setBackground(glass);
        android.widget.RelativeLayout.LayoutParams lp = new android.widget.RelativeLayout.LayoutParams(dp(360), dp(470));
        lp.addRule(android.widget.RelativeLayout.ALIGN_PARENT_BOTTOM);
        lp.addRule(android.widget.RelativeLayout.ALIGN_PARENT_START);
        lp.setMargins(dp(12), 0, 0, dp(66));
        panel.setLayoutParams(lp);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);
        ImageView avatar = new ImageView(this);
        avatar.setImageResource(R.drawable.ic_dx_ai);
        avatar.setPadding(dp(8), dp(8), dp(8), dp(8));
        android.graphics.drawable.GradientDrawable avatarBg = new android.graphics.drawable.GradientDrawable();
        avatarBg.setColor(0x443F8CFF); avatarBg.setCornerRadius(dp(30)); avatar.setBackground(avatarBg);
        header.addView(avatar, new LinearLayout.LayoutParams(dp(42), dp(42)));
        TextView title = new TextView(this); title.setText("Asistente DeXRust\nListo para ayudarte");
        title.setTextColor(0xFFF5F7FF); title.setTextSize(13); title.setPadding(dp(10), 0, 0, 0);
        header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        Button chatgpt = new Button(this); chatgpt.setText("Conectar"); chatgpt.setAllCaps(false); chatgpt.setOnClickListener(v -> openOfficialChatGPT());
        header.addView(chatgpt, new LinearLayout.LayoutParams(dp(86), dp(40)));
        TextView close = new TextView(this); close.setText("×"); close.setTextSize(26); close.setTextColor(0xFFEAF0FF);
        close.setGravity(android.view.Gravity.CENTER); close.setOnClickListener(v -> toggleAiPanel());
        header.addView(close, new LinearLayout.LayoutParams(dp(36), dp(40)));
        panel.addView(header);

        android.view.View line = new View(this); line.setBackgroundColor(0x33FFFFFF);
        LinearLayout.LayoutParams lineLp = new LinearLayout.LayoutParams(-1, dp(1)); lineLp.topMargin = dp(10); lineLp.bottomMargin = dp(10); panel.addView(line, lineLp);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        aiMessages = new LinearLayout(this); aiMessages.setOrientation(LinearLayout.VERTICAL);
        TextView welcome = new TextView(this); welcome.setText("Hola. Este es el espacio del asistente. Puedes escribir y adjuntar imágenes o archivos.");
        welcome.setTextColor(0xFFE4EAF7); welcome.setTextSize(13); welcome.setPadding(dp(12), dp(10), dp(12), dp(10));
        android.graphics.drawable.GradientDrawable bubble = new android.graphics.drawable.GradientDrawable(); bubble.setColor(0x332F80ED); bubble.setCornerRadius(dp(16)); welcome.setBackground(bubble);
        aiMessages.addView(welcome); scroll.addView(aiMessages);
        panel.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        LinearLayout attachRow = new LinearLayout(this); attachRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        Button imageBtn = new Button(this); imageBtn.setText("＋ Imagen"); imageBtn.setAllCaps(false); imageBtn.setOnClickListener(v -> pickAiImage());
        Button fileBtn = new Button(this); fileBtn.setText("＋ Archivo"); fileBtn.setAllCaps(false); fileBtn.setOnClickListener(v -> pickAiFile());
        attachRow.addView(imageBtn); attachRow.addView(fileBtn); panel.addView(attachRow);

        LinearLayout composerRow = new LinearLayout(this); composerRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        aiComposer = new EditText(this); aiComposer.setSingleLine(false); aiComposer.setMinLines(1); aiComposer.setMaxLines(3);
        aiComposer.setHint("Escribe un mensaje..."); aiComposer.setTextColor(0xFFFFFFFF); aiComposer.setHintTextColor(0xFFB5C0D3);
        android.graphics.drawable.GradientDrawable inputBg = new android.graphics.drawable.GradientDrawable();
        inputBg.setColor(0x33FFFFFF);        // el literal original (0x332FFFFFF) tenía 9 dígitos hex
        inputBg.setCornerRadius(dp(18));
        inputBg.setStroke(dp(1), 0x44FFFFFF);
        aiComposer.setBackground(inputBg);
        composerRow.addView(aiComposer, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button send = new Button(this); send.setText("Enviar"); send.setAllCaps(false); send.setOnClickListener(v -> sendAiMessage());
        composerRow.addView(send); panel.addView(composerRow);
        aiStatus = new TextView(this); aiStatus.setText("IA desconectada · configura el servidor"); aiStatus.setTextColor(0xFFB5C0D3); aiStatus.setTextSize(10); aiStatus.setPadding(0, dp(5), 0, 0); panel.addView(aiStatus);

        host.addView(panel);
        aiPanel = panel;
        aiPanel.setVisibility(View.GONE);
    }

    private void addAiBubble(String text, boolean user) {
        TextView bubble = new TextView(this); bubble.setText(text); bubble.setTextSize(13); bubble.setTextColor(0xFFF3F6FC);
        bubble.setPadding(dp(11), dp(9), dp(11), dp(9));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(user ? 0x553B82F6 : 0x26FFFFFF); bg.setCornerRadius(dp(15)); bubble.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2); lp.topMargin = dp(7);
        lp.gravity = user ? android.view.Gravity.END : android.view.Gravity.START; aiMessages.addView(bubble, lp);
        // La respuesta entra inflándose desde su borde, como en One UI.
        bubble.setPivotX(user ? 1f : 0f);
        bubble.setPivotY(0f);
        DexGlassUi.pop(bubble, 0);
    }

    private void sendAiMessage() {
        String message = aiComposer.getText().toString().trim(); if (message.isEmpty()) return;
        addAiBubble(message, true); aiComposer.setText("");
        String lower = message.toLowerCase(Locale.ROOT);
        if (lower.startsWith("/abrir ")) {
            String appName = message.substring(7).trim();
            if (launchInstalledAppByName(appName)) addAiBubble("Abriendo " + appName + ".", false);
            else addAiBubble("No encontré esa aplicación instalada. Prueba con su nombre tal como aparece en el cajón de apps.", false);
        } else if (lower.equals("/atrás") || lower.equals("/atras")) {
            boolean ok = DexAccessibilityService.performBack();
            addAiBubble(ok ? "Acción Atrás enviada." : "Activa el servicio DeXRust en Accesibilidad para usar esta acción.", false);
        } else if (lower.equals("/inicio")) {
            boolean ok = DexAccessibilityService.performHome();
            addAiBubble(ok ? "Volviendo al inicio." : "Activa el servicio DeXRust en Accesibilidad para usar esta acción.", false);
        } else if (lower.equals("/recientes")) {
            boolean ok = DexAccessibilityService.showRecents();
            addAiBubble(ok ? "Abriendo aplicaciones recientes." : "Activa el servicio DeXRust en Accesibilidad para usar esta acción.", false);
        } else {
            sendToOpenAIProxy(message);
        }
    }

    private void sendToOpenAIProxy(String message) {
        String endpoint = getSharedPreferences(AI_PREFS, MODE_PRIVATE).getString(AI_ENDPOINT, "").trim();
        if (endpoint.isEmpty()) {
            addAiBubble("Primero pulsa «Conectar» y configura la dirección HTTPS del servidor de IA. No pegues una clave API aquí.", false);
            return;
        }
        if (aiStatus != null) aiStatus.setText("Conectando con el asistente…");
        aiExecutor.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL(endpoint.endsWith("/") ? endpoint + "api/chat" : endpoint + "/api/chat");
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestMethod("POST");
                connection.setConnectTimeout(15000);
                connection.setReadTimeout(60000);
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                JSONObject payload = new JSONObject();
                payload.put("message", message);
                byte[] body = payload.toString().getBytes(StandardCharsets.UTF_8);
                connection.getOutputStream().write(body);
                int status = connection.getResponseCode();
                java.io.InputStream stream = status >= 200 && status < 300 ? connection.getInputStream() : connection.getErrorStream();
                BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8));
                StringBuilder response = new StringBuilder(); String line;
                while ((line = reader.readLine()) != null) response.append(line);
                reader.close();
                JSONObject result = new JSONObject(response.toString());
                if (status < 200 || status >= 300) throw new Exception(result.optString("error", "Error HTTP " + status));
                String answer = result.optString("reply", "").trim();
                if (answer.isEmpty()) answer = "El servidor respondió, pero no devolvió texto.";
                final String finalAnswer = answer;
                runOnUiThread(() -> { addAiBubble(finalAnswer, false); if (aiStatus != null) aiStatus.setText("Conectado · OpenAI"); });
            } catch (Exception e) {
                final String error = e.getMessage() == null ? "Error de conexión" : e.getMessage();
                runOnUiThread(() -> { addAiBubble("No pude conectar con la IA: " + error, false); if (aiStatus != null) aiStatus.setText("Sin conexión · revisa el servidor"); });
            } finally { if (connection != null) connection.disconnect(); }
        });
    }

    private boolean launchInstalledAppByName(String query) {
        if (query == null || query.trim().isEmpty()) return false;
        String q = query.trim().toLowerCase(Locale.ROOT);
        for (ResolveInfo info : installedApps) {
            CharSequence label = info.loadLabel(getPackageManager());
            if (label != null && label.toString().toLowerCase(Locale.ROOT).contains(q)) {
                Intent launch = getPackageManager().getLaunchIntentForPackage(info.activityInfo.packageName);
                if (launch != null) { launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(launch); return true; }
            }
        }
        return false;
    }

    private void openOfficialChatGPT() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setHint("https://tu-servidor.example");
        String saved = getSharedPreferences(AI_PREFS, MODE_PRIVATE).getString(AI_ENDPOINT, "");
        input.setText(saved);
        new AlertDialog.Builder(this)
                .setTitle("Conectar asistente OpenAI")
                .setMessage("Introduce la URL HTTPS de tu servidor intermediario (sin /api/chat). La clave secreta se guarda solamente en el servidor, nunca en el APK.")
                .setView(input)
                .setNegativeButton("Cancelar", null)
                .setNeutralButton("Desconectar", (d, w) -> {
                    getSharedPreferences(AI_PREFS, MODE_PRIVATE).edit().remove(AI_ENDPOINT).apply();
                    if (aiStatus != null) aiStatus.setText("IA desconectada");
                })
                .setPositiveButton("Guardar", (d, w) -> {
                    String value = input.getText().toString().trim();
                    if (!value.startsWith("https://")) {
                        Toast.makeText(this, "Usa una dirección HTTPS válida.", Toast.LENGTH_LONG).show();
                        return;
                    }
                    while (value.endsWith("/")) value = value.substring(0, value.length() - 1);
                    getSharedPreferences(AI_PREFS, MODE_PRIVATE).edit().putString(AI_ENDPOINT, value).apply();
                    if (aiStatus != null) aiStatus.setText("Servidor configurado · listo para probar");
                    Toast.makeText(this, "Servidor guardado.", Toast.LENGTH_SHORT).show();
                }).show();
    }

    private void pickAiImage() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT); i.setType("image/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(Intent.createChooser(i, "Elegir imagen"), REQ_AI_IMAGE);
    }

    private void pickAiFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.setType("*/*"); i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, REQ_AI_FILE);
    }


    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DexSpring.init(this);                 // escala de animación elegida en Ajustes
        applyPhoneOrientation();              // horizontal o vertical según Ajustes
        setContentView(R.layout.activity_desktop_dex);

        rootLayout = findViewById(R.id.dex_root);
        desktopCanvas = findViewById(R.id.dex_desktop_canvas);
        taskbarAppsContainer = findViewById(R.id.dex_taskbar_apps);
        shortcutsContainer = findViewById(R.id.dex_desktop_shortcuts);
        recentsList = findViewById(R.id.dex_recents_list);
        appDrawerModal = findViewById(R.id.dex_app_drawer_modal);
        // (Fuera el recorte "compacto" heredado del launcher anterior: el cajón del DeX de One UI 7
        //  es a pantalla completa encima de la barra, y lo manda el layout, no el código.)
        quickSettingsTray = findViewById(R.id.dex_quick_settings_tray);
        notificationTray = findViewById(R.id.dex_notifications_tray);
        contextMenu = findViewById(R.id.dex_context_menu);
        boolean popupGlassEnabled = getSharedPreferences("dex_wall", MODE_PRIVATE).getBoolean("glass_home_popup", true);
        boolean modernGlass = getSharedPreferences("dex_wall", MODE_PRIVATE).getBoolean("glass_modern_profile", true);
        int popupOpacity = getSharedPreferences("dex_wall", MODE_PRIVATE).getInt("glass_home_popup_opacity", modernGlass ? 38 : 48);
        if (popupGlassEnabled) {
            contextMenu.setBackground(LiquidGlassStyle.panel(popupOpacity, true, getResources().getDisplayMetrics().density));
            contextMenu.setElevation((modernGlass ? 18 : 12) * getResources().getDisplayMetrics().density);
        }
        recentsOverlay = findViewById(R.id.dex_recents_overlay);
        appGrid = findViewById(R.id.dex_app_grid);
        appSearchInput = findViewById(R.id.dex_app_search);
        trayClock = findViewById(R.id.dex_tray_clock);
        trayResolutionBadge = findViewById(R.id.dex_tray_resolution);
        trayIme = findViewById(R.id.dex_tray_ime);
        notifContent = findViewById(R.id.dex_notif_body);
        txtClipboardPreview = findViewById(R.id.txt_clipboard_preview);
        seekBrightness = findViewById(R.id.seek_brightness);
        seekVolume = findViewById(R.id.seek_volume);
        btnWifi = findViewById(R.id.btn_toggle_wifi);
        btnBt = findViewById(R.id.btn_toggle_bt);
        btnDnd = findViewById(R.id.btn_toggle_dnd);
        quickTilesGrid = findViewById(R.id.quick_tiles_grid);
        btnWs1 = findViewById(R.id.btn_ws_1);
        btnWs2 = findViewById(R.id.btn_ws_2);

        clipboardManager = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboardManager != null) {
            clipboardManager.addPrimaryClipChangedListener(clipListener);
        }

        DisplayResolutionManager.ResolutionPreset detected = DisplayResolutionManager.detectBestHardwarePreset(this);
        currentPresetIndex = Math.max(0, DisplayResolutionManager.PRESETS.indexOf(detected));
        applyCurrentResolution();

        appDrawerModal.setClickable(true);
        applyLiquidGlass();

        // Navegación y bandejas DeX
        for (int id : new int[]{R.id.dex_btn_apps, R.id.dex_btn_search, R.id.dex_btn_back, R.id.dex_btn_home,
                R.id.dex_btn_recents, R.id.dex_tray_screenshot, R.id.dex_tray_notifications}) DexAnim.icon(findViewById(id), false);
        DexAnim.icon(findViewById(R.id.dex_tray_quick_settings), true);
        findViewById(R.id.dex_btn_apps).setOnClickListener(v -> toggleExclusive(appDrawerModal));
        // El buscador de la barra abre el cajón con el cursor ya puesto en el campo, como en DeX.
        findViewById(R.id.dex_btn_search).setOnClickListener(v -> {
            if (!DexAnim.isOpen(appDrawerModal)) toggleExclusive(appDrawerModal);
            if (appSearchInput != null) {
                appSearchInput.requestFocus();
                android.view.inputmethod.InputMethodManager imm =
                        (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
                if (imm != null) imm.showSoftInput(appSearchInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        });
        findViewById(R.id.dex_btn_back).setOnClickListener(v -> closeFocusedWindow());
        findViewById(R.id.dex_btn_home).setOnClickListener(v -> minimizeAllWindows());
        findViewById(R.id.dex_btn_ai).setOnClickListener(v -> toggleAiPanel());
        findViewById(R.id.dex_btn_recents).setOnClickListener(v -> { refreshRecents(); toggleExclusive(recentsOverlay); });
        findViewById(R.id.dex_tray_quick_settings).setOnClickListener(v -> { readRealSystemState(); syncToggles(); toggleExclusive(quickSettingsTray); styleQuickPanel(); });
        findViewById(R.id.dex_tray_notifications).setOnClickListener(v -> { refreshNotifications(); toggleExclusive(notificationTray); });
        findViewById(R.id.dex_tray_screenshot).setOnClickListener(v -> takeDexScreenshot());
        findViewById(R.id.dex_tray_mouse_lock).setVisibility(View.GONE);
        desktopCanvas.setOnClickListener(v -> hideAllOverlays());
        trayClock.setGravity(android.view.Gravity.CENTER);
        trayClock.setOnClickListener(v -> toggleExclusive(findViewById(R.id.dex_calendar)));
        trayResolutionBadge.setOnClickListener(v -> { toggleExclusive(quickSettingsTray); styleQuickPanel(); });
        trayIme.setOnClickListener(v -> ((android.view.inputmethod.InputMethodManager)
                getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker());

        // Resoluciones virtuales (lienzo DeX, no panel 4K físico)
        findViewById(R.id.btn_res_fhd).setOnClickListener(v -> changeResolution(1080));
        findViewById(R.id.btn_res_qhd).setOnClickListener(v -> changeResolution(1440));
        findViewById(R.id.btn_res_uhd).setOnClickListener(v -> changeResolution(2160));
        findViewById(R.id.btn_res_4k).setOnClickListener(v -> changeResolution(0));
        DexAccessibilityService.onWindowsChanged = () -> {
            revertHandler.removeCallbacks(syncBar);
            revertHandler.postDelayed(syncBar, 800);
        };

        // Acciones reales Android 10 (con fallback a ajustes oficiales)
        btnWifi.setOnClickListener(v -> toggleRealWifi());
        btnBt.setOnClickListener(v -> toggleRealBluetooth());
        btnDnd.setOnClickListener(v -> toggleRealDnd());
        buildQuickTiles();
        btnWs1.setSelected(true);
        btnWs2.setAlpha(0.68f);
        findViewById(R.id.btn_quick_edit).setOnClickListener(v -> showQuickTileEditor());
        btnWs1.setOnClickListener(v -> switchWorkspace(0));
        btnWs2.setOnClickListener(v -> switchWorkspace(1));
        findViewById(R.id.btn_clear_notifs).setOnClickListener(v -> {
            clearNotifications();
        });

        readRealSystemState();
        seekBrightness.setProgress(brightness);
        seekVolume.setProgress(volume);
        seekBrightness.setOnSeekBarChangeListener(simpleSeek(this::applyRealBrightness));
        seekVolume.setOnSeekBarChangeListener(simpleSeek(this::applyRealVolume));

        // Menú contextual en escritorio (pulsación larga)
        desktopCanvas.setOnLongClickListener(v -> {
            if (DexAnim.isOpen(appDrawerModal)) return true;
            if (DexAnim.isOpen(contextMenu)) DexAnim.hide(contextMenu); else DexAnim.show(contextMenu);
            return true;
        });
        findViewById(R.id.ctx_show_desktop).setOnClickListener(v -> { hideAllOverlays(); minimizeAllWindows(); });
        findViewById(R.id.ctx_settings).setOnClickListener(v -> { hideAllOverlays(); startActivity(new Intent(Settings.ACTION_SETTINGS)); });
        findViewById(R.id.ctx_new_folder).setOnClickListener(v -> {
            DexAnim.hide(contextMenu);
            launchFolderPickerSaf();
        });
        findViewById(R.id.ctx_wallpaper).setOnClickListener(v -> { cycleWallpaper(); DexAnim.hide(contextMenu); });
        findViewById(R.id.ctx_4k).setOnClickListener(v -> { changeResolution(0); DexAnim.hide(contextMenu); });
        findViewById(R.id.ctx_sort_icons).setOnClickListener(v -> { sortDesktopShortcuts(); DexAnim.hide(contextMenu); });
        findViewById(R.id.btn_copy_sample).setOnClickListener(v -> copyDexInfoToClipboard());
        findViewById(R.id.btn_clear_clip).setOnClickListener(v -> clearDexClipboard());

        // Accesos directos iniciales

        setupPermissions();
        restoreSavedShortcuts();
        loadInstalledApps();
        setupAppSearch();
        wallpaper = new Wallpaper(this, rootLayout);
        rootLayout.post(backdropJob);           // primera foto del escritorio, ya enganchado
        setupHomeShortcuts();
        syncToggles();
        syncSystemClipboardToDex();
        startClockTicker();
        wireDesktopExtras();
        playBootIntro();
    }

    /**
     * Arranque del escritorio igual que el DeX del S25 Ultra: la barra sube desde abajo con
     * resorte, los controles de la bandeja entran escalonados y el fondo se revela con un fundido.
     */
    private void playBootIntro() {
        if (!DexSpring.motionAllowed()) return;
        rootLayout.setAlpha(0f);
        DexSpring.alpha(rootLayout, 1f, DexSpring.GLIDE_K, DexSpring.GLIDE_Z);
        View bar = findViewById(R.id.dex_taskbar);
        if (bar != null) {
            bar.setTranslationY(dp(68));
            bar.setAlpha(0f);
            DexSpring.alpha(bar, 1f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
            DexSpring.translationY(bar, 0f, DexSpring.SETTLE_K, 0.8f);
        }
        int[] trayIds = {R.id.dex_tray_ime, R.id.dex_tray_mouse_lock, R.id.dex_tray_screenshot,
                R.id.dex_tray_resolution, R.id.dex_tray_notifications, R.id.dex_tray_quick_settings,
                R.id.dex_tray_battery, R.id.dex_tray_clock};
        for (int i = 0; i < trayIds.length; i++) {
            View v = findViewById(trayIds[i]);
            if (v == null || v.getVisibility() != View.VISIBLE) continue;
            DexSpring.reveal(v, 260L + i * 34L);
        }
        View apps = findViewById(R.id.dex_btn_apps);
        if (apps != null) {
            apps.setScaleX(0.4f);
            apps.setScaleY(0.4f);
            apps.setAlpha(0f);
            DexSpring.after(180L, () -> {
                DexSpring.alpha(apps, 1f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
                DexSpring.scale(apps, 1f, DexSpring.BOUNCY_K, 0.6f);
            });
        }
        if (desktopCanvas != null) DexSpring.reveal(desktopCanvas, 90L);
        // Red de seguridad: el escritorio jamás puede quedar invisible.
        rootLayout.postDelayed(bootSafetyNet, 1400L);
    }

    /** Si un resorte se interrumpió a media introducción, devuelve todo a visible. */
    private final Runnable bootSafetyNet = new Runnable() {
        @Override public void run() {
            forceVisible(rootLayout);
            forceVisible(desktopCanvas);
            forceVisible(findViewById(R.id.dex_taskbar));
        }

        private void forceVisible(View v) {
            if (v == null || DexSpring.isMoving(v)) return;
            if (v.getAlpha() < 0.99f) v.setAlpha(1f);
            if (v.getTranslationY() != 0f) v.setTranslationY(0f);
        }
    };

    /**
     * Antes se tapaba el escritorio con un velo negro; sin desenfoque real eso se leía como
     * una pantalla muerta. Ahora el fondo desenfocado del propio panel hace el trabajo.
     */
    private void setScrim(boolean on) { /* intencionalmente vacío: DeX no oscurece el escritorio */ }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (requestCode == REQ_AI_IMAGE || requestCode == REQ_AI_FILE) {
            if (aiMessages != null) addAiBubble((requestCode == REQ_AI_IMAGE ? "Imagen adjunta: " : "Archivo adjunto: ") + uri.getLastPathSegment(), true);
        } else if (requestCode == REQ_OPEN_FOLDER) {
            int flags = data.getFlags() & (Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try { getContentResolver().takePersistableUriPermission(uri, flags); } catch (SecurityException ignored) {}
            DexPrefsManager.saveFolderUri(this, uri.toString());
            addSafFolderShortcut(uri);
            Toast.makeText(this, "Carpeta SAF vinculada", Toast.LENGTH_SHORT).show();
        }
    }

    private void launchFolderPickerSaf() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_OPEN_FOLDER);
        } catch (Exception e) {
            Toast.makeText(this, "Selector SAF no disponible", Toast.LENGTH_SHORT).show();
        }
    }

    private void setupPermissions() {
        if (checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED) {
            Settings.Global.putInt(getContentResolver(), "enable_freeform_support", 1);
            Settings.Global.putInt(getContentResolver(), "force_resizable_activities", 1);
        }
        String enabled = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled != null && enabled.contains(getPackageName() + "/")) return;
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Atajos globales")
                .setMessage("Activa DeXRust en Accesibilidad para usar Alt+Q, Alt+H y Alt+R en cualquier app.")
                .setPositiveButton("Abrir ajustes", (dlg, w) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Ahora no", null)
                .create();
        showRounded(dialog);
    }

    private void restoreSavedShortcuts() {
        for (String uriStr : DexPrefsManager.loadFolderUris(this)) {
            addSafFolderShortcut(Uri.parse(uriStr));
        }
    }

    private void addSafFolderShortcut(Uri treeUri) {
        String name = DocumentsContract.getTreeDocumentId(treeUri);
        int idx = name.lastIndexOf(':');
        if (idx >= 0 && idx + 1 < name.length()) name = name.substring(idx + 1);
        TextView tv = new TextView(this);
        final String folderName = name;
        tv.setText("📂\n" + folderName);
        tv.setTextColor(0xFFF4F6FA);
        tv.setTextSize(11f);
        tv.setPadding(16, 16, 16, 16);
        tv.setOnClickListener(v -> openSafFolderViewer(treeUri, folderName));
        shortcutsContainer.addView(tv);
    }

    private void openSafFolderViewer(Uri treeUri, String title) {
        int winId = RustBridge.nativeOpenWindow("dex.saf.folder", title);
        View win = LayoutInflater.from(this).inflate(R.layout.dex_window_frame, desktopCanvas, false);
        ((TextView) win.findViewById(R.id.dex_win_title)).setText("Carpeta: " + title);
        FrameLayout content = win.findViewById(R.id.dex_win_content);
        TextView listing = new TextView(this);
        listing.setTextColor(0xFFF4F6FA);
        listing.setTextSize(12f);
        listing.setText(listSafChildren(treeUri));
        content.addView(listing);
        attachWindowHandlers(winId, win, "dex.saf.folder", title);
    }

    private String listSafChildren(Uri treeUri) {
        String docId = DocumentsContract.getTreeDocumentId(treeUri);
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId);
        List<String> names = new ArrayList<>();
        try (Cursor c = getContentResolver().query(childrenUri, new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (c != null) {
                int col = c.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME);
                while (c.moveToNext() && names.size() < 40) {
                    names.add("• " + c.getString(col));
                }
            }
        } catch (Exception e) {
            return "Sin acceso de lectura a la carpeta.";
        }
        return names.isEmpty() ? "(Carpeta vacía)" : String.join("\n", names);
    }

    private java.util.Set<String> getQuickTileSelection() {
        java.util.Set<String> saved = getSharedPreferences("dex_quick_tiles", MODE_PRIVATE).getStringSet("items", null);
        return new java.util.LinkedHashSet<>(saved == null ? defaultQuickTiles : saved);
    }

    private void buildQuickTiles() {
        if (quickTilesGrid == null) return;
        quickTilesGrid.removeAllViews();
        quickTileViews.clear();
        java.util.Set<String> selected = getQuickTileSelection();
        for (int i = 0; i < quickTileKeys.length; i++) {
            final String key = quickTileKeys[i];
            if (!selected.contains(key)) continue;
            // Pastilla tipo One UI 7: dos por fila, icono + nombre dentro, azul cuando está activa.
            android.widget.LinearLayout tile = new android.widget.LinearLayout(this);
            tile.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            tile.setGravity(android.view.Gravity.CENTER_VERTICAL);
            tile.setPadding(dp(12), dp(9), dp(12), dp(9));
            tile.setMinimumHeight(dp(52));
            tile.setBackground(DexGlassUi.toggle(this));
            TextView icon = new TextView(this);
            icon.setText(tileGlyph(key));
            icon.setTextSize(key.equals("dnd") || key.equals("rotation") || key.equals("airplane") || key.equals("location") ? 12 : 18);
            icon.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
            icon.setTextColor(0xFFFFFFFF);
            icon.setGravity(android.view.Gravity.CENTER);
            tile.addView(icon, new android.widget.LinearLayout.LayoutParams(dp(26), dp(26)));
            TextView label = new TextView(this);
            label.setText(quickTileNames[i]);
            label.setTextSize(12);
            label.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
            label.setTextColor(0xFFF2F6FC);
            label.setGravity(android.view.Gravity.CENTER_VERTICAL);
            label.setMaxLines(1);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            label.setPadding(dp(9), 0, 0, 0);
            tile.addView(label, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
            GridLayout.LayoutParams lp = new GridLayout.LayoutParams();
            lp.width = 0;
            lp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 2, 1f);
            lp.setMargins(dp(3), dp(4), dp(3), dp(4));
            quickTilesGrid.addView(tile, lp);
            quickTileViews.put(key, tile);
            tile.setOnClickListener(v -> {
                DexAnim.pulse(v);
                runQuickTile(key);
            });
        }
        syncQuickTileStates();
        quickTilesGrid.requestLayout();
        quickSettingsTray.requestLayout();
    }

    private View mediaCard;
    private LinearLayout weatherCard;
    private TextView weatherTemp, weatherDesc, weatherTitle;
    private static final int REQ_WEATHER_LOCATION = 7210;

    private void styleQuickPanel() {
        if (quickSettingsTray.getVisibility() != View.VISIBLE) return;
        LinearLayout column = (LinearLayout) ((android.view.ViewGroup) quickSettingsTray).getChildAt(0);
        if (weatherCard == null) {
            weatherCard = findViewById(R.id.dex_weather_card);
            weatherTemp = findViewById(R.id.dex_weather_temp);
            weatherDesc = findViewById(R.id.dex_weather_desc);
            weatherTitle = findViewById(R.id.dex_weather_title);
            Button locationButton = findViewById(R.id.dex_weather_location);
            locationButton.setOnClickListener(v -> requestWeatherLocation());
            weatherCard.setBackground(DexGlassUi.glass(this, 24));
        }
        if (mediaCard == null) {
            mediaCard = DexGlassUi.media(this);
            column.addView(mediaCard, column.indexOfChild(quickTilesGrid) + 1, new LinearLayout.LayoutParams(-1, -2));
        }
        quickTilesGrid.setBackground(null);
        weatherCard.setBackground(DexGlassUi.glass(this, 22));
        DexGlassUi.slider((android.widget.SeekBar) findViewById(R.id.seek_brightness));
        DexGlassUi.slider((android.widget.SeekBar) findViewById(R.id.seek_volume));
        // Una sola cascada: los bloques del panel entran uno detrás de otro.
        DexGlassUi.cascade(column, 46L);
    }

    private void requestWeatherLocation() {
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED
                && checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_WEATHER_LOCATION);
            return;
        }
        loadWeatherForLocation();
    }

    private void loadWeatherForLocation() {
        try {
            android.location.LocationManager lm = (android.location.LocationManager) getSystemService(LOCATION_SERVICE);
            android.location.Location loc = null;
            if (checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED || checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                try { loc = lm.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER); } catch (Exception ignored) { }
                if (loc == null) try { loc = lm.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER); } catch (Exception ignored) { }
            }
            if (loc == null) { weatherTemp.setText("Ubicación no disponible"); weatherDesc.setText("Activá ubicación en Android y volvé a tocar el botón."); return; }
            final double lat = loc.getLatitude(), lon = loc.getLongitude();
            weatherTemp.setText("Consultando clima…"); weatherDesc.setText(String.format(Locale.getDefault(), "%.3f°, %.3f°", lat, lon));
            new Thread(() -> {
                HttpURLConnection c = null;
                try {
                    URL u = new URL("https://api.open-meteo.com/v1/forecast?latitude=" + lat + "&longitude=" + lon + "&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto");
                    c = (HttpURLConnection) u.openConnection(); c.setConnectTimeout(9000); c.setReadTimeout(9000); c.setRequestMethod("GET");
                    BufferedReader br = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8));
                    StringBuilder out = new StringBuilder(); String line; while ((line = br.readLine()) != null) out.append(line); br.close();
                    JSONObject current = new JSONObject(out.toString()).getJSONObject("current");
                    final String result = Math.round(current.getDouble("temperature_2m")) + "°C";
                    final String details = weatherCodeText(current.optInt("weather_code")) + " · Sensación " + Math.round(current.optDouble("apparent_temperature")) + "° · Humedad " + current.optInt("relative_humidity_2m") + "% · Viento " + Math.round(current.optDouble("wind_speed_10m")) + " km/h";
                    runOnUiThread(() -> { weatherTemp.setText(result); weatherDesc.setText(details); weatherTitle.setText("CLIMA ACTUAL · UBICACIÓN DETECTADA"); });
                } catch (Exception e) { runOnUiThread(() -> { weatherTemp.setText("No se pudo cargar el clima"); weatherDesc.setText("Revisá internet y tocá Usar ubicación otra vez."); }); }
                finally { if (c != null) c.disconnect(); }
            }).start();
        } catch (Exception e) { weatherTemp.setText("Clima no disponible"); weatherDesc.setText("No se pudo obtener la ubicación del teléfono."); }
    }

    private String weatherCodeText(int code) {
        if (code == 0) return "Despejado"; if (code <= 3) return "Nublado / parcialmente nublado";
        if (code == 45 || code == 48) return "Niebla"; if (code >= 51 && code <= 67) return "Llovizna o lluvia";
        if (code >= 71 && code <= 77) return "Nieve"; if (code >= 80 && code <= 82) return "Chaparrones";
        if (code >= 85 && code <= 86) return "Nieve"; if (code >= 95) return "Tormenta"; return "Condiciones variables";
    }

    private String tileGlyph(String key) {
        switch (key) {
            case "wifi": return "W";
            case "bluetooth": return "B";
            case "dnd": return "DND";
            case "flashlight": return "L";
            case "rotation": return "ROT";
            case "airplane": return "AIR";
            case "location": return "GPS";
            default: return "SET";
        }
    }

    private void showQuickTileEditor() {
        final boolean[] checked = new boolean[quickTileKeys.length];
        java.util.Set<String> selected = getQuickTileSelection();
        for (int i = 0; i < checked.length; i++) checked[i] = selected.contains(quickTileKeys[i]);
        android.app.AlertDialog editor = new android.app.AlertDialog.Builder(this)
                .setTitle("Personalizar panel")
                .setMultiChoiceItems(quickTileNames, checked, (dialog, which, isChecked) -> checked[which] = isChecked)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", (dialog, which) -> {
                    java.util.Set<String> next = new java.util.LinkedHashSet<>();
                    for (int i = 0; i < checked.length; i++) if (checked[i]) next.add(quickTileKeys[i]);
                    if (next.isEmpty()) next.add("wifi");
                    getSharedPreferences("dex_quick_tiles", MODE_PRIVATE).edit().putStringSet("items", next).apply();
                    buildQuickTiles();
                    DexGlassUi.cascade(quickTilesGrid, 30L);
                }).create();
        showRounded(editor);
    }

    private void runQuickTile(String key) {
        switch (key) {
            case "wifi": toggleRealWifi(); break;
            case "bluetooth": toggleRealBluetooth(); break;
            case "dnd": toggleRealDnd(); break;
            case "flashlight":
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && checkSelfPermission(android.Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                    requestPermissions(new String[]{android.Manifest.permission.CAMERA}, REQ_FLASHLIGHT_CAMERA);
                    return;
                }
                try {
                    CameraManager cm = (CameraManager) getSystemService(Context.CAMERA_SERVICE);
                    String cameraId = cm.getCameraIdList()[0];
                    flashlightOn = !flashlightOn;
                    cm.setTorchMode(cameraId, flashlightOn);
                    syncQuickTileStates();
                } catch (Exception e) { Toast.makeText(this, "Linterna no disponible", Toast.LENGTH_SHORT).show(); }
                break;
            case "rotation": startActivity(new Intent(Settings.ACTION_DISPLAY_SETTINGS)); break;
            case "airplane": startActivity(new Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)); break;
            case "location": startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)); break;
            case "battery":
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) startActivity(new Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS));
                else startActivity(new Intent(Settings.ACTION_SETTINGS));
                break;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_FLASHLIGHT_CAMERA && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) runQuickTile("flashlight");
        else if (requestCode == REQ_FLASHLIGHT_CAMERA) Toast.makeText(this, "Se necesita permiso de cámara para controlar la linterna", Toast.LENGTH_SHORT).show();
        else if (requestCode == REQ_WEATHER_LOCATION) {
            if (grantResults.length > 0 && (grantResults[0] == PackageManager.PERMISSION_GRANTED || (grantResults.length > 1 && grantResults[1] == PackageManager.PERMISSION_GRANTED))) loadWeatherForLocation();
            else { weatherTemp.setText("Ubicación denegada"); weatherDesc.setText("Permití ubicación para mostrar el clima local."); }
        }
    }

    private void syncQuickTileStates() {
        selectTile("wifi", wifiOn);
        selectTile("bluetooth", btOn);
        selectTile("dnd", dndOn);
        selectTile("flashlight", flashlightOn);
        try {
            selectTile("rotation", Settings.System.getInt(getContentResolver(), Settings.System.ACCELEROMETER_ROTATION, 1) == 1);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT)
                selectTile("location", Settings.Secure.getInt(getContentResolver(), Settings.Secure.LOCATION_MODE, 0) != 0);
        } catch (Exception ignored) { }
    }

    /** La pastilla se aplasta y rebota al cambiar de estado, y su glifo se endereza. */
    private void selectTile(String key, boolean on) {
        View v = quickTileViews.get(key);
        if (v == null || v.isSelected() == on) return;
        v.setSelected(on);
        if (!DexSpring.motionAllowed()) return;
        v.setScaleX(0.9f);
        v.setScaleY(0.9f);
        DexSpring.scale(v, 1f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
        if (v instanceof android.view.ViewGroup && ((android.view.ViewGroup) v).getChildCount() > 0) {
            View glyph = ((android.view.ViewGroup) v).getChildAt(0);
            glyph.setRotation(on ? -20f : 20f);
            DexSpring.rotation(glyph, 0f);
        }
    }

    private void readRealSystemState() {
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (wm != null) wifiOn = wm.isWifiEnabled();

        BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
        if (ba != null) btOn = ba.isEnabled();

        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            int filter = nm.getCurrentInterruptionFilter();
            dndOn = filter != android.app.NotificationManager.INTERRUPTION_FILTER_ALL;
        }

        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            int maxVol = Math.max(1, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC));
            volume = (am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / maxVol;
        }

        try {
            int sysBr = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS);
            brightness = (sysBr * 100) / 255;
        } catch (Exception ignored) {
        }
    }

    private void toggleRealWifi() {
        WifiManager wm = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startActivity(new Intent(Settings.Panel.ACTION_WIFI));
        } else if (wm != null) {
            wm.setWifiEnabled(!wm.isWifiEnabled());
        }
        readRealSystemState();
        syncToggles();
    }

    private void toggleRealBluetooth() {
        BluetoothAdapter ba = BluetoothAdapter.getDefaultAdapter();
        if (ba != null) {
            if (ba.isEnabled()) {
                ba.disable();
            } else {
                startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            }
        }
        readRealSystemState();
        syncToggles();
    }

    private void toggleRealDnd() {
        android.app.NotificationManager nm = (android.app.NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (!nm.isNotificationPolicyAccessGranted()) {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
                Toast.makeText(this, "Otorga acceso No Molestar en Ajustes", Toast.LENGTH_SHORT).show();
                return;
            }
            int next = dndOn ? android.app.NotificationManager.INTERRUPTION_FILTER_ALL : android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY;
            nm.setInterruptionFilter(next);
        }
        readRealSystemState();
        syncToggles();
    }

    private void applyRealBrightness(int pct) {
        brightness = Math.max(0, Math.min(100, pct));
        if (!Settings.System.canWrite(this)) {
            if (askedWriteSettings) return;
            askedWriteSettings = true;
            startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName())));
        } else {
            int val = (brightness * 255) / 100;
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, val);
        }
        syncToggles();
    }

    private void applyRealVolume(int pct) {
        volume = Math.max(0, Math.min(100, pct));
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am != null) {
            int maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            try {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * maxVol) / 100, 0);
            } catch (SecurityException e) {
                Toast.makeText(this, "No Molestar impide cambiar el volumen", Toast.LENGTH_SHORT).show();
            }
        }
        syncToggles();
    }

    private interface IntConsumer { void accept(int v); }
    private SeekBar.OnSeekBarChangeListener simpleSeek(IntConsumer cb) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean fromUser) { if (fromUser) cb.accept(p); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        };
    }

    private void syncToggles() {
        btnWifi.setSelected(wifiOn);
        btnBt.setSelected(btOn);
        btnDnd.setSelected(dndOn);
        btnWifi.setText("Wi-Fi");
        btnBt.setText("Bluetooth");
        btnDnd.setText("No molestar");
        if (wallpaperIdx == 0) {
            rootLayout.setBackgroundResource(R.drawable.dex_wallpaper_gradient);
        } else {
            rootLayout.setBackgroundColor(WALLPAPERS[wallpaperIdx]);
        }
        syncQuickTileStates();
        RustBridge.nativeUpdateToggles(wifiOn ? 1 : 0, btOn ? 1 : 0, dndOn ? 1 : 0, brightness, volume, IME_LANGS[imeIdx], wallpaperIdx);
    }

    private void cycleWallpaper() {
        getSharedPreferences("dex_wall", MODE_PRIVATE).edit().remove("type").apply();
        wallpaper.clear();
        int prev = wallpaperIdx;
        wallpaperIdx = (wallpaperIdx + 1) % WALLPAPERS.length;
        syncToggles();
        rootLayout.post(backdropJob);
        // Fundido cruzado del fondo en lugar de cambio brusco.
        rootLayout.animate().cancel();
        if (prev != wallpaperIdx) {
            rootLayout.setAlpha(0.35f);
            DexSpring.alpha(rootLayout, 1f, DexSpring.GLIDE_K, DexSpring.GLIDE_Z);
        }
    }
    private void cycleImeLang() { imeIdx = (imeIdx + 1) % IME_LANGS.length; trayIme.setText(IME_LANGS[imeIdx]); syncToggles(); }

    private void switchWorkspace(int ws) {
        if (ws == RustBridge.nativeGetWorkspace()) return;
        final int dir = ws > RustBridge.nativeGetWorkspace() ? 1 : -1;
        RustBridge.nativeSetWorkspace(ws);
        for (Map.Entry<Integer, View> e : activeWindowViews.entrySet()) {
            Integer winWs = windowWorkspaces.get(e.getKey());
            boolean visible = (winWs == null ? 0 : winWs) == ws;
            View win = e.getValue();
            View pill = activeTaskbarPills.get(e.getKey());
            if (pill != null) {
                if (visible) { pill.setVisibility(View.VISIBLE); DexGlassUi.pop(pill, 70L); }
                else DexSpring.alpha(pill, 0f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
            }
            if (visible) {
                // Entra desde el lado al que se viajó, como las páginas de DeX.
                win.setVisibility(View.VISIBLE);
                win.setTranslationX(dp(52) * dir);
                win.setAlpha(0f);
                DexSpring.alpha(win, 1f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
                DexSpring.translationX(win, 0f, DexSpring.GLIDE_K, DexSpring.GLIDE_Z);
            } else if (DexAnim.isOpen(win)) {
                DexSpring.alpha(win, 0f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
                DexSpring.translationX(win, dp(52) * -dir, DexSpring.SNAP_K, DexSpring.SNAP_Z);
            } else {
                win.setVisibility(View.GONE);
            }
        }
        for (String pkg : freeformPills.keySet()) {
            View pill = freeformPills.get(pkg);
            if (pill == null) continue;
            pill.setVisibility(View.VISIBLE);
            DexGlassUi.pop(pill, 70L);
        }
        btnWs1.setSelected(ws == 0);
        btnWs2.setSelected(ws == 1);
        DexSpring.alpha(btnWs1, ws == 0 ? 1f : 0.68f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
        DexSpring.alpha(btnWs2, ws == 1 ? 1f : 0.68f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
        Toast.makeText(this, "Escritorio DeX " + (ws + 1), Toast.LENGTH_SHORT).show();
    }

    private void sortDesktopShortcuts() {
        List<View> children = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < shortcutsContainer.getChildCount(); i++) {
            View child = shortcutsContainer.getChildAt(i);
            children.add(child);
            if (child instanceof TextView) {
                labels.add(((TextView) child).getText().toString().replace("\n", " "));
            }
        }
        Collections.sort(children, (a, b) -> {
            String ta = (a instanceof TextView) ? ((TextView) a).getText().toString() : "";
            String tb = (b instanceof TextView) ? ((TextView) b).getText().toString() : "";
            return ta.compareToIgnoreCase(tb);
        });
        shortcutsContainer.removeAllViews();
        for (View child : children) shortcutsContainer.addView(child);
        DexPrefsManager.saveShortcutOrder(this, labels);
        Toast.makeText(this, "Iconos ordenados (A-Z)", Toast.LENGTH_SHORT).show();
    }

    private void syncSystemClipboardToDex() {
        String text = "";
        if (clipboardManager != null && clipboardManager.hasPrimaryClip()) {
            ClipData clip = clipboardManager.getPrimaryClip();
            if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null) {
                text = clip.getItemAt(0).getText().toString();
            }
        }
        RustBridge.nativeSetClipboardPreview(text);
        refreshClipboardPreview();
    }

    private void copyDexInfoToClipboard() {
        DisplayResolutionManager.ResolutionPreset p = DisplayResolutionManager.PRESETS.get(currentPresetIndex);
        String info = "DeXRust 0.23 | " + p.label + " | WS " + (RustBridge.nativeGetWorkspace() + 1);
        if (clipboardManager != null) {
            clipboardManager.setPrimaryClip(ClipData.newPlainText("DeXRust", info));
        }
        RustBridge.nativeSetClipboardPreview(info);
        refreshClipboardPreview();
        Toast.makeText(this, "Copiado al portapapeles Android/DeX", Toast.LENGTH_SHORT).show();
    }

    private void clearDexClipboard() {
        if (clipboardManager != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try { clipboardManager.clearPrimaryClip(); } catch (Exception ignored) {}
        }
        RustBridge.nativeSetClipboardPreview("");
        refreshClipboardPreview();
    }

    private void refreshClipboardPreview() {
        String clip = RustBridge.nativeGetClipboardPreview();
        txtClipboardPreview.setText(clip == null || clip.isEmpty() ? "Portapapeles: vacío" : "Portapapeles: " + clip);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    /** Tarjeta de notificación sobre cristal oscuro (legible con el tema del S25 Ultra). */
    private TextView card(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(0xFFEAF1FB);
        tv.setTextSize(12f);
        tv.setMaxLines(3);
        tv.setLineSpacing(dp(2), 1f);
        tv.setPadding(dp(13), dp(11), dp(13), dp(11));
        tv.setBackground(DexGlassUi.glass(this, 18));
        return tv;
    }

    private void refreshNotifications() {
        LinearLayout list = findViewById(R.id.dex_notif_list);
        list.removeAllViews();
        notifContent.setOnClickListener(null);
        if (!DexNotificationListenerService.isEnabled(this)) {
            notifContent.setText("Acceso a notificaciones desactivado. Toca aquí para abrir los ajustes.");
            notifContent.setOnClickListener(v -> DexNotificationListenerService.requestPermission(this));
            return;
        }
        List<DexNotificationListenerService.LiveNotif> live = DexNotificationListenerService.getActiveNotificationsSafe();
        notifContent.setText(live.isEmpty() ? "Sin notificaciones nuevas" : "Toca para abrir la app. Mantén pulsado para descartar.");
        int index = 0;
        for (DexNotificationListenerService.LiveNotif n : live) {
            TextView item = card(n.title + "\n" + n.text);
            item.setOnClickListener(v -> { hideAllOverlays(); openDexWindow(n.pkg, n.title); });
            item.setOnLongClickListener(v -> {
                if (DexNotificationListenerService.dismissNotification(n.key)) dismissNotificationCard(v);
                return true;
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = dp(8);
            list.addView(item, lp);
            // Cada aviso entra deslizándose desde el borde, escalonado.
            item.setTranslationX(dp(28));
            item.setAlpha(0f);
            DexSpring.after(index * 45L, () -> {
                DexSpring.alpha(item, 1f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
                DexSpring.translationX(item, 0f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
            });
            index++;
        }
    }

    private void dismissNotificationCard(View v) {
        DexSpring.stop(v);
        DexSpring.alpha(v, 0f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.translationX(v, dp(46), DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.scale(v, 0.96f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.after(180L, () -> {
            android.view.ViewGroup parent = (android.view.ViewGroup) v.getParent();
            if (parent != null) parent.removeView(v);
        });
    }

    private void clearNotifications() {
        for (DexNotificationListenerService.LiveNotif n : DexNotificationListenerService.getActiveNotificationsSafe()) {
            DexNotificationListenerService.dismissNotification(n.key);
        }
        RustBridge.nativeClearNotifications();
        ((LinearLayout) findViewById(R.id.dex_notif_list)).removeAllViews();
        notifContent.setText("Sin notificaciones nuevas");
    }

    private void refreshRecents() {
        recentsList.removeAllViews();
        recentsList.setOrientation(LinearLayout.VERTICAL);
        recentsList.setClipChildren(false);
        recentsList.setClipToPadding(false);
        java.util.List<View> cards = new java.util.ArrayList<>();
        for (Map.Entry<Integer, String> e : windowTitles.entrySet()) {
            final int id = e.getKey();
            View win = activeWindowViews.get(id);
            Bitmap shot = null;
            if (win != null && win.getWidth() > 0 && win.getHeight() > 0) {
                shot = Bitmap.createBitmap(win.getWidth(), win.getHeight(), Bitmap.Config.ARGB_8888);
                win.draw(new Canvas(shot));
            }
            cards.add(recentCard(e.getValue(), shot, getApplicationInfo().loadIcon(getPackageManager()), () -> {
                setScrim(false);
                if (win != null) { DexAnim.show(win); focusWindow(id); }
                DexAnim.hide(recentsOverlay);
            }, () -> { killApp(windowPackages.get(id)); closeWindowById(id); }));
        }
        for (Map.Entry<String, View> e : freeformPills.entrySet()) {
            final String pkg = e.getKey();
            String title = ((TextView) e.getValue().findViewById(R.id.dex_pill_label)).getText().toString();
            android.graphics.drawable.Drawable icon;
            try { icon = getPackageManager().getApplicationIcon(pkg); }
            catch (PackageManager.NameNotFoundException x) { icon = getApplicationInfo().loadIcon(getPackageManager()); }
            cards.add(recentCard(title, null, icon,
                    () -> { hideAllOverlays(); openFreeform(pkg, title, WindowSystem.FLOAT); },
                    () -> { removePill(freeformPills.remove(pkg)); killApp(pkg); }));
        }
        LinearLayout row = null;
        for (int i = 0; i < cards.size(); i++) {
            if (i % 3 == 0) {
                row = new LinearLayout(this);
                row.setGravity(android.view.Gravity.CENTER);
                row.setClipChildren(false);
                recentsList.addView(row);
            }
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(210), dp(148));
            lp.setMargins(dp(12), dp(8), dp(12), dp(8));
            row.addView(cards.get(i), lp);
            DexGlassUi.pop(cards.get(i), i * 42L);
        }
        if (cards.isEmpty()) recentsList.addView(recentButton("No hay apps abiertas", null));
        else recentsList.addView(recentButton("Cerrar todo", () -> {
            for (Integer id : new java.util.ArrayList<>(windowTitles.keySet())) { killApp(windowPackages.get(id)); closeWindowById(id); }
            for (String pkg : new java.util.ArrayList<>(freeformPills.keySet()))
            {
                removePill(freeformPills.remove(pkg));
                killApp(pkg);
            }
            refreshRecents();
        }));
        recentsList.addView(recentButton("Apps en segundo plano del sistema", () -> {
            hideAllOverlays();
            if (!DexAccessibilityService.showRecents()) startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        }));
    }

    /** Android solo deja cerrar procesos en segundo plano; se reintenta cuando la app ya quedó detrás. */
    private void killApp(Object pkg) {
        if (pkg == null || getPackageName().equals(pkg.toString())) return;
        final String name = pkg.toString();
        android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        am.killBackgroundProcesses(name);
        rootLayout.postDelayed(() -> am.killBackgroundProcesses(name), 800);
    }

    /**
     * Tarjeta de recientes del DeX: miniatura, icono y título, con cierre en la esquina,
     * arrastre hacia arriba con inercia y rebote al devolverla a su sitio.
     */
    private View recentCard(String title, Bitmap shot, android.graphics.drawable.Drawable icon, Runnable open, Runnable close) {
        android.widget.FrameLayout box = new android.widget.FrameLayout(this);
        box.setClipChildren(false);
        box.setClipToPadding(false);
        android.widget.ImageView body = new android.widget.ImageView(this);
        android.graphics.drawable.GradientDrawable bodyBg = new android.graphics.drawable.GradientDrawable();
        bodyBg.setColor(0xFF161E2C);
        bodyBg.setCornerRadius(dp(18));
        bodyBg.setStroke(dp(1), 0x33CFE2FF);
        body.setBackground(bodyBg);
        body.setClipToOutline(true);
        if (shot != null) { body.setImageBitmap(shot); body.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP); }
        else { body.setImageDrawable(icon); body.setPadding(dp(66), dp(30), dp(66), dp(30)); }
        android.widget.FrameLayout.LayoutParams lp = new android.widget.FrameLayout.LayoutParams(-1, -1);
        lp.topMargin = dp(16);
        box.addView(body, lp);

        android.widget.ImageView badge = new android.widget.ImageView(this);
        badge.setImageDrawable(icon);
        badge.setPadding(dp(6), dp(6), dp(6), dp(6));
        badge.setBackground(DexGlassUi.glass(this, 46));
        badge.setElevation(dp(6));
        box.addView(badge, new android.widget.FrameLayout.LayoutParams(dp(36), dp(36),
                android.view.Gravity.TOP | android.view.Gravity.START));

        TextView name = new TextView(this);
        name.setText(title);
        name.setTextColor(0xFFEAF1FB);
        name.setTextSize(11);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setPadding(dp(10), dp(3), dp(10), dp(3));
        name.setBackground(DexGlassUi.round(this, 0xB3101722, 40));
        name.setElevation(dp(6));
        android.widget.FrameLayout.LayoutParams nameLp = new android.widget.FrameLayout.LayoutParams(-2, -2,
                android.view.Gravity.BOTTOM | android.view.Gravity.START);
        nameLp.leftMargin = dp(44);
        nameLp.bottomMargin = dp(8);
        box.addView(name, nameLp);

        TextView x = new TextView(this);
        x.setText("×");
        x.setTextSize(20);
        x.setTextColor(0xFFEAF1FB);
        x.setGravity(android.view.Gravity.CENTER);
        x.setPadding(0, dp(2), 0, 0);
        x.setContentDescription("Cerrar " + title);
        x.setBackground(DexGlassUi.windowButton(this));
        x.setElevation(dp(7));
        box.addView(x, new android.widget.FrameLayout.LayoutParams(dp(30), dp(30),
                android.view.Gravity.TOP | android.view.Gravity.END));
        x.setOnClickListener(v -> dismissRecentCard(box, close));

        box.setContentDescription(title);
        box.setElevation(dp(6));
        box.setOnClickListener(v -> {
            DexAnim.pulse(v);
            open.run();
        });
        box.setOnTouchListener(cardSwipe(close));
        return box;
    }

    /** Arrastrar la tarjeta hacia arriba la descarta; si no llega al umbral, vuelve con resorte. */
    private View.OnTouchListener cardSwipe(Runnable close) {
        return new View.OnTouchListener() {
            float downY, dy;
            boolean dragging;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downY = e.getRawY();
                        dy = 0f;
                        dragging = false;
                        DexSpring.stop(v);
                        return false;
                    case MotionEvent.ACTION_MOVE: {
                        dy = e.getRawY() - downY;
                        if (!dragging && dy < -dp(16)) dragging = true;
                        if (dragging) {
                            v.setTranslationY(dy);
                            v.setAlpha(Math.max(0.2f, 1f + dy / dp(190)));
                            v.setScaleX(1f + dy / dp(1400));
                            v.setScaleY(1f + dy / dp(1400));
                        }
                        return dragging;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        if (!dragging) return false;
                        float fling = dy < -dp(88) ? -1800f : 0f;
                        if (fling < 0f) {
                            DexSpring.translationY(v, -dp(200), DexSpring.SNAP_K, DexSpring.SNAP_Z, fling);
                            DexSpring.alpha(v, 0f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
                            DexSpring.scale(v, 0.9f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
                            DexSpring.after(200L, () -> { close.run(); refreshRecents(); });
                        } else {
                            DexSpring.translationY(v, 0f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
                            DexSpring.alpha(v, 1f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
                            DexSpring.scale(v, 1f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
                        }
                        return true;
                    }
                }
                return false;
            }
        };
    }

    private void dismissRecentCard(View card, Runnable close) {
        DexSpring.stop(card);
        DexSpring.alpha(card, 0f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.translationY(card, -dp(120), DexSpring.SNAP_K, DexSpring.SNAP_Z, -1200f);
        DexSpring.scale(card, 0.88f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.after(200L, () -> { close.run(); refreshRecents(); });
    }

    private View recentButton(String text, Runnable action) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFFFFFFFF);
        t.setGravity(android.view.Gravity.CENTER);
        t.setBackground(DexGlassUi.round(this, 0x55FFFFFF, 20));
        t.setPadding(dp(28), dp(9), dp(28), dp(9));
        if (action != null) t.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        lp.topMargin = dp(10);
        t.setLayoutParams(lp);
        return t;
    }

    private void takeDexScreenshot() {
        Bitmap bmp = null;
        try {
            int w = Math.max(1, rootLayout.getWidth());
            int h = Math.max(1, rootLayout.getHeight());
            bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            rootLayout.draw(new Canvas(bmp));

            ContentResolver resolver = getContentResolver();
            ContentValues values = new ContentValues();
            String name = "dex_" + new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".png";
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/DeXRust");

            Uri uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IllegalStateException("MediaStore insert returned null");
            try (OutputStream os = resolver.openOutputStream(uri)) {
                if (os == null || !bmp.compress(Bitmap.CompressFormat.PNG, 92, os)) {
                    throw new IllegalStateException("PNG compress failed");
                }
            }
            RustBridge.nativePushNotification("Captura DeX", "Guardada en Pictures/DeXRust", name);
            Toast.makeText(this, "Guardada en Pictures/DeXRust/" + name, Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(this, "Error al guardar captura", Toast.LENGTH_SHORT).show();
        } finally {
            if (bmp != null && !bmp.isRecycled()) bmp.recycle();
        }
    }

    private void cycleResolutionPreset() { currentPresetIndex = (currentPresetIndex + 1) % DisplayResolutionManager.PRESETS.size(); applyCurrentResolution(); }
    private void setPresetByIndex(int idx) { currentPresetIndex = idx; applyCurrentResolution(); }

    private void applyCurrentResolution() {
        DisplayResolutionManager.ResolutionPreset p = DisplayResolutionManager.PRESETS.get(currentPresetIndex);
        DisplayResolutionManager.applyPreset(this, p);
        trayResolutionBadge.setText("Pantalla");
        clampWindowsToCanvas();
    }

    private void changeResolution(int width) {
        boolean real = checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS") == PackageManager.PERMISSION_GRANTED;
        getSharedPreferences("dex_ui", MODE_PRIVATE).edit().putInt("res", real ? 0 : width).apply();
        if (!real) {
            for (Integer id : new ArrayList<>(activeWindowViews.keySet())) closeWindowById(id);
            recreate();
            return;
        }
        try {
            RealResolution.apply(this, width);
        } catch (Exception e) {
            Toast.makeText(this, "Este teléfono no permitió el cambio", Toast.LENGTH_LONG).show();
            return;
        }
        if (width == 0) return;
        Runnable revert = () -> {
            try { RealResolution.apply(this, 0); } catch (Exception ignored) {}
        };
        revertHandler.postDelayed(revert, 15000);
        android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setMessage("¿Conservar esta resolución? Se restaura en 15 segundos.")
                .setPositiveButton("Conservar", (dlg, w) -> revertHandler.removeCallbacks(revert))
                .setNegativeButton("Restaurar", (dlg, w) -> { revertHandler.removeCallbacks(revert); revert.run(); })
                .create();
        showRounded(dialog);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) return;
        // Oculta la barra de estado (hora, wifi, batería); deslizando desde arriba aparece un momento.
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        readRealSystemState();
        seekBrightness.setProgress(brightness);
        seekVolume.setProgress(volume);
        syncToggles();
    }

    private void toggleExclusive(View target) {
        boolean willShow = !DexAnim.isOpen(target);
        boolean somethingOpen = DexAnim.isOpen(appDrawerModal) || DexAnim.isOpen(quickSettingsTray)
                || DexAnim.isOpen(notificationTray) || DexAnim.isOpen(recentsOverlay);
        hideAllOverlays();
        if (willShow && !somethingOpen) refreshBackdrop();   // foto limpia, sin paneles
        if (willShow) {
            setScrim(target != null && target.getId() != R.id.dex_context_menu);
            DexAnim.show(target);
        } else {
            setScrim(false);
        }
    }

    private void loadInstalledApps() {
        PackageManager pm = getPackageManager();
        Intent mainIntent = new Intent(Intent.ACTION_MAIN, null);
        mainIntent.addCategory(Intent.CATEGORY_LAUNCHER);
        installedApps.clear();
        installedApps.addAll(pm.queryIntentActivities(mainIntent, 0));
        installedApps.sort((a, b) -> a.loadLabel(pm).toString().compareToIgnoreCase(b.loadLabel(pm).toString()));
        fitPanelsToScreen();   // el ancho del cajón y sus columnas salen de la pantalla real
        TextView drawerCount = findViewById(R.id.dex_app_count);
        if (drawerCount != null) drawerCount.setText(installedApps.size() + " apps");
        renderAppGrid("");
        renderPinned();
    }

    private java.util.Set<String> favorites() {
        return new java.util.HashSet<>(getSharedPreferences("dex_favs", MODE_PRIVATE)
                .getStringSet("pkgs", new java.util.HashSet<>()));
    }

    private void toggleFavorite(String pkg) {
        java.util.Set<String> f = favorites();
        if (!f.remove(pkg)) f.add(pkg);
        getSharedPreferences("dex_favs", MODE_PRIVATE).edit().putStringSet("pkgs", f).apply();
        renderAppGrid(appSearchInput.getText().toString().trim().toLowerCase(Locale.ROOT));
        renderPinned();
    }

    private LinearLayout pinnedBox;

    private void renderPinned() {
        if (pinnedBox == null) {
            pinnedBox = new LinearLayout(this);
            taskbarAppsContainer.addView(pinnedBox, 0);
        }
        pinnedBox.removeAllViews();
        PackageManager pm = getPackageManager();
        java.util.Set<String> f = favorites();
        int size = (int) (38 * getResources().getDisplayMetrics().density);
        java.util.Set<String> added = new java.util.HashSet<>();
        for (ResolveInfo info : installedApps) {
            String pkg = info.activityInfo.packageName;
            if (!f.contains(pkg) || !added.add(pkg)) continue;
            String label = info.loadLabel(pm).toString();
            ImageView icon = new ImageView(this);
            icon.setImageDrawable(info.loadIcon(pm));
            icon.setContentDescription(label);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setPadding(dp(6), dp(6), dp(6), dp(6));
            icon.setBackground(DexGlassUi.chip(this, 13));
            icon.setOnClickListener(v -> openDexWindow(pkg, label));
            icon.setOnLongClickListener(v -> { toggleFavorite(pkg); DexAnim.pulse(v); return true; });
            DexAnim.icon(icon, false);
            pinnedBox.addView(icon, new LinearLayout.LayoutParams(size, size));
            DexGlassUi.pop(icon, 26L);
        }
    }

    private void setupAppSearch() {
        appSearchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderAppGrid(s.toString().trim().toLowerCase(Locale.ROOT)); }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void renderAppGrid(String query) {
        appGrid.removeAllViews();
        PackageManager pm = getPackageManager();
        LayoutInflater inflater = LayoutInflater.from(this);
        java.util.Set<String> favs = favorites();
        List<ResolveInfo> ordered = new ArrayList<>(installedApps);
        ordered.sort((a, b) -> Boolean.compare(favs.contains(b.activityInfo.packageName), favs.contains(a.activityInfo.packageName)));
        int appeared = 0;
        for (ResolveInfo info : ordered) {
            String label = info.loadLabel(pm).toString();
            if (!query.isEmpty() && !label.toLowerCase(Locale.ROOT).contains(query)) continue;
            View item = inflater.inflate(R.layout.dex_app_grid_item, appGrid, false);
            ((ImageView) item.findViewById(R.id.dex_app_item_icon)).setImageDrawable(info.loadIcon(pm));
            ((TextView) item.findViewById(R.id.dex_app_item_label)).setText(favs.contains(info.activityInfo.packageName) ? "★ " + label : label);
            item.setOnClickListener(v -> {
                DexAnim.hide(appDrawerModal);
                setScrim(false);
                openApp(appId(info), label);
            });
            item.setOnLongClickListener(v -> {
                drag(v.findViewById(R.id.dex_app_item_icon), appId(info));
                hideOverlaysNow();
                return true;
            });
            DexAnim.icon(item, false);
            appGrid.addView(item);
            // Entrada escalonada del lanzador: filas que se asientan una tras otra.
            DexGlassUi.pop(item, Math.min(appeared++, 24) * 22L);
        }
    }

    private final Map<String, View> freeformPills = new HashMap<>();
    private final Map<Integer, float[]> restoreBounds = new HashMap<>();

    private boolean openFreeform(String pkg, String title, int mode) {
        if (getSharedPreferences("dex_wall", MODE_PRIVATE).getBoolean("use_launcher_windows", false)) return false;
        if (!WindowSystem.freeformAvailable(this)) return false;
        android.graphics.Rect r = WindowSystem.bounds(desktopCanvas, mode, freeformPills.size());
        if (getPackageManager().getLaunchIntentForPackage(pkg) == null) return false;
        animateLaunch(pkg, r, () -> {
            if (WindowSystem.launch(this, pkg, r)) return;
            View failed = freeformPills.remove(pkg);
            if (failed != null) taskbarAppsContainer.removeView(failed);
            openDexWindow(pkg, title);
        });
        if (!freeformPills.containsKey(pkg)) {
            View pill = LayoutInflater.from(this).inflate(R.layout.dex_taskbar_app_pill, taskbarAppsContainer, false);
            pill.setOnClickListener(v -> openFreeform(pkg, title, mode));
            pill.setOnLongClickListener(v -> {
                freeformPills.remove(pkg);
                removePill(v);
                return true;
            });
            android.graphics.drawable.Drawable fIcon;
            try { fIcon = getPackageManager().getApplicationIcon(pkg); }
            catch (PackageManager.NameNotFoundException x) { fIcon = null; }
            addPill(pill, fIcon, title);
            freeformPills.put(pkg, pill);
        }
        return true;
    }

    private static final String SETTINGS_ID = "dex:settings";

    private String appId(ResolveInfo info) {
        return SettingsActivity.class.getName().equals(info.activityInfo.name)
                ? SETTINGS_ID : info.activityInfo.packageName;
    }

    private void openApp(String id, String label) {
        if (SETTINGS_ID.equals(id)) startActivity(new Intent(this, SettingsActivity.class));
        else openDexWindow(id, label);
    }

    /** Cierra los paneles al instante, sin animación, para que solo se vea el icono arrastrado. */
    private void hideOverlaysNow() {
        for (View v : new View[]{findViewById(R.id.dex_calendar), appDrawerModal, quickSettingsTray,
                notificationTray, contextMenu, recentsOverlay}) DexAnim.hideNow(v);
    }

    private void drag(View shadow, Object payload) {
        shadow.startDragAndDrop(ClipData.newPlainText("app", "app"),
                new View.DragShadowBuilder(shadow), payload, 0);
    }

    /** Arrastrar al escritorio crea o mueve un acceso; soltarlo en la barra lo quita. */
    private void setupHomeShortcuts() {
        android.content.SharedPreferences sp = getSharedPreferences("dex_home", MODE_PRIVATE);
        desktopCanvas.setOnDragListener((canvas, event) -> {
            if (event.getAction() == android.view.DragEvent.ACTION_DROP) {
                Object payload = event.getLocalState();
                String id = null;
                if (payload instanceof String) id = (String) payload;
                else if (payload instanceof View) id = (String) ((View) payload).getTag();
                if (id == null) return false;
                float x = event.getX() / canvas.getWidth(), y = event.getY() / canvas.getHeight();
                sp.edit().putString(id, x + "," + y).apply();
                placeShortcut(id, x, y);
            }
            return true;
        });
        findViewById(R.id.dex_taskbar).setOnDragListener((bar, event) -> {
            if (event.getAction() == android.view.DragEvent.ACTION_DROP
                    && event.getLocalState() instanceof View) {
                View shortcut = (View) event.getLocalState();
                sp.edit().remove((String) shortcut.getTag()).apply();
                desktopCanvas.removeView(shortcut);
            }
            return true;
        });
        desktopCanvas.post(() -> {
            for (Map.Entry<String, ?> e : sp.getAll().entrySet()) {
                String[] p = String.valueOf(e.getValue()).split(",");
                placeShortcut(e.getKey(), Float.parseFloat(p[0]), Float.parseFloat(p[1]));
            }
        });
    }

    private void placeShortcut(String id, float x, float y) {
        View old = desktopCanvas.findViewWithTag(id);
        if (old != null) desktopCanvas.removeView(old);
        PackageManager pm = getPackageManager();
        for (ResolveInfo info : installedApps) {
            if (!id.equals(appId(info))) continue;
            String label = info.loadLabel(pm).toString();
            View item = LayoutInflater.from(this).inflate(R.layout.dex_app_grid_item, desktopCanvas, false);
            ((ImageView) item.findViewById(R.id.dex_app_item_icon)).setImageDrawable(info.loadIcon(pm));
            ((TextView) item.findViewById(R.id.dex_app_item_label)).setText(label);
            item.setTag(id);
            int size = dp(104);
            item.setX(Math.max(0, Math.min(x * desktopCanvas.getWidth() - size / 2f, desktopCanvas.getWidth() - size)));
            item.setY(Math.max(0, Math.min(y * desktopCanvas.getHeight() - size / 2f, desktopCanvas.getHeight() - size)));
            item.setOnClickListener(v -> openApp(id, label));
            item.setOnLongClickListener(v -> { drag(v, v); hideOverlaysNow(); return true; });
            DexAnim.icon(item, false);
            desktopCanvas.addView(item, new FrameLayout.LayoutParams(size, size));
            // Cae en su sitio con un rebote corto, como al soltar un icono en DeX.
            item.setPivotX(size / 2f);
            item.setPivotY(size / 2f);
            DexGlassUi.pop(item, 0);
            return;
        }
    }

    private Wallpaper wallpaper;


    private void tintGlassContent(View view) {
        if (view == null) return;
        if (view instanceof TextView && !(view instanceof Button)) {
            ((TextView) view).setTextColor(view.isSelected() ? 0xFFFFFFFF : 0xFFEAF1FB);
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) tintGlassContent(group.getChildAt(i));
        }
    }

    /**
     * Aplica el cristal a los paneles flotantes. Cada superficie toma el escritorio
     * desenfocado que tiene detrás (DexBlur), que es lo que hace que DeX se lea como
     * vidrio y no como un rectángulo negro.
     */
    private void applyLiquidGlass() {
        android.content.SharedPreferences sp = getSharedPreferences(LiquidGlassStyle.PREFS, MODE_PRIVATE);
        boolean enabled = sp.getBoolean(LiquidGlassStyle.KEY_ENABLED, true);
        int quick = sp.getInt(LiquidGlassStyle.KEY_QUICK, 38);
        int recents = sp.getInt(LiquidGlassStyle.KEY_RECENTS, 46);
        int clock = sp.getInt(LiquidGlassStyle.KEY_CLOCK, 34);
        int apps = sp.getInt(LiquidGlassStyle.KEY_APPS, 34);
        int notifications = sp.getInt(LiquidGlassStyle.KEY_NOTIFICATIONS, 34);
        int bar = sp.getInt(SettingsActivity.KEY_BAR, SettingsActivity.DEFAULT_BAR);

        glassPanel(appDrawerModal, enabled ? apps : 96, 26, 0f, 26, enabled);
        glassPanel(notificationTray, enabled ? notifications : 96, 26, 0f, 20, enabled);
        glassPanel(quickSettingsTray, enabled ? quick : 96, 26, 0f, 20, enabled);
        glassPanel(findViewById(R.id.dex_calendar), enabled ? clock : 96, 24, 0f, 20, enabled);
        glassPanel(contextMenu, enabled ? 44 : 96, 22, 0f, 22, enabled);
        glassPanel(recentsOverlay, enabled ? recents : 92, 0, 0.55f, 18, enabled);

        tintGlassContent(appDrawerModal);
        tintGlassContent(notificationTray);
        View clockText = findViewById(R.id.dex_tray_clock);
        if (clockText != null) {
            clockText.setBackgroundColor(android.graphics.Color.TRANSPARENT);
            clockText.setPadding(dp(4), 0, dp(4), 0);
        }
        View taskbar = findViewById(R.id.dex_taskbar);
        if (taskbar != null) {
            glassPanel(taskbar, enabled ? bar : 100, 22, 0f, 14, enabled);
        }
        // Las ventanas abiertas antes de cambiar el ajuste también pasan a vidrio.
        for (View win : activeWindowViews.values()) {
            applyTitlebarGlass(win.findViewById(R.id.dex_win_titlebar), win.getZ() >= 10f);
        }
    }

    /** Fondo de vidrio (o panel opaco si el cristal está apagado) + elevación y recorte. */
    private void glassPanel(View v, int opacity, float radiusDp, float dim, float elevationDp, boolean enabled) {
        if (v == null) return;
        float densityPx = getResources().getDisplayMetrics().density;
        v.setBackground(enabled
                ? DexBlur.glass(v, opacity, radiusDp, dim)
                : LiquidGlassStyle.panel(opacity, false, densityPx));
        v.setElevation(elevationDp * densityPx);
        v.setClipToOutline(true);
        v.setOutlineProvider(android.view.ViewOutlineProvider.BACKGROUND);
    }

    /**
     * Rehace la foto del escritorio usada como fondo de los cristales.
     * Los propios paneles se ocultan durante la captura: si no, cada refresco metería en la
     * foto su propio vidrio y los paneles se irían oscureciendo cuadro tras cuadro.
     */
    private void refreshBackdrop() {
        if (rootLayout == null || rootLayout.getWidth() <= 0) return;
        View[] quiet = {appDrawerModal, quickSettingsTray, notificationTray, contextMenu,
                recentsOverlay, findViewById(R.id.dex_calendar), findViewById(R.id.dex_taskbar)};
        int[] prev = new int[quiet.length];
        for (int i = 0; i < quiet.length; i++) {
            if (quiet[i] != null) {
                prev[i] = quiet[i].getVisibility();
                quiet[i].setVisibility(View.INVISIBLE);
            }
        }
        DexBlur.capture(rootLayout);
        for (int i = 0; i < quiet.length; i++) {
            if (quiet[i] != null) quiet[i].setVisibility(prev[i]);
        }
        applyLiquidGlass();
    }

    private final java.util.Set<Integer> pinnedWindows = new java.util.HashSet<>();
    private int focusedWindowId = -1;

    /** Fijar delante de las demás: el primer botón del título en el DeX original. */
    private void togglePin(int winId, View win) {
        View btn = win.findViewById(R.id.dex_win_pin);
        if (pinnedWindows.remove(winId)) {
            if (btn != null) btn.setAlpha(0.6f);
            win.setZ(winId == focusedWindowId ? 12f : 4f);
        } else {
            pinnedWindows.add(winId);
            if (btn != null) { btn.setAlpha(1f); DexAnim.pulse(btn); }
            win.setZ(winId == focusedWindowId ? 44f : 30f);
        }
        DexSpring.scale(win, 1f, DexSpring.BOUNCY_K, 0.7f);
    }

    /** Menú de la ventana desde el icono de la app: ajustar, pantalla completa, fijar, cerrar. */
    private void showWindowMenu(final int winId, final View win, String title) {
        final String[] items = {"Ajustar a la izquierda", "Ajustar a la derecha", "Pantalla completa",
                "Minimizar", pinnedWindows.contains(winId) ? "Quitar de arriba" : "Fijar delante de las demás",
                "Cerrar ventana"};
        android.app.AlertDialog menu = new android.app.AlertDialog.Builder(this,
                android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle(title)
                .setItems(items, (dialog, which) -> {
                    switch (which) {
                        case 0: snapView(winId, win, 0, Math.max(200, desktopCanvas.getWidth() / 2), 2); break;
                        case 1: snapView(winId, win, Math.max(200, desktopCanvas.getWidth() / 2),
                                Math.max(200, desktopCanvas.getWidth() / 2), 3); break;
                        case 2: toggleMaximize(winId, win); break;
                        case 3: hideToIcon(win, activeTaskbarPills.get(winId), null);
                                RustBridge.nativeSnapWindow(winId, 4); break;
                        case 4: togglePin(winId, win); break;
                        case 5: closeWindowById(winId); break;
                        default: break;
                    }
                })
                .setNegativeButton("Cancelar", null)
                .create();
        menu.show();
    }

    private final Runnable backdropJob = this::refreshBackdrop;

    /** Se agrupa con retardo: arrastrar una ventana no debe capturar en cada cuadro. */
    private void refreshBackdropSoon() {
        revertHandler.removeCallbacks(backdropJob);
        revertHandler.postDelayed(backdropJob, 260L);
    }

    // ---------------------------------------------------------------- vidrio en ventanas

    /**
     * Barra de título de vidrio: deja ver, desenfocado, el escritorio que hay debajo de la ventana.
     * En el DeX del S25 Ultra el marco sigue sólido (el contenido tiene que leerse) y sólo la barra
     * de título es translúcida; la ventana inactiva sube el tinte y baja el brillo.
     */
    private void applyTitlebarGlass(View titleBar, boolean focused) {
        if (titleBar == null) return;
        boolean glass = getSharedPreferences(LiquidGlassStyle.PREFS, MODE_PRIVATE)
                .getBoolean(LiquidGlassStyle.KEY_ENABLED, true) && DexBlur.ready();
        if (!glass) {
            titleBar.setBackgroundResource(focused
                    ? R.drawable.dex_win_titlebar_active : R.drawable.dex_win_titlebar_inactive);
            return;
        }
        android.graphics.drawable.Drawable d =
                DexBlur.glass(titleBar, focused ? 24 : 38, 0f, focused ? 0f : 0.22f);
        d.setAlpha(focused ? 255 : 200);
        titleBar.setBackground(d);
    }

    // ------------------------------------------------------------- extras de la barra

    /** Tira del borde derecho (mostrar escritorio, como el DeX real) y botón de salida del cajón. */
    private void wireDesktopExtras() {
        View strip = findViewById(R.id.dex_tray_show_desktop);
        if (strip != null) {
            strip.setOnClickListener(v -> {
                hideAllOverlays();
                minimizeAllWindows();
                DexAnim.pulse(strip);
                refreshBackdropSoon();
            });
        }
        View power = findViewById(R.id.dex_drawer_power);
        if (power != null) power.setOnClickListener(v -> leaveDesktop(power));

        // One UI 7 separa los dos paneles: se baja desde la esquina superior izquierda para ver las
        // notificaciones y desde la derecha para el panel rápido.
        attachEdgeSwipe(findViewById(R.id.dex_edge_top_left), true, () -> {
            refreshNotifications();
            toggleExclusive(notificationTray);
        });
        attachEdgeSwipe(findViewById(R.id.dex_edge_top_right), true, () -> {
            readRealSystemState();
            syncToggles();
            toggleExclusive(quickSettingsTray);
            styleQuickPanel();
        });
        TextView stamp = findViewById(R.id.dex_build_stamp);
        if (stamp != null) {
            String version = "DeXRust";
            try { version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
            catch (Exception ignored) { }
            stamp.setText("DeX · " + version);
        }

        // Y los paneles se miden contra la pantalla real del teléfono, no contra un monitor.
        fitPanelsToScreen();
    }

    /**
     * Los paneles están medidos para un monitor; en la pantalla del teléfono hay que contrastarlos
     * con lo que hay de verdad, o en vertical se salen de la pantalla. Se llama al nacer, al volver
     * a primer plano y cuando cambia la orientación.
     */
    private void fitPanelsToScreen() {
        android.content.res.Configuration cfg = getResources().getConfiguration();
        int screenW = Math.max(240, cfg.screenWidthDp);
        int screenH = Math.max(360, cfg.screenHeightDp);
        int drawerW = Math.min(506, screenW - 32);
        // El cajón del DeX de One UI 7 va a pantalla completa: no se recorta, sólo se recalculan columnas.
        appGrid.setColumnCount(Math.max(4, Math.min(9, (screenW - 48) / 90)));
        resizePanel(quickSettingsTray, Math.min(386, screenW - 24), Math.min(318, screenH - 150), 250, 250);
        resizePanel(notificationTray, Math.min(348, screenW - 24), Math.min(268, screenH - 150), 230, 200);
        resizePanel(findViewById(R.id.dex_calendar), Math.min(320, screenW - 24), Math.min(286, screenH - 170), 200, 200);
        resizePanel(contextMenu, Math.min(218, screenW - 24), -1, 180, -1);
        if (appGrid != null) appGrid.requestLayout();
    }

    /** Cambia el tamaño de un panel sin tocar los demás parámetros de layout. */
    private void resizePanel(View v, int widthDp, int heightDp, int minW, int minH) {
        if (v == null || widthDp <= 0) return;
        android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
        if (lp == null) return;
        int w = dp(Math.max(minW, widthDp));
        lp.width = w;
        if (heightDp > 0) lp.height = dp(Math.max(minH, heightDp));
        v.setLayoutParams(lp);
    }

    /** Cambiar de orientación en el móvil no debe recrear el escritorio: sólo re-medir los paneles. */
    @Override
    public void onConfigurationChanged(android.content.res.Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        fitPanelsToScreen();
        if (rootLayout != null) rootLayout.post(backdropJob);
    }



    /**
     * El escritorio se usa en la pantalla del teléfono, así que la orientación es una elección del
     * usuario: horizontal (el aspecto del DeX en monitor) o vertical (como se sostiene el móvil).
     * El manifest arranca en horizontal y esto lo corrige en cuanto se conoce el ajuste.
     */
    private void applyPhoneOrientation() {
        boolean portrait = getSharedPreferences(LiquidGlassStyle.PREFS, MODE_PRIVATE)
                .getBoolean(SettingsActivity.KEY_PORTRAIT, false);
        try {
            setRequestedOrientation(portrait
                    ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                    : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        } catch (Exception ignored) {
        }
    }

    /**
     * Si DeXRust es el inicio del teléfono, Atrás jamás puede cerrar el escritorio: primero cierra
     * paneles, después minimiza la ventana que está delante, y con el escritorio despejado se queda
     * donde está. Sin esto, un pulsación de Atrás devolvía al launcher de Android y "moría" la sesión.
     */
    @Override
    public void onBackPressed() {
        boolean panelOpen = DexAnim.isOpen(appDrawerModal) || DexAnim.isOpen(quickSettingsTray)
                || DexAnim.isOpen(notificationTray) || DexAnim.isOpen(recentsOverlay)
                || DexAnim.isOpen(contextMenu);
        if (panelOpen) {
            hideAllOverlays();
            return;
        }
        View top = null;
        int topId = -1;
        float bestZ = -1f;
        for (Map.Entry<Integer, View> e : activeWindowViews.entrySet()) {
            View w = e.getValue();
            if (w != null && w.getVisibility() == View.VISIBLE && w.getZ() > bestZ) {
                bestZ = w.getZ();
                top = w;
                topId = e.getKey();
            }
        }
        if (top != null && topId >= 0) {
            hideToIcon(top, activeTaskbarPills.get(topId), null);
            RustBridge.nativeSnapWindow(topId, 4);
            refreshBackdropSoon();
            return;
        }
        // Sin paneles y sin ventanas: el escritorio no se cierra con Atrás.
    }

    /**
     * Deslizamiento desde un borde de la pantalla, igual que en un móvil: bajeando desde arriba
     * aparecen las notificaciones y arrastrando desde el borde derecho, el panel rápido. El borde
     * es una tira fina por encima de todo, así que no le roba gestos al escritorio.
     */
    private void attachEdgeSwipe(View edge, final boolean fromTop, final Runnable action) {
        if (edge == null) return;
        edge.setOnTouchListener(new View.OnTouchListener() {
            float downX, downY;
            boolean fired;

            @Override public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        downX = e.getRawX();
                        downY = e.getRawY();
                        fired = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!fired) {
                            float dx = e.getRawX() - downX;
                            float dy = e.getRawY() - downY;
                            if (fromTop ? dy > dp(26) : dx < -dp(26)) {
                                fired = true;
                                action.run();
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        // En el borde derecho un toque también abre; en el de arriba hace falta arrastrar,
                        // como la barra de estado de Android, para no abrir notificaciones por accidente.
                        if (!fired && !fromTop) action.run();
                        fired = false;
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        fired = false;
                        return true;
                    default:
                        return false;
                }
            }
        });
    }



    /** Salir del escritorio: cierra paneles, minimiza las ventanas y devuelve al launcher. */
    private void leaveDesktop(View from) {
        if (from != null) DexAnim.pulse(from);
        hideAllOverlays();
        minimizeAllWindows();
        revertHandler.postDelayed(this::moveTaskToBackQuietly, 280L);
    }

    private void moveTaskToBackQuietly() {
        try { moveTaskToBack(true); } catch (Exception ignored) { }
    }




    @Override
    protected void onResume() {
        super.onResume();
        wallpaper.apply();
        rootLayout.post(backdropJob);
        DisplayHz.useHighest(this);
        applyLiquidGlass();
        applyPhoneOrientation();
        fitPanelsToScreen();
        updateBattery();
        int percent = getSharedPreferences("dex_wall", MODE_PRIVATE)
                .getInt(SettingsActivity.KEY_BAR, SettingsActivity.DEFAULT_BAR);
        // The background is already styled; preserve the legacy taskbar opacity control.
        View taskbar = findViewById(R.id.dex_taskbar);
        if (taskbar != null) taskbar.getBackground().mutate().setAlpha(percent * 255 / 100);
    }

    @Override
    protected void onStop() {
        wallpaper.pause();
        super.onStop();
    }

    private void toggleMaximize(int id, View win) {
        float[] b = restoreBounds.remove(id);
        if (b == null) {
            saveBounds(id, win);
            maximizeWindow(id, win);
            return;
        }
        animateWindow(id, win, b[0], b[1], (int) b[2], (int) b[3]);
    }

    /** Maximizar con el gesto de DeX: la ventana se expande hacia los bordes y se asienta. */
    private void maximizeWindow(int id, View win) {
        animateWindow(id, win, 0f, 0f, desktopCanvas.getWidth(), desktopCanvas.getHeight());
        RustBridge.nativeSnapWindow(id, 1);
    }

    /** Mueve y redimensiona de verdad (no con escala) y sincroniza el núcleo al asentarse. */
    private void animateWindow(int id, View win, float x, float y, int w, int h) {
        if (win == null) return;
        focusWindow(id);
        DexSpring.stop(win);
        win.setPivotX(win.getWidth() / 2f);
        win.setPivotY(win.getHeight() / 2f);
        if (!DexSpring.motionAllowed()) {
            FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) win.getLayoutParams();
            lp.width = w;
            lp.height = h;
            win.setLayoutParams(lp);
            win.setX(x);
            win.setY(y);
            RustBridge.nativeUpdateWindowBounds(id, (int) x, (int) y, w, h);
            return;
        }
        DexSpring.bounds(win, x, y, w, h, () -> {
            RustBridge.nativeUpdateWindowBounds(id, (int) x, (int) y, w, h);
            refreshBackdropSoon();
        });
    }

    private void saveBounds(int id, View win) {
        restoreBounds.put(id, new float[]{win.getX(), win.getY(), win.getWidth(), win.getHeight()});
    }

    private void addResizeHandle(int id, View win) {
        TextView handle = new TextView(this);
        handle.setText("◢");
        handle.setTextSize(20f);
        handle.setTextColor(0xFFF4F6FA);
        ((FrameLayout) win.findViewById(R.id.dex_win_content)).addView(handle,
                new FrameLayout.LayoutParams(-2, -2, android.view.Gravity.BOTTOM | android.view.Gravity.END));
        handle.setOnTouchListener(new View.OnTouchListener() {
            float x, y;
            int w, h;
            @Override public boolean onTouch(View v, MotionEvent e) {
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) win.getLayoutParams();
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    focusWindow(id);
                    restoreBounds.remove(id);
                    x = e.getRawX(); y = e.getRawY();
                    w = win.getWidth(); h = win.getHeight();
                } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE) {
                    lp.width = Math.max(360, Math.min(w + (int) (e.getRawX() - x), desktopCanvas.getWidth() - (int) win.getX()));
                    lp.height = Math.max(260, Math.min(h + (int) (e.getRawY() - y), desktopCanvas.getHeight() - (int) win.getY()));
                    win.setLayoutParams(lp);
                } else if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                    RustBridge.nativeUpdateWindowBounds(id, (int) win.getX(), (int) win.getY(), lp.width, lp.height);
                }
                return true;
            }
        });
    }

    /** Cierra la ventana encogiéndose hacia su icono de la barra de tareas y el icono pulsa. */
    private void hideToIcon(View win, View icon, Runnable end) {
        if (icon == null) { DexAnim.hide(win, end); return; }
        int[] o = new int[2];
        icon.getLocationOnScreen(o);
        DexAnim.hide(win, o[0] + icon.getWidth() / 2f, o[1] + icon.getHeight() / 2f, () -> {
            DexAnim.nudge(icon);
            if (end != null) end.run();
        });
    }

    /** Quita una ficha de la barra con contracción, no de golpe. */
    private void removePill(View pill) {
        if (pill == null) return;
        DexSpring.alpha(pill, 0f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.scale(pill, 0.7f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.translationY(pill, dp(10), DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.after(200L, () -> {
            android.view.ViewGroup parent = (android.view.ViewGroup) pill.getParent();
            if (parent != null) parent.removeView(pill);
        });
    }

    /** Ficha nueva en la barra: crece desde abajo con rebote corto. */
    private void addPill(View pill, android.graphics.drawable.Drawable icon, String title) {
        TextView label = pill.findViewById(R.id.dex_pill_label);
        if (label != null) label.setText(title);
        ImageView view = pill.findViewById(R.id.dex_pill_icon);
        if (view != null && icon != null) view.setImageDrawable(icon);
        taskbarAppsContainer.addView(pill);
        pill.post(() -> {
            pill.setPivotX(pill.getWidth() / 2f);
            pill.setPivotY(pill.getHeight());
        });
        DexGlassUi.pop(pill, 0);
    }

    private void showRounded(android.app.AlertDialog dialog) {
        dialog.show();
        dialog.getWindow().setBackgroundDrawableResource(R.drawable.dex_dialog_bg);
        View decor = dialog.getWindow().getDecorView();
        decor.setVisibility(View.INVISIBLE);
        DexAnim.show(decor);
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) DexAnim.touch(e.getRawX(), e.getRawY());
        return super.dispatchTouchEvent(e);
    }

    /** Alt+Tab, Alt+F4 y Alt+flechas para las ventanas internas. */
    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        if (e.getKeyCode() == android.view.KeyEvent.KEYCODE_ESCAPE && e.getAction() == android.view.KeyEvent.ACTION_DOWN) {
            hideAllOverlays();
            return true;
        }
        if (e.getAction() == android.view.KeyEvent.ACTION_DOWN && e.isAltPressed()) {
            Integer top = null, bottom = null;
            for (Map.Entry<Integer, View> w : activeWindowViews.entrySet()) {
                if (windowWorkspaces.get(w.getKey()) != RustBridge.nativeGetWorkspace()) continue;
                if (w.getValue().getVisibility() == View.VISIBLE && w.getValue().getZ() >= 10f) top = w.getKey();
                else if (bottom == null || w.getKey() < bottom) bottom = w.getKey();
            }
            int k = e.getKeyCode(), half = desktopCanvas.getWidth() / 2;
            if (k == android.view.KeyEvent.KEYCODE_TAB && bottom != null) {
                // Siguiente id después de la ventana activa; si no hay, el menor
                Integer next = null;
                for (Integer id : activeWindowViews.keySet()) {
                    if (top != null && id > top && windowWorkspaces.get(id) == RustBridge.nativeGetWorkspace()
                            && (next == null || id < next)) next = id;
                }
                if (next == null) next = bottom;
                DexAnim.show(activeWindowViews.get(next));
                focusWindow(next);
                return true;
            }
            if (top != null) {
                View win = activeWindowViews.get(top);
                if (k == android.view.KeyEvent.KEYCODE_F4) { closeWindowById(top); return true; }
                if (k == android.view.KeyEvent.KEYCODE_DPAD_LEFT) { snapView(top, win, 0, half, 2); return true; }
                if (k == android.view.KeyEvent.KEYCODE_DPAD_RIGHT) { snapView(top, win, half, half, 3); return true; }
                if (k == android.view.KeyEvent.KEYCODE_DPAD_UP) { toggleMaximize(top, win); return true; }
            }
        }
        return super.dispatchKeyEvent(e);
    }

    private void openDexWindow(String pkg, String title) {
        if (openFreeform(pkg, title, WindowSystem.FLOAT)) return;
        int winId = RustBridge.nativeOpenWindow(pkg, title);
        View win = LayoutInflater.from(this).inflate(R.layout.dex_window_frame, desktopCanvas, false);
        ((TextView) win.findViewById(R.id.dex_win_title)).setText(title + " (Marco DeX)");
        FrameLayout content = win.findViewById(R.id.dex_win_content);
        Button launchBtn = new Button(this);
        launchBtn.setText("Abrir " + title + " en Android");
        launchBtn.setOnClickListener(v -> launchRealAndroidApp(pkg));
        content.addView(launchBtn);
        attachWindowHandlers(winId, win, pkg, title);
        win.setVisibility(View.INVISIBLE);
        DexAnim.show(win);
    }

    private void launchRealAndroidApp(String pkg) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(launch);
        } else {
            Toast.makeText(this, "App no instalada o sin actividad lanzable", Toast.LENGTH_SHORT).show();
        }
    }

    private void attachWindowHandlers(int winId, View win, String pkg, String title) {
        // En Android 10 el recorte a la silueta sólo se puede pedir desde código
        // (android:clipToOutline en XML recién existe desde API 31).
        win.setClipToOutline(true);
        DisplayResolutionManager.ResolutionPreset p = DisplayResolutionManager.PRESETS.get(currentPresetIndex);
        int initW = Math.min((int) (680 * p.virtualScale), desktopCanvas.getWidth() > 0 ? desktopCanvas.getWidth() - 48 : 860);
        int initH = Math.min((int) (420 * p.virtualScale), desktopCanvas.getHeight() > 0 ? desktopCanvas.getHeight() - 48 : 540);
        float initX = dp(16) + (winId * dp(20));
        // Nace por debajo de la tira de gestos del borde superior (24 dp): si no, arrastrar la barra
        // de título desde arriba abriría las notificaciones en vez de mover la ventana.
        float initY = dp(34) + (winId * dp(20));
        win.setX(initX);
        win.setY(initY);
        desktopCanvas.addView(win, new FrameLayout.LayoutParams(Math.max(360, initW), Math.max(260, initH)));

        View pill = LayoutInflater.from(this).inflate(R.layout.dex_taskbar_app_pill, taskbarAppsContainer, false);
        android.graphics.drawable.Drawable appIcon;
        try { appIcon = getPackageManager().getApplicationIcon(pkg); }
        catch (PackageManager.NameNotFoundException x) { appIcon = null; }
        addPill(pill, appIcon, title);
        pill.setOnClickListener(v -> {
            if (DexAnim.isOpen(win) && win.getZ() >= 10f) {
                hideToIcon(win, activeTaskbarPills.get(winId), null);
                RustBridge.nativeSnapWindow(winId, 4);
            } else {
                hideAllOverlays();
                DexAnim.show(win);
                focusWindow(winId);
            }
        });
        pill.setOnLongClickListener(v -> { closeWindowById(winId); return true; });

        View winIcon = win.findViewById(R.id.dex_win_icon);
        if (winIcon instanceof ImageView && appIcon != null) ((ImageView) winIcon).setImageDrawable(appIcon);
        activeWindowViews.put(winId, win);
        activeTaskbarPills.put(winId, pill);
        windowTitles.put(winId, title);
        windowPackages.put(winId, pkg);
        windowWorkspaces.put(winId, RustBridge.nativeGetWorkspace());
        RustBridge.nativeUpdateWindowBounds(winId, (int) initX, (int) initY, Math.max(360, initW), Math.max(260, initH));
        focusWindow(winId);
        win.setOnClickListener(v -> focusWindow(winId));

        View titleBar = win.findViewById(R.id.dex_win_titlebar);
        applyTitlebarGlass(titleBar, true);
        titleBar.setOnTouchListener(new View.OnTouchListener() {
            float offsetX, offsetY, downX, downY, lastX, lastY, vx, vy;
            long lastTap, lastMove;

            @Override public boolean onTouch(View v, MotionEvent e) {
                if (mouseLocked && e.getToolType(0) != MotionEvent.TOOL_TYPE_MOUSE) {
                    return true;
                }
                int[] canvasLoc = new int[2];
                desktopCanvas.getLocationOnScreen(canvasLoc);
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        focusWindow(winId);
                        downX = e.getRawX();
                        downY = e.getRawY();
                        lastX = e.getRawX();
                        lastY = e.getRawY();
                        lastMove = e.getEventTime();
                        vx = vy = 0f;
                        offsetX = (e.getRawX() - canvasLoc[0]) - win.getX();
                        offsetY = (e.getRawY() - canvasLoc[1]) - win.getY();
                        lift(win, true);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        long dt = Math.max(1L, e.getEventTime() - lastMove);
                        vx = 0.7f * vx + 0.3f * ((e.getRawX() - lastX) * 1000f / dt);
                        vy = 0.7f * vy + 0.3f * ((e.getRawY() - lastY) * 1000f / dt);
                        lastX = e.getRawX();
                        lastY = e.getRawY();
                        lastMove = e.getEventTime();
                        float nx = (e.getRawX() - canvasLoc[0]) - offsetX;
                        float ny = (e.getRawY() - canvasLoc[1]) - offsetY;
                        nx = Math.max(0f, Math.min(nx, Math.max(0f, desktopCanvas.getWidth() - win.getWidth())));
                        ny = Math.max(0f, Math.min(ny, Math.max(0f, desktopCanvas.getHeight() - win.getHeight())));
                        DexSpring.stop(win);
                        win.setX(nx);
                        win.setY(ny);
                        showSnapPreview(snapZone(e.getRawX() - canvasLoc[0], e.getRawY() - canvasLoc[1]));
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        showSnapPreview(null);
                        lift(win, false);
                        return true;
                    case MotionEvent.ACTION_UP:
                        showSnapPreview(null);
                        lift(win, false);
                        refreshBackdropSoon();   // el vidrio de los títulos va detrás de la ventana
                        if (Math.hypot(e.getRawX() - downX, e.getRawY() - downY) < 16) {
                            if (e.getEventTime() - lastTap < 300) toggleMaximize(winId, win);
                            lastTap = e.getEventTime();
                            return true;
                        }
                        android.graphics.Rect zone = snapZone(e.getRawX() - canvasLoc[0], e.getRawY() - canvasLoc[1]);
                        if (zone != null) {
                            applyZone(winId, win, zone);
                        } else {
                            // Suelta con inercia: la ventana desliza un poco y se asienta en su sitio.
                            float tx = Math.max(0f, Math.min(win.getX(), Math.max(0f, desktopCanvas.getWidth() - win.getWidth())));
                            float ty = Math.max(0f, Math.min(win.getY(), Math.max(0f, desktopCanvas.getHeight() - win.getHeight())));
                            final int w = win.getWidth(), h = win.getHeight();
                            DexSpring.moveTo(win, tx, ty, vx * 0.22f, vy * 0.22f,
                                    () -> RustBridge.nativeUpdateWindowBounds(winId, (int) tx, (int) ty, w, h));
                        }
                        return true;
                }
                return false;
            }
        });

        win.findViewById(R.id.dex_win_snap_left).setOnClickListener(v -> snapView(winId, win, 0, desktopCanvas.getWidth() / 2, 2));
        win.findViewById(R.id.dex_win_snap_right).setOnClickListener(v -> snapView(winId, win, desktopCanvas.getWidth() / 2, desktopCanvas.getWidth() / 2, 3));
        win.findViewById(R.id.dex_win_maximize).setOnClickListener(v -> toggleMaximize(winId, win));
        addResizeHandle(winId, win);
        for (int id : new int[]{R.id.dex_win_snap_left, R.id.dex_win_snap_right, R.id.dex_win_minimize,
                R.id.dex_win_maximize, R.id.dex_win_close}) DexAnim.icon(win.findViewById(id), false);
        win.findViewById(R.id.dex_win_minimize).setOnClickListener(v -> { hideToIcon(win, activeTaskbarPills.get(winId), null); RustBridge.nativeSnapWindow(winId, 4); });
        win.findViewById(R.id.dex_win_close).setOnClickListener(v -> closeWindowById(winId));
        View pinBtn = win.findViewById(R.id.dex_win_pin);
        if (pinBtn != null) pinBtn.setOnClickListener(v -> togglePin(winId, win));
        // En el DeX del S25 Ultra el ajuste izquierdo/derecho no es un botón del título: vive en el
        // menú del icono de la app. Aquí hace lo mismo, con el icono que ya tiene la ventana.
        if (winIcon != null) winIcon.setOnClickListener(v -> showWindowMenu(winId, win, title));
    }

    /** Zona de ajuste bajo el puntero: borde superior, lados o esquinas. null si no hay ninguna. */
    private android.graphics.Rect snapZone(float x, float y) {
        int w = desktopCanvas.getWidth(), h = desktopCanvas.getHeight(), edge = dp(20), corner = dp(72);
        boolean left = x < edge, right = x > w - edge;
        if (left || right) {
            int l = left ? 0 : w / 2;
            if (y < corner) return new android.graphics.Rect(l, 0, l + w / 2, h / 2);
            if (y > h - corner) return new android.graphics.Rect(l, h / 2, l + w / 2, h);
            return new android.graphics.Rect(l, 0, l + w / 2, h);
        }
        return y < edge ? new android.graphics.Rect(0, 0, w, h) : null;
    }

    private View snapPreview;

    /**
     * Vista previa de ajuste tipo DeX: la guía se desvanece al aparecer y se deforma de una zona
     * a otra con resorte, en lugar de saltar de lado a lado de la pantalla.
     */
    private void showSnapPreview(android.graphics.Rect zone) {
        if (zone == null) {
            if (snapPreview != null) {
                DexSpring.alpha(snapPreview, 0f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
                DexSpring.scale(snapPreview, 0.985f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
            }
            return;
        }
        if (snapPreview == null) {
            snapPreview = new View(this);
            snapPreview.setBackgroundResource(R.drawable.dex_snap_preview);
            snapPreview.setZ(20f);
            snapPreview.setAlpha(0f);
            desktopCanvas.addView(snapPreview, new FrameLayout.LayoutParams(zone.width(), zone.height()));
            snapPreview.setX(zone.left);
            snapPreview.setY(zone.top);
        }
        snapPreview.setVisibility(View.VISIBLE);
        DexSpring.alpha(snapPreview, 1f, DexSpring.SNAP_K, DexSpring.SNAP_Z);
        DexSpring.scale(snapPreview, 1f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
        DexSpring.bounds(snapPreview, zone.left, zone.top, zone.width(), zone.height());
    }

    private void applyZone(int id, View win, android.graphics.Rect zone) {
        focusWindow(id);
        restoreBounds.remove(id);
        if (zone.width() == desktopCanvas.getWidth()) saveBounds(id, win);
        animateWindow(id, win, zone.left, zone.top, zone.width(), zone.height());
    }

    private void snapView(int id, View win, int x, int w, int mode) {
        animateWindow(id, win, x, 0, w, desktopCanvas.getHeight());
        RustBridge.nativeSnapWindow(id, mode);
    }

    private void closeWindowById(int id) {
        View win = activeWindowViews.remove(id);
        View pill = activeTaskbarPills.remove(id);
        windowTitles.remove(id);
        pinnedWindows.remove(id);
        if (focusedWindowId == id) focusedWindowId = -1;
        windowPackages.remove(id);
        windowWorkspaces.remove(id);
        if (win != null) {
            if (win.getVisibility() == View.VISIBLE) {
                lift(win, false);
                hideToIcon(win, pill, () -> desktopCanvas.removeView(win));
            } else desktopCanvas.removeView(win);
        }
        if (pill != null) removePill(pill);
        RustBridge.nativeCloseWindow(id);
        refreshBackdropSoon();
    }

    private void closeFocusedWindow() {
        Integer topId = null; float maxZ = -1f;
        for (Map.Entry<Integer, View> e : activeWindowViews.entrySet()) {
            if (e.getValue().getVisibility() == View.VISIBLE && e.getValue().getZ() > maxZ) {
                maxZ = e.getValue().getZ();
                topId = e.getKey();
            }
        }
        if (topId != null) closeWindowById(topId);
    }

    /** La ventana "se levanta" mientras se arrastra: más sombra y un dedo de escala. */
    private void lift(View win, boolean up) {
        if (win == null) return;
        DexSpring.elevation(win, dp(up ? 22 : 10));
        DexSpring.scale(win, up ? 1.012f : 1f, up ? DexSpring.SNAP_K : DexSpring.BOUNCY_K,
                up ? DexSpring.SNAP_Z : DexSpring.BOUNCY_Z);
    }

    private void focusWindow(int targetId) {
        RustBridge.nativeFocusWindow(targetId);
        int previousFocus = focusedWindowId;
        focusedWindowId = targetId;
        for (Map.Entry<Integer, View> e : activeWindowViews.entrySet()) {
            boolean focused = e.getKey() == targetId;
            boolean pinned = pinnedWindows.contains(e.getKey());
            View win = e.getValue();
            // El testigo de "activa" ya no se deduce de la Z: una ventana fijada manda sin estar activa.
            boolean wasFocused = previousFocus == e.getKey();
            win.setZ(focused ? (pinned ? 44f : 12f) : (pinned ? 30f : 4f));
            View titleBar = win.findViewById(R.id.dex_win_titlebar);
            if (titleBar != null) {
                applyTitlebarGlass(titleBar, focused);
                if (wasFocused != focused) {
                    DexSpring.alpha(titleBar, focused ? 1f : 0.9f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
                }
            }
            if (wasFocused != focused && !DexSpring.isMoving(win)) {
                DexSpring.elevation(win, dp(focused ? 14 : 8));
            }
            View pill = activeTaskbarPills.get(e.getKey());
            if (pill != null) {
                pill.setBackgroundResource(focused ? R.drawable.dex_taskbar_pill_active : R.drawable.dex_taskbar_pill_inactive);
                TextView pillLabel = pill.findViewById(R.id.dex_pill_label);
                if (pillLabel != null && pillLabel.getVisibility() != (focused ? View.VISIBLE : View.GONE)) {
                    // En el DeX real la barra muestra sólo iconos: el nombre aparece en la app activa.
                    pillLabel.setVisibility(focused ? View.VISIBLE : View.GONE);
                    if (focused) { pillLabel.setAlpha(0f); DexSpring.alpha(pillLabel, 1f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z); }
                }
                if (wasFocused != focused) DexAnim.nudge(pill);
            }
        }
    }

    private void toggleMouseLock() {
        mouseLocked = !mouseLocked;
        RustBridge.nativeSetMouseLocked(mouseLocked ? 1 : 0);
        View btn = findViewById(R.id.dex_tray_mouse_lock);
        if (btn != null) btn.setAlpha(mouseLocked ? 0.55f : 1.0f);
        Toast.makeText(this, mouseLocked ? "Solo ratón (bloqueo táctil en barras)" : "Táctil + ratón habilitados", Toast.LENGTH_SHORT).show();
    }

    private void hideAllOverlays() {
        setScrim(false);
        DexAnim.hide(findViewById(R.id.dex_calendar));
        DexAnim.hide(appDrawerModal);
        DexAnim.hide(quickSettingsTray);
        DexAnim.hide(notificationTray);
        DexAnim.hide(contextMenu);
        DexAnim.hide(recentsOverlay);
    }

    private void clampWindowsToCanvas() {
        int maxW = desktopCanvas.getWidth();
        int maxH = desktopCanvas.getHeight();
        if (maxW <= 0 || maxH <= 0) return;
        for (Map.Entry<Integer, View> e : activeWindowViews.entrySet()) {
            View win = e.getValue();
            float nx = Math.max(0f, Math.min(win.getX(), Math.max(0f, maxW - win.getWidth())));
            float ny = Math.max(0f, Math.min(win.getY(), Math.max(0f, maxH - win.getHeight())));
            win.setX(nx);
            win.setY(ny);
            RustBridge.nativeUpdateWindowBounds(e.getKey(), (int) nx, (int) ny, win.getWidth(), win.getHeight());
        }
        RustBridge.nativeClampWindowsToCanvas(maxW, maxH);
    }

    private void minimizeAllWindows() {
        for (Map.Entry<Integer, View> e : activeWindowViews.entrySet()) {
            hideToIcon(e.getValue(), activeTaskbarPills.get(e.getKey()), null);
            RustBridge.nativeSnapWindow(e.getKey(), 4);
        }
    }

    private void updateBattery() {
        android.os.BatteryManager bm = (android.os.BatteryManager) getSystemService(Context.BATTERY_SERVICE);
        if (bm == null) return;
        int pct = bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY);
        ((TextView) findViewById(R.id.dex_tray_battery)).setText(pct + "%");
    }

    private String lastClock = "";

    private void startClockTicker() {
        Runnable r = new Runnable() {
            @Override public void run() {
                String now = new SimpleDateFormat("HH:mm\nd MMM", Locale.getDefault()).format(new Date());
                if (!now.equals(lastClock)) {
                    lastClock = now;
                    trayClock.setText(now);
                    // El minuto nuevo entra con un pequeño salto, como en One UI.
                    if (DexSpring.motionAllowed() && trayClock.getHeight() > 0) {
                        DexSpring.stop(trayClock);
                        trayClock.setAlpha(0.25f);
                        trayClock.setTranslationY(dp(5));
                        DexSpring.alpha(trayClock, 1f, DexSpring.SETTLE_K, DexSpring.SETTLE_Z);
                        DexSpring.translationY(trayClock, 0f, DexSpring.BOUNCY_K, DexSpring.BOUNCY_Z);
                    }
                }
                updateBattery();
                clockHandler.postDelayed(this, 15000);
            }
        };
        clockHandler.post(r);
    }

    @Override
    protected void onDestroy() {
        DexBlur.release();
        super.onDestroy();
        clockHandler.removeCallbacksAndMessages(null);
        revertHandler.removeCallbacks(syncBar);
        if (clipboardManager != null) {
            try { clipboardManager.removePrimaryClipChangedListener(clipListener); } catch (Exception ignored) {}
        }
    }
}
