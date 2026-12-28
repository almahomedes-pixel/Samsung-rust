package com.dexrust.desktop;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;

/**
 * Arranque del escritorio: fondo AMOLED, halo azul del DeX del S25 Ultra, el anillo trazándose
 * y el nombre entrando letra a letra con rebote. Dura poco y cede el paso con un fundido cruzado.
 */
public class SplashIntroActivity extends Activity {
    private static final long TOTAL = 2350L;      // antes eran 5 s de espera innecesaria
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long startedAt;
    private boolean launched = false;
    private IntroView introView;

    /** Seña visible de la compilación: sin esto no hay forma de saber si el APK instalado es el nuevo. */
    private static String introTag = "Escritorio Samsung DeX";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            introTag = "Escritorio Samsung DeX · " + getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
        }
        // La intro sale en la orientación que el usuario eligió para el escritorio del teléfono.
        setRequestedOrientation(getSharedPreferences("dex_wall", MODE_PRIVATE)
                .getBoolean(SettingsActivity.KEY_PORTRAIT, false)
                ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
        getWindow().requestFeature(Window.FEATURE_NO_TITLE);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().setStatusBarColor(0xFF000000);
        getWindow().setNavigationBarColor(0xFF000000);
        introView = new IntroView();
        setContentView(introView);
        startedAt = System.currentTimeMillis();
        handler.post(frame);
        handler.postDelayed(this::openDesktop, TOTAL);
    }

    /** Se puede saltar tocando la pantalla. */
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN && !launched) {
            openDesktop();
            return true;
        }
        return super.onTouchEvent(event);
    }

    private void openDesktop() {
        if (isFinishing() || launched) return;
        launched = true;
        handler.removeCallbacks(frame);
        if (introView != null) introView.stop();
        // Sale con un fundido suave en lugar del corte brusco de antes.
        introView.animate().alpha(0f).setDuration(260).start();
        startActivity(new Intent(this, DesktopActivity.class));
        overridePendingTransition(R.anim.dex_fade_in, R.anim.dex_fade_out);
        handler.postDelayed(this::finish, 240);
    }

    private final Runnable frame = new Runnable() {
        @Override public void run() {
            if (introView != null && !launched && !isFinishing()) {
                introView.invalidate();
                handler.postDelayed(this, 16);
            }
        }
    };

    @Override protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        introView = null;
        super.onDestroy();
    }

    private static float clamp01(float x) { return x < 0f ? 0f : (x > 1f ? 1f : x); }

    /** Curva con rebote corto, parecida a la del lanzador real. */
    private static float springy(float x) {
        x = clamp01(x);
        return 1f - (float) Math.pow(1f - x, 3) * (float) Math.cos(x * 7.2) ;
    }

    private static float easeOut(float x) {
        x = clamp01(x);
        return 1f - (float) Math.pow(1f - x, 4);
    }

    private class IntroView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] sx = new float[46];
        private final float[] sy = new float[46];
        private final float[] sr = new float[46];
        private final RectF ring = new RectF();
        private boolean fading;

        IntroView() {
            super(SplashIntroActivity.this);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            java.util.Random random = new java.util.Random(23);
            for (int i = 0; i < sx.length; i++) {
                sx[i] = random.nextFloat();
                sy[i] = random.nextFloat();
                sr[i] = 0.5f + random.nextFloat() * 1.0f;
            }
            setBackgroundColor(0xFF000000);
        }

        void stop() { fading = true; }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth(), h = getHeight();
            long t = System.currentTimeMillis() - startedAt;
            canvas.drawColor(0xFF000000);

            // Estrellas: muy tenues y con deriva lenta.
            for (int i = 0; i < sx.length; i++) {
                float tw = 0.5f + 0.5f * (float) Math.sin(t / 900.0 + i);
                int a = (int) (10 + 26 * tw);
                paint.setColor((a << 24) | 0x00FFFFFF);
                float drift = (t / 26000f) * (0.2f + (i % 5) * 0.1f);
                float x = (sx[i] + drift) % 1f;
                canvas.drawCircle(x * w, sy[i] * h, sr[i], paint);
            }

            float cx = w / 2f, cy = h / 2f;
            float radius = Math.min(w, h) * 0.19f;

            // Halo azul del DeX, que respira mientras carga.
            float glow = easeOut(t / 900f) * (0.82f + 0.18f * (float) Math.sin(t / 620.0));
            paint.setStyle(Paint.Style.FILL);
            android.graphics.RadialGradient halo = new android.graphics.RadialGradient(cx, cy, radius * 3.1f,
                    new int[]{argb((int) (120 * glow), 0xFF4D8DFF), argb((int) (46 * glow), 0xFF1F5FE0), 0x00000000},
                    null, android.graphics.Shader.TileMode.CLAMP);
            paint.setShader(halo);
            canvas.drawCircle(cx, cy, radius * 3.1f, paint);
            paint.setShader(null);

            // Anillo que se traza de menos a más.
            float sweep = easeOut((t - 120f) / 1050f) * 360f;
            int ringAlpha = 90 + (int) (165 * easeOut(t / 700f));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(2f, radius * 0.055f));
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(argb(ringAlpha, 0xFF7FB2FF));
            float rr = radius * 1.18f;
            ring.set(cx - rr, cy - rr, cx + rr, cy + rr);
            canvas.drawArc(ring, -90f, sweep, false, paint);

            // Punto que recorre el anillo mientras se dibuja.
            if (sweep > 0f && sweep < 360f) {
                double ang = Math.toRadians(-90f + sweep);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(argb(220, 0xFFE8F2FF));
                canvas.drawCircle((float) (cx + rr * Math.cos(ang)), (float) (cy + rr * Math.sin(ang)),
                        Math.max(3f, radius * 0.07f), paint);
            }

            // Wordmark: letra a letra, subiendo con rebote.
            String[] letters = {"D", "e", "x", "R", "u", "s", "t"};
            paint.setStyle(Paint.Style.FILL);
            paint.setStrokeWidth(0f);
            paint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
            paint.setTextAlign(Paint.Align.CENTER);
            float textPx = Math.min(w * 0.13f, h * 0.13f);
            paint.setTextSize(textPx);
            float total = 0f;
            for (String l : letters) total += paint.measureText(l);
            float x = cx - total / 2f;
            float baseline = cy + textPx * 0.36f;
            for (int i = 0; i < letters.length; i++) {
                float p = springy((t - (420f + i * 82f)) / 460f);
                float a = clamp01((t - (420f + i * 82f)) / 300f);
                paint.setColor(argb((int) (255 * a), i < 3 ? 0xFFFFFFFF : 0xFFB9D4FF));
                float lw = paint.measureText(letters[i]);
                canvas.save();
                canvas.translate(x + lw / 2f, baseline + (1f - p) * textPx * 0.5f);
                canvas.drawText(letters[i], 0f, 0f, paint);
                canvas.restore();
                x += lw;
            }

            // Subtítulo, solo cuando el nombre ya está armado.
            float sub = clamp01((t - 1150f) / 500f);
            if (sub > 0f) {
                paint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
                paint.setTextSize(Math.max(11f, textPx * 0.24f));
                paint.setColor(argb((int) (180 * sub), 0xFF8FA9C8));
                canvas.drawText(introTag, cx, baseline + textPx * 0.62f, paint);
            }
            if (!fading) {
                // Barra de progreso fina estilo One UI, cerca de la barra de tareas.
                float prog = easeOut((t - 260f) / (TOTAL - 460f));
                paint.setColor(argb(70, 0xFF4D8DFF));
                canvas.drawRoundRect(cx - w * 0.16f, h - dp(26), cx + w * 0.16f, h - dp(23),
                        dp(2), dp(2), paint);
                paint.setColor(argb(220, 0xFF7FB2FF));
                canvas.drawRoundRect(cx - w * 0.16f, h - dp(26), cx - w * 0.16f + w * 0.32f * prog, h - dp(23),
                        dp(2), dp(2), paint);
            }
        }

        private int argb(int a, int rgb) { return (Math.max(0, Math.min(255, a)) << 24) | (rgb & 0x00FFFFFF); }
        private float dp(float v) { return v * getResources().getDisplayMetrics().density; }
    }
}
