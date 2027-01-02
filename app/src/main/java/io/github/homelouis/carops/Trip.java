package io.github.homelouis.carops;

import android.content.SharedPreferences;
import android.location.Location;
import android.os.Build;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Fuel prices and trouble on the road, for Thailand only. Prices of today come from the Energy Policy and Planning Office (EPPO), what Bangchak
 * asks today and tomorrow from Bangchak, and trouble from the iTIC Foundation (CC BY 4.0, must be named). Every list is read whole and searched
 * here, so none of these sites learns where the car is.
 *
 * EPPO's site speaks TLS 1.3 only, which Android 9 does not know. There PTT's prices come from PTT's own service, and the other brands and gas have none.
 */
final class Trip {
    private static final String PRICES = "https://www.eppo.go.th/wp-json/oil-api/v1/oil-prices", GAS = "https://www.eppo.go.th/wp-json/oil-api/v1/lpg-prices",
            BANGCHAK = "https://oil-price.bangchak.co.th/ApiOilPrice2/en", ROADS = "https://event.longdo.com/feed/json",
            OR = "https://orapiweb.pttor.com/oilservice/OilPrice.asmx";
    private static final long MINUTE = 60_000, EPPO_MS = 180 * MINUTE, BANGCHAK_MS = 60 * MINUTE, ROADS_MS = 5 * MINUTE, RETRY_MS = 2 * MINUTE;
    private static final long ROADS_OLD_MS = 30 * MINUTE, PRICES_OLD_MS = 7 * 24 * 60 * MINUTE;
    static final int RANGE = 10; // Kilometres around the car.
    private static final ZoneId THAI = ZoneId.of("Asia/Bangkok");

    private static final boolean OLD = Build.VERSION.SDK_INT < 29;

    /** id in the settings, EPPO's id, the name to show, and what the map app looks for: Thai names find more stations, whatever the language of the unit. */
    private static final String[][] BRANDS = {{"bcp", "bcp", Lang.t("บางจาก", "Bangchak"), "ปั๊มบางจาก"}, {"ptt", "ptt", Lang.t("ปตท.", "PTT"), "ปั๊ม ปตท."}, {"pt", "pt", "PT", "ปั๊มน้ำมัน PT"},
            {"shell", "shell", "Shell", "ปั๊มเชลล์"}, {"caltex", "caltex", "Caltex", "ปั๊มคาลเท็กซ์"}};
    /** Our id, EPPO's id, the start of Bangchak's English name, and the name to show. */
    private static final String[][] KINDS = {{"g95", "gh95", "Gasohol 95", Lang.t("แก๊สโซฮอล์ 95", "Gasohol 95")}, {"g91", "gh91", "Gasohol 91", Lang.t("แก๊สโซฮอล์ 91", "Gasohol 91")},
            {"e20", "e20", "Gasohol E20", "E20"}, {"e85", "e85", "Gasohol E85", "E85"}, {"d", "ds", "Hi Diesel", Lang.t("ดีเซล", "Diesel")},
            {"dp", "pds", "Hi Premium Diesel", Lang.t("ดีเซลพรีเมียม", "Premium diesel")}};

    /** Baht for one litre. */
    static final class Fuel {
        final String id, name, price;
        final int change; // Satang that Bangchak adds tomorrow. Zero when nothing is announced.
        final LocalDate since; // May be null.
        Fuel(String id, String name, String price, int change, LocalDate since) { this.id = id; this.name = name; this.price = price; this.change = change; this.since = since; }
        boolean known() { return !price.isEmpty(); }
        /** Gas costs more the further it is taken, so it has a lowest and a highest price. */
        boolean range() { return price.indexOf('–') >= 0; }
    }

    private static final class Event {
        int icon;
        boolean bad, fresh;
        String name, place;
        double lat, lon;
        LocalDateTime stop;
    }

    /** angle: degrees clockwise from the way the car drives, or from north while that is not known. */
    static final class Trouble {
        final int icon;
        final boolean bad, fresh;
        final String name, place;
        final float km, angle;
        Trouble(Event e, float km, float angle) { icon = e.icon; bad = e.bad; fresh = e.fresh; name = e.name; place = e.place; this.km = km; this.angle = angle; }
    }

