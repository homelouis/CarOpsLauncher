package io.github.homelouis.carops;

import android.content.SharedPreferences;
import android.location.Location;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/** Current weather from Open-Meteo. Sends only a position rounded to about one kilometre. */
final class Weather {
    static final long FRESH_MS = 30 * 60_000L, KEEP_MS = 3 * 3600_000L;

    /** True while the last reading is recent and was taken within about 20 km. */
    static boolean fresh(SharedPreferences prefs, Location at) {
        float[] d = new float[1];
        Location.distanceBetween(prefs.getFloat("wxLat", 0), prefs.getFloat("wxLon", 0), at.getLatitude(), at.getLongitude(), d);
        return d[0] < 20_000 && Math.abs(System.currentTimeMillis() - prefs.getLong("wxTime", 0)) < FRESH_MS;
    }

    /** Blocking: call it off the main thread. */
    static void fetch(SharedPreferences prefs, Location at) throws Exception {
        JSONObject o = new JSONObject(get(String.format(Locale.US, "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                + "&current=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=1",
                at.getLatitude(), at.getLongitude()), 65_536));
        JSONObject now = o.getJSONObject("current"), day = o.getJSONObject("daily");
        prefs.edit().putInt("wxTemp", (int) Math.round(now.getDouble("temperature_2m")))
                .putInt("wxCode", now.getInt("weather_code"))
                .putInt("wxMax", (int) Math.round(day.getJSONArray("temperature_2m_max").getDouble(0)))
                .putInt("wxMin", (int) Math.round(day.getJSONArray("temperature_2m_min").getDouble(0)))
                .putFloat("wxLat", (float) at.getLatitude()).putFloat("wxLon", (float) at.getLongitude())
                .putLong("wxTime", System.currentTimeMillis()).apply();
    }

    static String get(String url, int max) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(10_000);
        try (InputStream in = c.getInputStream()) { return read(in, max); } finally { c.disconnect(); }
    }

    static String read(InputStream in, int max) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] b = new byte[8192];
        for (int n; (n = in.read(b)) > 0; ) {
            out.write(b, 0, n);
            if (out.size() > max) throw new IOException("Too large");
        }
        return out.toString("UTF-8");
    }

    static String text(int code) {
        if (code == 0) return Lang.t("ฟ้าใส", "Clear");
        if (code <= 2) return Lang.t("มีเมฆบางส่วน", "Partly cloudy");
        if (code == 3) return Lang.t("มีเมฆมาก", "Cloudy");
        if (code <= 48) return Lang.t("หมอก", "Fog");
        if (code <= 57) return Lang.t("ฝนปรอย", "Drizzle");
        if (code >= 95) return Lang.t("ฝนฟ้าคะนอง", "Thunderstorm");
        return Lang.t("ฝนตก", "Rain");
    }

    static int icon(int code) { return code <= 1 ? R.drawable.ic_sun : code <= 48 ? R.drawable.ic_cloud : R.drawable.ic_rain; }

    private Weather() {}
}
