package io.github.homelouis.carops;

import android.graphics.Bitmap;

/**
 * Any colour for any car, from two of its pictures. The white and the black car differ only where there is paint, so a colour
 * lies between them, while glass, lamps, shadows and reflections stay as they are.
 */
final class CarPaint {
    private CarPaint() {}

    /**
     * The red and the blue car, made from the grey one: how much of its paint each colour channel keeps, of 256. Grey is metallic paint
     * as these are, so its shine is right. Measured from rendered red and blue cars.
     */
    private static final int[] RED = {426, -61, -61}, BLUE = {-63, 77, 281};

    /** The shares of a colour that is made from the grey car, or null if it has a picture of its own. */
    static int[] metallic(String colour) { return colour.equals("red") ? RED : colour.equals("blue") ? BLUE : null; }

    static boolean own(String colour) { return colour.startsWith("#"); }

    static int rgb(String colour) { return Integer.parseInt(colour.substring(1), 16); }

    static String name(int rgb) { return String.format(java.util.Locale.ROOT, "#%06X", rgb & 0xFFFFFF); }

    static void mix(Bitmap white, Bitmap black, int rgb) {
        mix(white, black, new int[] {share(rgb >> 16 & 255, rgb), share(rgb >> 8 & 255, rgb), share(rgb & 255, rgb)});
    }

    /** Paints the first picture, white or grey, with the black one of the same size as a guide. */
    static void mix(Bitmap white, Bitmap black, int[] shares) {
        int w = white.getWidth(), h = white.getHeight(), rows = 32;
        int[] a = new int[w * rows], b = new int[w * rows];
        for (int y = 0; y < h; y += rows) {
            int n = Math.min(rows, h - y);
            white.getPixels(a, 0, w, 0, y, w, n);
            black.getPixels(b, 0, w, 0, y, w, n);
            mix(a, b, a, w * n, shares, 1);
            white.setPixels(a, 0, w, 0, y, w, n);
        }
    }

    /** light: 1 as in the picture, more for a brighter day. */
    static void mix(int[] white, int[] black, int[] out, int count, int rgb, float light) {
        mix(white, black, out, count, new int[] {share(rgb >> 16 & 255, rgb), share(rgb >> 8 & 255, rgb), share(rgb & 255, rgb)}, light);
    }

    private static void mix(int[] white, int[] black, int[] out, int count, int[] shares, float light) {
        int r = shares[0], g = shares[1], b = shares[2], l = Math.round(light * 256);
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