    private static volatile List<Event> events = Collections.emptyList();
    private static volatile long roadsTime;
    private static volatile boolean roadsFailed;
    private static long roadsTried, bangchakTried, eppoTried;

    /** Prices, stations and reports are all Thai. */
    static boolean shown() { return Lang.thai() || TimeZone.getDefault().getID().equals("Asia/Bangkok") || Locale.getDefault().getCountry().equals("TH"); }

    // ---- Reading ----

    private static boolean due(long got, long every, long tried) {
        long now = System.currentTimeMillis();
        return Math.abs(now - got) > every && Math.abs(now - tried) > RETRY_MS;
    }

    static boolean due(SharedPreferences prefs) {
        return due(roadsTime, ROADS_MS, roadsTried) || due(prefs.getLong("bcpTime", 0), BANGCHAK_MS, bangchakTried) || due(prefs.getLong("eppoTime", 0), EPPO_MS, eppoTried)
                || !today().toString().equals(prefs.getString("bcpDay", "")) && due(0, 0, bangchakTried); // After midnight, tomorrow is another day.
    }

    /** Blocking: call it off the main thread. One site that fails does not stop the others. */
    static void fetch(SharedPreferences prefs) {
        long now = System.currentTimeMillis();
        if (due(roadsTime, ROADS_MS, roadsTried)) {
            roadsTried = now;
            try { events = roads(new JSONArray(Weather.get(ROADS, 3_000_000))); roadsTime = now; roadsFailed = false; } catch (Exception e) { roadsFailed = true; Log.w("CarOps", "roads", e); }
        }
        boolean other = !today().toString().equals(prefs.getString("bcpDay", ""));
        if (due(other ? 0 : prefs.getLong("bcpTime", 0), BANGCHAK_MS, bangchakTried)) {
            bangchakTried = now;
            try { bangchak(prefs); } catch (Exception e) { Log.w("CarOps", "Bangchak", e); }
        }
        if (due(prefs.getLong("eppoTime", 0), EPPO_MS, eppoTried)) {
            eppoTried = now;
            try { if (OLD) ptt(prefs); else eppo(prefs); } catch (Exception e) { Log.w("CarOps", OLD ? "OR" : "EPPO", e); }
        }
    }

    private static LocalDate today() { return LocalDate.now(THAI); }

    private static boolean likely(double baht) { return baht > 5 && baht < 200; }

    /** Kept as {"g95": [today, change in satang], ...}. */
    private static void bangchak(SharedPreferences prefs) throws JSONException, java.io.IOException {
        JSONObject o = new JSONArray(Weather.get(BANGCHAK, 262_144)).getJSONObject(0), keep = new JSONObject();
        JSONArray list = new JSONArray(o.getString("OilList"));
        for (int i = 0; i < list.length(); i++) {
            JSONObject f = list.getJSONObject(i);
            double today = f.optDouble("PriceToday", 0), next = f.optDouble("PriceTomorrow", 0);
            for (String[] k : KINDS) if (f.optString("OilName").trim().startsWith(k[2]) && likely(today) && !keep.has(k[0]))
                keep.put(k[0], new JSONArray().put(today).put(likely(next) ? Math.round(next * 100) - Math.round(today * 100) : 0));
        }
        if (keep.length() == 0) throw new JSONException("No prices");
        String[] d = o.optString("OilPriceDate").split("/"); // Told on this day, and in force from the next morning.
        try { keep.put("since", LocalDate.of(Integer.parseInt(d[2]), Integer.parseInt(d[1]), Integer.parseInt(d[0])).plusDays(1).toString()); } catch (RuntimeException e) { Log.w("CarOps", "Bangchak date", e); }
        prefs.edit().putString("bcpPrices", keep.toString()).putLong("bcpTime", System.currentTimeMillis()).putString("bcpDay", today().toString()).apply();
    }

