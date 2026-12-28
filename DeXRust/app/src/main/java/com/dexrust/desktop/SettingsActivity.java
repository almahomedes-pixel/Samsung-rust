package com.dexrust.desktop;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Display;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** DeXRust settings, styled as Crystal Liquid Glass and compatible with API 29. */
public class SettingsActivity extends Activity {
    static final String KEY_BAR = "bar_alpha";
    static final String KEY_EXTERNAL = "external_desktop";
    static final int DEFAULT_BAR = 50;
    private static final int PHOTO = 1, VIDEO = 2;
    private TextView wallpaperState;
    private LinearLayout page;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(20), dp(20), dp(28)); page.setBackgroundColor(0xFF050608);
        TextView title = text("DeXRust", 28, 0xFFF2F5F7); title.setTypeface(null, 1); page.addView(title);
        page.addView(text("Ajustes del escritorio", 13, 0xFF9BAAB5));

        LinearLayout popupGlass = card("Menú al mantener presionada la pantalla");
        popupGlass.addView(text("Personalizá la ventanita emergente del escritorio con transparencia y efecto cristal.", 12, 0xFFABB7C2));
        Switch popupEnabled = new Switch(this); popupEnabled.setText("Liquid Glass en menú emergente");
        popupEnabled.setTextColor(0xFFE6EDF2); popupEnabled.setTextSize(14);
        popupEnabled.setChecked(prefs().getBoolean("glass_home_popup", true));
        popupGlass.addView(popupEnabled, matchWrap());
        popupEnabled.setOnCheckedChangeListener((button, checked) -> prefs().edit().putBoolean("glass_home_popup", checked).apply());
        addSlider(popupGlass, "Transparencia del menú emergente", "glass_home_popup_opacity", prefs().getInt("glass_home_popup_opacity", 38));

        LinearLayout android12Glass = card("Liquid Glass · Android 12+");
        android12Glass.addView(text("Perfil cristal moderno: capas más limpias, transparencia suave, bordes delicados y animación ligera. En Android 10 usa una versión compatible; en Android 12+ activa el estilo avanzado sin exigir APIs nuevas.", 12, 0xFFABB7C2));
        Switch modernGlass = new Switch(this); modernGlass.setText("Activar estilo Liquid Glass moderno");
        modernGlass.setTextColor(0xFFE6EDF2); modernGlass.setTextSize(14);
        modernGlass.setChecked(prefs().getBoolean("glass_modern_profile", true));
        android12Glass.addView(modernGlass, matchWrap());
        modernGlass.setOnCheckedChangeListener((button, checked) -> prefs().edit().putBoolean("glass_modern_profile", checked).apply());

        LinearLayout glass = card("Liquid Glass · Crystal");
        glass.addView(text("Cristal claro, reflejos blancos y superficies translúcidas.", 12, 0xFFABB7C2));
        Switch enabled = new Switch(this); enabled.setText("Activar Liquid Glass");
        enabled.setTextColor(0xFFE6EDF2); enabled.setTextSize(14);
        enabled.setChecked(prefs().getBoolean(LiquidGlassStyle.KEY_ENABLED, true));
        glass.addView(enabled, matchWrap());
        addSlider(glass, "Ajustes rápidos", LiquidGlassStyle.KEY_QUICK, 42);
        addSlider(glass, "Aplicaciones abiertas", LiquidGlassStyle.KEY_RECENTS, 34);
        addSlider(glass, "Panel de hora y calendario", LiquidGlassStyle.KEY_CLOCK, 38);
        addSlider(glass, "Menú de aplicaciones", LiquidGlassStyle.KEY_APPS, 36);
        addSlider(glass, "Notificaciones", LiquidGlassStyle.KEY_NOTIFICATIONS, 38);
        glass.addView(text("Menor porcentaje = más transparente. Los cambios se aplican al volver al escritorio.", 11, 0xFF9AAAB6));
        enabled.setOnCheckedChangeListener((button, checked) -> prefs().edit().putBoolean(LiquidGlassStyle.KEY_ENABLED, checked).apply());

        LinearLayout external = card("Pantalla externa (HDMI / USB-C)");
        external.addView(text("Una app de terceros no puede lanzar el DeX oficial: eso es función del sistema. Lo que Android 10 sí permite, y es el mismo mecanismo que usa DeX por dentro, es pintar el escritorio de DeXRust en el monitor conectado con una Presentation: el teléfono queda libre para usar otras apps.", 12, 0xFFABB7C2));
        Switch externalOn = new Switch(this); externalOn.setText("Mostrar el escritorio en la pantalla externa");
        externalOn.setTextColor(0xFFE6EDF2); externalOn.setTextSize(14);
        externalOn.setChecked(prefs().getBoolean(KEY_EXTERNAL, true));
        external.addView(externalOn, matchWrap());
        externalOn.setOnCheckedChangeListener((button, checked) -> prefs().edit().putBoolean(KEY_EXTERNAL, checked).apply());
        int detected = DexDisplays.countExternal(this);
        external.addView(text(detected == 0
                ? "Ahora mismo no hay ningún monitor detectado. Conéctalo por HDMI o USB-C y vuelve a entrar aquí."
                : detected + " pantalla(s) de presentación detectada(s).", 11, 0xFF9AAAB6));

        LinearLayout windows = card("Sistema de ventanas emergentes");
        windows.addView(text("Elegí cómo abrir las aplicaciones desde el escritorio.", 12, 0xFFABB7C2));
        android.widget.RadioGroup windowMode = new android.widget.RadioGroup(this);
        windowMode.setOrientation(android.widget.RadioGroup.VERTICAL);
        android.widget.RadioButton androidWindows = new android.widget.RadioButton(this);
        androidWindows.setId(1001); androidWindows.setText("Ventanas emergentes del teléfono (Android)");
        androidWindows.setTextColor(0xFFE6EDF2); androidWindows.setButtonTintList(android.content.res.ColorStateList.valueOf(0xFF6BA9FF));
        android.widget.RadioButton launcherWindows = new android.widget.RadioButton(this);
        launcherWindows.setId(1002); launcherWindows.setText("Ventanas propias de DeXRust (launcher)");
        launcherWindows.setTextColor(0xFFE6EDF2); launcherWindows.setButtonTintList(android.content.res.ColorStateList.valueOf(0xFF6BA9FF));
        windowMode.addView(androidWindows, matchWrap()); windowMode.addView(launcherWindows, matchWrap());
        windowMode.check(prefs().getBoolean("use_launcher_windows", false) ? 1002 : 1001);
        windowMode.setOnCheckedChangeListener((group, checkedId) -> prefs().edit().putBoolean("use_launcher_windows", checkedId == 1002).apply());
        windows.addView(windowMode, matchWrap());
        windows.addView(text("Android: intenta abrir apps en ventanas del sistema si el teléfono lo admite. DeXRust: usa los marcos internos del escritorio.", 11, 0xFF9AAAB6));

        LinearLayout wall = card("Fondo de pantalla");
        wallpaperState = text("", 13, 0xFF587181); wall.addView(wallpaperState);
        button(wall, "Elegir foto (hasta 4K)", () -> pick("image/*", PHOTO));
        button(wall, "Elegir video (4K / 120 fps, en bucle y sin sonido)", () -> pick("video/*", VIDEO));
        button(wall, "Volver al fondo original", () -> save("", ""));

        LinearLayout taskbar = card("Barra de tareas");
        addSlider(taskbar, "Opacidad de la barra", KEY_BAR, prefs().getInt(KEY_BAR, DEFAULT_BAR));
        LinearLayout screen = card("Pantalla");
        Display.Mode best = DisplayHz.best(this);
        screen.addView(text("Máximo de esta pantalla: " + best.getPhysicalWidth() + "×" + best.getPhysicalHeight()
                + " a " + Math.round(best.getRefreshRate()) + " Hz", 12, 0xFF617A88));
        button(screen, "Ajustes de pantalla de Android", () -> open(new Intent(Settings.ACTION_DISPLAY_SETTINGS)));
        LinearLayout system = card("Permisos y sistema");
        button(system, "Accesibilidad (atajos y barra)", () -> open(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        button(system, "Acceso a notificaciones", () -> open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
        button(system, "Permiso para cambiar el brillo", () -> open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + getPackageName()))));
        button(system, "Elegir launcher predeterminado", () -> open(new Intent(Settings.ACTION_HOME_SETTINGS)));
        button(system, "Ajustes de Android", () -> open(new Intent(Settings.ACTION_SETTINGS)));

        ScrollView scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(0xFF050608);
        scroll.addView(page); setContentView(scroll); DisplayHz.useHighest(this); showWallpaperState();
    }

    private SharedPreferences prefs() { return getSharedPreferences("dex_wall", MODE_PRIVATE); }
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
    private LinearLayout.LayoutParams matchWrap() { return new LinearLayout.LayoutParams(-1, -2); }
    private GradientDrawable pageBackground() {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF050608, 0xFF101318, 0xFF080A0D});
    }
    private TextView text(String value, int size, int color) {
        TextView v = new TextView(this); v.setText(value); v.setTextSize(size); v.setTextColor(color);
        v.setPadding(0, dp(4), 0, dp(7)); return v;
    }
    private LinearLayout card(String title) {
        LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(17), dp(14), dp(17), dp(14)); box.setBackground(LiquidGlassStyle.panel(43, true, getResources().getDisplayMetrics().density)); box.setElevation(dp(7));
        TextView heading = text(title, 16, 0xFFF0F4F7); heading.setTypeface(null, 1); box.addView(heading);
        LinearLayout.LayoutParams lp = matchWrap(); lp.topMargin = dp(14); page.addView(box, lp); return box;
    }
    private void addSlider(LinearLayout box, String label, String key, int fallback) {
        int initial = prefs().getInt(key, fallback);
        LinearLayout row = new LinearLayout(this); row.setOrientation(LinearLayout.VERTICAL); row.setPadding(0, dp(5), 0, dp(5));
        LinearLayout line = new LinearLayout(this); line.setGravity(Gravity.CENTER_VERTICAL);
        TextView name = text(label, 13, 0xFFD4DEE6); name.setPadding(0, 0, dp(8), 0);
        line.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        TextView value = text(initial + "%", 12, 0xFF9EB6C8); value.setGravity(Gravity.END); line.addView(value); row.addView(line);
        SeekBar seek = new SeekBar(this); seek.setMax(100); seek.setProgress(initial);
        seek.setProgressTintList(android.content.res.ColorStateList.valueOf(0xFF70AEBB));
        seek.setThumbTintList(android.content.res.ColorStateList.valueOf(0xFF477F91));
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { value.setText(p + "%"); prefs().edit().putInt(key, p).apply(); }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
        row.addView(seek); box.addView(row, matchWrap());
    }
    private void button(LinearLayout box, String label, Runnable action) {
        Button b = new Button(this); b.setText(label); b.setAllCaps(false); b.setTextColor(0xFFE6EDF2); b.setTextSize(13);
        b.setGravity(Gravity.CENTER_VERTICAL); b.setPadding(dp(14), 0, dp(14), 0);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xB0232A32, 0x66202A35});
        bg.setCornerRadius(dp(15)); bg.setStroke(dp(1), 0x884B5968); b.setBackground(bg); b.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(46)); lp.bottomMargin = dp(6); box.addView(b, lp);
    }
    private void open(Intent intent) { try { startActivity(intent); } catch (Exception e) { Toast.makeText(this, "Este teléfono no tiene esa pantalla", Toast.LENGTH_SHORT).show(); } }
    private void pick(String type, int request) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType(type);
        try { startActivityForResult(i, request); } catch (Exception e) { Toast.makeText(this, "No hay selector de archivos", Toast.LENGTH_SHORT).show(); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data); if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData(); try { getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION); } catch (SecurityException ignored) {}
        save(request == VIDEO ? "video" : "photo", uri.toString());
    }
    private void save(String type, String uri) { prefs().edit().putString("type", type).putString("uri", uri).apply(); showWallpaperState(); Toast.makeText(this, "Fondo guardado", Toast.LENGTH_SHORT).show(); }
    private void showWallpaperState() {
        String type = prefs().getString("type", "");
        if (type.equals("video")) wallpaperState.setText("Video " + VideoCheck.describe(this, Uri.parse(prefs().getString("uri", ""))));
        else wallpaperState.setText(type.equals("photo") ? "Foto elegida" : "Fondo original");
    }
}
