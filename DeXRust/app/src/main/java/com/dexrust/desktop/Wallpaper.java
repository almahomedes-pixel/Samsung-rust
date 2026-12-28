package com.dexrust.desktop;

import android.app.Activity;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.graphics.SurfaceTexture;
import android.media.MediaPlayer;
import android.net.Uri;
import android.view.Surface;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.Toast;

/** Fondo de foto o video detrás del escritorio. */
final class Wallpaper {
    private final Activity activity;
    private final ViewGroup root;
    private View view;
    private MediaPlayer player;
    private String current = "";

    Wallpaper(Activity activity, ViewGroup root) {
        this.activity = activity;
        this.root = root;
    }

    void apply() {
        android.content.SharedPreferences sp = activity.getSharedPreferences("dex_wall", Activity.MODE_PRIVATE);
        String type = sp.getString("type", ""), uri = sp.getString("uri", "");
        String wanted = type + uri;
        if (wanted.equals(current)) {
            if (player != null) player.start();
            return;
        }
        clear();
        current = wanted;
        if (type.equals("photo")) photo(Uri.parse(uri));
        else if (type.equals("video")) video(Uri.parse(uri));
    }

    void pause() {
        if (player != null && player.isPlaying()) player.pause();
    }

    void clear() {
        release();
        if (view != null) root.removeView(view);
        view = null;
        current = "";
    }

    private void release() {
        if (player != null) player.release();
        player = null;
    }

    private void add(View v) {
        view = v;
        root.addView(v, 0, new ViewGroup.LayoutParams(-1, -1));
    }

    private void photo(Uri uri) {
        try {
            ImageView image = new ImageView(activity);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            image.setImageBitmap(ImageDecoder.decodeBitmap(
                    ImageDecoder.createSource(activity.getContentResolver(), uri), (decoder, info, source) -> {
                        int side = Math.max(info.getSize().getWidth(), info.getSize().getHeight());
                        // Hasta 4K (3840 px en el lado mayor) sin superar la memoria del teléfono
                        if (side > 3840) {
                            float k = 3840f / side;
                            decoder.setTargetSize(Math.round(info.getSize().getWidth() * k),
                                    Math.round(info.getSize().getHeight() * k));
                        }
                    }));
            add(image);
        } catch (Exception e) {
            fail("No se pudo abrir la foto");
        }
    }

    private void video(Uri uri) {
        TextureView texture = new TextureView(activity);
        texture.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
            @Override public void onSurfaceTextureAvailable(SurfaceTexture st, int w, int h) {
                release();
                try {
                    player = new MediaPlayer();
                    player.setDataSource(activity, uri);
                    player.setSurface(new Surface(st));
                    player.setLooping(true);
                    player.setVolume(0f, 0f);
                    player.setOnVideoSizeChangedListener((p, vw, vh) -> crop(texture, vw, vh));
                    player.setOnPreparedListener(MediaPlayer::start);
                    player.setOnErrorListener((p, what, extra) -> {
                        fail("El teléfono no puede reproducir este video");
                        return true;
                    });
                    player.prepareAsync();
                } catch (Exception e) {
                    fail("No se pudo abrir el video");
                }
            }
            @Override public void onSurfaceTextureSizeChanged(SurfaceTexture st, int w, int h) {
                if (player != null) crop(texture, player.getVideoWidth(), player.getVideoHeight());
            }
            @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture st) {
                release();
                return true;
            }
            @Override public void onSurfaceTextureUpdated(SurfaceTexture st) {}
        });
        add(texture);
    }

    /** Llena la pantalla sin deformar el video. */
    private void crop(TextureView t, int vw, int vh) {
        float w = t.getWidth(), h = t.getHeight();
        if (vw <= 0 || vh <= 0 || w <= 0 || h <= 0) return;
        float scale = Math.max(w / vw, h / vh);
        Matrix matrix = new Matrix();
        matrix.setScale(vw * scale / w, vh * scale / h, w / 2f, h / 2f);
        t.setTransform(matrix);
    }

    private void fail(String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