    private static void eppo(SharedPreferences prefs) throws JSONException, java.io.IOException {
        JSONObject all = new JSONObject(Weather.get(PRICES, 262_144)).getJSONObject("data"), keep = new JSONObject();
        for (String[] b : BRANDS) {
            JSONObject from = all.optJSONObject(b[1]), to = new JSONObject();
            if (from == null) continue;
            for (String[] k : KINDS) {
                double v = from.optDouble("oil_" + b[1] + "_" + k[1], 0); // "-" where this brand does not sell it.
                if (likely(v)) to.put(k[0], v);
            }
            to.put("since", from.optString("oil_" + b[1] + "_date"));
            keep.put(b[0], to);
        }
        if (keep.length() == 0) throw new JSONException("No prices");
        SharedPreferences.Editor e = prefs.edit().putString("eppoPrices", keep.toString()).putLong("eppoTime", System.currentTimeMillis());
        try {
            JSONObject gas = new JSONObject(Weather.get(GAS, 262_144)).getJSONObject("data").getJSONObject("ptt");
            String[] p = gas.getString("lpg_ptt_litre").split("-");
            double low = Double.parseDouble(p[0].trim()), high = Double.parseDouble(p[p.length - 1].trim());
            if (!likely(low) || !likely(high)) throw new JSONException("Odd price");
            e.putString("gasPrice", low == high ? baht(low) : baht(low) + "–" + baht(high)).putString("gasSince", gas.optString("lpg_ptt_date"));
        } catch (JSONException | NumberFormatException | java.io.IOException x) { Log.w("CarOps", "LPG", x); }
        e.apply();
    }

    /** In place of eppo() on Android 9. */
    private static void ptt(SharedPreferences prefs) throws JSONException, java.io.IOException {
        String ask = "<?xml version=\"1.0\" encoding=\"utf-8\"?><soap:Envelope xmlns:soap=\"http://schemas.xmlsoap.org/soap/envelope/\"><soap:Body>"
                + "<CurrentOilPrice xmlns=\"http://www.pttor.com\"><Language>en</Language></CurrentOilPrice></soap:Body></soap:Envelope>";
        java.net.HttpURLConnection c = (java.net.HttpURLConnection) new java.net.URL(OR).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(10_000);
        c.setDoOutput(true);
        c.setRequestProperty("Content-Type", "text/xml; charset=utf-8");
        String said;
        try {
            try (java.io.OutputStream out = c.getOutputStream()) { out.write(ask.getBytes(java.nio.charset.StandardCharsets.UTF_8)); }
            try (java.io.InputStream in = c.getInputStream()) { said = Weather.read(in, 262_144); }
        } finally { c.disconnect(); }
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<PRICE_DATE>([^<]*)</PRICE_DATE>\\s*<PRODUCT>([^<]*)</PRODUCT>\\s*<PRICE>([0-9.]+)</PRICE>").matcher(said.replace("&lt;", "<").replace("&gt;", ">"));
        JSONObject to = new JSONObject();
        while (m.find()) for (String[] k : KINDS) {
            double v = Double.parseDouble(m.group(3));
            if (!m.group(2).trim().equals(k[0].equals("d") ? "Diesel" : k[0].equals("dp") ? "Premium Diesel" : k[2]) || !likely(v)) continue;
            to.put(k[0], v).put("since", m.group(1).split("T")[0]);
        }
        if (to.length() == 0) throw new JSONException("No prices");
        prefs.edit().putString("eppoPrices", new JSONObject().put("ptt", to).toString()).putLong("eppoTime", System.currentTimeMillis()).apply();
    }

    /** The brands that this unit can get prices for. */
    static String[][] brands() { return OLD ? java.util.Arrays.copyOf(BRANDS, 2) : BRANDS; }

    private static LocalDateTime time(String s) { return LocalDateTime.parse(s.trim().replace(' ', 'T')); }

