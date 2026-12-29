package io.github.homelouis.carops;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.PowerManager;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.Locale;

/**
 * How long the driver has been at it since the car started. No signal tells an app that the engine runs, but the unit gets its power from
 * the car: it boots, or wakes from sleep, when the car starts. The time goes on while other apps are open and when Android restarts CarOps.
 */
final class Session {
    private static final long BOOT_MS = 600_000; // First opened this soon after booting: the drive began with the boot.
    private static final long SLEPT_MS = 60_000, DARK_MS = 600_000; // Asleep, or with the screen off, this long: the car was off.
    private static final long REST_MS = 900_000; // Standing this long is a break, so driving on starts afresh.
    private static final long LIGHT_MS = 180_000; // Longer than a red light.
    private static final long HOUR_MS = 3_600_000;

    private final SharedPreferences prefs;
    private final PowerManager power;
    private final int boot;
    private long start, slept; // Since boot.
    private int told; // Whole hours the driver has heard about.
    private long stillAt, darkAt; // 0 when it moves, or when that is not known.

    Session(Context c, SharedPreferences prefs) {
        this.prefs = prefs;
        power = c.getSystemService(PowerManager.class);
        boot = Settings.Global.getInt(c.getContentResolver(), Settings.Global.BOOT_COUNT, 0);
        long now = SystemClock.elapsedRealtime();
        start = prefs.getLong("driveStart", 0);
        slept = prefs.getLong("driveSlept", 0);
        told = prefs.getInt("driveTold", 0);
        if (!prefs.contains("driveStart") || prefs.getInt("driveBoot", -1) != boot || start > now) begin(now < BOOT_MS ? 0 : now);
    }

    private static long asleep() { return SystemClock.elapsedRealtime() - SystemClock.uptimeMillis(); }

    private void begin(long at) {
        start = at;
        slept = asleep();
        told = 0;
        stillAt = 0;
        prefs.edit().putLong("driveStart", start).putLong("driveSlept", slept).putInt("driveTold", 0).putInt("driveBoot", boot).apply();
    }

    void restart() { begin(SystemClock.elapsedRealtime()); }

    /** Call this about every second. Speed below zero means unknown. True when another whole hour is full. */
    boolean tick(int speed) {
        long now = SystemClock.elapsedRealtime();
        boolean dark = !power.isInteractive();
        if (asleep() - slept > SLEPT_MS || !dark && darkAt > 0 && now - darkAt > DARK_MS) begin(now);
        darkAt = !dark ? 0 : darkAt > 0 ? darkAt : now;
        if (speed > 5 && stillAt > 0 && now - stillAt > REST_MS) begin(now);
        stillAt = speed < 0 || speed > 5 ? 0 : stillAt > 0 ? stillAt : now;
        if (dark || hours() <= told || stillAt > 0 && now - stillAt > LIGHT_MS) return false; // Nobody needs this while parked.
        told = hours();
        prefs.edit().putInt("driveTold", told).apply();
        return true;
    }

    int hours() { return (int) ((SystemClock.elapsedRealtime() - start) / HOUR_MS); }

    /** Until the clock shows the next second. */
    long next() { return 1000 - (SystemClock.elapsedRealtime() - start) % 1000; }

    String time() {
        long s = (SystemClock.elapsedRealtime() - start) / 1000;
        return String.format(Locale.US, "%d:%02d:%02d", s / 3600, s / 60 % 60, s % 60);
    }
}
