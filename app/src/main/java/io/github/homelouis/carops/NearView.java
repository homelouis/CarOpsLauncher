package io.github.homelouis.carops;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

/** Trouble around the car. The car is in the middle and drives upwards, the rim is Trip.RANGE away. */
final class NearView extends View {
    private final Look look;
    private final Trip.Trouble[] all;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Drawable car;
    private Shader glow;

    NearView(Context c, Look look, Trip.Trouble[] all) {
        super(c);
        this.look = look;
        this.all = all;
        car = c.getDrawable(R.drawable.ic_arrow).mutate();
        car.setTint(look.accent);
        p.setTypeface(Look.face(c, false));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); // The list beside it says the same.
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { glow = null; }

    @Override protected void onDraw(Canvas c) {
        float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) * .88f, u = look.u;
        if (r <= 0) return;
        if (glow == null) glow = new RadialGradient(x, y, r, look.glow & 0xFFFFFF | (look.dark ? 0x59000000 : 0x40000000), look.glow & 0xFFFFFF, Shader.TileMode.CLAMP);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        p.setShader(glow);
        c.drawCircle(x, y, r, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(u * 2);
        for (int i = 1; i <= 2; i++) { p.setColor(look.dim & 0xFFFFFF | (i == 2 ? 0x8C000000 : 0x40000000)); c.drawCircle(x, y, r * i / 2, p); }
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(17 * u);
        p.setColor(look.dim);
        c.drawText(Trip.RANGE / 2 + Lang.t(" กม.", " km"), x, y + r / 2 - 9 * u, p);
        c.drawText(Trip.RANGE + Lang.t(" กม.", " km"), x, y + r - 9 * u, p);
        for (Trip.Trouble t : all) {
            double a = Math.toRadians(t.angle - 90);
            float far = r * Math.min(1, t.km / Trip.RANGE), tx = x + far * (float) Math.cos(a), ty = y + far * (float) Math.sin(a);
            int color = t.bad ? look.warn : look.dim;
            p.setColor(color & 0xFFFFFF | 0x40000000);
            c.drawCircle(tx, ty, 17 * u, p);
            p.setColor(color);
            c.drawCircle(tx, ty, 8 * u, p);
        }
        int s = Math.round(21 * u);
        car.setBounds(Math.round(x) - s, Math.round(y) - s, Math.round(x) + s, Math.round(y) + s);
        car.draw(c);
    }
}
