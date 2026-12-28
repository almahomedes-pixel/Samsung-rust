package com.dexrust.desktop;

import android.content.Context;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.view.Display;

/**
 * Localiza la pantalla conectada por HDMI o USB-C.
 *
 * Hay que ser honesto con esto: Samsung DeX es una función del sistema (la lanza el servicio
 * {@code com.samsung.desktop.knoxagent} y exige permisos de plataforma), así que una app de
 * terceros NO puede "entrar en DeX" ni hacer que el móvil saque el escritorio oficial por el
 * adaptador. Lo que sí permite Android 10, y lo que hace DeXRust, es pintar su propio escritorio
 * en el monitor externo con {@link android.app.Presentation}: la pantalla del móvil sigue libre
 * para usar otras apps y el monitor muestra el escritorio, igual que hace DeX de verdad.
 *
 * Limitaciones reales de esta vía, para no prometer lo que no es:
 * <ul>
 *   <li>El monitor externo no recibe entrada de ratón/teclado del sistema hacia otras apps: son
 *       eventos de la pantalla donde están conectados. Con un teclado y un ratón Bluetooth ambos
 *       trabajan en el escritorio del monitor.</li>
 *   <li>Las ventanas que se ven son las del propio DeXRust (marcos internos + contenido que
 *       produce el núcleo Rust), no capturas de las apps de Android: un app de terceros no puede
 *       dibujar otras apps encima.</li>
 *   <li>El desenfoque de {@link DexBlur} no se usa aquí: su mapa de fondo está capturado en las
 *       coordenadas de la pantalla del teléfono y no tiene sentido en otra resolución.</li>
 * </ul>
 */
final class DexDisplays {

    private DexDisplays() {}

    /** Primera pantalla presentación (HDMI/USB-C/mirror de escritorio) distinta del teléfono. */
    static Display pickExternal(Context c) {
        DisplayManager dm = manager(c);
        if (dm == null) return null;
        Display[] displays = dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        if (displays == null) return null;
        Display best = null;
        for (Display d : displays) {
            if (d == null || d.getDisplayId() == Display.DEFAULT_DISPLAY) continue;
            if ((d.getFlags() & Display.FLAG_PRESENTATION) == 0) continue;
            if (best == null || area(d) > area(best)) best = d;   // si hay varias, la más grande
        }
        return best;
    }

    /** Cuántas hay conectadas ahora mismo, para escribirlo en Ajustes. */
    static int countExternal(Context c) {
        DisplayManager dm = manager(c);
        if (dm == null) return 0;
        int n = 0;
        Display[] displays = dm.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION);
        if (displays != null) {
            for (Display d : displays) {
                if (d != null && d.getDisplayId() != Display.DEFAULT_DISPLAY
                        && (d.getFlags() & Display.FLAG_PRESENTATION) != 0) n++;
            }
        }
        return n;
    }

    /** "HDMI 1920×1080 · 30" o cadena vacía si no hay nada. */
    static String describe(Context c, Display d) {
        if (d == null) return "";
        Point p = new Point();
        try {
            d.getRealSize(p);
        } catch (Exception ignored) {
            p.set(0, 0);
        }
        String name = d.getName();
        if (name != null && name.length() > 18) name = name.substring(0, 18) + "…";
        return (name == null || name.isEmpty() ? "Pantalla " + d.getDisplayId() : name)
                + " · " + p.x + "×" + p.y;
    }

    private static DisplayManager manager(Context c) {
        if (c == null) return null;
        Object o = c.getSystemService(Context.DISPLAY_SERVICE);
        return o instanceof DisplayManager ? (DisplayManager) o : null;
    }

    private static long area(Display d) {
        Point p = new Point();
        try {
            d.getRealSize(p);
        } catch (Exception ignored) {
            return 0L;
        }
        return (long) p.x * (long) p.y;
    }
}
