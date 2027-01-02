package io.github.homelouis.carops;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the parts of the home screen lie, and the background that goes with it. Units: 1250 x 696.
 * They are written for a driver on the right, with the map on the far side. For a driver on the left all is mirrored.
 */
final class Theme {
    static final class Box {
        final String part;
        final float x, w;
        float y, h;
        final boolean bare; // Without a glass card.
        float x(boolean left, float wide) { return left ? wide - x - w : x; }

        /** On an upright screen: y and h below zero count from the bottom edge. */
        Box(String s, float high) {
            this(s);
            if (y < 0) y += high;
            if (h < 0) h += high - y;
        }

        private Box(Box b, float x, float w) {
            part = b.part;
            bare = b.bare;
            y = b.y;
            h = b.h;
            this.x = x;
            this.w = w;
        }

        Box(String s) {
            String[] a = s.trim().split(" ");
            bare = a[0].startsWith("~");
            part = bare ? a[0].substring(1) : a[0];
            x = Float.parseFloat(a[1]);
            y = Float.parseFloat(a[2]);
            w = Float.parseFloat(a[3]);
            h = Float.parseFloat(a[4]);
        }
    }

    static final Theme[] ALL = {
            new Theme("road", "road", Lang.t("ถนนของฉัน", "My road"), "map 28 8 360 544,clock 892 8 330 150,music 892 178 330 374,dock 28 572 1194 100,~gauge 408 0 464 196"),
            new Theme("map", "terrain", Lang.t("แผนที่นำ", "Map first"), "map 28 8 780 664,gauge 828 8 394 236,music 828 264 394 218,dock 828 502 394 170"),
            new Theme("sky", "sky", Lang.t("ฟ้าตามจริง", "Real sky"), "map 28 8 410 664,gauge 846 322 376 230,music 458 322 368 230,dock 458 572 764 100,~clock 482 14 700 300"),
            new Theme("dial", "rings", Lang.t("หน้าปัดกลาง", "Centre dial"), "map 28 8 330 664,gauge 378 8 494 544,clock 892 8 330 150,weather 892 178 330 120,music 892 318 330 234,dock 378 572 844 100"),
            new Theme("music", "bars", Lang.t("เพลงนำ", "Music first"), "map 28 8 330 544,~music 392 348 542 204,gauge 968 8 254 262,clock 968 290 254 262,dock 28 572 1194 100"),
            new Theme("minimal", "glow", Lang.t("โล่ง", "Minimal"), "map 28 8 500 664,~gauge 570 42 620 360,~music 570 432 620 110,~dock 548 572 674 100"),
            new Theme("now", "gauge", Lang.t("ดั้งเดิม", "Classic"), "map 28 8 330 664,clock 378 8 412 128,weather 810 8 412 128,gauge 378 156 420 396,music 818 156 404 396,dock 378 572 844 100"),
            new Theme("info", "plain", Lang.t("ข้อมูล", "Information"), "gauge 28 8 384 262,clock 432 8 386 121,weather 432 149 386 121,fuel 838 8 384 262,music 28 290 384 262,car 432 290 386 262,roads 838 290 384 262,dock 28 572 1194 100")}; // No map. Shown only with Trip.

    final String id, background, name;
    final List<Box> boxes = new ArrayList<>();

    private Theme(String id, String background, String name, String layout) {
        this.id = id;
        this.background = background;
        this.name = name;
        for (String s : layout.split(",")) boxes.add(new Box(s));
    }

    /** With a map of at least this width. What lies beside it moves together to make room. */
    List<Box> mapAtLeast(float wide) {
        Box map = null;
        for (Box b : boxes) if (b.part.equals("map")) map = b;
        if (map == null || map.w >= wide) return boxes;
        float from = map.x + map.w, shrink = (1222 - map.x - wide) / (1222 - from);
        List<Box> out = new ArrayList<>();
        for (Box b : boxes) out.add(b == map ? new Box(b, b.x, wide) : b.x < from ? b : new Box(b, 1222 - (1222 - b.x) * shrink, b.w * shrink));
        return out;
    }

