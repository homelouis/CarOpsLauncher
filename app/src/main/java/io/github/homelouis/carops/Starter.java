package io.github.homelouis.carops;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ResolveInfo;
import android.media.browse.MediaBrowser;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.KeyEvent;

import java.util.Collections;
import java.util.List;
import java.util.function.Consumer;

/**
 * Makes a music app go on playing without opening its screen. An app that already runs is told to play. One that does not is woken the way
 * a car or a headset does it: through its service for browsing music, then with a press of the play key.
 */
final class Starter {
    private static final int PATIENT = 75, QUICK = 14; // Seconds. After a cold start the unit needs a while for the network.
    private static final long SLEPT_MS = 60_000; // Asleep this long: the car was off.

    private final Context context;
    private final SharedPreferences prefs;
    private final MediaSessionManager sessions;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticks = this::tick;
    private MediaBrowser browser;
    private String app; // Not null while at work.
    private int second, last;
    private Consumer<Boolean> then;

    Starter(Context c, SharedPreferences prefs) {
        context = c;
        this.prefs = prefs;
        sessions = c.getSystemService(MediaSessionManager.class);
    }

    boolean busy() { return app != null; }

    /** True once after the car started: the unit has booted or was asleep since the last call. Call it about every second. */
    boolean carStarted() {
        int boot = Settings.Global.getInt(context.getContentResolver(), Settings.Global.BOOT_COUNT, 0), was = prefs.getInt("playBoot", -1);
        long slept = SystemClock.elapsedRealtime() - SystemClock.uptimeMillis(), before = prefs.getLong("playSlept", 0);
        if (was == boot && slept - before < 2000) return false;
        prefs.edit().putInt("playBoot", boot).putLong("playSlept", slept).apply();
        return was != -1 && (was != boot || slept - before > SLEPT_MS);
    }

    /** Whether this app can be woken at all. */
    boolean can(String app) { return service(app) != null || receiver(app) != null; }

    /** patient: the car has just started. Else the driver is waiting. Afterwards then hears whether it plays. */
    void play(String app, boolean patient, Consumer<Boolean> then) {
        stop();
        this.app = app;
        this.then = then;
        second = patient ? -3 : 0;
        last = patient ? PATIENT : QUICK;
        tick();
    }

    void stop() {
        app = null;
        handler.removeCallbacks(ticks);
        drop();
    }

    private void tick() {
        if (app == null) return;
        MediaController own = null;
        for (MediaController c : active()) {
            if (c.getPackageName().equals(app)) { if (own == null || playing(c)) own = c; }
            else if (playing(c)) { end(false, "another app plays"); return; } // The unit's radio, for example. Leave it.
        }
        if (own != null && playing(own)) { end(true, "plays"); return; }
        if (second >= last) { end(false, "no answer"); return; }
        if (second >= 0 && !waiting(own)) {
            if (own != null) { if (second % 4 == 0) own.getTransportControls().play(); }
            else if (second % 15 == 0) browse();
            else if (second % 15 == 4) press();
        }
        second++;
        handler.postDelayed(ticks, 1000);
    }

    private List<MediaController> active() {
        try { return sessions.getActiveSessions(new ComponentName(context, MediaAccessService.class)); } catch (SecurityException e) { return Collections.emptyList(); }
    }

    private static boolean playing(MediaController c) { return state(c) == PlaybackState.STATE_PLAYING; }

    /** It is fetching the song, so another play would only disturb it. */
    private static boolean waiting(MediaController c) { return state(c) == PlaybackState.STATE_BUFFERING || state(c) == PlaybackState.STATE_CONNECTING; }

    private static int state(MediaController c) {
        PlaybackState s = c == null ? null : c.getPlaybackState();
        return s == null ? PlaybackState.STATE_NONE : s.getState();
    }

    private void browse() {
        ComponentName service = service(app);
        if (service == null) { press(); return; }
        drop();
        MediaBrowser[] mine = {null};
        mine[0] = browser = new MediaBrowser(context, service, new MediaBrowser.ConnectionCallback() {
            @Override public void onConnected() {
                if (app == null || browser != mine[0]) return;
                try { new MediaController(context, mine[0].getSessionToken()).getTransportControls().play(); } catch (RuntimeException e) { Log.w("CarOps", "music", e); }
            }
        }, null);
        try { browser.connect(); } catch (RuntimeException e) { Log.w("CarOps", "music", e); browser = null; }
    }

    private void press() {
        ComponentName to = receiver(app);
        if (to == null) return;
        long now = SystemClock.uptimeMillis();
        for (int act : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP})
            context.sendBroadcast(new Intent(Intent.ACTION_MEDIA_BUTTON).setComponent(to).addFlags(Intent.FLAG_RECEIVER_FOREGROUND)
                    .putExtra(Intent.EXTRA_KEY_EVENT, new KeyEvent(now, now, act, KeyEvent.KEYCODE_MEDIA_PLAY, 0)));
    }

    private ComponentName service(String app) {
        for (ResolveInfo r : context.getPackageManager().queryIntentServices(new Intent("android.media.browse.MediaBrowserService").setPackage(app), 0))
            if (r.serviceInfo.exported && r.serviceInfo.permission == null) return new ComponentName(r.serviceInfo.packageName, r.serviceInfo.name);
        return null;
    }

    private ComponentName receiver(String app) {
        for (ResolveInfo r : context.getPackageManager().queryBroadcastReceivers(new Intent(Intent.ACTION_MEDIA_BUTTON).setPackage(app), 0))
            if (r.activityInfo.exported) return new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
        return null;
    }

    private void end(boolean plays, String why) {
        Log.i("CarOps", "music " + app + ": " + why + " after " + second + " s");
        app = null;
        Consumer<Boolean> tell = then;
        then = null;
        MediaBrowser held = browser;
        browser = null;
        if (held != null) handler.postDelayed(held::disconnect, plays ? 5000 : 0); // Until its service stands on its own feet.
        if (tell != null) tell.accept(plays);
    }

    private void drop() {
        if (browser != null) browser.disconnect();
        browser = null;
    }
}
