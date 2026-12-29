package io.github.homelouis.carops;

import android.graphics.Bitmap;

/**
 * Any colour for any car, from two of its pictures. The white and the black car differ only where there is paint, so a colour
 * lies between them, while glass, lamps, shadows and reflections stay as they are.
 */
final class CarPaint {
    private CarPaint() {}

    static boolean own(String colour) { return colour.startsWith("#"); }

    static int rgb(String colour) { return Integer.parseInt(colour.substring(1), 16); }

    static String name(int rgb) { return String.format(java.util.Locale.ROOT, "#%06X", rgb & 0xFFFFFF); }

    /** Paints the white picture, with the black one of the same size as a guide. */
    static void mix(Bitmap white, Bitmap black, int rgb) {
        int w = white.getWidth(), h = white.getHeight(), rows = 32;
        int[] a = new int[w * rows], b = new int[w * rows];
        for (int y = 0; y < h; y += rows) {
            int n = Math.min(rows, h - y);
            white.getPixels(a, 0, w, 0, y, w, n);
            black.getPixels(b, 0, w, 0, y, w, n);
            mix(a, b, a, w * n, rgb, 1);
            white.setPixels(a, 0, w, 0, y, w, n);
        }
    }

    /** light: 1 as in the picture, more for a brighter day. */
    static void mix(int[] white, int[] black, int[] out, int count, int rgb, float light) {
        int r = share(rgb >> 16 & 255, rgb), g = share(rgb >> 8 & 255, rgb), b = share(rgb & 255, rgb), l = Math.round(light * 256);
        for (int i = 0; i < count; i++) {
            int w = white[i], k = black[i];
            if (w >>> 24 == 0) { out[i] = 0; continue; }
            out[i] = w & 0xFF000000 | part(w >> 16 & 255, k >> 16 & 255, r, l) << 16 | part(w >> 8 & 255, k >> 8 & 255, g, l) << 8 | part(w & 255, k & 255, b, l);
        }
    }

    private static int part(int white, int black, int share, int light) {
        int v = (black * 256 + (white - black) * share) * light >> 16;
        return v < 0 ? 0 : Math.min(v, 255);
    }

    /** How far from black to white, of 256. Below zero takes the grey shine off a strong colour, as the rendered red and blue cars have it. */
    private static int share(int part, int rgb) {
        int most = Math.max(rgb >> 16 & 255, Math.max(rgb >> 8 & 255, rgb & 255));
        return Math.round(Math.max(-.12f, (part - .25f * (most - part)) / 255) * 256);
    }

    /** 1 for a white car, 0 for one of a middle or dark colour. Pale paint must not become one bright patch at noon. */
    static float pale(String colour) {
        if (!own(colour)) return colour.equals("white") ? 1 : 0;
        int c = rgb(colour);
        float light = ((c >> 16 & 255) * .3f + (c >> 8 & 255) * .59f + (c & 255) * .11f) / 255;
        return Math.max(0, Math.min(1, (light - .55f) / .35f));
    }
}