    /** For an upright screen of 800 units across. The map takes the height that the rest leaves. */
    List<Box> tall(float high) {
        String all;
        switch (id) {
            case "road": all = "map 24 8 752 -800,~gauge 24 -784 440 180,clock 476 -784 300 150,~music 40 -238 720 100,dock 24 -124 752 100"; break; // The car drives between speed and music.
            case "map": all = "map 24 8 752 -394,gauge 24 -374 366 230,music 410 -374 366 230,dock 24 -124 752 100"; break;
            case "sky": all = "~clock 48 14 704 300,map 24 326 752 -394,music 24 -374 366 230,gauge 410 -374 366 230,dock 24 -124 752 100"; break;
            case "dial": all = "map 24 8 752 -584,gauge 24 -564 400 420,clock 444 -564 332 166,music 444 -378 332 234,dock 24 -124 752 100"; break;
            case "music": all = "map 24 8 752 -770,clock 24 -750 366 200,gauge 410 -750 366 200,~music 100 -348 600 204,dock 24 -124 752 100"; break;
            case "minimal": all = "map 24 8 752 -634,~gauge 90 -614 620 350,~music 50 -254 700 110,~dock 24 -124 752 100"; break;
            case "info": all = "clock 24 8 366 150,weather 410 8 366 150,gauge 24 178 366 262,car 410 178 366 262,fuel 24 460 366 -394,roads 410 460 366 -394,music 24 -374 752 230,dock 24 -124 752 100"; break;
            default: all = "map 24 8 752 -628,clock 24 -608 366 128,weather 410 -608 366 128,gauge 24 -460 366 316,music 410 -460 366 316,dock 24 -124 752 100";
        }
        List<Box> out = new ArrayList<>();
        for (String s : all.split(",")) out.add(new Box(s, high));
        return out;
    }

    /** The same without the map: the other parts share its room. With a road, a wave or a clear picture behind them, some of it stays open. */
    List<Box> noMap(boolean tall, float high) {
        if (id.equals("info")) return tall ? tall(high) : boxes;
        String all;
        switch (id) {
            case "road": all = tall ? "~gauge 24 -784 440 180,clock 476 -784 300 150,~music 40 -238 720 100,dock 24 -124 752 100" : "clock 892 8 330 150,music 892 178 330 374,dock 28 572 1194 100,~gauge 408 0 464 196"; break;
            case "map": all = tall ? "gauge 24 8 752 -394,music 24 -374 752 230,dock 24 -124 752 100" : "gauge 28 8 587 544,music 635 8 587 544,dock 28 572 1194 100"; break;
            case "sky": all = tall ? "~clock 48 14 704 300,gauge 24 326 752 -394,music 24 -374 752 230,dock 24 -124 752 100" : "music 28 322 587 230,gauge 635 322 587 230,dock 28 572 1194 100,~clock 44 14 700 300"; break;
            case "dial": all = tall ? "gauge 24 8 752 -414,clock 24 -394 366 250,music 410 -394 366 250,dock 24 -124 752 100" : "clock 28 8 330 262,weather 28 290 330 262,gauge 378 8 494 544,music 892 8 330 544,dock 28 572 1194 100"; break;
            case "music": all = tall ? "clock 24 8 366 240,gauge 410 8 366 240,~music 100 -348 600 204,dock 24 -124 752 100" : "clock 28 8 254 262,~music 392 348 542 204,gauge 968 8 254 262,dock 28 572 1194 100"; break;
            case "minimal": all = tall ? "~gauge 90 40 620 -284,~music 50 -254 700 110,~dock 24 -124 752 100" : "~gauge 315 42 620 360,~music 315 432 620 110,~dock 288 572 674 100"; break;
            default: all = tall ? "clock 24 8 366 160,weather 410 8 366 160,gauge 24 188 752 -484,music 24 -464 752 320,dock 24 -124 752 100"
                    : "clock 28 8 587 128,weather 635 8 587 128,gauge 28 156 587 396,music 635 156 587 396,dock 28 572 1194 100";
        }
        List<Box> out = new ArrayList<>();
        for (String s : all.split(",")) out.add(new Box(s, high));
        return out;
    }

    static Theme of(String id) {
        for (Theme t : ALL) if (t.id.equals(id)) return t;
        return of("now");
    }

