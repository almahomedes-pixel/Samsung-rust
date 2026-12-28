package com.dex25.desktop;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Ajustes mínimos del escritorio. Todo lo que hay aquí se aplica de verdad: fondo de cristal, opacidad
 * de los paneles, abrir las apps a pantalla completa y accesos a los permisos que el sistema exige.
 */
public class SettingsActivity extends Activity {

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle("Ajustes DeX");
        final android.content.SharedPreferences p = getSharedPreferences("dex25", MODE_PRIVATE);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding((int) dp(20), (int) dp(18), (int) dp(20), (int) dp(24));
        page.setBackgroundColor(0xFF06090F);
        setContentView(page);

        page.addView(label("DeX " + version(), 24, 0xFFF2F6FC, Typeface.BOLD));
        page.addView(label("Todo en la pantalla del teléfono. No hay monitor de por medio.", 12, 0xFF9FB2CC, 0));
        page.addView(space(16));

        page.addView(row("Cristal esmerilado", "Muestra el escritorio desenfocado detrás de cada panel.",
                switchFor(p, "glass_on", true)));
        page.addView(row("Abrir las apps a pantalla completa",
                "Sin esta opción el cajón abre una ventana del escritorio; con ella abre la app de Android.",
                switchFor(p, "launch_direct", false)));
        page.addView(slider("Opacidad de los paneles", "opacity", 34));

        page.addView(space(14));
        page.addView(label("Permisos que el sistema exige", 13, 0xFFB9CBE4, Typeface.BOLD));
        page.addView(button("Acceso a notificaciones (para el panel)",
                () -> startActivity(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))));
        page.addView(button("Accesibilidad (botones Atrás/Inicio/Recientes y capturas)",
                () -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        page.addView(button("Escribir ajustes de sistema (brillo y rotación)",
                () -> {
                    Intent i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            Uri.parse("package:" + getPackageName()));
                    try { startActivity(i); } catch (Exception ignored) { }
                }));
        page.addView(button("Poner DeX como pantalla de inicio",
                () -> {
                    Intent i = new Intent(Intent.ACTION_MAIN);
                    i.addCategory(Intent.CATEGORY_HOME);
                    i.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                }));
    }

    private Switch switchFor(final android.content.SharedPreferences p, final String key, boolean fallback) {
        Switch sw = new Switch(this);
        sw.setChecked(p.getBoolean(key, fallback));
        sw.setOnCheckedChangeListener((b, checked) -> p.edit().putBoolean(key, checked).apply());
        return sw;
    }

    private LinearLayout row(String title, String hint, Switch sw) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int) dp(14), (int) dp(12), (int) dp(14), (int) dp(12));
        box.setBackgroundResource(R.drawable.dex_card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) dp(10);
        box.setLayoutParams(lp);
        box.addView(label(title, 14, 0xFFEFF4FB, Typeface.BOLD));
        box.addView(label(hint, 11, 0xFF93A4BC, 0));
        sw.setTextColor(0xFFE6EDF2);
        sw.setTextSize(12f);
        box.addView(sw, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    private LinearLayout slider(final String label, final String key, final int fallback) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding((int) dp(14), (int) dp(12), (int) dp(14), (int) dp(12));
        box.setBackgroundResource(R.drawable.dex_card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) dp(10);
        box.setLayoutParams(lp);
        final TextView caption = label(label + " · " + getSharedPreferences("dex25", MODE_PRIVATE)
                .getInt(key, fallback) + "%", 14, 0xFFEFF4FB, Typeface.BOLD);
        box.addView(caption);
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(getSharedPreferences("dex25", MODE_PRIVATE).getInt(key, fallback));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                caption.setText(label + " · " + progress + "%");
                getSharedPreferences("dex25", MODE_PRIVATE).edit().putInt(key, progress).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        box.addView(sb, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) dp(44)));
        return box;
    }

    private LinearLayout button(String text, final Runnable onClick) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.dex_hot);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding((int) dp(14), (int) dp(12), (int) dp(14), (int) dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) dp(8);
        box.setLayoutParams(lp);
        box.addView(label(text, 13, 0xFFDCE7F7, 0));
        box.setOnClickListener(v -> {
            try { onClick.run(); } catch (Exception ignored) { }
        });
        return box;
    }

    private TextView label(String value, int size, int color, int style) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (style != 0) t.setTypeface(null, style);
        return t;
    }

    private View space(int dpValue) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, (int) dp(dpValue)));
        return v;
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }

    private String version() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "1.0";
        }
    }
}
