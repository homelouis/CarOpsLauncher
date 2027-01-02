package io.github.homelouis.carops;

import android.content.Context;

import java.io.IOException;

/**
 * Fuel prices and trouble on the road. Everything here is made up: the pages are a design to look at, and only "build.ps1 -Preview" shows them.
 * Before real figures come in, Bangchak and OR must agree to it, and iTIC (CC BY 4.0) must be named.
 */
final class Trip {
    /** Baht for one litre. Tomorrow is NaN until it is announced. */
    static final class Fuel {
        final String id, name;
        final float today, tomorrow;
        Fuel(String id, String name, double today, double tomorrow) { this.id = id; this.name = name; this.today = (float) today; this.tomorrow = (float) tomorrow; }
        /** In satang, so that no rounding shows a change that is none. */
        int change() { return Math.round(tomorrow * 100) - Math.round(today * 100); }
        boolean known() { return !Float.isNaN(tomorrow); }
    }

    /** angle: degrees from straight ahead, clockwise. */
    static final class Trouble {
        final int icon;
        final boolean bad;
        final String name, place;
        final float km, angle;
        Trouble(int icon, boolean bad, String name, String place, double km, int angle) { this.icon = icon; this.bad = bad; this.name = name; this.place = place; this.km = (float) km; this.angle = angle; }
    }

    static final int RANGE = 10; // Kilometres around the car.
    private static Boolean preview;

    static boolean shown(Context c) {
        if (preview == null) try { c.getAssets().open("preview").close(); preview = true; } catch (IOException e) { preview = false; }
        return preview;
    }

    static Fuel[] fuels(String brand) {
        boolean b = brand.equals("bcp");
        return new Fuel[]{
                new Fuel("g95", Lang.t("แก๊สโซฮอล์ 95", "Gasohol 95"), 32.45, 32.05),
                new Fuel("g91", Lang.t("แก๊สโซฮอล์ 91", "Gasohol 91"), 32.08, 31.68),
                new Fuel("e20", "E20", 30.24, 29.84),
                new Fuel("e85", "E85", b ? 27.99 : 28.19, b ? 27.99 : 28.19),
                new Fuel("d", Lang.t("ดีเซล", "Diesel"), 31.94, 32.24),
                new Fuel("dp", Lang.t("ดีเซลพรีเมียม", "Premium diesel"), b ? 43.84 : 43.94, b ? 43.84 : 43.94),
                new Fuel("lpg", "LPG", 14.02, 14.02)}; // For cars, by the litre. Sold at gas stations of any brand.
    }

    static Fuel fuel(Fuel[] all, String id) {
        for (Fuel f : all) if (f.id.equals(id)) return f;
        return all[0];
    }

    static String station(String brand, Fuel f) { return f.id.equals("lpg") ? Lang.t("ปั๊ม LPG", "LPG station") : brand.equals("bcp") ? Lang.t("ปั๊มบางจาก", "Bangchak") : Lang.t("ปั๊ม ปตท.", "PTT Station"); }

    /** What the map app looks for. Thai names find more stations, whatever the language of the unit. */
    static String search(String brand, Fuel f) { return f.id.equals("lpg") ? "ปั๊มแก๊ส LPG" : brand.equals("bcp") ? "ปั๊มบางจาก" : "ปั๊ม ปตท."; }

    /** The nearest first. */
    static Trouble[] troubles() {
        return new Trouble[]{
                new Trouble(R.drawable.ic_crash, true, Lang.t("อุบัติเหตุ", "Accident"), Lang.t("ถนนตัวอย่าง 1 ขาเข้า", "Sample Road 1, inbound"), 1.4, 12),
                new Trouble(R.drawable.ic_closed, true, Lang.t("ปิดถนน", "Road closed"), Lang.t("ถนนตัวอย่าง 2 ทั้งสองฝั่ง", "Sample Road 2, both ways"), 3.8, -48),
                new Trouble(R.drawable.ic_works, false, Lang.t("ซ่อมถนน", "Roadworks"), Lang.t("ถนนตัวอย่าง 3 ปิด 1 เลน", "Sample Road 3, one lane shut"), 6.2, 118)};
    }

    /** Charging networks: the name to show and what the map app looks for. */
    static final String[][] CHARGERS = {{Lang.t("ทุกเครือข่าย", "All networks"), "สถานีชาร์จรถยนต์ไฟฟ้า"}, {"EV Station PluZ", "EV Station PluZ"}, {"PEA VOLTA", "PEA VOLTA"},
            {"EleX by EGAT", "EleX by EGAT"}, {"EA Anywhere", "EA Anywhere"}, {"SHARGE", "SHARGE EV charger"}, {"Evolt", "Evolt EV charger"}};

    static String km(float km) { return String.format(java.util.Locale.US, "%.1f", km) + Lang.t(" กม.", " km"); }

    private Trip() {}
}