    private static List<Event> roads(JSONArray all) {
        List<Event> list = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(THAI);
        for (int i = 0; i < all.length(); i++) {
            try {
                JSONObject o = all.getJSONObject(i);
                Event e = new Event();
                switch (o.optInt("type")) {
                    case 1: e.icon = R.drawable.ic_crash; e.name = Lang.t("รถเสีย", "Broken-down car"); break;
                    case 2: e.icon = R.drawable.ic_works; e.name = Lang.t("ซ่อมถนน", "Roadworks"); break;
                    case 3: e.icon = R.drawable.ic_crash; e.bad = true; e.name = Lang.t("อุบัติเหตุ", "Accident"); break;
                    case 6: e.icon = R.drawable.ic_rain; e.bad = true; e.name = Lang.t("น้ำท่วม", "Flood"); break;
                    case 7: e.icon = R.drawable.ic_closed; e.bad = true; e.name = Lang.t("มีการชุมนุม", "Demonstration"); break;
                    case 15: e.icon = R.drawable.ic_crash; e.bad = true; e.name = Lang.t("ไฟไหม้", "Fire"); break;
                    case 18: e.icon = R.drawable.ic_works; e.name = Lang.t("เบี่ยงจราจร", "Diversion"); break;
                    case 19: e.icon = R.drawable.ic_closed; e.bad = true; e.name = Lang.t("ปิดถนน", "Road closed"); break;
                    default: continue; // Fairs, sales, rain, news: nothing that blocks the road.
                }
                LocalDateTime start = time(o.getString("start"));
                e.stop = time(o.getString("stop"));
                e.lat = o.getDouble("latitude");
                e.lon = o.getDouble("longitude");
                if (start.isAfter(now) || e.stop.isBefore(now) || Math.abs(e.lat) > 90 || Math.abs(e.lon) > 180) continue;
                e.fresh = start.isAfter(now.minusDays(1));
                e.place = place(o.optString("title"), o.optString("title_en"));
                list.add(e);
            } catch (JSONException | DateTimeException x) { Log.d("CarOps", "road report " + i + ": " + x.getMessage()); }
        }
        return list;
    }

    /** The title without the kind of trouble, which stands above it. */
    private static String place(String thai, String english) {
        String s = Lang.thai() || english.trim().isEmpty() ? thai : english;
        s = s.replaceAll("<[^>]*>|&[a-z]+;", " ").replaceAll("\\s+", " ").trim();
        int at = s.indexOf(" at ");
        if (at > 0) return s.substring(at + 4);
        String cut = s.replaceFirst("^(?:เกิด)?(?:อุบัติเหตุ|(?:ปิด)?เบี่ยง(?:การ)?จราจร|ถนนปิด|ปิดถนน|ปิดการจราจร|(?:การ)?ก่อสร้าง|ซ่อมถนน|น้ำท่วม(?:ขัง)?|รถเสีย|เพลิงไหม้|ไฟไหม้|(?:การ)?ชุมนุม)(?: |$)", "");
        return cut.trim(); // Some reports name no place.
    }

    // ---- Asking ----

    static String[] brand(SharedPreferences prefs) {
        String id = prefs.getString("fuelBrand", "bcp");
        for (String[] b : brands()) if (b[0].equals(id)) return b;
        return BRANDS[0];
    }

    private static JSONObject object(SharedPreferences prefs, String key, String time) {
        if (Math.abs(System.currentTimeMillis() - prefs.getLong(time, 0)) > PRICES_OLD_MS) return new JSONObject();
        try { return new JSONObject(prefs.getString(key, "{}")); } catch (JSONException e) { return new JSONObject(); }
    }

    private static LocalDate date(String s) { try { return LocalDate.parse(s); } catch (DateTimeException e) { return null; } }

    /** What this brand sells. Empty until the first answer. */
    static List<Fuel> fuels(SharedPreferences prefs) {
        String brand = brand(prefs)[0];
        JSONObject own = object(prefs, "bcpPrices", "bcpTime"), all = object(prefs, "eppoPrices", "eppoTime").optJSONObject(brand);
        boolean bcp = brand.equals("bcp") && own.length() > 0, now = today().toString().equals(prefs.getString("bcpDay", ""));
        List<Fuel> list = new ArrayList<>();
        for (String[] k : KINDS) {
            JSONArray b = own.optJSONArray(k[0]);
            double v = bcp && b != null ? b.optDouble(0) : all == null ? 0 : all.optDouble(k[0], 0);
            if (likely(v)) list.add(new Fuel(k[0], k[3], baht(v), b != null && now ? b.optInt(1) : 0, date(bcp && b != null ? own.optString("since") : all.optString("since"))));
        }
        String gas = prefs.getString("gasPrice", "");
        if (!gas.isEmpty() && !object(prefs, "eppoPrices", "eppoTime").toString().equals("{}")) list.add(new Fuel("lpg", "LPG", gas, 0, date(prefs.getString("gasSince", ""))));
        return list;
    }

