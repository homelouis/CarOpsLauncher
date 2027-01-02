package io.github.homelouis.carops;

import android.content.res.AssetManager;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/**
 * The picture sheets of the cars. A car has the same outline and shadow in every colour, so only the grey sheet holds the
 * transparency. The white and the black sheet hold colour alone and borrow it here, which makes the app a fifth smaller.
 */
final class CarSheet {
    private CarSheet() {}

    /** A whole WebP file with transparency, for a name such as "civic-white.webp". */
    static byte[] read(AssetManager assets, String file) throws IOException {
        byte[] own = all(assets, file);
        int dash = file.lastIndexOf('-') + 1;
        String colour = file.substring(dash);
        if (!colour.equals("white.webp") && !colour.equals("black.webp") || chunk(own, "VP8X") >= 0) return own;
        byte[] grey = all(assets, file.substring(0, dash) + "grey.webp");
        int head = chunk(grey, "VP8X"), alpha = chunk(grey, "ALPH"), paint = chunk(own, "VP8 ");
        if (head < 0 || alpha < 0 || paint < 0) throw new IOException("no transparency for " + file);
        int a = size(grey, head), b = size(grey, alpha), c = size(own, paint), total = 12 + a + b + c;
        byte[] out = new byte[total];
        System.arraycopy(grey, 0, out, 0, 12);
        for (int i = 0; i < 4; i++) out[4 + i] = (byte) (total - 8 >> 8 * i);
        System.arraycopy(grey, head, out, 12, a);
        System.arraycopy(grey, alpha, out, 12 + a, b);
        System.arraycopy(own, paint, out, 12 + a + b, c);
        return out;
    }

    /** Where the part with this name starts, or -1. */
    private static int chunk(byte[] f, String name) {
        byte[] n = name.getBytes(StandardCharsets.US_ASCII);
        for (int i = 12; i + 8 <= f.length; i += size(f, i))
            if (f[i] == n[0] && f[i + 1] == n[1] && f[i + 2] == n[2] && f[i + 3] == n[3]) return i;
        return -1;
    }

    /** The length of a part with its name and its padding, never beyond the end of the file. */
    private static int size(byte[] f, int at) {
        long n = (f[at + 4] & 255L) | (f[at + 5] & 255L) << 8 | (f[at + 6] & 255L) << 16 | (f[at + 7] & 255L) << 24;
        return (int) Math.min(8 + n + (n & 1), f.length - at);
    }

    private static byte[] all(AssetManager assets, String file) throws IOException {
        try (InputStream in = assets.open("scene/" + file)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream(Math.max(8192, in.available()));
            byte[] b = new byte[16384];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            return out.toByteArray();
        }
    }
}