    /** The speedometer that suits this theme. */
    String dial() { return id.equals("dial") ? "metal" : id.equals("map") || id.equals("music") ? "glow" : id.equals("sky") ? "line" : "ticks"; }


    /** A small drawing of the layout over a picture of its background. */
    static final class Thumb extends View {
        private final Theme theme;
        private final Bitmap picture;
        private final Look look;
        private final boolean left;
        private final String side;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final RectF r = new RectF();

        Thumb(Context c, Theme theme, Bitmap picture, Look look, boolean left, String side) {
            super(c);
            this.theme = theme;
            this.picture = picture;
            this.look = look;
            this.left = left;
            this.side = side;
        }

        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            boolean tall = Look.tall(getWidth(), getHeight());
            float wide = tall ? 800 : 1250, high = tall ? h * 800 / w : 696, s = Math.min(w / wide, h / high);
            r.set(0, 0, w, h);
            boolean dark = look.dark || theme.id.equals("road");
            if (picture != null) {
                float k = Math.max(w / picture.getWidth(), h / picture.getHeight()), pw = picture.getWidth() * k, ph = picture.getHeight() * k;
                r.set((w - pw) / 2, (h - ph) / 2, (w + pw) / 2, (h + ph) / 2);
                boolean turn = left && LiveView.turns(theme.background);
                if (turn) { c.save(); c.scale(-1, 1, w / 2, 0); }
                c.drawBitmap(picture, null, r, p);
                if (turn) c.restore();
            } else c.drawColor(dark ? 0xFF17191C : 0xFFE3E9EE);
            for (Box b : side.equals("off") ? theme.noMap(tall, high) : tall ? theme.tall(high) : theme.boxes) {
                float x = b.x(left, wide);
                r.set(x * w / wide, b.y * h / high, (x + b.w) * w / wide, (b.y + b.h) * h / high);
                if (!b.bare) {
                    p.setColor(b.part.equals("map") && side.equals("map") ? dark ? 0xE6395A70 : 0xF0B9D4E4 : dark ? 0xC72A3036 : 0xD9FFFFFF);
                    c.drawRoundRect(r, 40 * s, 40 * s, p);
                }
                p.setColor(dark ? 0xFFF4F7F9 : 0xFF0E1317);
                p.setTypeface(Look.face(getContext(), true));
                p.setTextAlign(Paint.Align.CENTER);
                float size = b.part.equals("gauge") ? Math.min(b.h * .5f, b.w * .36f) : b.part.equals("clock") ? Math.min(b.h * .6f, b.w * .25f) : 0;
                if (size > 0) {
                    p.setTextSize(size * s);
                    c.drawText(b.part.equals("gauge") ? "60" : "10:24", r.centerX(), r.centerY() + size * s * .35f, p);
                } else if (b.part.equals("map") && (side.equals("obd") || side.equals("info")) || "fuel car roads".contains(b.part)) { // Lines with a value at the end.
                    int lines = b.h < 300 ? 3 : 4;
                    float step = Math.min(70, b.h / (lines + 1)) * s, span = r.width() * .62f, y = r.centerY() - (lines - 1) / 2f * step;
                    for (int i = 0; i < lines; i++, y += step) {
                        p.setAlpha(90);
                        c.drawRoundRect(r.centerX() - span / 2, y - 7 * s, r.centerX() + span * .1f, y + 7 * s, 7 * s, 7 * s, p);
                        p.setAlpha(255);
                        c.drawRoundRect(r.centerX() + span * .25f, y - 9 * s, r.centerX() + span / 2, y + 9 * s, 9 * s, 9 * s, p);
                    }
                } else if (b.part.equals("dock")) {
                    boolean two = b.h > 130;
                    int n = two ? 4 : 8;
                    for (int i = 0; i < 8; i++) c.drawCircle(r.left + r.width() * (i % n + .5f) / n, two ? r.top + r.height() * (i / 4 + .5f) / 2 : r.centerY(), 17 * s, p);
                } else if (b.part.equals("music")) {
                    p.setColor(look.accent);
                    c.drawCircle(b.bare ? r.right - 60 * s : r.centerX(), b.bare ? r.centerY() : r.bottom - Math.min(100, b.h * .3f) * s, 42 * s, p);
                }
            }
        }
    }
}
