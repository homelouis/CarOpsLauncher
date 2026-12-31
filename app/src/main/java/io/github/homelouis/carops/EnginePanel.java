package io.github.homelouis.carops;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

/** What the OBD2 adapter reads, in the place of the map: engine speed on top, the rest in lines below it. It fits any card, wide or narrow. */
final class EnginePanel extends View {
    /** The letters of Obd, in the order of the lines. R is the engine speed and goes on top. */
    static final String KINDS = "CGLVSTOE";
    private static final int[] ICONS = {R.drawable.ic_coolant, R.drawable.ic_gearbox, R.drawable.ic_oil, R.drawable.ic_battery, R.drawable.ic_charge, R.drawable.ic_pack, R.drawable.ic_road, R.drawable.ic_engine};
    private static final float FAST = 7000;
    private final Look look;
    private final TextPaint p = new TextPaint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Drawable[] icons = new Drawable[ICONS.length];
    private final Drawable car;
    private String kinds = "", head = "", note = "";
    private String[] names, values;
    private int rpm = Obd.NONE;
    private float u; // Pixels in one unit of this card.

    EnginePanel(Context c, Look look) {
        super(c);
        this.look = look;
        for (int i = 0; i < icons.length; i++) { icons[i] = c.getDrawable(ICONS[i]).mutate(); icons[i].setTint(look.dim); }
        car = c.getDrawable(R.drawable.ic_engine).mutate();
        car.setTint(look.accent);
    }

    /** One letter of KINDS for each value. */
    void set(int rpm, String kinds, String[] names, String[] values) {
        if (rpm == this.rpm && kinds.equals(this.kinds) && java.util.Arrays.equals(values, this.values)) return;
        this.rpm = rpm;
        this.kinds = kinds;
        this.names = names;
        this.values = values;
        invalidate();
    }

    /** Shown as long as there is no value. */
    void say(String head, String note) {
        if (head.equals(this.head) && note.equals(this.note)) return;
        this.head = head;
        this.note = note;
        invalidate();
    }

    private void type(float size, int color, boolean strong) {
        p.setTypeface(Look.face(getContext(), strong));
        p.setTextSize(size * u);
        p.setColor(color);
        p.setTextAlign(Paint.Align.LEFT);
    }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth() / look.u, h = getHeight() / look.u, big = Math.max(1, Math.min(1.5f, Math.min(w / 330, h / 420))); // A large card has larger figures, not more air.
        u = look.u * big;
        w /= big;
        h /= big;
        if (w < 80 || h < 60) return;
        if (kinds.isEmpty() && rpm == Obd.NONE) words(c, w, h);
        else values(c, w, h);
    }

    private void words(Canvas c, float w, float h) {
        float round = h > 300 ? Math.min(130, h * .3f) : 0;
        type(26, look.ink, true);
        StaticLayout a = lines(head, w - 40);
        float ah = a.getHeight() / u;
        type(19, look.dim, false);
        StaticLayout b = lines(note, w - 40);
        float bh = b.getHeight() / u, y = (h - round - (round > 0 ? 24 : 0) - ah - 8 - bh) / 2;
        if (round > 0) {
            p.setColor(look.soft);
            c.drawCircle(w * u / 2, (y + round / 2) * u, round * u / 2, p);
            float s = round * .24f;
            car.setBounds(Math.round((w / 2 - s) * u), Math.round((y + round / 2 - s) * u), Math.round((w / 2 + s) * u), Math.round((y + round / 2 + s) * u));
            car.draw(c);
            y += round + 24;
        }
        c.save();
        c.translate(20 * u, y * u);
        type(26, look.ink, true);
        lines(head, w - 40).draw(c);
        c.translate(0, (ah + 8) * u);
        type(19, look.dim, false);
        b.draw(c);
        c.restore();
    }

    private StaticLayout lines(String s, float w) {
        return StaticLayout.Builder.obtain(s, 0, s.length(), p, Math.max(1, Math.round(w * u))).setAlignment(Layout.Alignment.ALIGN_CENTER).build();
    }

    private void values(Canvas c, float w, float h) {
        int n = kinds.length();
        float pad = 18, top = rpm == Obd.NONE ? 0 : h < 260 ? 74 : 132, gap = 36;
        int columns = w > 900 ? 3 : w > 560 && n > 3 ? 2 : 1;
        while (columns < 4 && n > 0 && (h - 2 * pad - top) / ((n + columns - 1) / columns) < 44) columns++;
        int rows = n == 0 ? 0 : (n + columns - 1) / columns;
        float line = rows == 0 ? 0 : Math.min(84, (h - 2 * pad - top) / rows), y = Math.max(pad, (h - top - rows * line) / 2);
        if (rpm != Obd.NONE) {
            boolean low = top < 100;
            type(low ? 19 : 20, look.dim, false);
            c.drawText(Lang.t("รอบเครื่อง", "Engine speed"), pad * u, (y + (low ? 34 : 24)) * u, p);
            type(low ? 38 : 62, look.ink, true);
            String s = String.format(java.util.Locale.US, "%,d", rpm / 10 * 10);
            if (low) p.setTextAlign(Paint.Align.RIGHT);
            c.drawText(s, low ? (w - pad) * u : pad * u, (y + (low ? 38 : 82)) * u, p);
            if (!low) {
                float at = pad * u + p.measureText(s) + 10 * u;
                type(19, look.dim, false);
                c.drawText(Lang.t("รอบ/นาที", "rpm"), at, (y + 82) * u, p);
            }
            float by = y + (low ? 52 : 102);
            r.set(pad * u, by * u, (w - pad) * u, (by + 7) * u);
            p.setColor(look.soft);
            c.drawRoundRect(r, 4 * u, 4 * u, p);
            float full = r.width();
            r.right = r.left + Math.max(7 * u, full * Math.min(1, rpm / FAST));
            p.setColor(look.accent);
            if (rpm > 0) c.drawRoundRect(r, 4 * u, 4 * u, p);
            y += top;
        }
        float cell = (w - 2 * pad - gap * (columns - 1)) / columns, size = Math.min(30, line * .5f), side = Math.min(28, line * .5f);
        for (int i = 0; i < n; i++) {
            float x = pad + i % columns * (cell + gap), mid = y + (i / columns + .5f) * line;
            if (i >= columns) {
                p.setColor(look.line);
                p.setAlpha(p.getAlpha() / 2);
                c.drawRect(x * u, (mid - line / 2) * u, (x + cell) * u, (mid - line / 2) * u + Math.max(1, u), p);
            }
            Drawable icon = icons[KINDS.indexOf(kinds.charAt(i))];
            icon.setBounds(Math.round(x * u), Math.round((mid - side / 2) * u), Math.round((x + side) * u), Math.round((mid + side / 2) * u));
            icon.draw(c);
            type(size, look.ink, true);
            p.setTextAlign(Paint.Align.RIGHT);
            float wide = p.measureText(values[i]) / u;
            c.drawText(values[i], (x + cell) * u, (mid + size * .35f) * u, p);
            type(Math.min(19, line * .42f), look.dim, false);
            float room = cell - side - 12 - wide - 12, need = p.measureText(names[i]) / u;
            if (need > room && room > 0) p.setTextSize(p.getTextSize() * Math.max(.8f, room / need));
            CharSequence name = TextUtils.ellipsize(names[i], p, Math.max(0, room * u), TextUtils.TruncateAt.END);
            c.drawText(name, 0, name.length(), (x + side + 12) * u, (mid + 6.5f) * u, p);
        }
    }
}
