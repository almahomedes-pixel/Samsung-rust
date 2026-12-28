package com.dexrust.desktop;

import android.content.Context;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;

/** Lee resolución y fps del video elegido y comprueba si el teléfono puede decodificarlo. */
final class VideoCheck {
    static String describe(Context context, Uri uri) {
        MediaExtractor extractor = new MediaExtractor();
        try {
            extractor.setDataSource(context, uri, null);
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat f = extractor.getTrackFormat(i);
                String mime = f.getString(MediaFormat.KEY_MIME);
                if (mime == null || !mime.startsWith("video/")) continue;
                int w = f.getInteger(MediaFormat.KEY_WIDTH), h = f.getInteger(MediaFormat.KEY_HEIGHT);
                int fps = fps(f);
                String text = w + "×" + h + (fps > 0 ? " a " + fps + " fps" : "");
                return text + (supported(mime, w, h, fps > 0 ? fps : 30)
                        ? ": compatible con este teléfono."
                        : ": este teléfono no lo soporta; puede verse a saltos o no abrir.");
            }
        } catch (Exception e) {
            return "No se pudieron leer los datos del video.";
        } finally {
            extractor.release();
        }
        return "El archivo no tiene video.";
    }

    private static int fps(MediaFormat f) {
        if (!f.containsKey(MediaFormat.KEY_FRAME_RATE)) return 0;
        try {
            return f.getInteger(MediaFormat.KEY_FRAME_RATE);
        } catch (ClassCastException e) {
            return Math.round(f.getFloat(MediaFormat.KEY_FRAME_RATE));
        }
    }

    private static boolean supported(String mime, int w, int h, int fps) {
        for (MediaCodecInfo codec : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
            if (codec.isEncoder()) continue;
            try {
                MediaCodecInfo.VideoCapabilities video = codec.getCapabilitiesForType(mime).getVideoCapabilities();
                if (video != null && video.areSizeAndRateSupported(w, h, fps)) return true;
            } catch (IllegalArgumentException ignored) {
                // Este decodificador no maneja ese formato
            }
        }
        return false;
    }
}