    /** The chosen fuel. Without a price when this brand does not sell it or nothing is known yet. */
    static Fuel mine(SharedPreferences prefs, List<Fuel> all) {
        String id = prefs.getString("fuel", "g95"), name = "LPG";
        for (Fuel f : all) if (f.id.equals(id)) return f;
        for (String[] k : KINDS) if (k[0].equals(id)) name = k[3];
        return new Fuel(id, name, "", 0, null);
    }

    /** Only Bangchak tells tomorrow's price. The others mostly follow, but that is not for us to promise. */
    static boolean tells(SharedPreferences prefs) { return brand(prefs)[0].equals("bcp"); }

    static String station(SharedPreferences prefs, Fuel f) { return f.id.equals("lpg") ? Lang.t("ปั๊ม LPG", "LPG station") : brand(prefs)[Lang.thai() ? 3 : 2]; }

    static String search(SharedPreferences prefs, Fuel f) { return f.id.equals("lpg") ? "ปั๊มแก๊ส LPG" : brand(prefs)[3]; }

    /** Since when this price holds, with the year only if that was long ago. */
    static String since(Fuel f) {
        if (f.since == null) return "";
        String s = f.since.format(DateTimeFormatter.ofPattern("d MMM", Lang.thai() ? new Locale("th") : Locale.ENGLISH));
        if (f.since.isBefore(today().minusDays(300))) s += " " + (f.since.getYear() + (Lang.thai() ? 543 : 0));
        return (f.id.equals("lpg") ? Lang.t("ของ ปตท. ตั้งแต่ ", "PTT, since ") : Lang.t("ราคาตั้งแต่ ", "Price since ")) + s;
    }

    static boolean roadsKnown() { return Math.abs(System.currentTimeMillis() - roadsTime) < ROADS_OLD_MS; }

    static boolean roadsFailed() { return roadsFailed; }

    static String roadsAt() { return LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(roadsTime), ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm", Locale.US)); }

    /** The nearest first. facing may be NaN. */
    static Trouble[] troubles(Location at, float facing) {
        if (at == null || !roadsKnown()) return new Trouble[0];
        List<Trouble> list = new ArrayList<>();
        LocalDateTime now = LocalDateTime.now(THAI);
        float[] d = new float[2];
        List<Event> seen = new ArrayList<>();
        next:
        for (Event e : events) {
            if (e.stop.isBefore(now)) continue;
            Location.distanceBetween(at.getLatitude(), at.getLongitude(), e.lat, e.lon, d);
            if (d[0] > RANGE * 1000) continue;
            float km = d[0] / 1000, angle = d[1] - (Float.isNaN(facing) ? 0 : facing);
            for (Event s : seen) { // The same works are often reported twice.
                Location.distanceBetween(s.lat, s.lon, e.lat, e.lon, d);
                if (s.name.equals(e.name) && d[0] < 200) continue next;
            }
            seen.add(e);
            list.add(new Trouble(e, km, angle));
        }
        list.sort((a, b) -> Float.compare(a.km, b.km));
        return list.toArray(new Trouble[0]);
    }

    /** Charging networks: the name to show and what the map app looks for. */
    static final String[][] CHARGERS = {{Lang.t("ทุกเครือข่าย", "All networks"), "สถานีชาร์จรถยนต์ไฟฟ้า"}, {"EV Station PluZ", "EV Station PluZ"}, {"PEA VOLTA", "PEA VOLTA"},
            {"EleX by EGAT", "EleX by EGAT"}, {"EA Anywhere", "EA Anywhere"}, {"SHARGE", "SHARGE EV charger"}, {"Evolt", "Evolt EV charger"}};

    static String baht(double v) { return String.format(Locale.US, "%.2f", v); }

    static String km(float km) { return String.format(Locale.US, "%.1f", km) + Lang.t(" กม.", " km"); }

    private Trip() {}
}
