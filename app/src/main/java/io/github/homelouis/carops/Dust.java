package io.github.homelouis.carops;

import android.content.SharedPreferences;
import android.location.Location;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Locale;

/**
 * PM2.5 as the average of the last 24 hours, the figure Thailand's limits are about. From the nearest station of the Pollution Control
 * Department, and where none is near from Open-Meteo's model, which read 11 too low on average beside 40 stations.
 */
final class Dust {
    private static final String STATIONS = "https://air4thai.pcd.go.th/services/getNewAQI_JSON.php";
    private static final float NEAR_M = 30_000;
    private static final int OLD_HOURS = 3;
    /** The top of each level but the last, and the colours of the Thai index. */
    private static final float[] TOPS = {15, 25, 37.5f, 75};
    private static final int[] COLOURS = {0xFF35B5F0, 0xFF43B649, 0xFFF2C230, 0xFFF58A2C, 0xFFE5484D};

    /** True when it was looked up lately and near here, even if nothing was found. */
    static boolean fresh(SharedPreferences prefs, Location at) {
        float[] d = new float[1];
        Location.distanceBetween(prefs.getFloat("pmLat", 0), prefs.getFloat("pmLon", 0), at.getLatitude(), at.getLongitude(), d);
        return d[0] < 5000 && Math.abs(System.currentTimeMillis() - prefs.getLong("pmTried", 0)) < Weather.FRESH_MS;
    }

    static boolean known(SharedPreferences prefs) {
        return prefs.getBoolean("pm", true) && prefs.contains("pmValue") && Math.abs(System.currentTimeMillis() - prefs.getLong("pmTime", 0)) < Weather.KEEP_MS;
    }

    static boolean nearThailand(Location at) { return at.getLatitude() > 5.4 && at.getLatitude() < 20.6 && at.getLongitude() > 97.2 && at.getLongitude() < 105.8; }

    /** Blocking: call it off the main thread. */
    static void fetch(SharedPreferences prefs, Location at) throws Exception {
        prefs.edit().putLong("pmTried", System.currentTimeMillis()).putFloat("pmLat", (float) at.getLatitude()).putFloat("pmLon", (float) at.getLongitude()).apply();
        double lat = at.getLatitude(), lon = at.getLongitude();
        if (nearThailand(at)) {
            try { if (station(prefs, at)) return; } catch (Exception e) { Log.w("CarOps", "dust stations", e); }
        }
        JSONArray hours = new JSONObject(Weather.get(String.format(Locale.US, "https://air-quality-api.open-meteo.com/v1/air-quality?latitude=%.2f&longitude=%.2f"
                + "&hourly=pm2_5&past_hours=23&forecast_hours=1", lat, lon), 65_536)).getJSONObject("hourly").getJSONArray("pm2_5");
        double sum = 0;
        int n = 0;
        for (int i = 0; i < hours.length(); i++) if (!hours.isNull(i)) { sum += hours.getDouble(i); n++; }
        if (n < 12) throw new JSONException("Only " + n + " hours");
        prefs.edit().putFloat("pmValue", (float) (sum / n)).putLong("pmTime", System.currentTimeMillis()).remove("pmTh").remove("pmEn").apply();
    }

    /** The whole list is read and searched here, so the stations' site never learns where the car is. */
    private static boolean station(SharedPreferences prefs, Location at) throws Exception {
        JSONArray all = new JSONObject(Weather.get(STATIONS, 2_000_000)).getJSONArray("stations");
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Bangkok"));
        JSONObject best = null;
        float near = NEAR_M;
        double value = 0;
        float[] d = new float[1];
        for (int i = 0; i < all.length(); i++) {
            try {
                JSONObject s = all.getJSONObject(i), last = s.getJSONObject("AQILast");
                double v = last.getJSONObject("PM25").optDouble("value", -1); // Below zero: this station has none now.
                if (!(v > 0) || v > 2000) continue;
                Location.distanceBetween(at.getLatitude(), at.getLongitude(), s.getDouble("lat"), s.getDouble("long"), d);
                if (d[0] >= near) continue;
                LocalDateTime then = LocalDateTime.parse(last.getString("date") + "T" + last.getString("time"));
                if (Math.abs(Duration.between(then, now).toMinutes()) > OLD_HOURS * 60) continue;
                near = d[0];
                best = s;
                value = v;
            } catch (JSONException | java.time.DateTimeException e) { Log.d("CarOps", "dust station " + i + ": " + e.getMessage()); }
        }
        if (best == null) return false;
        prefs.edit().putFloat("pmValue", (float) value).putLong("pmTime", System.currentTimeMillis())
                .putString("pmTh", best.optString("nameTH")).putString("pmEn", best.optString("nameEN")).putFloat("pmFar", near).apply();
        return true;
    }

    private static int level(float v) { int n = 0; while (n < TOPS.length && v > TOPS[n]) n++; return n; }

    static int value(SharedPreferences prefs) { return Math.round(prefs.getFloat("pmValue", 0)); }

    static int colour(SharedPreferences prefs) { return COLOURS[level(prefs.getFloat("pmValue", 0))]; }

    static String text(SharedPreferences prefs) {
        switch (level(prefs.getFloat("pmValue", 0))) {
            case 0: return Lang.t("ดีมาก", "Very good");
            case 1: return Lang.t("ดี", "Good");
            case 2: return Lang.t("ปานกลาง", "Moderate");
            case 3: return Lang.t("เริ่มมีผลต่อสุขภาพ", "Starts to affect health");
            default: return Lang.t("มีผลต่อสุขภาพ", "Affects health");
        }
    }

    static String source(SharedPreferences prefs) {
        String name = prefs.getString(Lang.t("pmTh", "pmEn"), "");
        if (name.isEmpty()) return Lang.t("ค่าประมาณจาก Open-Meteo ไม่มีสถานีวัดใกล้ๆ", "Estimate from Open-Meteo, no station nearby");
        return Lang.t("สถานี ", "Station: ") + name + String.format(Locale.US, Lang.t(" ห่าง %.0f กม. (Air4Thai)", ", %.0f km away (Air4Thai)"), Math.max(1, prefs.getFloat("pmFar", 0) / 1000));
    }

    private Dust() {}
}
