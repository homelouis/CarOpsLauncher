package io.github.homelouis.carops;

import android.Manifest;
import android.app.Activity;
import android.app.ActivityManager;
import android.util.Log;
import android.app.ActivityOptions;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.ImageDecoder;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Space;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.text.Collator;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.IntConsumer;

public class MainActivity extends Activity {
    private static final long SKIP_MS = 24 * 3_600_000L;
    private static final int PICK_PHOTO = 1, ASK_LOCATION = 2, ASK_BLUETOOTH = 3, ASK_HOME = 4, SLOTS = 6;
    private static final float MAP_MOST = 470;
    private static final int MAP_SLOT = SLOTS, MUSIC_SLOT = SLOTS + 1; // Chosen on the same page as the app bar.
    private static final int MIN_SHARE = 30; // Percent. Narrower than this, map apps hide their buttons.
    private static final int DRIVE_MS = 45_000;
    private static final long PICK_MS = 10_000;
    private static final int OBD_ROW = 38;
    private static final int HOME = 0, APPS = 1, SETTINGS = 2, CARE = 3, SPLIT = 4, HELP = 5, OBD = 6, OBD_CAR = 7, DIAG = 8, CAN = 9, CONTACT = 10, TRIP = 11;
    private static final int FULL = 1;
    private static final int FREEFORM = 5; // Android's windowing mode for apps in a window.
    /** Android 11, as on the Q11, does not shrink a full-screen app that is opened again with a smaller size. */
    private static final boolean OLD_WINDOWS = Build.VERSION.SDK_INT <= 30;
    private static final String OWN_SETTINGS = "@settings", CAR_SETTINGS = "@car", SPLIT_APPS = "@split", AUTO = "";
    private final String[][] sections = {{"theme", Lang.t("ธีม", "Theme")}, {"road", Lang.t("รถและถนน", "Car and road")}, {"bg", Lang.t("พื้นหลัง", "Background")}, {"look", Lang.t("หน้าตา", "Look")},
            {"apps", Lang.t("เลือกแอป", "Choose apps")}, {"care", Lang.t("ขับขี่และดูแลรถ", "Driving and care")}, {"map", Lang.t("แผนที่และอากาศ", "Map and weather")}, {"sys", Lang.t("ระบบ", "System")}};
    private final String[][] scenes = {{"road", Lang.t("ถนน", "Road")}, {"sky", Lang.t("ท้องฟ้า", "Sky")}, {"terrain", Lang.t("ภูมิประเทศ", "Terrain")}, {"bars", Lang.t("คลื่นเสียง", "Sound bars")},
            {"glow", Lang.t("แสงนุ่ม", "Soft glow")}, {"rings", Lang.t("วงแหวน", "Rings")}, {"slit", Lang.t("เส้นแสง", "Light line")}, {"alu", Lang.t("อะลูมิเนียม", "Aluminium")}, {"flute", Lang.t("กระจกลอน", "Fluted glass")}, {"fold", Lang.t("แผ่นโค้ง", "Curved sheets")},
            {"gauge", Lang.t("มาตรวัด", "Gauge")}, {"plain", Lang.t("เรียบ", "Plain")}, {"hills", Lang.t("ภูเขา", "Hills")},
            {"wave", Lang.t("คลื่น", "Waves")}, {"city", Lang.t("เมือง", "City")}, {"photo", Lang.t("รูปของฉัน", "My photo")}};
    /** Words that identify an app: they pick the first dock and give known apps a line icon. */
    private static final Object[][] KNOWN = {
            {R.drawable.ic_radio, "radio", "วิทยุ"}, {R.drawable.ic_youtube, "youtube"},
            {R.drawable.ic_phone, "phone", "dialer", "โทร"}, {R.drawable.ic_bluetooth, "bluetooth", "บลูทูธ"},
            {R.drawable.ic_camera, "camera", "กล้อง", "avin"}, {R.drawable.ic_map, "maps", "แผนที่", "waze"},
            {R.drawable.ic_music, "music", "เพลง", "spotify"}, {R.drawable.ic_video, "video", "วิดีโอ"},
            {R.drawable.ic_web, "chrome", "browser"}, {R.drawable.ic_files, "files", "ไฟล์", "file manager"}};

    private static final class App {
        String label;
        ComponentName component;
        Drawable icon;
        int line; // Line icon resource, or 0.
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final List<App> apps = new ArrayList<>();
    private SharedPreferences prefs;
    private AudioManager audio;
    private MediaSessionManager sessions;
    private CarData car;
    private Obd obd;
    private EngineRow obdRow;
    private EnginePanel obdPanel; // In the place of the map.
    private final java.util.Map<Character, TextView> obdCells = new java.util.HashMap<>(); // On the adapter's page.
    private String pickMake = "", pickModel; // While choosing the car. No model yet is null, "" is one that is not listed.
    private Drive drive;
    private Care care;
    private Session session;
    private Starter starter; // Plays music without opening its app.
    private boolean musicDue; // The car has started, and the list of apps may still be on its way.
    private boolean roadTab, peek; // Fuel and road: which of the two, and whether the panel over Home shows them instead of the shortcuts.
    private FrameLayout musicHold; // The reminder to take a break lies in the place of the music, which no map window covers.
    private int restLeft; // Seconds that the reminder still shows on Home. It waits while another page or app is open.

    private Look look;
    private Backdrop backdrop;
    private FrameLayout root, stage; // stage holds the moving background with root on top.
    private LiveView live;
    private final LiveView.State scene = new LiveView.State();
    private final ExecutorService pictures = Executors.newSingleThreadExecutor();
    private final java.util.Map<String, Bitmap> thumbs = new java.util.HashMap<>();
    private Bitmap shot;
    private String shotScene = "";
    private boolean liveFails, enter = true;
    private long demoUntil;
    private int votesRight, votesLeft; // How often the wheel agreed with GPS in corners each way, -4 to 4.
    private int wheelSide, wheelOdd; // wheelOdd counts checks in a row where a turned wheel did not turn the car.
    private long sideSince;
    private WheelView canWheel; // The car's own page.
    private TextView canAngle, canCaption;
    private String canNow = "";
    private final Runnable canTicks = this::canTick;
    private int page = HOME, slot = 0, selected = 0;
    private boolean quick, wasDark, fetching;
    private String section = "theme", undo;
    private Bitmap photo;

    // Live parts of the current screen; null when that screen is not showing.
    private boolean dateLine, dateShort, monthShort, dateWeather, dateDust;
    private TextView clock, date, song, artist, volume, heading, wxTemp, wxText, wxRange, wxDust;
    private ImageView art, play, mute, arrow, wxIcon;
    private Bar songBar, volumeBar;
    private int playInk = 0xFF07243C;
    private GaugeView gauge;
    private CompassView compass;
    // The check page, which looks again twice a second.
    private GpsCheck gps;
    private final List<CheckRow> diagRows = new ArrayList<>();
    private TextView diagTitle, diagCount, diagCaption;
    private long diagBorn;
    private boolean diagNew;
    private Boolean online; // Null while the answer is on its way.
    private final Runnable diagTicks = this::diagTick;

    // The questions of the first start. The page lies over all others while guide names its step.
    private String guide;
    private final List<String> guideSteps = new ArrayList<>();
    private boolean guideReview, guideAll, guideMoves, homeAsked, placeShut, roughAsked; // guideReview: opened from Settings or from the list at the end.
    private int guideOff; // How many are still off, in the list at the end.
    private int guideIn; // The next build moves the page in: 1 from the right, -1 from the left.
    private long guideBorn, guideDoneAt;
    private View guideBody;
    private final Runnable guideOn = this::nextGuide;
    private LinearLayout strip;
    private LinearLayout facts; // Figures of the car, on the information theme.
    private int factRows;
    private TextView evBig, evCell; // How full the drive battery is, on Home and its pages.
    private boolean evKnown;
    private final List<Runnable> tripFills = new ArrayList<>(); // Each fills one part with prices or road reports again.
    private String tripSaid = "";
    private long tripFilled;
    private boolean tripBusy;
    private String factsSaid = "";
    private Care.Item picked; // Chosen by tapping the strip; null shows the one due soonest.
    private long pickedAt;
    private final Runnable unpick = () -> { if (strip != null) fillStrip(); };
    private int shownOdo;
    private boolean asking; // A dialog is open, so the map window must stay below us.
    private ScrollView scroller;
    private String scrollKey = "";

    // The real maps app, shown as a window over the map card.
    private View mapWell;
    private final Rect mapAt = new Rect();
    private boolean started, mapShown, mapFails;
    private boolean mapOut; // A map window was opened and not covered since. mapShown can be false while it is still there.
    private boolean top; // Nothing is in front of us, not even the map.
    private long leftAt; // When another app was opened from here; 0 once we are back.
    private Runnable hunt; // Not null while huntMap() is busy.
    private int hunted, lastProbe, hunts;
    private final java.util.Set<Integer> notMaps = new java.util.HashSet<>(); // Task numbers that huntMap() need not try (again).
    private int placing, probes; // Counters: leaving the page raises placing, which stops a map on its way.
    private long mapDockedAt, touchedAt, resizedAt;
    private int mapReturns;
    private String splitShown = "";

    // Two apps side by side, as windows over these views. Index 0 is the main app, which gets the larger part.
    private final View[] wells = new View[2];
    private final Rect[] wellsAt = {new Rect(), new Rect()};
    private int picking = -1; // Which of the two is being chosen.
    private TextView splitSpeed;
    private boolean videoTold, dragging; // dragging: the line between the two apps is being moved.
    private boolean testing, windowGuess; // testWindow() is at work; it gave no answer, so go on without.
    private int windowTries, windowStops;
    private long mapAfter; // Not before this: the test window is still closing.
    private boolean leaving; // giveBack() is at work. Home stops it.
    private int search, searches; // The number of the findMap() that is at work, or 0. Home stops it, and a new one gets another number.
    private boolean mapLost; // It found nothing.
    private String openedApp; // Opened in full, to learn its task number when we are back.
    private int openedAfter, openedProbe;

    // A newer release covers Home until it is installed or skipped for a day, but only while the car is parked.
    private Update update;
    private boolean behind; // See pageBehind().
    private boolean helpMusic, helpAway; // Which help page, and whether one of its buttons opened Android's settings.
    private boolean updateShown, checking, installing, askedAgain, openUpdate; // openUpdate: the driver opened the update page, so it need not wait until the car is parked.
    private long nextCheck, movedAt;

    private final BroadcastReceiver installs = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                Intent ask = i.getParcelableExtra(Intent.EXTRA_INTENT);
                if (ask == null) return;
                pageBehind();
                startActivity(ask.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            }
            if (status == PackageInstaller.STATUS_SUCCESS) return; // Android restarts us.
            Log.w("CarOps", "install " + status + " " + i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE));
            installEnded();
        }
    };

    private MediaController media;
    private boolean listening;

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionListener = this::useSession;
    private final MediaController.Callback mediaCallback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(PlaybackState s) { showMedia(); }
        @Override public void onMetadataChanged(MediaMetadata m) { showMedia(); }
        @Override public void onSessionDestroyed() { connectMedia(); }
    };
    private final BroadcastReceiver ticks = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            // Android can drop our GPS request, for example after an app update. Ask again each minute while there is no speed.
            if (Intent.ACTION_TIME_TICK.equals(i.getAction()) && drive.speed < 0) drive.start();
            if ("android.media.VOLUME_CHANGED_ACTION".equals(i.getAction())
                    || "android.media.STREAM_MUTE_CHANGED_ACTION".equals(i.getAction())) { showVolume(); return; }
            if (isDark() != wasDark || mustUpdate() != updateShown || page == HOME && look != null && !wasDark && look.dark != darkPicture(background())) build(); else showTime();
            refreshWeather();
            refreshTrip();
            checkUpdate(false);
        }
    };
    private BroadcastReceiver power;
    private long parkedAt; // The engine went off.
    private final BroadcastReceiver packages = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { loadApps(); }
    };
    private final Runnable dockMap = this::dockMapNow;
    private final Runnable progress = new Runnable() {
        @Override public void run() { showProgress(); feed(); if (starter.carStarted()) musicDue = true; if (musicDue && !apps.isEmpty()) playOn(); handler.postDelayed(this, 1000); }
    };

    /** Goes on while another app is in front, unlike progress. */
    private final Runnable driving = new Runnable() {
        @Override public void run() {
            handler.removeCallbacks(this);
            if (session == null) return;
            if (session.tick(started ? drive.speed : -1)) rest();
            else if (session.hours() == 0 && restLeft > 0) endRest(); // A new drive.
            else if (restLeft > 0 && started && musicHold != null && --restLeft == 0) endRest();
            if (started && gauge != null) gauge.setDrive(session.time());
            handler.postDelayed(this, session.next() + (started ? 0 : 4000));
        }
    };

    // ---- Lifecycle ----

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("home", MODE_PRIVATE);
        mapFails = mapGone();
        audio = getSystemService(AudioManager.class);
        sessions = getSystemService(MediaSessionManager.class);
        care = new Care(prefs);
        car = new CarData(this, prefs, this::showCar, () -> { if (started && look != null) feed(); });
        drive = new Drive(this, prefs, car, this::onSpeed);
        gps = new GpsCheck(this);
        obd = new Obd(this, prefs, this::obdChanged, this::showObd);
        obd.unitMake = CarBox.listed(android.provider.Settings.System.getInt(getContentResolver(), "SETTING_FACTORY_CAR", 0));
        if (prefs.getBoolean("driveTime", true)) session = new Session(this, prefs);
        handler.post(driving);
        starter = new Starter(this, prefs);
        photo = BitmapFactory.decodeFile(photoFile().getPath());
        stage = new FrameLayout(this);
        root = new FrameLayout(this);
        stage.addView(root, new FrameLayout.LayoutParams(-1, -1));
        // Three starts in a row that ended early: the moving background may be what this unit cannot take.
        // Here the card starts with a button; Settings can still turn the map on. Android 9 leaves parts of the old map around a window that
        // got smaller. A Redmi tablet kept the place of the window but not its size, so the map lay over the speed.
        if ((Build.VERSION.SDK_INT < 29 || Build.MANUFACTURER.equalsIgnoreCase("Xiaomi")) && !prefs.contains("embed")) prefs.edit().putBoolean("embed", false).apply();
        liveFails = !LiveView.supported(this) || prefs.getInt("liveTries", 0) >= 3;
        // The unit's own top bar takes part of the screen, so measure what is really ours.
        root.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) { resizedAt = SystemClock.uptimeMillis(); handler.post(this::build); }
        });
        setContentView(stage);

        IntentFilter f = new IntentFilter(Intent.ACTION_PACKAGE_ADDED);
        f.addAction(Intent.ACTION_PACKAGE_REMOVED);
        f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        registerReceiver(packages, f);
        IntentFilter done = new IntentFilter(Update.RESULT);
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(installs, done, RECEIVER_NOT_EXPORTED); else registerReceiver(installs, done);
        power = Parked.listen(this, this::onPower);
        loadApps();
        closeOthers();
        String setup = prefs.getString("setup", null);
        if (setup != null && !setup.equals("done")) resumeGuide(setup);
        else if (setup == null && !prefs.contains("side") && freshInstall()) startGuide();
        if (guide == null && !drive.allowed() && state == null) askLocation();
    }

    @Override protected void onStart() {
        super.onStart();
        IntentFilter f = new IntentFilter(Intent.ACTION_TIME_TICK);
        f.addAction(Intent.ACTION_TIME_CHANGED);
        f.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        f.addAction("android.media.VOLUME_CHANGED_ACTION");
        f.addAction("android.media.STREAM_MUTE_CHANGED_ACTION");
        registerReceiver(ticks, f);
        car.start();
        obd.start();
        drive.start();
        connectMedia();
        handler.post(progress);
        if (page == HELP) helpBack();
        if (guide != null) checkGuide(); else if (page == DIAG || page == CAN) build();
        if (look != null && (isDark() != wasDark || mustUpdate() != updateShown || lowMemory() && live == null && moving(background()))) build();
        checkUpdate(false);
        showAll();
        refreshWeather();
        started = true;
        if (!windowsOn() && (prefs.contains("winTest") || prefs.contains("mapStays"))) prefs.edit().remove("winTest").remove("mapStays").apply(); // Test again when it is back on.
        if (hunt != null) huntEnds();
        if (prefs.getBoolean("parkedHome", false) || prefs.contains("updating")) prefs.edit().remove("parkedHome").remove("updating").apply(); // Home is back.
        handler.post(driving);
        leftAt = 0;
        if (openedApp != null) {
            String app = openedApp;
            openedApp = null;
            if (openedProbe == probes) probe(after -> { if (after - openedAfter == 2) prefs.edit().putInt("task:" + app, openedAfter + 1).apply(); });
        }
        if (live != null) { live.onResume(); live.show(homeShown()); }
        dockMapSoon();
    }

    /** Android 9 has no onTopResumedActivityChanged(). There only one app is resumed, so this means the same. The touch that caused it comes a moment later. */
    @Override protected void onResume() {
        super.onResume();
        handler.postDelayed(() -> { if (started) helpAway = false; }, 600); // Not at once: onNewIntent() still needs it when Home was pressed.
        if (Build.VERSION.SDK_INT < 29) handler.postDelayed(() -> onTopResumedActivityChanged(true), 100);
    }

    /** We are in front again, for example after Back closed the full map. */
    @Override public void onTopResumedActivityChanged(boolean top) {
        this.top = top;
        if (!top || !started || search != 0) return;
        long now = SystemClock.uptimeMillis();
        // Android sometimes lifts Home over the map after a touch. Without a touch, the window went away by itself: do not loop.
        if (mapShown) { if (now - mapDockedAt < 5000 && now - touchedAt > 1500) mapWentAway(); else mapReturns = 0; }
        mapShown = false;
        dockMapSoon();
    }

    /** Some units put the map window away as soon as it opens. Trying again and again would only make the card flash. */
    private void mapWentAway() {
        mapReturns++;
        if (page == SPLIT || prefs.getBoolean("mapStays", false)) { if (mapReturns >= 4) stopDocking(); return; }
        if (mapReturns < 4) return;
        prefs.edit().putLong("mapGone", installedAt()).apply();
        stopDocking();
    }

    /** The map never stayed in the card on this unit. An update of CarOps or the switch in Settings tries again. */
    private boolean mapGone() { return prefs.getLong("mapGone", 0) == installedAt(); }

    private long installedAt() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).lastUpdateTime; } catch (PackageManager.NameNotFoundException e) { return -1; }
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        touchedAt = SystemClock.uptimeMillis();
        return super.dispatchTouchEvent(e);
    }

    @Override protected void onStop() {
        started = mapShown = mapOut = false;
        handler.removeCallbacks(canTicks);
        handler.removeCallbacks(diagTicks);
        gps.stop();
        if (live != null) { live.show(false); live.onPause(); }
        demoUntil = 0;
        // A window leaves us visible. If maps covered us instead, it was already open in full. Android gives apps no way
        // to shrink it, so stop trying, or Home could never be reached.
        if (mapDockedAt != 0 && SystemClock.uptimeMillis() - mapDockedAt < 3000) {
            if (OLD_WINDOWS && page == HOME && lastProbe > 0) huntMap();
            else if (OLD_WINDOWS && page == SPLIT) handler.postDelayed(() -> { if (!started) stopDocking(); }, 1500); // shrinkMap() may still fix it.
            else stopDocking();
        }
        mapDockedAt = 0;
        handler.removeCallbacks(dockMap);
        unregisterReceiver(ticks);
        handler.removeCallbacks(progress);
        car.stop();
        obd.stop();
        drive.stop();
        if (listening) sessions.removeOnActiveSessionsChangedListener(sessionListener);
        listening = false;
        setController(null);
        super.onStop();
    }

    /** On units with little memory the moving background makes room for the app in front. onStart() makes it again. */
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (!started && lowMemory() && level >= TRIM_MEMORY_RUNNING_LOW && level != TRIM_MEMORY_UI_HIDDEN) dropLive();
    }

    @Override protected void onDestroy() {
        handler.removeCallbacks(driving);
        handler.removeCallbacks(guideOn);
        unregisterReceiver(packages);
        unregisterReceiver(installs);
        unregisterReceiver(power);
        obd.destroy();
        starter.stop();
        worker.shutdownNow();
        pictures.shutdownNow();
        super.onDestroy();
    }

    /** See Parked. Nothing to do when another app covers Home: the unit may bring that one back. */
    private void onPower(boolean on) {
        parkedAt = 0;
        prefs.edit().putBoolean("parkedHome", !on && started).apply();
        if (on) { musicDue = true; dockMapSoon(); return; }
        musicDue = false;
        starter.stop();
        if (!started) return;
        parkedAt = SystemClock.uptimeMillis();
        placing++; // A map on its way would come out on top.
        mapShown = false;
        startActivity(new Intent(this, Parked.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
    }

    /** The Home button was pressed while we were already open. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("stay", false)) return; // Sent by coverMap().
        if (mapShown && !prefs.getBoolean("mapStays", false) && SystemClock.uptimeMillis() - mapDockedAt < 2500) mapWentAway(); // Once may be the driver, but not that fast every time.
        mapShown = false; // Home now lies on top of the map window.
        leftAt = 0;
        leaving = false;
        search = 0;
        if (page == HELP && helpAway) return; // Back from Android's settings, to the next step.
        if (guide != null && (helpAway || !prefs.getString("setup", "done").equals("done"))) { checkGuide(); return; }
        boolean asked = guide != null && page == HOME; // Opened from the map card, so go() sees no change.
        guide = null;
        guideReview = false;
        go(HOME);
        if (asked) build();
        dockMapSoon();
    }

    @Override public void onBackPressed() {
        if (openUpdate) { openUpdate = false; build(); }
        else if (guide != null) backGuide();
        else if (page == SPLIT && picking >= 0 && splitApp(0) != null && splitApp(1) != null) pickFor(-1);
        else if (page == SETTINGS && section.equals("paint")) { section = "road"; build(); }
        else if (page == OBD || page == DIAG || page == CAN || page == CONTACT) go(SETTINGS);
        else if (page == OBD_CAR && pickModel != null) { pickModel = null; build(); }
        else if (page == OBD_CAR) go(OBD);
        else if (page != HOME || quick) go(HOME); // Home never exits.
    }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (code == ASK_LOCATION) {
            drive.start();
            boolean more = roughly() && !roughAsked; // After the approximate place Android asks once more, for the precise one.
            roughAsked = roughly();
            placeShut = !more && !drive.allowed() && r.length > 0 && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION);
            if (guide != null) checkGuide(); else build();
        }
        if (code == ASK_BLUETOOTH) { if (obd.missing().length == 0) obd.search(); else build(); }
    }

    // ---- Screens ----

    private void go(int to) {
        boolean same = page == to && !quick && !openUpdate;
        openUpdate = false;
        if (to != HOME || page == SPLIT) coverMap();
        if (page == SPLIT && to != SPLIT) mapFails = mapGone(); // That was about the two apps, not the map card.
        if (page == OBD && to != OBD) obd.endSearch();
        page = to;
        quick = false;
        if (!same) build();
    }

    private boolean isDark() {
        String m = prefs.getString("mode", "auto");
        int h = java.time.LocalTime.now().getHour();
        return m.equals("dark") || m.equals("auto") && (h >= 18 || h < 6);
    }

    private void set(String key, Object v) {
        SharedPreferences.Editor e = prefs.edit();
        if (v instanceof Boolean) e.putBoolean(key, (Boolean) v);
        else if (v instanceof Integer) e.putInt(key, (Integer) v);
        else e.putString(key, (String) v);
        e.apply();
        if (key.equals("music")) connectMedia();
        if (key.equals("lowMemory")) prefs.edit().remove("lowLevel").remove("lowUses").apply();
        if (key.equals("driveTime")) { // Off and on starts again from zero.
            session = v.equals(true) ? new Session(this, prefs) : null;
            if (session != null) session.restart();
            restLeft = 0;
            handler.post(driving);
        }
        if (key.equals("embed") || key.equals("nav")) { // Try again.
            prefs.edit().remove("mapGone").remove("mapStays").remove("winTest").apply();
            mapFails = windowGuess = false;
            mapReturns = windowTries = windowStops = 0;
        }
        build();
    }

    private void build() {
        int w = root.getWidth(), h = root.getHeight();
        if (w == 0 || h == 0 || isDestroyed()) return;
        int keep = scroller == null ? 0 : scroller.getScrollY();
        String key = guide != null ? guide : page + section;
        wasDark = isDark();
        updateShown = mustUpdate();
        boolean home = homeShown();
        String bg = background();
        boolean moving = LiveView.SCENES.contains(bg);
        look = new Look(home ? Look.unit(w, h) : (guide != null || page == DIAG || page == CAN || page == CONTACT || page == TRIP) && !updateShown && Look.tall(w, h) ? w / 880f : Math.min(w / 1250f, h / 696f), wasDark || home && darkPicture(bg), home, prefs.getInt("glass", 4));
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(look.dark ? 0xFF17191C : 0xFFFBFCFD)); // Shows behind the top bar.
        // Dark icons on a light screen.
        if (Build.VERSION.SDK_INT >= 30) getWindow().getInsetsController().setSystemBarsAppearance(look.dark ? 0 : 8 | 16, 8 | 16);
        else getWindow().getDecorView().setSystemUiVisibility(look.dark ? 0 : View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        root.removeAllViews();
        clock = date = song = artist = volume = heading = wxTemp = wxText = wxRange = wxDust = null;
        art = play = mute = arrow = wxIcon = null;
        songBar = volumeBar = null;
        gauge = null;
        musicHold = null;
        compass = null;
        strip = null;
        facts = null;
        evBig = evCell = null;
        tripFills.clear();
        factsSaid = "";
        shownOdo = odo();
        obdRow = null;
        obdPanel = null;
        obdCells.clear();
        mapWell = null;
        wells[0] = wells[1] = null;
        splitSpeed = null;
        scroller = null;
        guideBody = null;
        diagRows.clear();

        useLive(moving, bg, home);
        backdrop = new Backdrop(this, look, bg, photo, moving && home, !moving ? null : bg.equals(shotScene) ? shot : thumb(bg));
        root.addView(backdrop, new FrameLayout.LayoutParams(-1, -1));
        if (updateShown) {
            coverMap();
            root.addView(updatePage(), new FrameLayout.LayoutParams(-1, -1));
        } else if (guide != null) {
            coverMap();
            root.addView(guidePage(), new FrameLayout.LayoutParams(-1, -1));
        } else if (page == HOME) {
            Theme theme = theme();
            root.addView(theme.id.equals("now") && !Look.tall(w, h) && !mapSide().equals("off") ? home() : home(theme), new FrameLayout.LayoutParams(-1, -1));
            if (quick) root.addView(peek ? tripPanel() : quickPanel());
            dockMapSoon();
        } else if (page == SPLIT && picking < 0) {
            root.addView(splitPage(), new FrameLayout.LayoutParams(-1, -1));
            dockMapSoon();
        } else {
            LinearLayout sheet = box(true);
            sheet.setClickable(true);
            sheet.setPadding(px(40), px(16), px(40), px(28));
            backdrop.applyGlass(sheet, 0, look.sheet);
            if (page == APPS) appsPage(sheet);
            else if (page == SETTINGS) settingsPage(sheet);
            else if (page == SPLIT) splitPicker(sheet);
            else if (page == HELP) helpPage(sheet);
            else if (page == OBD) obdPage(sheet);
            else if (page == DIAG) diagPage(sheet);
            else if (page == CAN) canPage(sheet);
            else if (page == TRIP) tripPage(sheet);
            else if (page == CONTACT) contactPage(sheet);
            else if (page == OBD_CAR) obdCarPage(sheet);
            else carePage(sheet);
            root.addView(sheet, new FrameLayout.LayoutParams(-1, -1));
        }
        if (scroller != null && key.equals(scrollKey) && keep > 0) {
            ScrollView s = scroller;
            s.post(() -> s.scrollTo(0, keep));
        }
        scrollKey = key;
        showAll();
        diagTick();
        canTick();
    }

    // ---- Updates ----

    private void onSpeed() {
        learnWheel();
        if (drive.speed > 5) movedAt = SystemClock.elapsedRealtime();
        if (look != null && mustUpdate() != updateShown) build();
        if (page == SPLIT && drive.speed > 5) stopVideo();
        showSpeed();
    }

    /** Parked: not driven since start-up, or standing for three minutes, which is longer than a red light. Without GPS, as in a garage, ten. */
    private boolean parked() {
        return drive.speed <= 5 && (movedAt == 0 || SystemClock.elapsedRealtime() - movedAt > (drive.speed >= 0 ? 180_000 : 600_000));
    }

    /** By itself the update page only covers the screen of a parked car. Opened by hand it shows at any time. */
    private boolean mustUpdate() { return update != null && (openUpdate || parked() && !skipped()); }

    private void showUpdate() {
        openUpdate = true;
        quick = false;
        build();
    }

    private boolean skipped() {
        long left = prefs.getLong("skipUntil", 0) - System.currentTimeMillis();
        return update.version.equals(prefs.getString("skip", "")) && left > 0 && left <= SKIP_MS; // The clock may have been set back.
    }

    /** Every hour, or in ten minutes when it fails, for example without internet. Goes on after one is found, for a still newer one. */
    private void checkUpdate(boolean asked) {
        if (installing || !asked && SystemClock.elapsedRealtime() < nextCheck) return;
        if (asked && update != null) { showUpdate(); return; }
        if (asked) say(Lang.t("กำลังตรวจและโหลดอัปเดต รอสักครู่", "Checking for updates and downloading. One moment"));
        if (checking) { askedAgain |= asked; return; } // The answer of the check that is running is for this tap too.
        checking = true;
        Update have = update;
        askedAgain = asked;
        worker.execute(() -> {
            Update found = null;
            boolean ok = false;
            try { found = Update.find(this, have); ok = true; } catch (Exception e) { Log.w("CarOps", "update check", e); }
            Update u = found;
            boolean fine = ok;
            runOnUiThread(() -> {
                checking = false;
                nextCheck = SystemClock.elapsedRealtime() + (fine ? 3_600_000L : 600_000L);
                if (u != null && !installing) update = u;
                boolean tell = askedAgain;
                if (tell) prefs.edit().remove("skip").apply();
                if (tell && update != null) {
                    if (page == SETTINGS) openUpdate = true;
                    else if (!parked()) say(Lang.t("อัปเดตพร้อมแล้ว กดได้ที่ ทางลัด", "The update is ready. Open it from Shortcuts")); // Went on to the map meanwhile: do not cover it.
                }
                else if (tell && update == null) say(fine ? Lang.t("ใช้เวอร์ชันล่าสุดอยู่แล้ว", "You have the latest version") : Lang.t("ตรวจอัปเดตไม่ได้ ลองใหม่ตอนมีเน็ต", "Could not check. Try again with internet"));
                if (mustUpdate() != updateShown || updateShown && u != null) build();
            });
        });
    }

    /** An upright screen: see Look.tall(). */
    private boolean upright() { return Look.tall(root.getWidth(), root.getHeight()); }

    private boolean homeShown() { return page == HOME && !updateShown && guide == null; }

    /** False after an update: those drivers already know their screen. */
    private boolean freshInstall() {
        try {
            android.content.pm.PackageInfo p = getPackageManager().getPackageInfo(getPackageName(), 0);
            return p.firstInstallTime == p.lastUpdateTime;
        } catch (android.content.pm.PackageManager.NameNotFoundException e) { return false; }
    }

    // ---- First start ----

    /** One question a page. Asks only for what this unit does not have yet. */
    private void startGuide() {
        guideSteps.clear();
        if (Trip.shown()) guideSteps.add("power");
        guideSteps.add("side");
        if (!guideDone("home")) guideSteps.add("home");
        if (!guideDone("place")) guideSteps.add("place");
        guideSteps.add("map");
        if (!guideDone("window")) guideSteps.add("window");
        guideSteps.add("music");
        if (!guideDone("access")) guideSteps.add("access");
        guideSteps.add("end");
        guide = "hello";
        prefs.edit().putString("setup", guide).putString("setupSteps", TextUtils.join(",", guideSteps)).apply();
        guideBorn = SystemClock.uptimeMillis();
        guideIn = 1;
    }

    /** Goes on after a restart of the unit, which window mode needs, or after the app was closed. */
    private void resumeGuide(String at) {
        guideSteps.clear();
        Collections.addAll(guideSteps, prefs.getString("setupSteps", "end").split(","));
        guide = guideSteps.contains(at) ? at : "hello";
        guideBorn = SystemClock.uptimeMillis();
    }

    /** Opened from its icon and later as the home screen, there are two of us. The first is of no use any more. */
    private void closeOthers() {
        if (getIntent().hasCategory(Intent.CATEGORY_HOME)) for (android.app.ActivityManager.AppTask task : getSystemService(android.app.ActivityManager.class).getAppTasks()) {
            android.app.ActivityManager.RecentTaskInfo info = task.getTaskInfo();
            if (info != null && info.id != getTaskId() && info.baseIntent.getComponent() != null && info.baseIntent.getComponent().getClassName().equals(MainActivity.class.getName())) task.finishAndRemoveTask();
        }
    }

    /** From Settings, or from the list at the end: each step comes back to the list. */
    private void openGuide(String at) {
        guideReview = true;
        showGuide(at, 1);
    }

    private void showGuide(String to, int way) {
        guide = to;
        guideAll = homeAsked = false;
        guideBorn = SystemClock.uptimeMillis();
        guideDoneAt = guideDone(to) ? 1 : 0; // Long ago, so the tick does not draw itself again.
        guideIn = way;
        if (!guideReview) prefs.edit().putString("setup", to).apply();
        build();
    }

    /** The old question leaves, then the new one comes in. */
    private void turnGuide(String to, int way) {
        handler.removeCallbacks(guideOn);
        if (guideMoves || guide == null) return;
        if (guideBody == null || still()) { showGuide(to, way); return; }
        guideMoves = true;
        guideBody.animate().alpha(0).translationX(-way * px(40)).setDuration(150).start();
        handler.postDelayed(() -> { guideMoves = false; if (guide != null) showGuide(to, way); }, 160); // Not at the end of the animation: a rebuild would lose that.
    }

    private void nextGuide() {
        if (guide == null) return;
        if (guide.equals("end")) endGuide(false);
        else turnGuide(guideReview ? "end" : guideSteps.get(guideSteps.indexOf(guide) + 1), 1); // Hello is not in the list: -1.
    }

    private void backGuide() {
        int n = guideSteps.indexOf(guide);
        if (guideReview) { if (guide.equals("end")) endGuide(false); else turnGuide("end", -1); }
        else if (!guide.equals("hello")) turnGuide(n <= 0 ? "hello" : guideSteps.get(n - 1), -1);
    }

    private void endGuide(boolean skipped) {
        handler.removeCallbacks(guideOn);
        boolean first = !guideReview;
        guide = null;
        guideReview = guideMoves = false;
        prefs.edit().putString("setup", "done").remove("setupSteps").commit(); // Before we close ourselves.
        if (skipped) say(Lang.t("เปิดอีกครั้งได้ที่ ตั้งค่า > ระบบ > ตัวช่วยตั้งค่า", "Open it again in Settings > System > Setup guide"));
        if (isHome() && !getIntent().hasCategory(Intent.CATEGORY_HOME)) { asHome(); return; }
        if (first) enter = true;
        build();
    }

    /** Started from its icon we are an ordinary app, and Android puts the map window behind those at every touch. As the home screen it stays in front. */
    private void asHome() {
        Context app = getApplicationContext();
        finishAndRemoveTask();
        Updated.goHome(app);
    }

    /** Back from Android's settings or its question: did it work? Then show the tick and go on. */
    private void checkGuide() {
        if (guide == null) return;
        if (guideDoneAt == 0 && guideDone(guide)) {
            guideDoneAt = SystemClock.uptimeMillis();
            handler.removeCallbacks(guideOn);
            if (!guide.equals("window")) handler.postDelayed(guideOn, 1500); // Window mode needs a restart, so let the driver read that.
        }
        build();
    }

    private boolean guideDone(String step) {
        switch (step) {
            case "home": return isHome();
            case "place": return drive.allowed() && locationOn();
            case "window": return windowsOn() || !mapInCard();
            case "access": return listening;
            default: return false;
        }
    }

    private boolean isHome() {
        ResolveInfo now = getPackageManager().resolveActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return now != null && getPackageName().equals(now.activityInfo.packageName);
    }

    /** Android 12 and newer let the driver give only the approximate place. */
    private boolean roughly() { return !drive.allowed() && checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED; }

    private boolean locationOn() { return getSystemService(android.location.LocationManager.class).isLocationEnabled(); }

    /** See onCreate(): on some units the map card starts with a button. */
    private boolean mapInCard() { return Build.VERSION.SDK_INT >= 29 && prefs.getBoolean("embed", true) && mapSide().equals("map") && !infoTheme(); }

    /** What the home screen has on the map's side: map, obd (values from the car) or off. */
    private String mapSide() {
        String s = prefs.getString("mapSide", "map");
        return s.equals("info") && !Trip.shown() ? "map" : s;
    }

    private Theme theme() {
        Theme t = Theme.of(prefs.getString("theme", "now"));
        return t.id.equals("info") && !Trip.shown() ? Theme.of("now") : t;
    }

    private boolean infoTheme() { return theme().id.equals("info"); }

    /** What the car runs on. Its fuel is then the one shown first. */
    private final String[][] powers = {{"petrol", Lang.t("เบนซิน", "Petrol"), "g95"}, {"diesel", Lang.t("ดีเซล", "Diesel"), "d"}, {"lpg", "LPG", "lpg"}, {"ev", Lang.t("ไฟฟ้า EV", "Electric"), ""}};
    private static final int[] POWER_ICONS = {R.drawable.ic_fuel, R.drawable.ic_drop, R.drawable.ic_gas, R.drawable.ic_ev};

    private String power() { return prefs.getString("power", ""); }

    private boolean ev() { return power().equals("ev"); }

    private void usePower(String[] p) {
        SharedPreferences.Editor e = prefs.edit().putString("power", p[0]);
        if (!p[2].isEmpty() && !p[0].equals(power())) e.putString("fuel", p[2]);
        e.apply();
    }

    /** Fuel and roads are on the home screen already. */
    private boolean infoHome() { return infoTheme() || mapSide().equals("info"); }

    private boolean still() { return prefs.getString("motion", "full").equals("off") || !android.animation.ValueAnimator.areAnimatorsEnabled(); }

    private void askHome() {
        if (Build.VERSION.SDK_INT >= 29 && !homeAsked) {
            android.app.role.RoleManager roles = getSystemService(android.app.role.RoleManager.class);
            if (roles != null && roles.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME)) {
                try { startActivityForResult(roles.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME), ASK_HOME); return; } catch (RuntimeException e) { Log.w("CarOps", "role", e); }
            }
        }
        homeAsked = true;
        open(new Intent(Settings.ACTION_HOME_SETTINGS));
        build();
    }

    private void askPlace() {
        if (drive.allowed()) open(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
        else if (placeShut) open(appDetails()); // Android does not ask any more.
        else askLocation();
    }

    private String guideTitle() {
        switch (guide) {
            case "hello": return Lang.t("มาตั้งค่า CarOps กัน", "Let's set up CarOps");
            case "power": return Lang.t("รถของคุณใช้พลังงานอะไร", "What does your car run on?");
            case "side": return Lang.t("พวงมาลัยรถคุณอยู่ฝั่งไหน", "Which side is your steering wheel on?");
            case "home": return guideDoneAt != 0 ? Lang.t("CarOps เป็นหน้าหลักแล้ว", "CarOps is your home screen") : Lang.t("ให้ CarOps เป็นหน้าหลักไหม", "Make CarOps your home screen?");
            case "place": return guideDoneAt != 0 ? Lang.t("เปิดตำแหน่งแล้ว", "Location is on") : Lang.t("เปิดตำแหน่งไหม", "Turn on location?");
            case "map": return Lang.t("ใช้แผนที่ตัวไหน", "Which map do you use?");
            case "window": return Lang.t("แสดงแผนที่บนหน้าหลักไหม", "Show the map on the home screen?");
            case "music": return Lang.t("ฟังเพลงจากแอปไหน", "Which app plays your music?");
            case "access": return guideDoneAt != 0 ? Lang.t("คุมเพลงได้แล้ว", "Music control is on") : Lang.t("ให้ CarOps คุมเพลงไหม", "Let CarOps control your music?");
            default: return Lang.t("พร้อมใช้งานแล้ว", "Ready to go");
        }
    }

    private String guideText() {
        switch (guide) {
            case "hello": return Lang.t("ตอบทีละข้อ แล้วกดปุ่มเดียวเพื่อไปเปิดสิ่งที่ต้องใช้ ข้ามข้อไหนก็ได้", "One question at a time, with a button to the right settings page. You can skip any of them");
            case "power": return Lang.t("เพื่อแสดงราคาและปั๊มหรือที่ชาร์จให้ตรงกับรถ ไฮบริดเลือกเบนซิน", "To show the right price, and stations or chargers. For a hybrid choose petrol");
            case "side": return Lang.t("ปุ่มที่ใช้บ่อยจะอยู่ใกล้คนขับ", "The main buttons go near the driver");
            case "home": return guideDoneAt != 0 ? Lang.t("CarOps จะเปิดเองทุกครั้งที่สตาร์ทรถ", "CarOps opens by itself each time the car starts")
                    : homeAsked || Build.VERSION.SDK_INT < 29 ? Lang.t("ในหน้าถัดไปแตะ \"แอปหน้าแรก\" แล้วเลือก CarOps ถ้าไม่มีให้เลือก กดปุ่ม Home ของจอ เลือก CarOps แล้วกด \"ตลอด\"", "On the next page tap \"Home app\" and choose CarOps. If it is not there, press the unit's Home button, choose CarOps, then \"Always\"")
                    : Lang.t("เปิดเองทุกครั้งที่สตาร์ทรถ และแผนที่ไม่หายเวลาแตะจอ สลับกลับหน้าเดิมได้ตลอด", "It opens each time the car starts, and the map stays when you touch the screen. You can switch back at any time");
            case "place": return guideDoneAt != 0 ? Lang.t("แสดงความเร็ว เข็มทิศ และอากาศได้แล้ว", "Speed, compass and weather are on")
                    : drive.allowed() ? Lang.t("CarOps ได้สิทธิ์แล้ว แต่จอปิดตำแหน่งอยู่ กดแล้วเปิดสวิตช์ในหน้าถัดไป", "CarOps is allowed, but location is off on this unit. Turn on the switch on the next page")
                    : roughly() && placeShut ? Lang.t("ตอนนี้ให้แค่ตำแหน่งคร่าว ๆ ความเร็วจะไม่ขึ้น กดแล้วเลือก สิทธิ์ > ตำแหน่ง แล้วเปิด \"ใช้ตำแหน่งที่แน่นอน\"", "Only the approximate location is allowed, which gives no speed. Tap the button, then Permissions > Location, and turn on \"Use precise location\"")
                    : roughly() ? Lang.t("ตอนนี้ให้แค่ตำแหน่งคร่าว ๆ ความเร็วจะไม่ขึ้น กดแล้วเลือกตำแหน่งที่แน่นอน", "Only the approximate location is allowed, which gives no speed. Tap the button and choose the precise one")
                    : placeShut ? Lang.t("จอไม่ถามซ้ำแล้ว กดเปิดหน้าของ CarOps เลือก สิทธิ์ > ตำแหน่ง > อนุญาต", "The unit does not ask again. On the page of CarOps choose Permissions > Location > Allow")
                    : Lang.t("ใช้แสดงความเร็ว เข็มทิศ อากาศ และค่าฝุ่นตรงที่รถอยู่", "For the speed, compass, weather and dust where your car is");
            case "map": return Lang.t("แอปนี้จะอยู่ในการ์ดแผนที่บนหน้าหลัก", "It goes in the map card on the home screen");
            case "window": return guideDoneAt != 0 && !windowsAllowed() ? Lang.t("เปิดแล้ว แผนที่จะขึ้นหลังรีสตาร์ทจอ ตั้งค่าข้ออื่นต่อก่อนได้", "Turned on. The map shows after you restart the unit. You can finish the other steps first")
                    : Lang.t("ต้องเปิดโหมดหน้าต่างของจอก่อน ทำครั้งเดียว ใช้แบ่งจอได้ด้วย", "The unit needs window mode for this. You do it once, and split screen works too");
            case "music": return Lang.t("ปุ่มเพลงบนหน้าหลักจะคุมแอปนี้ เลือกอัตโนมัติถ้าใช้หลายแอป", "The music buttons control this app. Choose Auto if you use several");
            case "access": return guideDoneAt != 0 ? Lang.t("เห็นชื่อเพลงและเปลี่ยนเพลงจากหน้าหลักได้แล้ว", "You can see and change songs on the home screen")
                    : Build.VERSION.SDK_INT >= 33 ? Lang.t("เพื่อเห็นชื่อเพลงและเปลี่ยนเพลงจากหน้าหลัก CarOps ไม่อ่านข้อความแจ้งเตือน", "To see and change songs on the home screen. CarOps never reads your notifications")
                    : Lang.t("เปิดสวิตช์ CarOps ในหน้าถัดไป แล้วกดย้อนกลับ จอเรียกสิทธิ์นี้ว่าการเข้าถึงการแจ้งเตือน แต่ CarOps ใช้ดูและเปลี่ยนเพลงเท่านั้น", "Turn on CarOps on the next page, then go back. Android calls this notification access, but CarOps only uses it to show and change songs");
            default: return Lang.t("แตะเพื่อเปลี่ยน กลับมาหน้านี้ได้ที่ ตั้งค่า > ระบบ > ตัวช่วยตั้งค่า", "Tap to change. This page is also in Settings > System > Setup guide");
        }
    }

    private View guidePage() {
        boolean tall = upright(), power = guide.equals("power"), side = power || guide.equals("side"), hello = guide.equals("hello"), end = guide.equals("end"), done = guideDoneAt != 0;
        boolean asks = !done && (guide.equals("home") || guide.equals("place") || guide.equals("access") && Build.VERSION.SDK_INT < 33);
        LinearLayout sheet = box(true);
        sheet.setClickable(true);
        sheet.setPadding(px(48), px(22), px(48), px(34));
        backdrop.applyGlass(sheet, 0, look.sheet);

        LinearLayout top = box(false);
        top.setGravity(Gravity.CENTER_VERTICAL);
        int n = guideSteps.indexOf(guide), all = guideSteps.size();
        if (!guideReview) for (int i = 0; i < all; i++) {
            Bar b = new Bar(look.soft, look.accent);
            b.set(i < n || i == n && guideIn <= 0 ? 1 : 0);
            if (i == n && guideIn > 0) {
                if (still()) b.set(1);
                else {
                    android.animation.ValueAnimator fill = android.animation.ValueAnimator.ofFloat(0, 1).setDuration(520);
                    fill.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
                    fill.addUpdateListener(v -> b.set((float) v.getAnimatedValue()));
                    fill.start();
                }
            }
            if (i > 0) gap(top, 8);
            top.addView(b, size(0, 6, 1));
        } else top.addView(new Space(this), size(0, 1, 1));
        TextView leave = text(guideReview ? Lang.t("ปิด", "Close") : Lang.t("ข้ามทั้งหมด", "Skip all"), 21, look.dim, false);
        leave.setGravity(Gravity.CENTER);
        leave.setPadding(px(22), 0, px(22), 0);
        press(leave, 0, 24, v -> { if (guideReview) backGuide(); else endGuide(true); });
        if (guideReview ? asks : !hello && !end) { gap(top, 14); top.addView(leave, size(-2, 60, 0)); }
        sheet.addView(top, size(-1, 60, 0));
        gap(sheet, 14);

        LinearLayout body = box(tall);
        guideBody = body;
        LinearLayout side2 = box(true);
        List<View> comes = new ArrayList<>(); // In the order in which they come in.
        TextView title = text(guideTitle(), side || tall ? 40 : 42, look.ink, true);
        TextView about = text(guideText(), 23, look.dim, false);
        for (TextView t : new TextView[]{title, about}) {
            t.setSingleLine(false);
            t.setEllipsize(null);
            t.setLineSpacing(0, 1.14f);
            if (side) t.setGravity(Gravity.CENTER);
            comes.add(t);
        }
        if (!side) {
            FrameLayout frame = new FrameLayout(this);
            frame.setBackground(round(look.dark ? 0x1AFFFFFF : 0xFFE6EFF6, 40)); // The usual grey looks dirty under blue light.
            frame.setClipToOutline(true);
            frame.addView(new GuideArt(this, look, guide, still(), guideBorn, guideDoneAt), new FrameLayout.LayoutParams(-1, -1));
            comes.add(0, frame);
            body.addView(frame, tall ? size(-1, 0, 1) : size(440, -1, 0));
            gap(body, tall ? 40 : 56);
        }
        boolean list = guide.equals("map") || guide.equals("music") || guide.equals("window") || end || guide.equals("access") && !done && Build.VERSION.SDK_INT >= 33;
        side2.setGravity(list || side ? Gravity.TOP : Gravity.CENTER_VERTICAL);
        if (side) side2.setGravity(Gravity.CENTER);
        side2.addView(title, size(-1, -2, 0));
        gap(side2, 12);
        side2.addView(about, size(-1, -2, 0));
        if (side) {
            gap(side2, 34);
            View both = power ? powerCards(tall) : sideCards(tall);
            comes.add(both);
            side2.addView(both, size(-2, -2, 0));
        } else if (list) {
            gap(side2, 18);
            LinearLayout rows = box(true);
            if (end) endRows(rows);
            else if (guide.equals("window")) windowSteps(rows);
            else if (guide.equals("access")) accessSteps(rows);
            else appChoice(rows, guide.equals("map"));
            View s = scroll(rows);
            comes.add(s);
            side2.addView(s, size(-1, 0, 1));
        }
        body.addView(side2, tall && !side ? size(-1, 0, list ? 1.5f : .7f) : size(tall ? -1 : 0, tall ? 0 : -1, 1));
        sheet.addView(body, size(-1, 0, 1));
        gap(sheet, 22);

        LinearLayout bar = box(false);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        if (!hello && !guideReview) bar.addView(guideButton(Lang.t("ย้อนกลับ", "Back"), false, v -> backGuide()), size(-2, 76, 0));
        bar.addView(new Space(this), size(0, 1, 1));
        boolean open = !done && (guide.equals("window") || guide.equals("access")) || asks, main = !side && (asks || !open || guideReview);
        if (hello || side || open && !guideReview) {
            bar.addView(guideButton(hello ? Lang.t("ข้าม ตั้งเอง", "Skip, I know how") : Lang.t("ข้ามข้อนี้", "Skip this"), false, v -> { if (hello) endGuide(true); else nextGuide(); }), size(-2, 76, 0));
            if (main) gap(bar, 14);
        }
        if (main) {
            View go = guideButton(hello ? Lang.t("เริ่มเลย", "Start") : end ? guideReview ? Lang.t("เสร็จแล้ว", "Done") : Lang.t("เริ่มใช้งาน", "Start using CarOps")
                    : !asks ? guideReview ? Lang.t("เสร็จแล้ว", "Done") : Lang.t("ถัดไป", "Next")
                    : guide.equals("home") ? Lang.t("ตั้งเป็นหน้าหลัก", "Set as home screen") : guide.equals("place") ? drive.allowed() ? Lang.t("เปิดตำแหน่ง", "Turn on location") : Lang.t("อนุญาตตำแหน่ง", "Allow location") : Lang.t("เปิดสิทธิ์", "Allow"), true, v -> {
                if (!asks) nextGuide();
                else if (guide.equals("home")) askHome();
                else if (guide.equals("place")) askPlace();
                else helpAway = open(accessPage());
            });
            bar.addView(go, size(-2, 76, 0));
        }
        sheet.addView(bar, size(-1, 76, 0));

        int way = guideIn;
        guideIn = 0;
        if (way != 0 && !still()) for (int i = 0; i < comes.size(); i++) {
            View v = comes.get(i);
            v.setAlpha(0);
            v.setTranslationX(way * px(54));
            v.animate().alpha(1).translationX(0).setStartDelay(55 * i).setDuration(460).setInterpolator(new android.view.animation.DecelerateInterpolator(2)).start();
        }
        return sheet;
    }

    private View guideButton(String name, boolean main, View.OnClickListener l) {
        TextView t = text(name, 24, main ? look.onAccent : look.ink, main);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(main ? 44 : 30), 0, px(main ? 44 : 30), 0);
        press(t, main ? look.accent : look.soft, 38, l);
        return t;
    }

    private View sideCards(boolean tall) {
        LinearLayout both = box(false);
        for (String side : new String[]{"left", "right"}) {
            boolean on = side.equals(prefs.getString("side", ""));
            LinearLayout card = box(true);
            card.setGravity(Gravity.CENTER);
            card.setPadding(px(10), px(10), px(10), px(20));
            ImageView car = new ImageView(this);
            car.setScaleType(ImageView.ScaleType.CENTER_CROP);
            car.setImageResource(side.equals("left") ? look.dark ? R.drawable.side_left_dark : R.drawable.side_left_light : look.dark ? R.drawable.side_right_dark : R.drawable.side_right_light);
            car.setClipToOutline(true);
            car.setOutlineProvider(new ViewOutlineProvider() {
                @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), px(22)); }
            });
            card.addView(car, size(-1, 0, 1));
            gap(card, 16);
            String name = side.equals("left") ? Lang.t("พวงมาลัยซ้าย", "Left") : Lang.t("พวงมาลัยขวา", "Right");
            TextView t = text(name, 27, look.ink, true);
            t.setGravity(Gravity.CENTER);
            card.addView(t, size(-1, -2, 0));
            card.setContentDescription(name);
            card.setSelected(on);
            press(card, look.soft, 30, v -> { prefs.edit().putString("side", side).apply(); nextGuide(); });
            if (on) card.setForeground(frame(30));
            if (both.getChildCount() > 0) gap(both, 28);
            both.addView(card, size(tall ? 378 : 500, 300, 0));
        }
        return both;
    }

    private View powerCards(boolean tall) {
        LinearLayout all = box(true);
        LinearLayout line = null;
        for (int i = 0; i < powers.length; i++) {
            String[] p = powers[i];
            boolean on = p[0].equals(power());
            LinearLayout card = box(true);
            card.setGravity(Gravity.CENTER);
            card.addView(icon(POWER_ICONS[i], look.accent), size(92, 92, 0));
            gap(card, 24);
            TextView t = text(p[1], 27, look.ink, true);
            t.setGravity(Gravity.CENTER);
            card.addView(t, size(-1, -2, 0));
            card.setContentDescription(p[1]);
            card.setSelected(on);
            press(card, look.soft, 30, v -> { usePower(p); nextGuide(); });
            if (on) card.setForeground(frame(30));
            if (line == null || tall && i == 2) { if (line != null) gap(all, 22); all.addView(line = box(false), size(-2, -2, 0)); } else gap(line, 22);
            line.addView(card, size(tall ? 378 : 264, tall ? 230 : 260, 0));
        }
        return all;
    }

    private Drawable frame(float radius) {
        GradientDrawable g = round(0, radius);
        g.setStroke(px(4), look.accent);
        return g;
    }

    /** Only apps that look right, with a way to all the others. */
    private void appChoice(LinearLayout rows, boolean map) {
        int line = map ? R.drawable.ic_map : R.drawable.ic_music;
        List<App> fit = new ArrayList<>(), rest = new ArrayList<>();
        for (App a : apps) (a.line == line ? fit : rest).add(a);
        if (map && !apps.isEmpty() && mapApp() == null && !fit.isEmpty()) prefs.edit().putString("nav", fit.get(0).component.getPackageName()).apply(); // Google Maps is not here.
        App chosen = map ? mapApp() : find(musicId());
        if (chosen != null && !fit.contains(chosen)) { fit.add(0, chosen); rest.remove(chosen); }
        if (map && !apps.isEmpty() && fit.isEmpty()) words(rows, Lang.t("ไม่เจอแอปแผนที่ในจอ ติดตั้ง Google Maps จาก Play Store แล้วกลับมาหน้านี้ได้", "No map app found. Install Google Maps from the Play Store, then come back here"));
        if (guideAll) fit.addAll(rest);
        GridLayout g = new GridLayout(this);
        g.setColumnCount(4);
        if (!map) g.addView(choice(cell(symbol(R.drawable.ic_music, look.ink), true, Lang.t("อัตโนมัติ", "Auto"), 60, 19, look.ink), chosen == null, v -> set("music", AUTO)), gridCell(142));
        for (App a : fit) g.addView(choice(cell(a.icon, false, a.label, 60, 19, look.ink), a == chosen, v -> { if (map) set("nav", a.component.getPackageName()); else set("music", a.component.flattenToString()); }), gridCell(142));
        if (!guideAll && !rest.isEmpty()) g.addView(choice(cell(symbol(R.drawable.ic_apps, look.ink), true, Lang.t("แอปอื่น", "Other apps"), 60, 19, look.ink), false, v -> { guideAll = true; build(); }), gridCell(142));
        while (g.getChildCount() < 4) g.addView(new Space(this), gridCell(142)); // Or a few would spread over the whole row.
        rows.addView(g, size(-1, -2, 0));
    }

    private View choice(View cell, boolean on, View.OnClickListener l) {
        press(cell, on ? look.accent & 0xFFFFFF | 0x24000000 : 0, 28, l);
        if (on) cell.setForeground(frame(28));
        cell.setSelected(on);
        return cell;
    }

    /** Everything at a glance. What is still off comes first. */
    private void endRows(LinearLayout rows) {
        guideOff = 0;
        App music = find(musicId());
        endRow(rows, R.drawable.ic_home, Lang.t("หน้าหลัก", "Home screen"), isHome() ? "CarOps" : null, Lang.t("ตั้ง", "Set"), v -> openGuide("home"));
        endRow(rows, R.drawable.ic_arrow, Lang.t("ตำแหน่ง", "Location"), guideDone("place") ? Lang.t("เปิดแล้ว", "On") : null, Lang.t("เปิด", "Turn on"), v -> openGuide("place"));
        endRow(rows, R.drawable.ic_map, Lang.t("แอปแผนที่", "Map app"), mapApp() == null ? null : mapName(), Lang.t("เลือก", "Choose"), v -> openGuide("map"));
        if (mapInCard()) endRow(rows, R.drawable.ic_split, Lang.t("แผนที่บนหน้าหลัก", "Map on the home screen"), windowsAllowed() ? Lang.t("เปิดแล้ว", "On") : windowsOn() ? Lang.t("รอรีสตาร์ทจอ", "After a restart") : null, Lang.t("เปิด", "Turn on"), v -> openGuide("window"));
        if (Trip.shown()) {
            String runs = null;
            for (String[] p : powers) if (p[0].equals(power())) runs = p[1];
            endRow(rows, R.drawable.ic_fuel, Lang.t("รถใช้พลังงาน", "The car runs on"), runs, Lang.t("เลือก", "Choose"), v -> openGuide("power"));
        }
        endRow(rows, R.drawable.ic_music, Lang.t("แอปเพลง", "Music app"), music == null ? Lang.t("อัตโนมัติ", "Auto") : music.label, null, v -> openGuide("music"));
        endRow(rows, R.drawable.ic_play, Lang.t("ควบคุมเพลง", "Music control"), listening ? Lang.t("เปิดแล้ว", "On") : null, Lang.t("เปิด", "Turn on"), v -> openGuide("access"));
        endRow(rows, R.drawable.ic_sun, Lang.t("ปรับความสว่างจอ", "Screen brightness"), canBright() ? Lang.t("เปิดแล้ว", "On") : null, Lang.t("เปิด", "Turn on"), v -> open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", getPackageName(), null))));
        endRow(rows, R.drawable.ic_apps, Lang.t("ติดตั้งอัปเดต", "Install updates"), getPackageManager().canRequestPackageInstalls() ? Lang.t("เปิดแล้ว", "On") : null, Lang.t("เปิด", "Turn on"), v -> open(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", getPackageName(), null))));
    }

    /** state null: still off, so a button says what to do. Else a tap on the row changes it. */
    private void endRow(LinearLayout rows, int res, String name, String state, String todo, View.OnClickListener l) {
        LinearLayout r = box(false);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(px(14), 0, px(10), 0);
        press(r, 0, 20, l);
        r.addView(icon(res, state == null ? look.dim : look.accent), size(32, 32, 0));
        gap(r, 20);
        r.addView(text(name, 23, look.ink, false), size(0, -2, 1));
        gap(r, 16);
        TextView t = text(state == null ? todo : state, 20, state == null ? look.onAccent : look.dim, false);
        t.setMaxWidth(px(250));
        t.setGravity(Gravity.CENTER);
        if (state == null) { t.setBackground(round(look.accent, 23)); t.setPadding(px(22), 0, px(22), 0); }
        r.addView(t, size(-2, state == null ? 46 : -2, 0));
        r.setContentDescription(name + ", " + (state == null ? todo : state));
        rows.addView(r, state == null ? guideOff++ : -1, size(-1, 58, 0));
    }

    // ---- System check ----

    private static final int WAIT = 0, FINE = 1, HINT = 2, WRONG = 3;

    /** What a check found, and what the driver can do about it. */
    private static final class Found {
        final int state;
        final String text, todo;
        final Runnable fix;
        Found(int state, String text) { this(state, text, null, null); }
        Found(int state, String text, String todo, Runnable fix) { this.state = state; this.text = text; this.todo = todo; this.fix = fix; }
    }

    private final class CheckRow {
        final String name;
        final java.util.function.Supplier<Found> test;
        TextView mark, text, fix;
        Found now;
        CheckRow(String name, java.util.function.Supplier<Found> test) { this.name = name; this.test = test; }

        void show(Found f) {
            if (now != null && now.state == f.state && now.text.equals(f.text)) { now = f; return; }
            boolean pop = now != null && now.state != f.state && !still();
            now = f;
            mark.setText(f.state == WAIT ? "…" : f.state == FINE ? "✓" : "!");
            mark.setTextColor(f.state == FINE ? look.onAccent : f.state == WAIT ? look.dim : look.dark ? 0xFF1B0D09 : 0xFFFFFFFF);
            mark.setBackground(round(f.state == FINE ? look.accent : f.state == WAIT ? look.soft : f.state == HINT ? look.dark ? 0xFFFFC46B : 0xFFB26A00 : look.warn, 22));
            text.setText(f.text);
            fix.setVisibility(f.todo == null ? View.GONE : View.VISIBLE);
            fix.setText(f.todo);
            fix.setContentDescription(f.todo + ", " + name);
            if (pop) {
                mark.setScaleX(.4f);
                mark.setScaleY(.4f);
                mark.animate().scaleX(1).scaleY(1).setDuration(380).setInterpolator(new android.view.animation.OvershootInterpolator(2.4f)).start();
            }
        }
    }

    private void openDiag() {
        diagBorn = SystemClock.uptimeMillis();
        diagNew = true;
        online = null;
        worker.execute(() -> {
            boolean ok = Update.online();
            runOnUiThread(() -> online = ok);
        });
        go(DIAG);
    }

    private boolean diagShown() { return page == DIAG && guide == null && !updateShown; }

    private void diagTick() {
        handler.removeCallbacks(diagTicks);
        if (!diagShown() || diagRows.isEmpty()) { gps.stop(); return; }
        if (locationOn()) gps.start(); else gps.stop();
        long open = SystemClock.uptimeMillis() - diagBorn;
        int bad = 0, waits = 0;
        for (int i = 0; i < diagRows.size(); i++) {
            CheckRow r = diagRows.get(i);
            r.show(open < 350 + i * 160 && !still() ? new Found(WAIT, Lang.t("กำลังตรวจ", "Checking")) : r.test.get()); // One after another.
            if (r.now.state == WAIT) waits++; else if (r.now.state != FINE) bad++;
        }
        boolean asking = !still() && open < 350 + diagRows.size() * 160;
        diagTitle.setText(asking ? Lang.t("กำลังตรวจ", "Checking") : bad > 0 ? Lang.t("เจอ " + bad + " ข้อที่ควรดู", bad == 1 ? "1 thing to look at" : bad + " things to look at") : waits > 0 ? Lang.t("กำลังตรวจ", "Checking") : Lang.t("ปกติทุกข้อ", "All good"));
        boolean fix = gps.fix();
        diagCount.setText(!drive.allowed() || !locationOn() ? "--" : !gps.reports && fix ? "GPS" : Lang.t("ดาวเทียม ", "Satellites ") + gps.used + "/" + gps.sky.length);
        diagCaption.setText(!drive.allowed() || !locationOn() ? Lang.t("ตำแหน่งยังปิดอยู่", "Location is off") : fix ? Lang.t("จับตำแหน่งได้ คลาดเคลื่อน ", "Position found, within ") + Math.round(gps.accuracy) + Lang.t(" ม.", " m")
                : Lang.t("กำลังหาตำแหน่ง ", "Searching, ") + gps.waited() + Lang.t(" วินาที", " s"));
        handler.postDelayed(diagTicks, 500);
    }

    /** From the permission up to the speed: the first thing that is missing explains the rest. */
    private Found checkGps() {
        String turn = Lang.t("เปิด", "Turn on");
        if (!drive.allowed()) return new Found(WRONG, roughly() ? Lang.t("ได้แค่ตำแหน่งคร่าว ๆ ต้องเปิดตำแหน่งที่แน่นอน", "Only the approximate location is allowed. It needs the precise one") : Lang.t("CarOps ยังไม่ได้สิทธิ์ตำแหน่ง", "CarOps may not use the location"), turn, () -> openGuide("place"));
        if (!locationOn()) return new Found(WRONG, Lang.t("จอปิดตำแหน่งอยู่", "Location is off on this unit"), turn, () -> open(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)));
        if (!gps.exists()) return new Found(WRONG, Lang.t("จอไม่มี GPS ให้แอปใช้ ความเร็วจะไม่ขึ้น ถามร้านที่ติดตั้ง", "This unit offers no GPS to apps, so there is no speed. Ask the shop that installed it"));
        if (gps.fix()) return new Found(FINE, gps.speed ? Lang.t("ใช้ได้ ความเร็วขึ้นเมื่อรถวิ่ง", "Works. The speed shows when you drive") : Lang.t("ใช้ได้ จอไม่ส่งความเร็วมา CarOps คำนวณจากระยะทางแทน", "Works. The unit sends no speed, so CarOps works it out from the distance"));
        String map = gps.net() ? Lang.t(" แผนที่ยังรู้ตำแหน่งจาก Wi-Fi ได้ แต่จะไม่มีความเร็ว", " Maps can still find you by Wi-Fi, but that gives no speed") : "";
        int waited = gps.waited();
        String again = Lang.t("รีเซ็ต GPS", "Reset GPS");
        if (gps.sky.length == 0) return waited < 45 ? new Found(WAIT, Lang.t("กำลังหาดาวเทียม ต้องอยู่กลางแจ้ง", "Looking for satellites. The car must be in the open"))
                : new Found(WRONG, Lang.t("ไม่ได้ยินดาวเทียมเลย ถ้าอยู่กลางแจ้งแล้ว สายเสา GPS หลังจอมักหลวมหรือไม่ได้เสียบ", "No satellites at all. If the car is in the open, the GPS aerial behind the unit is often loose or not plugged in") + map, again, this::resetGps);
        return waited < 90 ? new Found(WAIT, Lang.t("ได้ยินดาวเทียม " + gps.sky.length + " ดวง รอจับตำแหน่ง", "Hears " + gps.sky.length + " satellites. Waiting for a position"))
                : new Found(HINT, Lang.t("ได้ยินดาวเทียมแต่สัญญาณอ่อน ย้ายเสา GPS ไปใกล้กระจกหน้า หรือลองรีเซ็ต", "Hears satellites, but too weakly. Move the GPS aerial near the windscreen, or try a reset") + map, again, this::resetGps);
    }

    private void resetGps() {
        say(gps.reset() ? Lang.t("ล้างข้อมูล GPS แล้ว จอดกลางแจ้งรอ 3 ถึง 5 นาที", "GPS data cleared. Wait 3 to 5 minutes in the open") : Lang.t("จอนี้ไม่ให้แอปรีเซ็ต GPS ลองรีสตาร์ทจอแทน", "This unit does not let apps reset the GPS. Restart the unit instead"));
    }

    private Found checkHome() {
        if (!isHome()) return new Found(HINT, Lang.t("ยังใช้หน้าหลักเดิมอยู่ แผนที่อาจหายเวลาแตะจอ", "Another home screen is chosen. The map may vanish when you touch the screen"), Lang.t("ตั้ง", "Set"), () -> openGuide("home"));
        if (!getIntent().hasCategory(Intent.CATEGORY_HOME)) return new Found(HINT, Lang.t("เปิดจากไอคอน แผนที่จะหายเวลาแตะจอ กดเปิดใหม่เป็นหน้าหลัก", "Opened from its icon, so the map vanishes when you touch the screen. Open it again as the home screen"), Lang.t("เปิดใหม่", "Reopen"), this::asHome);
        return new Found(FINE, Lang.t("CarOps เป็นหน้าหลัก", "CarOps is the home screen"));
    }

    private Found checkMap() {
        if (mapApp() == null) return apps.isEmpty() ? new Found(WAIT, Lang.t("กำลังตรวจ", "Checking")) : new Found(WRONG, Lang.t("ไม่เจอแอปแผนที่ที่เลือกไว้", "The chosen map app is not here"), Lang.t("เลือก", "Choose"), () -> openGuide("map"));
        if (Build.VERSION.SDK_INT < 29) return new Found(FINE, Lang.t(mapName() + " เปิดเต็มจอ", mapName() + " opens full screen"));
        if (!mapSide().equals("map")) return new Found(FINE, Lang.t(mapName() + " เปิดเต็มจอ ช่องแผนที่บนหน้าหลักตั้งเป็นอย่างอื่น", mapName() + " opens full screen. The home screen shows something else in the map's place"));
        if (!prefs.getBoolean("embed", true)) return new Found(FINE, Lang.t(mapName() + " เปิดเต็มจอ การ์ดแผนที่ปิดไว้ในตั้งค่า", mapName() + " opens full screen. The map card is off in Settings"));
        if (!windowsOn()) return new Found(HINT, Lang.t("ยังไม่ได้เปิดโหมดหน้าต่าง แผนที่จึงไม่ขึ้นบนหน้าหลัก", "Window mode is off, so the map does not show on the home screen"), Lang.t("วิธีเปิด", "How to"), () -> openGuide("window"));
        if (!windowsAllowed()) return new Found(HINT, Lang.t("เปิดโหมดหน้าต่างแล้ว ต้องรีสตาร์ทจอก่อน", "Window mode is on. Restart the unit first"));
        if (mapGone()) return new Found(HINT, Lang.t("จอนี้เคยปิดหน้าต่างแผนที่เอง ลองใหม่ได้", "This unit closed the map window by itself. You can try again"), Lang.t("ลองใหม่", "Try again"), () -> set("embed", true));
        String again = Lang.t("ลองใหม่", "Try again"), sizes = windowSizes();
        Runnable test = () -> { set("embed", true); go(HOME); dockMapSoon(); };
        switch (String.valueOf(windowResult())) {
            case "fit": return new Found(FINE, Lang.t(mapName() + " ขึ้นบนหน้าหลักได้ หน้าต่างตรงขนาด", mapName() + " can show on the home screen. The window fits"));
            case "off": return new Found(HINT, Lang.t("หน้าต่างของจอนี้ไม่พอดีการ์ด " + sizes + " แผนที่จึงเปิดเต็มจอ", "This unit's windows do not fit the card " + sizes + ", so the map opens full screen"), again, test);
            case "cover": return new Found(HINT, Lang.t("จอย่อแอปได้ แต่ไม่ใช่หน้าต่างจริง " + sizes + " แผนที่จึงเปิดเต็มจอ", "The unit makes apps smaller, but not as real windows " + sizes + ", so the map opens full screen"), again, test);
            case "full": return new Found(HINT, Lang.t("เปิดโหมดหน้าต่างไว้ แต่จอยังเปิดแอปเต็มจอ รีสตาร์ทจอแล้วลองใหม่", "Window mode is on, but the unit still opens apps full screen. Restart the unit and try again"), again, test);
            default: return new Found(HINT, Lang.t("ยังไม่ได้ลองหน้าต่างของจอนี้", "Windows are not tested on this unit yet"), Lang.t("ทดสอบ", "Test"), test);
        }
    }

    private Found checkMusic() {
        if (!listening) return new Found(HINT, Lang.t("ยังไม่ได้เปิดสิทธิ์ ชื่อเพลงและปุ่มเพลงใช้ไม่ได้", "Not allowed yet, so the song and its buttons do not work"), Lang.t("เปิด", "Turn on"), () -> openGuide("access"));
        if (media == null) return new Found(FINE, Lang.t("เปิดสิทธิ์แล้ว ยังไม่มีแอปไหนเล่นเพลง", "Allowed. No app is playing now"));
        String from = media.getPackageName();
        for (App a : apps) if (a.component.getPackageName().equals(from)) from = a.label;
        return new Found(FINE, Lang.t("เห็นเพลงจาก ", "Sees the music of ") + from);
    }

    private Found checkOnline() {
        return online == null ? new Found(WAIT, Lang.t("กำลังตรวจ", "Checking")) : online ? new Found(FINE, Lang.t("ใช้ได้ อากาศและอัปเดตทำงาน", "Works. Weather and updates can load"))
                : new Found(HINT, Lang.t("ต่อเน็ตไม่ได้ อากาศและอัปเดตจะไม่ขึ้น", "No connection, so no weather and no updates"), "Wi-Fi", () -> open(new Intent(Settings.ACTION_WIFI_SETTINGS)));
    }

    /** Many units show a newer Android than they run, so this goes by the number that apps get. No serial numbers: the page is made to be photographed. */
    private String unitLine() {
        int sdk = Build.VERSION.SDK_INT;
        String real = sdk <= 31 ? String.valueOf(sdk - 19) : sdk == 32 ? "12" : String.valueOf(sdk - 20);
        return "CarOps " + Update.current(this) + "   Android " + real + (Build.VERSION.RELEASE.startsWith(real) ? "" : Lang.t(" (จอแสดง ", " (shown as ") + Build.VERSION.RELEASE + ")") + "   " + stage.getWidth() + " x " + stage.getHeight() + "   " + Build.MANUFACTURER + " " + Build.MODEL;
    }

    private void diagPage(LinearLayout sheet) {
        boolean tall = upright(), come = diagNew && !still();
        diagNew = false;
        LinearLayout head = header(sheet, "");
        diagTitle = (TextView) head.getChildAt(0);
        LinearLayout body = box(tall);
        LinearLayout sky = box(true);
        sky.setBackground(round(look.dark ? 0x1AFFFFFF : 0xFFE6EFF6, 36));
        sky.setGravity(Gravity.CENTER_HORIZONTAL);
        sky.setPadding(px(20), px(18), px(20), px(24));
        sky.addView(new SkyView(this, look, gps, still()), size(-1, 0, 1));
        gap(sky, 8);
        diagCount = text("--", 32, look.ink, true);
        sky.addView(diagCount, size(-2, -2, 0));
        gap(sky, 6);
        diagCaption = text("", 20, look.dim, false);
        sky.addView(diagCaption, size(-2, -2, 0));
        body.addView(sky, tall ? size(-1, 0, 1) : size(400, -1, 0));
        gap(body, 28);
        LinearLayout list = box(true);
        diagRows.add(new CheckRow("GPS", this::checkGps));
        diagRows.add(new CheckRow(Lang.t("หน้าหลัก", "Home screen"), this::checkHome));
        diagRows.add(new CheckRow(Lang.t("แผนที่", "Map"), this::checkMap));
        diagRows.add(new CheckRow(Lang.t("เพลง", "Music"), this::checkMusic));
        diagRows.add(new CheckRow(Lang.t("อินเทอร์เน็ต", "Internet"), this::checkOnline));
        for (int i = 0; i < diagRows.size(); i++) {
            CheckRow r = diagRows.get(i);
            LinearLayout l = box(false);
            l.setGravity(Gravity.CENTER_VERTICAL);
            l.setPadding(0, px(14), 0, px(14));
            r.mark = text("", 21, look.dim, true);
            r.mark.setGravity(Gravity.CENTER);
            l.addView(r.mark, size(44, 44, 0));
            gap(l, 20);
            LinearLayout words = box(true);
            words.addView(text(r.name, 24, look.ink, true));
            r.text = text("", 20, look.dim, false);
            r.text.setSingleLine(false);
            r.text.setEllipsize(null);
            r.text.setLineSpacing(0, 1.12f);
            words.addView(r.text);
            l.addView(words, size(0, -2, 1));
            gap(l, 18);
            r.fix = pill("", look.accent, look.onAccent, v -> { if (r.now != null && r.now.fix != null) r.now.fix.run(); });
            l.addView(r.fix, size(-2, 60, 0));
            if (i > 0) {
                View line = new View(this);
                line.setBackgroundColor(look.soft);
                list.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, px(1))));
            }
            list.addView(l, size(-1, -2, 0));
            if (!come) continue;
            l.setAlpha(0);
            l.setTranslationX(px(40));
            l.animate().alpha(1).translationX(0).setStartDelay(70 * i).setDuration(420).setInterpolator(new android.view.animation.DecelerateInterpolator(2)).start();
        }
        LinearLayout side = box(true);
        LinearLayout card = box(true);
        card.setPadding(px(28), px(6), px(28), px(6));
        backdrop.applyGlass(card, 30, 0);
        card.addView(scroll(list), size(-1, 0, 1));
        side.addView(card, size(-1, 0, 1));
        gap(side, 14);
        side.addView(sendRow(Lang.t("ยังไม่หาย ถ่ายรูปหน้านี้ส่งมาได้ ไม่มีข้อมูลส่วนตัว", "Still stuck? Send a photo of this page. It shows nothing private"), unitLine()), size(-1, -2, 0));
        body.addView(side, tall ? size(-1, 0, 1.45f) : size(0, -1, 1));
        sheet.addView(body, size(-1, 0, 1));
    }

    // ---- Fuel and road ----

    /** Looks for new prices and road reports while something shows them. */
    private void refreshTrip() {
        if (tripFills.isEmpty()) return;
        showTrip();
        if (tripBusy || !Trip.due(prefs)) return;
        tripBusy = true;
        new Thread(() -> { // Its own, for a slow site must not hold up the weather or the pictures.
            try { Trip.fetch(prefs); } finally { runOnUiThread(() -> { tripBusy = false; showTrip(); }); }
        }).start();
    }

    /** Fills the parts again when a price, a report or the way to it has changed, but not under a finger. */
    private void showTrip() {
        if (tripFills.isEmpty() || look == null || SystemClock.uptimeMillis() - touchedAt < 800 || SystemClock.elapsedRealtime() - tripFilled < 3000) return;
        String said = tripState();
        if (said.equals(tripSaid)) return;
        tripSaid = said;
        tripFilled = SystemClock.elapsedRealtime();
        int at = page == TRIP && scroller != null ? scroller.getScrollY() : 0;
        for (Runnable r : new ArrayList<>(tripFills)) r.run();
        if (at > 0 && scroller != null) { ScrollView s = scroller; s.post(() -> s.scrollTo(0, at)); }
    }

    private String tripState() {
        StringBuilder s = new StringBuilder(roadNote());
        for (Trip.Fuel f : Trip.fuels(prefs)) s.append(f.price).append(f.change);
        for (Trip.Trouble t : troubles()) s.append(t.name).append(t.place).append(Trip.km(t.km)).append(Math.round(t.angle / 10));
        return s.toString();
    }

    /** Fills l now, and again when something changes. */
    private void filled(LinearLayout l, Runnable fill) {
        fill.run();
        if (tripFills.isEmpty()) { tripSaid = tripState(); handler.post(this::refreshTrip); }
        tripFills.add(() -> { l.removeAllViews(); fill.run(); });
    }

    /** Why there is no road report to show, or nothing when there is one. */
    private String roadNote() {
        android.location.Location at = drive.where();
        if (!drive.allowed()) return Lang.t("ยังไม่ได้เปิดตำแหน่ง", "Location is off");
        if (at == null) return Lang.t("รอตำแหน่งรถจาก GPS", "Waiting for GPS");
        if (!Dust.nearThailand(at)) return Lang.t("มีข้อมูลเฉพาะในไทย", "Reports are for Thailand only");
        if (!Trip.roadsKnown()) return Trip.roadsFailed() ? Lang.t("โหลดไม่ได้ ตรวจอินเทอร์เน็ต", "No answer. Check the internet") : Lang.t("กำลังโหลด", "Loading");
        return troubles().length == 0 ? Lang.t("ยังไม่มีรายงานเหตุใกล้รถ", "Nothing reported near the car") : ""; // Not "all clear": few accidents reach the list.
    }

    /** What fuel costs today and tomorrow, and where the road near the car is blocked. */
    private void tripPage(LinearLayout sheet) {
        boolean tall = upright();
        LinearLayout head = header(sheet, "");
        head.removeViewAt(0);
        LinearLayout tabs = segmentBox();
        segment(tabs, Lang.t("พลังงาน", "Energy"), !roadTab, true, v -> { roadTab = false; build(); });
        segment(tabs, Lang.t("ถนนรอบรถ", "Roads nearby"), roadTab, true, v -> { roadTab = true; build(); });
        head.addView(tabs, 0, size(400, 68, 0));
        head.addView(new Space(this), 1, size(0, 1, 1));
        LinearLayout body = box(tall), left = box(true), card = box(true);
        left.setBackground(round(look.dark ? 0x1AFFFFFF : 0xFFE6EFF6, 36));
        left.setPadding(px(28), px(28), px(28), px(28));
        card.setPadding(px(28), px(10), px(28), px(10));
        backdrop.applyGlass(card, 30, 0);
        if (!roadTab && ev()) chargers(left, card);
        else filled(left, () -> { card.removeAllViews(); if (roadTab) roads(left, card); else fuels(left, card); });
        body.addView(left, tall ? size(-1, 0, 1) : size(400, -1, 0));
        gap(body, 28);
        body.addView(card, tall ? size(-1, 0, 1.3f) : size(0, -1, 1));
        sheet.addView(body, size(-1, 0, 1));
    }

    private void fuels(LinearLayout left, LinearLayout card) {
        List<Trip.Fuel> all = Trip.fuels(prefs);
        Trip.Fuel now = Trip.mine(prefs, all);
        left.addView(text(now.name, 24, look.dim, false));
        left.addView(price(now, 84, look.dim));
        gap(left, 4);
        tomorrow(left, now, all);
        left.addView(new Space(this), size(1, 0, 1));
        View line = new View(this);
        line.setBackgroundColor(look.line);
        left.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, px(1))));
        gap(left, 22);
        left.addView(text(Lang.t("หาปั๊มใกล้รถ", "Stations near the car"), 20, look.dim, false));
        gap(left, 4);
        left.addView(text(Trip.station(prefs, now), 27, look.ink, true), size(-1, -2, 0));
        gap(left, 18);
        left.addView(mapButton(Trip.search(prefs, now)), size(-1, 72, 0));

        LinearLayout brands = segmentBox();
        String mine = Trip.brand(prefs)[0];
        for (String[] b : Trip.brands()) segment(brands, b[2], b[0].equals(mine), true, v -> set("fuelBrand", b[0]));
        LinearLayout.LayoutParams tp = size(-1, 60, 0);
        tp.setMargins(0, px(10), 0, px(10));
        card.addView(brands, tp);
        LinearLayout list = box(true);
        for (Trip.Fuel f : all) {
            boolean on = f == now;
            LinearLayout r = box(false);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(px(18), 0, px(18), 0);
            press(r, on ? look.soft : 0, 22, v -> set("fuel", f.id));
            r.setSelected(on);
            r.addView(text(f.name, 24, look.ink, on), size(0, -2, 1));
            if (Trip.tells(prefs) && f.change != 0) {
                r.addView(text(step(f), 20, f.change < 0 ? look.accent : look.warn, false));
                gap(r, 20);
            }
            r.addView(text(f.price, 26, look.ink, true));
            list.addView(r, size(-1, 61, 0));
        }
        if (all.isEmpty()) {
            TextView none = text(Lang.t("รอราคาจากอินเทอร์เน็ต", "Waiting for prices from the internet"), 24, look.ink, false);
            none.setGravity(Gravity.CENTER);
            list.addView(none, size(-1, 300, 0));
        }
        card.addView(scroll(list), size(-1, 0, 1));
        TextView by = text(Lang.t("บาทต่อลิตร ราคากรุงเทพฯ จาก สนพ. และบางจาก", "Baht a litre in Bangkok. From EPPO and Bangchak").replace(Lang.t("สนพ.", "EPPO"), Build.VERSION.SDK_INT < 29 ? Lang.t("โออาร์", "OR") : Lang.t("สนพ.", "EPPO")), 17, look.dim, false);
        by.setPadding(px(18), px(6), 0, px(6));
        card.addView(by);
    }

    private static String step(Trip.Fuel f) { return (f.change < 0 ? Lang.t("พรุ่งนี้ลง ", "Tomorrow down ") : Lang.t("พรุ่งนี้ขึ้น ", "Tomorrow up ")) + Trip.baht(Math.abs(f.change) / 100f); }

    /** The figure large, the unit small beside it. */
    private View price(Trip.Fuel f, int big, int quiet) {
        if (f.range()) big = Math.round(big * .62f); // Two prices in the same width.
        LinearLayout l = box(false);
        l.setGravity(Gravity.BOTTOM);
        l.addView(text(f.known() ? f.price : "--", big, look.ink, true));
        TextView unit = text(Lang.t("บาท", "baht"), big > 70 ? 22 : 19, quiet, false);
        unit.setPadding(px(9), 0, 0, px(big * .18f));
        if (f.known()) l.addView(unit);
        return l;
    }

    /** How full the drive battery is, from the OBD2 adapter. Without it, how to get that. */
    private void battery(LinearLayout l, int big, int color) {
        evKnown = obd.known() && obd.charge.value() != Obd.NONE;
        evBig = text(evKnown ? obdText('S') : Lang.t("ยังไม่มีค่าแบต", "No battery level"), evKnown ? big : 27, look.ink, true);
        l.addView(evBig);
        gap(l, 4);
        TextView t = text(evKnown ? Lang.t("แบตเตอรี่รถ", "Car battery") : obd.chosen() ? Lang.t("รอค่าจากกล่อง OBD2", "Waiting for the OBD2 adapter") : Lang.t("ต่อกล่อง OBD2 เพื่อดู", "Connect an OBD2 adapter"), 20, color, false);
        if (!evKnown) { t.setPadding(0, px(6), px(12), px(10)); t.setOnClickListener(v -> go(OBD)); }
        l.addView(t, size(-2, -2, 0));
    }

    private void chargers(LinearLayout left, LinearLayout card) {
        battery(left, 84, look.dim);
        left.addView(new Space(this), size(1, 0, 1));
        View line = new View(this);
        line.setBackgroundColor(look.line);
        left.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, px(1))));
        gap(left, 22);
        left.addView(text(Lang.t("หาใกล้รถ", "Near the car"), 20, look.dim, false));
        gap(left, 4);
        left.addView(text(Lang.t("ที่ชาร์จ EV", "EV chargers"), 27, look.ink, true));
        gap(left, 18);
        left.addView(mapButton(Trip.CHARGERS[0][1]), size(-1, 72, 0));
        LinearLayout list = box(true);
        for (String[] c : Trip.CHARGERS) {
            LinearLayout r = box(false);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(px(18), 0, px(18), 0);
            press(r, 0, 22, v -> findNear(c[1]));
            r.addView(text(c[0], 24, look.ink, c == Trip.CHARGERS[0]), size(0, -2, 1));
            r.addView(icon(R.drawable.ic_arrow, look.accent), size(26, 26, 0));
            r.setContentDescription(c[0] + Lang.t(" หาในแผนที่", ", find on the map"));
            list.addView(r, size(-1, 74, 0));
        }
        card.addView(scroll(list), size(-1, 0, 1));
    }

    /** What changes tomorrow, and what that means for the driver. */
    private void tomorrow(LinearLayout l, Trip.Fuel f, List<Trip.Fuel> all) {
        boolean told = f.change != 0 && Trip.tells(prefs);
        if (told) {
            l.addView(text(step(f), 24, look.ink, true));
            gap(l, 6);
            l.addView(text(f.change < 0 ? Lang.t("รอเติมพรุ่งนี้ได้", "Worth waiting") : Lang.t("เติมวันนี้ดีกว่า", "Better fill up today"), 20, f.change < 0 ? look.accent : look.warn, false));
        } else l.addView(text(below(f, all), 21, look.ink, false));
    }

    /** One line under a price: what is announced, or since when it holds. */
    private String below(Trip.Fuel f, List<Trip.Fuel> all) {
        if (!f.known()) return all.isEmpty() ? Lang.t("รอราคาจากอินเทอร์เน็ต", "Waiting for prices") : Lang.t("ไม่มีราคา ", "No price for ") + f.name;
        if (f.change == 0) return Trip.since(f);
        return Trip.tells(prefs) ? step(f) : Lang.t("บางจาก", "Bangchak: ") + step(f).substring(0, 1).toLowerCase(Locale.ENGLISH) + step(f).substring(1);
    }

    private View mapButton(String what) {
        LinearLayout go = box(false);
        go.setGravity(Gravity.CENTER);
        press(go, look.accent, 24, v -> findNear(what));
        go.addView(icon(R.drawable.ic_arrow, look.onAccent), size(26, 26, 0));
        gap(go, 12);
        go.addView(text(Lang.t("เปิดแผนที่", "Open map"), 23, look.onAccent, true));
        return go;
    }

    /** The map app shows the stations around the car with their distance, and starts the way there. It needs no data from us. */
    private void findNear(String what) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(what)));
        for (String app : new String[]{mapPackage(), "com.google.android.apps.maps"}) {
            if (getPackageManager().resolveActivity(i.setPackage(app), 0) == null) continue;
            if (app.equals(mapPackage())) openFull(i); else open(i);
            return;
        }
        open(i.setPackage(null));
    }

    private Trip.Trouble[] troubles() { return Trip.troubles(drive.where(), drive.facing); }

    private View trouble(Trip.Trouble t) {
        LinearLayout r = box(false);
        r.setGravity(Gravity.CENTER_VERTICAL);
        int color = t.bad ? look.warn : look.dim;
        ImageView sign = icon(t.icon, color);
        sign.setBackground(round(color & 0xFFFFFF | 0x26000000, 30));
        sign.setPadding(px(14), px(14), px(14), px(14));
        r.addView(sign, size(60, 60, 0));
        gap(r, 20);
        LinearLayout words = box(true);
        words.addView(text(t.name, 25, look.ink, true));
        if (!t.place.isEmpty()) {
            gap(words, 2);
            words.addView(text(t.place, 20, look.dim, false));
        }
        r.addView(words, size(0, -2, 1));
        gap(r, 18);
        r.addView(text(Trip.km(t.km), 26, look.ink, true));
        return r;
    }

    /** In the app bar: what my fuel costs today, and a red dot when something has just happened near the car. */
    private View tripButton(int icon, int words) {
        boolean known = obd.known() && obd.charge.value() != Obd.NONE;
        String price = ev() ? known ? obdText('S') : Lang.t("ที่ชาร์จ", "Chargers") : "";
        LinearLayout v = (LinearLayout) cell(symbol(ev() ? R.drawable.ic_ev : R.drawable.ic_fuel, look.ink), true, price, icon, words, look.ink);
        if (ev()) { evCell = (TextView) v.getChildAt(1); evKnown = known; }
        View sign = v.getChildAt(0);
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(look.warn);
        int d = px(12);
        sign.addOnLayoutChangeListener((x, l, t, r, b, ol, ot, or, ob) -> dot.setBounds(r - l - d, 0, r - l, d));
        sign.getOverlay().add(dot);
        boolean electric = ev();
        Runnable fill = () -> {
            boolean bad = false;
            for (Trip.Trouble t : troubles()) bad |= t.bad && t.fresh; // A bridge that stays closed for years is no news.
            dot.setAlpha(bad ? 255 : 0);
            TextView name = (TextView) v.getChildAt(1);
            if (!electric) {
                Trip.Fuel f = Trip.mine(prefs, Trip.fuels(prefs));
                name.setText(f.known() && !f.range() ? f.price : f.range() ? f.name : Lang.t("พลังงาน", "Energy"));
            }
            v.setContentDescription((electric ? "" : Lang.t("น้ำมัน ", "Fuel ")) + name.getText() + (bad ? Lang.t(" มีเหตุใกล้รถ", ", trouble near the car") : ""));
        };
        fill.run();
        if (tripFills.isEmpty()) { tripSaid = tripState(); handler.post(this::refreshTrip); }
        tripFills.add(fill);
        press(v, 0, 26, x -> {
            quick = !quick || !peek;
            peek = quick;
            roadTab = false;
            if (quick && panelOverMap()) coverMap();
            build();
        });
        return v;
    }

    /** Fuel and roads in the place of the map. */
    private View infoCard(float w, float h) {
        boolean across = w > 600;
        LinearLayout card = box(!across);
        card.setPadding(px(10), px(10), px(10), px(10));
        backdrop.applyGlass(card, 30, 0);
        float each = across ? h - 20 : (h - 29) / 2, wide = across ? (w - 29) / 2 : w - 20;
        card.addView(infoBlock("fuel", wide, each), across ? size(0, -1, 1) : size(-1, 0, 1));
        View line = new View(this);
        line.setBackgroundColor(look.line);
        int thin = Math.max(1, px(1)), air = px(4), in = px(18);
        LinearLayout.LayoutParams lp = across ? new LinearLayout.LayoutParams(thin, -1) : new LinearLayout.LayoutParams(-1, thin);
        if (across) lp.setMargins(air, in, air, in); else lp.setMargins(in, air, in, air);
        card.addView(line, lp);
        card.addView(infoBlock("roads", wide, each), across ? size(0, -1, 1) : size(-1, 0, 1));
        return card;
    }

    private View infoTile(String part, float w, float h) {
        FrameLayout card = new FrameLayout(this);
        backdrop.applyGlass(card, 30, 0);
        card.addView(infoBlock(part, w, h), new FrameLayout.LayoutParams(-1, -1));
        return card;
    }

    /** No picture shines through the cards, so grey and blue words stay readable. */
    private boolean calm() { return infoTheme() || !look.dark; }

    private int quiet() { return calm() ? look.dim : look.ink & 0xFFFFFF | 0xD9000000; }

    /** One subject: its name small on top, then the figures. Tapping it opens the full page. */
    private View infoBlock(String part, float w, float h) {
        LinearLayout l = box(true);
        boolean low = h < 240;
        int side = w < 340 ? 18 : 24, edge = low ? 12 : 18;
        l.setPadding(px(side), px(edge), px(side), px(edge));
        LinearLayout head = box(false);
        boolean car = part.equals("car");
        head.addView(text(part.equals("fuel") ? ev() ? Lang.t("รถไฟฟ้า", "Electric car") : Trip.mine(prefs, Trip.fuels(prefs)).name : part.equals("roads") ? Lang.t("ถนนรอบรถ", "Roads nearby") : Lang.t("รถของฉัน", "My car"), 20, quiet(), false), size(0, -2, 1));
        l.addView(head, size(-1, -2, 0));
        float room = h - 2 * edge - 26;
        press(l, 0, 24, v -> { if (car) go(CARE); else { roadTab = part.equals("roads"); go(TRIP); } });
        if (car) {
            gap(l, 6);
            facts = box(true);
            factRows = Math.max(1, Math.min(6, (int) ((room - 6) / 46)));
            l.addView(facts, size(-1, 0, 1));
            fillFacts();
        } else if (part.equals("fuel") && ev()) {
            gap(l, 8);
            battery(l, room < 190 ? 52 : 62, quiet());
            l.addView(new Space(this), size(1, 0, 1));
            if (room >= 130) l.addView(near(Lang.t("ที่ชาร์จ EV", "EV chargers"), Trip.CHARGERS[0][1]), size(-1, -2, 0));
        } else {
            LinearLayout in = box(true);
            filled(in, () -> { if (part.equals("fuel")) fuelBlock(in, room); else roadBlock(in, room); });
            l.addView(in, size(-1, 0, 1));
        }
        return l;
    }

    private void fuelBlock(LinearLayout l, float room) {
        List<Trip.Fuel> all = Trip.fuels(prefs);
        Trip.Fuel now = Trip.mine(prefs, all);
        l.addView(price(now, room < 190 ? 52 : 62, quiet()));
        boolean told = now.change != 0 && Trip.tells(prefs);
        l.addView(text(below(now, all), 21, !told ? quiet() : !calm() ? look.ink : now.change < 0 ? look.accent : look.warn, false));
        if (room > 430) { // Room for the other kinds as well.
            gap(l, 14);
            int rows = (int) Math.min(all.size() - 1, (room - 220) / 46);
            for (Trip.Fuel f : all) if (f != now && rows-- > 0) l.addView(fact(f.name, f.price, look.ink), size(-1, 46, 0));
        }
        l.addView(new Space(this), size(1, 0, 1));
        if (room >= 150) l.addView(near(Trip.station(prefs, now), Trip.search(prefs, now)), size(-1, -2, 0));
    }

    /** One line that opens the map with the stations around the car. */
    private View near(String name, String what) {
        LinearLayout at = box(false);
        at.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout words = box(true);
        words.addView(text(name, 22, look.ink, true));
        words.addView(text(Lang.t("หาใกล้รถ", "Near the car"), 18, quiet(), false));
        at.addView(words, size(0, -2, 1));
        at.addView(round(R.drawable.ic_arrow, Lang.t("เปิดแผนที่", "Open map"), 60, 28, look.accent, look.onAccent, v -> findNear(what)), size(60, 60, 0));
        at.setOnClickListener(v -> findNear(what)); // The words do the same as the arrow.
        return at;
    }

    private void roadBlock(LinearLayout l, float room) {
        Trip.Trouble[] all = troubles();
        String note = roadNote();
        boolean view = room > 480, full = view || room > 280; // full: with the name of the road.
        if (view) {
            gap(l, 8);
            l.addView(new NearView(this, look, all), size(-1, 0, 1));
            room -= 260;
        }
        gap(l, 8);
        if (all.length == 0) {
            TextView none = text(note, 21, look.ink, false);
            none.setSingleLine(false);
            none.setMaxLines(2);
            none.setGravity(view ? Gravity.CENTER : Gravity.CENTER_VERTICAL);
            l.addView(none, view ? size(-1, 80, 0) : size(-1, 0, 1));
            return;
        }
        int each = full ? 80 : Math.round(Math.max(48, Math.min(60, (room - 8) / 3))), rows = Math.max(1, (int) ((room - 8) / each));
        for (Trip.Trouble t : all) {
            if (rows-- <= 0) break;
            if (full) { l.addView(trouble(t), size(-1, each, 0)); continue; }
            LinearLayout r = box(false);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.addView(icon(t.icon, t.bad ? look.warn : look.dim), size(32, 32, 0));
            gap(r, 14);
            r.addView(text(t.name, 22, look.ink, true), size(0, -2, 1));
            r.addView(text(Trip.km(t.km), 21, look.ink, false));
            l.addView(r, size(-1, each, 0));
        }
    }

    private View fact(String name, String value, int color) {
        LinearLayout r = box(false);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(text(name, 21, look.ink, false), size(0, -2, 1));
        gap(r, 12);
        r.addView(text(value, 22, color, true));
        return r;
    }

    /** What is known about the car, the most useful first. Built again only when a figure changes. */
    private void fillFacts() {
        if (facts == null) return;
        String km = Lang.t(" กม.", " km");
        List<String[]> list = new ArrayList<>();
        Care.Item due = care.urgent(odo(), warnDays());
        if (due != null) list.add(new String[]{due.name, due.left(odo()), due.soon(odo(), warnDays()) ? "!" : ""});
        if (odo() > 0) list.add(new String[]{Lang.t("เลขไมล์", "Odometer"), String.format(Locale.US, "%,d", odo()) + km, ""});
        if (car.trip >= 0) list.add(new String[]{Lang.t("ทริป A", "Trip A"), distance(car.trip) + km, ""});
        if (car.average >= 0) list.add(new String[]{Lang.t("กินน้ำมันเฉลี่ย", "Average"), String.format(Locale.US, "%.1f", car.average) + Lang.t(" กม./ลิตร", " km/l"), ""});
        if (obd.known()) for (char k : obdShown().toCharArray()) list.add(new String[]{obdName(k), obdText(k), ""});
        StringBuilder said = new StringBuilder();
        for (String[] f : list) said.append(String.join(" ", f)).append('\n');
        if (said.toString().equals(factsSaid) && facts.getChildCount() > 0) return;
        factsSaid = said.toString();
        facts.removeAllViews();
        if (list.isEmpty()) {
            facts.addView(text(Lang.t("ยังไม่มีข้อมูลรถ", "No figures yet"), 22, look.ink, true));
            gap(facts, 4);
            facts.addView(text(Lang.t("แตะเพื่อตั้งค่าดูแลรถ", "Tap to set up car care"), 19, look.dim, false));
        }
        for (int i = 0; i < Math.min(factRows, list.size()); i++) facts.addView(fact(list.get(i)[0], list.get(i)[1], list.get(i)[2].isEmpty() ? look.ink : look.warn), size(-1, 46, 0));
    }

    /** One tap from the home screen, which stays in sight with the speed. */
    private View tripPanel() {
        FrameLayout cover = new FrameLayout(this);
        cover.setOnClickListener(v -> { quick = false; build(); });
        LinearLayout p = box(true);
        p.setClickable(true);
        p.setPadding(px(24), px(20), px(24), px(20));
        backdrop.applyGlass(p, 30, look.sheet | 0xF0000000);
        if (!roadTab && ev()) fillPanel(p); else filled(p, () -> fillPanel(p));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(450), -2, (left() ? Gravity.START : Gravity.END) | Gravity.BOTTOM);
        lp.setMargins(px(28), 0, px(28), px(140));
        cover.addView(p, lp);
        cover.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        return cover;
    }

    private void fillPanel(LinearLayout p) {
        LinearLayout head = box(false);
        LinearLayout tabs = segmentBox();
        segment(tabs, Lang.t("พลังงาน", "Energy"), !roadTab, true, v -> { roadTab = false; build(); });
        segment(tabs, Lang.t("ถนนรอบรถ", "Roads"), roadTab, true, v -> { roadTab = true; build(); });
        head.addView(tabs, size(0, -1, 1));
        gap(head, 12);
        head.addView(pill(Lang.t("ปิด", "Close"), look.soft, look.ink, v -> { quick = false; build(); }), size(-2, -1, 0));
        p.addView(head, size(-1, 64, 0));
        gap(p, roadTab ? 14 : 20);
        if (roadTab) {
            Trip.Trouble[] all = troubles();
            for (int i = 0; i < Math.min(3, all.length); i++) p.addView(trouble(all[i]), size(-1, 88, 0));
            if (all.length == 0) {
                TextView none = text(roadNote(), 23, look.ink, false);
                none.setGravity(Gravity.CENTER);
                p.addView(none, size(-1, 140, 0));
            }
        } else if (power().isEmpty()) { // Cars that were set up before this question existed.
            p.addView(text(Lang.t("รถของคุณใช้พลังงานอะไร", "What does your car run on?"), 25, look.ink, true));
            gap(p, 16);
            for (int i = 0; i < powers.length; i += 2) {
                if (i > 0) gap(p, 12);
                LinearLayout line = box(false);
                for (int k = i; k < i + 2; k++) {
                    String[] w = powers[k];
                    if (k > i) gap(line, 12);
                    LinearLayout b = box(false);
                    b.setGravity(Gravity.CENTER);
                    press(b, look.soft, 24, v -> { usePower(w); build(); });
                    b.addView(icon(POWER_ICONS[k], look.accent), size(36, 36, 0));
                    gap(b, 12);
                    b.addView(text(w[1], 23, look.ink, true));
                    line.addView(b, size(0, 96, 1));
                }
                p.addView(line, size(-1, -2, 0));
            }
            return;
        } else if (ev()) {
            battery(p, 72, look.dim);
            gap(p, 22);
            LinearLayout at = box(false);
            at.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout words = box(true);
            words.addView(text(Lang.t("ที่ชาร์จ EV", "EV chargers"), 24, look.ink, true));
            gap(words, 2);
            words.addView(text(Lang.t("หาใกล้รถ", "Near the car"), 20, look.dim, false));
            at.addView(words, size(0, -2, 1));
            at.addView(mapButton(Trip.CHARGERS[0][1]), size(196, 64, 0));
            p.addView(at, size(-1, -2, 0));
        } else {
            List<Trip.Fuel> all = Trip.fuels(prefs);
            Trip.Fuel now = Trip.mine(prefs, all);
            p.addView(text(now.name + Lang.t(" วันนี้", " today"), 21, look.dim, false), size(-1, -2, 0));
            p.addView(price(now, 72, look.dim));
            tomorrow(p, now, all);
            gap(p, 18);
            View line = new View(this);
            line.setBackgroundColor(look.line);
            p.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, px(1))));
            gap(p, 16);
            LinearLayout at = box(false);
            at.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout words = box(true);
            words.addView(text(Trip.station(prefs, now), 24, look.ink, true));
            gap(words, 2);
            words.addView(text(Lang.t("หาใกล้รถ", "Near the car"), 20, look.dim, false));
            at.addView(words, size(0, -2, 1));
            at.addView(mapButton(Trip.search(prefs, now)), size(196, 64, 0));
            p.addView(at, size(-1, -2, 0));
        }
        gap(p, 18);
        p.addView(pill(roadTab ? Lang.t("ดูรอบรถ", "See around the car") : ev() ? Lang.t("เลือกเครือข่าย", "Choose a network") : Lang.t("ดูทุกราคา", "All prices"), look.soft, look.ink, v -> go(TRIP)), size(-1, 60, 0));
        if (roadTab) {
            gap(p, 12);
            TextView note = text(source(), 17, look.dim, false);
            note.setGravity(Gravity.CENTER);
            p.addView(note);
        }
    }

    private String source() { return Lang.t("ข้อมูลจากมูลนิธิ iTIC, CC BY 4.0", "Data: iTIC Foundation, CC BY 4.0") + (Trip.roadsKnown() ? Lang.t(" เมื่อ ", ", ") + Trip.roadsAt() : ""); }

    private void roads(LinearLayout left, LinearLayout card) {
        Trip.Trouble[] all = troubles();
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        left.addView(new NearView(this, look, all), size(-1, 0, 1));
        gap(left, 14);
        left.addView(text(all.length == 0 && !Trip.roadsKnown() ? "--" : all.length + Lang.t(" จุดรอบรถ", " nearby"), 32, look.ink, true), size(-2, -2, 0));
        gap(left, 6);
        left.addView(text(Lang.t("ในระยะ " + Trip.RANGE + " กม.", "Within " + Trip.RANGE + " km") + (Float.isNaN(drive.facing) ? Lang.t(" ด้านบนคือทิศเหนือ", ", north is up") : ""), 20, look.dim, false), size(-2, -2, 0));
        if (all.length == 0) {
            LinearLayout none = box(true);
            none.setGravity(Gravity.CENTER);
            none.addView(text(roadNote(), 26, look.ink, true), size(-2, -2, 0));
            gap(none, 8);
            if (Trip.roadsKnown() && drive.where() != null) none.addView(text(Lang.t("บางเหตุอาจยังไม่ถูกแจ้งเข้าระบบ", "Some trouble may not have been reported yet"), 20, look.dim, false), size(-2, -2, 0));
            card.addView(none, size(-1, 0, 1));
        } else {
            LinearLayout list = box(true);
            for (Trip.Trouble t : all) {
                list.addView(trouble(t), size(-1, 112, 0));
                View line = new View(this);
                line.setBackgroundColor(look.soft);
                list.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, px(1))));
            }
            card.addView(scroll(list), size(-1, 0, 1));
        }
        TextView by = text(source(), 18, look.dim, false);
        by.setPadding(0, px(10), 0, px(10));
        card.addView(by);
    }

    // ---- Help and contact ----

    /** Under a page that is made to be photographed: what the unit is, and where to send the photo. */
    private View sendRow(String what, String unit) {
        LinearLayout r = box(false), words = box(true);
        r.setGravity(Gravity.CENTER_VERTICAL);
        for (TextView t : new TextView[]{text(what, 19, look.ink, false), text(unit, 18, look.dim, false)}) {
            t.setSingleLine(false);
            t.setEllipsize(null);
            words.addView(t, size(-1, -2, 0));
        }
        r.addView(words, size(0, -2, 1));
        gap(r, 20);
        r.addView(pill(Lang.t("ส่งที่ไหน", "Where to send"), look.soft, look.ink, v -> go(CONTACT)), size(-2, 60, 0));
        return r;
    }

    /** Codes for the phone: most units have no account to write from, and typing in a car is no fun. */
    private void contactPage(LinearLayout sheet) {
        boolean tall = upright();
        header(sheet, Lang.t("ช่วยเหลือและติดต่อ", "Help and contact"));
        LinearLayout both = box(tall);
        both.addView(contact(R.drawable.qr_line, "LINE", Lang.t("สแกนเพื่อแอดเพื่อน แล้วส่งรูปและถามในแชทได้เลย", "Scan to add us as a friend, then send photos and ask in the chat"), "@747kvxqz"), tall ? size(-1, 0, 1) : size(0, -1, 1));
        gap(both, 24);
        both.addView(contact(R.drawable.qr_github, "GitHub", Lang.t("คำถามที่พบบ่อย แจ้งปัญหา โค้ด และเลี้ยงกาแฟคนทำ", "Answers, problem reports, the code, and a coffee for the developer"), "github.com/homelouis/CarOpsLauncher"), tall ? size(-1, 0, 1) : size(0, -1, 1));
        sheet.addView(both, size(-1, 0, 1));
        gap(sheet, 20);
        LinearLayout r = box(false), words = box(true);
        r.setGravity(Gravity.CENTER_VERTICAL);
        for (TextView t : new TextView[]{text(Lang.t("เล่าว่าเจออะไร บอกรุ่นรถและรุ่นจอ แล้วแนบรูปหน้า ตรวจเครื่อง มาด้วย", "Say what happened, with the models of the car and the unit, and add a photo of System check"), 20, look.ink, false), text(unitLine(), 18, look.dim, false)}) {
            t.setSingleLine(false);
            t.setEllipsize(null);
            words.addView(t, size(-1, -2, 0));
        }
        r.addView(words, size(0, -2, 1));
        gap(r, 20);
        r.addView(pill(Lang.t("ตรวจเครื่อง", "System check"), look.accent, look.onAccent, v -> openDiag()), size(-2, 64, 0));
        sheet.addView(r, size(-1, -2, 0));
    }

    private View contact(int code, String name, String what, String address) {
        LinearLayout c = box(false), words = box(true);
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.setPadding(px(28), px(24), px(28), px(24));
        backdrop.applyGlass(c, 30, 0);
        ImageView qr = new ImageView(this);
        qr.setImageResource(code);
        qr.setBackground(round(0xFFFFFFFF, 18)); // Phones read dark on light, also at night.
        qr.setContentDescription(Lang.t("คิวอาร์ไปที่ ", "QR code to ") + address);
        c.addView(qr, size(264, 264, 0));
        gap(c, 26);
        words.addView(text(name, 28, look.ink, true));
        gap(words, 8);
        for (TextView t : new TextView[]{text(what, 21, look.ink, false), text(address.replace("/", "/\u200B"), 19, look.dim, false)}) {
            t.setSingleLine(false);
            t.setEllipsize(null);
            t.setLineSpacing(0, 1.14f);
            words.addView(t, size(-1, -2, 0));
            gap(words, 10);
        }
        c.addView(words, size(0, -2, 1));
        return c;
    }

    private void installUpdate() {
        if (!getPackageManager().canRequestPackageInstalls()) {
            say(Lang.t("อนุญาตให้ CarOps ติดตั้งแอปก่อน แล้วกลับมากดอีกครั้ง", "Allow CarOps to install apps, then come back and tap again"));
            open(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", getPackageName(), null)));
            return;
        }
        installing = true;
        build();
        Update u = update;
        worker.execute(() -> {
            try { u.install(this); } catch (Exception e) { Log.w("CarOps", "install", e); runOnUiThread(this::installEnded); }
        });
    }

    /**
     * Android 10 and 11 close us to install the update, and with a map window open they show that map and no home screen. Updated.goHome() may
     * come back only with access to notifications and while an app of the system itself can be seen, so put one behind the question.
     */
    private void pageBehind() {
        if (!OLD_WINDOWS || Build.VERSION.SDK_INT < 29 || !listening || !windowsAllowed() || !windowFits() || mapTask() == 0) return;
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
            behind = true;
            prefs.edit().putString("updating", Update.current(this)).apply();
        } catch (RuntimeException e) { Log.w("CarOps", "settings", e); }
    }

    private void installEnded() {
        installing = false;
        if (behind) comeToFront();
        behind = false;
        say(Lang.t("ยังไม่ได้อัปเดต", "Not updated"));
        build();
    }

    private View updatePage() {
        LinearLayout sheet = box(true);
        sheet.setClickable(true);
        sheet.setGravity(Gravity.CENTER);
        backdrop.applyGlass(sheet, 0, look.sheet);
        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo);
        sheet.addView(logo, size(130, 130, 0));
        TextView title = text(Lang.t("มีเวอร์ชันใหม่", "New version available"), 34, look.ink, true);
        title.setGravity(Gravity.CENTER);
        sheet.addView(title, size(900, -2, 0));
        gap(sheet, 10);
        TextView about = text(Lang.t("เวอร์ชัน ", "Version ") + update.version, 20, look.dim, false);
        about.setGravity(Gravity.CENTER);
        sheet.addView(about, size(900, -2, 0));
        if (!update.notes.isEmpty()) {
            gap(sheet, 20);
            TextView news = text(update.notes, 21, look.ink, false);
            news.setSingleLine(false);
            news.setLineSpacing(px(6), 1);
            news.setPadding(px(30), px(20), px(30), px(20));
            news.setBackground(round(look.soft, 24));
            View box = scroll(news);
            sheet.addView(box, size(820, -2, 0));
            // Long notes scroll, so the buttons always stay on the screen.
            box.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                if (b - t > px(250)) v.post(() -> { v.getLayoutParams().height = px(250); v.requestLayout(); });
            });
        }
        gap(sheet, 28);
        sheet.addView(pill(installing ? Lang.t("กำลังติดตั้ง...", "Installing...") : Lang.t("อัปเดตเลย", "Update now"), look.accent, look.onAccent, v -> { if (!installing) installUpdate(); }), size(420, 76, 0));
        gap(sheet, 14);
        sheet.addView(pill(Lang.t("ข้ามไปก่อน", "Skip for now"), look.soft, look.ink, v -> {
            installing = openUpdate = false;
            prefs.edit().putString("skip", update.version).putLong("skipUntil", System.currentTimeMillis() + SKIP_MS).apply();
            build();
        }), size(420, 64, 0));
        return sheet;
    }

    private void showAll() {
        if (look == null) return;
        showTime();
        showSpeed();
        showMedia();
        showVolume();
        showWeather();
    }

    private View home() {
        LinearLayout all = box(false);
        all.setPadding(px(28), px(8), px(28), px(24));
        float spare = Math.max(0, root.getWidth() / look.u - 1250); // On a long screen the map gets more than half of it, not all for the music.
        float side = Math.max(330 + spare * .6f, mapNeeds());
        all.addView(sideCard(side, 664), size(Math.round(side), -1, 0));
        gap(all, 20);

        LinearLayout right = box(true);
        LinearLayout top = box(false);
        LinearLayout time = box(false);
        time.setGravity(Gravity.CENTER_VERTICAL);
        time.setPadding(px(28), 0, px(28), 0);
        backdrop.applyGlass(time, 30, 0);
        clock = text("", 84, look.ink, false);
        dateLine = dateWeather = false;
        monthShort = side - spare * .6f > 380 && prefs.getBoolean("wx", true);
        dateDust = !prefs.getBoolean("wx", true);
        date = text("", 21, look.ink, false);
        date.setSingleLine(false);
        date.setGravity(Gravity.END);
        date.setOnClickListener(v -> tellDust());
        time.addView(clock);
        time.addView(date, size(0, -2, 1));
        top.addView(time, size(0, -1, 1));
        if (prefs.getBoolean("wx", true)) {
            gap(top, 20);
            top.addView(weatherCard(412), size(0, -1, 1));
        }
        int grow = barGrow(1);
        right.addView(top, size(-1, 0, 128 - grow * .2f));
        gap(right, 20);

        LinearLayout mid = box(false);
        mid.addView(gaugeCard(396, false), size(420, -1, 0));
        gap(mid, 20);
        mid.addView(holdMusic(musicCard(404, 396), 404, 396), size(0, -1, 1));
        right.addView(mid, size(-1, 0, 396 - grow * .8f));
        gap(right, 20);
        right.addView(dock(1, false, 844 + spare * .4f), size(-1, 0, 100 + grow));
        all.addView(right, size(0, -1, 1));
        if (left()) for (LinearLayout l : new LinearLayout[]{all, top, mid}) mirror(l);
        return all;
    }

    /** The steering wheel is on the left. */
    private boolean left() { return prefs.getString("side", "right").equals("left"); }

    private static void mirror(LinearLayout l) {
        for (int i = 1; i < l.getChildCount(); i++) {
            View v = l.getChildAt(i);
            l.removeViewAt(i);
            l.addView(v, 0);
        }
    }

    /** The home screen of every theme but the classic one, which stretches in its own way. */
    private View home(Theme theme) {
        FrameLayout all = new FrameLayout(this);
        boolean tall = upright();
        float high = root.getHeight() / look.u, kx = tall ? 1 : root.getWidth() / look.u / 1250, ky = tall ? 1 : high / 696;
        List<Theme.Box> boxes = mapSide().equals("off") ? theme.noMap(tall, high) : tall ? theme.tall(high) : theme.mapAtLeast(mapNeeds() / kx);
        boolean weather = false;
        float barTop = 0, grow = 0;
        for (Theme.Box b : boxes) {
            weather |= b.part.equals("weather");
            if (b.part.equals("dock")) { barTop = b.y; grow = barGrow(b.h > 160 ? 2 : 1); }
        }
        boolean arrive = enter && !prefs.getString("motion", "full").equals("off");
        enter = false;
        int n = 0;
        for (Theme.Box b : boxes) {
            if (b.part.equals("weather") && !prefs.getBoolean("wx", true)) continue;
            // A larger bar grows upwards, and what lies above it gives way. A map beside the bar keeps its height.
            boolean bar = b.part.equals("dock"), above = !bar && b.y + b.h <= barTop;
            float give = above ? (barTop - grow) / barTop : 1, w = b.w * kx, h = (bar ? b.h + grow : b.h * give) * ky;
            boolean stage = above && b.bare && b.part.equals("music") && b.h > 150; // It lies under the sound wave of the background, which stays where it is.
            if (stage) h = (b.h - Math.max(0, grow - 16)) * ky;
            View v = b.part.equals("map") ? sideCard(w, h) : b.part.equals("fuel") || b.part.equals("roads") || b.part.equals("car") ? infoTile(b.part, w, h) : b.part.equals("gauge") ? gaugeCard(h, b.bare) : b.part.equals("clock") ? clockCard(w, h, b.bare, weather)
                    : b.part.equals("weather") ? weatherCard(w) : b.part.equals("music") ? holdMusic(b.bare ? h > 150 ? musicStage() : musicLine() : musicCard(w, h), w, h) : dock(b.h > 160 ? 2 : 1, b.bare, w);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(w), px(h));
            lp.leftMargin = px(b.x(left(), tall ? 800 : 1250) * kx);
            lp.topMargin = px((bar ? b.y - grow : stage ? b.y : b.y * give) * ky);
            all.addView(v, lp);
            if (!arrive || b.part.equals("map")) continue; // The real map window must not chase a moving card.
            v.setAlpha(0);
            v.setTranslationY(px(26));
            v.animate().alpha(1).translationY(0).setStartDelay(60 * n++).setDuration(480).setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f));
        }
        return all;
    }

    private View clockCard(float w, float h, boolean bare, boolean weather) {
        boolean tall = !bare && h > 200;
        dateLine = bare || !weather && !tall;
        LinearLayout c = box(bare || tall || dateLine);
        c.setGravity(bare ? Gravity.CENTER_VERTICAL : Gravity.CENTER);
        c.setPadding(px(bare ? 0 : 24), 0, px(bare ? 0 : 24), 0);
        if (!bare) backdrop.applyGlass(c, 30, 0);
        clock = text("", bare ? 140 : tall ? 80 : dateLine ? prefs.getBoolean("pm", true) ? 58 : 72 : Math.min(h * .52f, w * .23f), look.ink, bare);
        // The widest time must fit: beside the date it gets two thirds of the card.
        float room = px(w - 48) * (tall || dateLine ? 1 : .62f), wide = clock.getPaint().measureText("08:08");
        if (!bare && wide > room) clock.setTextSize(0, clock.getTextSize() * room / wide);
        date = text("", bare ? 30 : w < 340 && !tall ? 18 : 21, look.ink, false);
        dateWeather = !weather && prefs.getBoolean("wx", true);
        dateDust = !weather || !prefs.getBoolean("wx", true);
        date.setSingleLine(false);
        date.setOnClickListener(v -> tellDust());
        if (bare) for (TextView t : new TextView[]{clock, date}) t.setShadowLayer(px(16), 0, px(2), look.shade);
        date.setGravity(bare ? Gravity.START : tall || dateLine ? Gravity.CENTER : Gravity.END);
        if (!bare) clock.setGravity(Gravity.CENTER);
        c.addView(clock);
        dateShort = dateLine && !bare;
        monthShort = !tall && w < 340;
        LinearLayout.LayoutParams lp = tall || dateLine ? size(-1, -2, 0) : size(0, -2, 1);
        if (tall || dateLine) lp.topMargin = -Math.round(clock.getTextSize() * .22f); // Large figures leave much air below them.
        c.addView(date, lp);
        return c;
    }

    /** Window mode is on, but Android needs a restart for it. */
    private boolean mapWaits() { return mapInCard() && windowsOn() && !windowsAllowed(); }

    private View sideCard(float w, float h) { return mapSide().equals("obd") ? obdCard(h) : mapSide().equals("info") ? infoCard(w, h) : mapCard(h); }

    /** Values from the car in the place of the map, and a way to the map. */
    private View obdCard(float h) {
        LinearLayout card = box(true);
        card.setPadding(px(12), px(12), px(12), px(12));
        backdrop.applyGlass(card, 30, 0);
        obdPanel = new EnginePanel(this, look);
        press(obdPanel, 0, 20, v -> go(OBD));
        obdPanel.setOnLongClickListener(v -> { section = "map"; go(SETTINGS); return true; });
        card.addView(obdPanel, size(-1, 0, 1));
        if (h > 300 && getPackageManager().getLaunchIntentForPackage(mapPackage()) != null) {
            gap(card, 12);
            LinearLayout go = box(false);
            go.setGravity(Gravity.CENTER);
            press(go, look.soft, 22, v -> openMaps());
            go.addView(icon(R.drawable.ic_arrow, look.accent), size(26, 26, 0));
            gap(go, 12);
            go.addView(text(Lang.t("เปิดแผนที่", "Open map"), 21, look.ink, true));
            card.addView(go, size(-1, 64, 0));
        }
        showObd();
        return card;
    }

    private View mapCard(float h) {
        boolean docked = canDock() && getPackageManager().getLaunchIntentForPackage(mapPackage()) != null; // The map itself fills the card.
        float room = h - (docked ? 24 : 108);
        boolean flat = room < 190; // Too low for words under the arrow.
        int round = Math.round(Math.max(80, Math.min(200, flat ? room - 24 : room - 100)));
        LinearLayout card = box(true);
        card.setPadding(px(12), px(12), px(12), px(12));
        backdrop.applyGlass(card, 30, 0);
        LinearLayout body = box(!flat);
        body.setGravity(Gravity.CENTER);
        press(body, look.soft, 20, v -> openMaps());
        mapWell = body;
        FrameLayout ring = new FrameLayout(this);
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(look.soft);
        ring.setBackground(circle);
        arrow = icon(R.drawable.ic_arrow, look.accent);
        ring.addView(arrow, new FrameLayout.LayoutParams(px(round * .55f), px(round * .55f), Gravity.CENTER));
        body.addView(ring, size(round, round, 0));
        gap(body, round < 200 ? 16 : 28);
        LinearLayout words = flat ? box(true) : body;
        TextView name = text(mapName(), 27, look.ink, true);
        name.setGravity(flat ? Gravity.START : Gravity.CENTER);
        words.addView(name, size(flat ? -2 : -1, -2, 0));
        heading = text("", 19, look.dim, false);
        heading.setGravity(flat ? Gravity.START : Gravity.CENTER);
        words.addView(heading, size(flat ? -2 : -1, -2, 0));
        if (flat) body.addView(words);
        card.addView(body, size(-1, 0, 1));
        if (docked) return card;
        gap(card, 12);
        if (h > 420 && mapInCard() && !windowsOn() && mapApp() != null) {
            TextView here = text(Lang.t("แสดงแผนที่ตรงนี้", "Show the map here"), 20, look.ink, false);
            here.setGravity(Gravity.CENTER);
            press(here, look.soft, 22, v -> openGuide("window"));
            card.addView(here, size(-1, 64, 0));
            gap(card, 12);
        }
        LinearLayout go = box(false);
        go.setGravity(Gravity.CENTER);
        press(go, look.accent, 22, v -> openMaps());
        go.addView(icon(R.drawable.ic_arrow, look.onAccent), size(28, 28, 0));
        gap(go, 12);
        go.addView(text(Lang.t("เปิดแผนที่", "Open map"), 23, look.onAccent, true));
        card.addView(go, size(-1, 72, 0));
        return card;
    }

    private View weatherCard(float w) {
        boolean narrow = w < 360;
        LinearLayout card = box(false);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(px(narrow ? 20 : 28), 0, px(narrow ? 12 : 24), 0);
        backdrop.applyGlass(card, 30, 0);
        wxIcon = icon(R.drawable.ic_cloud, look.ink);
        card.addView(wxIcon, size(narrow ? 54 : 62, narrow ? 54 : 62, 0));
        gap(card, narrow ? 12 : 20);
        wxTemp = text("", 54, look.ink, false);
        card.addView(wxTemp);
        gap(card, narrow ? 12 : 20);
        LinearLayout words = box(true);
        wxText = text("", 19, look.ink, true);
        wxRange = text("", 19, look.dim, false);
        words.addView(wxText);
        words.addView(wxRange);
        wxDust = text("", 19, look.ink, false);
        words.addView(wxDust);
        card.setOnClickListener(v -> { if (weatherKnown()) tellDust(); else openDiag(); });
        card.addView(words, size(0, -2, 1));
        return card;
    }

    private View gaugeCard(float height, boolean bare) {
        boolean row = obd.chosen() && !bare && !mapSide().equals("obd"); // The card in the map's place has them all.
        if (row) height -= OBD_ROW + 8;
        LinearLayout card = box(true);
        if (!bare) {
            card.setPadding(px(20), px(height > 300 ? 16 : 10), px(20), px(height > 300 ? 16 : 6));
            backdrop.applyGlass(card, 30, 0);
        }
        String dial = prefs.getString("dial", AUTO);
        gauge = new GaugeView(this, look, bare, dial.equals(AUTO) ? theme().dial() : dial);
        gauge.setOnClickListener(v -> {
            if (drive.speed < 0 && (car.trip < 0 || !drive.allowed() || !locationOn())) { openDiag(); return; } // It says that there is no GPS. Here is why.
            if (car.trip < 0) return;
            prefs.edit().putInt("meter", (prefs.getInt("meter", 0) + 1) % 3).apply();
            showCar();
        });
        gauge.setOnLongClickListener(v -> car.trip >= 0 && editMeter());
        showCar();
        showObd();
        if (session != null) gauge.setDrive(session.time());
        if (!prefs.getBoolean("compass", true)) card.addView(gauge, size(-1, 0, 1));
        else if (bare || height > 300) {
            compass = new CompassView(this, look, false, bare);
            if (bare) gap(card, 6);
            card.addView(compass, size(-1, 40, 0));
            card.addView(gauge, size(-1, 0, 1));
        } else { // A low card has no height to spare, but its corners are free.
            compass = new CompassView(this, look, true, false);
            FrameLayout both = new FrameLayout(this);
            both.addView(gauge);
            both.addView(compass, new FrameLayout.LayoutParams(px(38), px(58), Gravity.TOP | Gravity.END));
            card.addView(both, size(-1, 0, 1));
        }
        gauge.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> v.post(() -> {
            int[] a = new int[2], o = new int[2];
            v.getLocationInWindow(a);
            backdrop.getLocationInWindow(o);
            float x = a[0] - o[0] + v.getWidth() / 2f, y = a[1] - o[1] + v.getHeight() * ((GaugeView) v).middle();
            backdrop.setCentre(x, y);
            scene.dialX = 640 - 640 * root.getWidth() / look.u / 1250 + x / look.u;
            scene.dialY = 750 - (root.getHeight() - y) / look.u;
        }));
        if (row) { // Lying on a picture, the dial has them in its own frame.
            LinearLayout.LayoutParams lp = size(-1, OBD_ROW, 0);
            lp.topMargin = px(8);
            obdRow = new EngineRow(this, look);
            press(obdRow, 0, 14, v -> go(OBD));
            card.addView(obdRow, lp);
            showObd();
        }
        if (!bare && height > 300 && prefs.getBoolean("careHome", true)) {
            gap(card, 10);
            strip = box(false);
            strip.setGravity(Gravity.CENTER_VERTICAL);
            strip.setPadding(px(18), 0, px(18), 0);
            press(strip, look.soft, 18, v -> nextCare());
            strip.setOnLongClickListener(v -> { go(CARE); return true; });
            fillStrip();
            card.addView(strip, size(-1, 56, 0));
        }
        return card;
    }

    private static String degrees(int t) { return t == Obd.NONE ? "--" : t + "°"; }

    /** One value from the car as text: the letters of EngineRow, and R engine speed, E stored codes, O odometer. */
    private String obdText(char kind) {
        switch (kind) {
            case 'C': return degrees(obd.coolant);
            case 'G': return degrees(obd.gear.value());
            case 'L': return degrees(obd.oil.value());
            case 'T': return degrees(obd.pack.value());
            case 'S': return obd.charge.value() == Obd.NONE ? "--" : obd.charge.value() + "%";
            case 'V': return obd.volts < 0 ? "--" : String.format(Locale.US, "%.1f V", obd.volts);
            case 'R': return obd.rpm == Obd.NONE ? "--" : String.format(Locale.US, "%,d", obd.rpm / 10 * 10);
            case 'O': return obd.odo.value() == Obd.NONE ? "--" : String.format(Locale.US, "%,d", obd.odo.value()) + Lang.t(" กม.", " km");
            default: return obd.codes == Obd.NONE ? "--" : obd.codes == 0 && !obd.light ? Lang.t("ปกติ", "OK") : obd.codes + Lang.t(" โค้ด", obd.codes == 1 ? " code" : " codes");
        }
    }

    private Obd.Slot obdSlot(char kind) { return kind == 'G' ? obd.gear : kind == 'L' ? obd.oil : kind == 'T' ? obd.pack : kind == 'S' ? obd.charge : kind == 'O' ? obd.odo : null; }

    /** The values for the home screen, three at most: the driver's choice, or the first proven ones this car has. Those it does not have take no room. */
    private String obdShown() {
        String own = prefs.getString("obdShow", null);
        StringBuilder b = new StringBuilder();
        for (char k : OBD_ORDER.toCharArray()) {
            Obd.Slot s = obdSlot(k);
            boolean has = !obdText(k).equals("--") || s != null && s.answers;
            if (has && b.length() < 3 && (own == null ? s == null || !s.trial : own.indexOf(k) >= 0)) b.append(k);
        }
        return b.toString();
    }

    private void showObd() {
        if (obdPanel != null) fillPanel();
        fillFacts();
        if (evBig != null || evCell != null) {
            boolean known = obd.known() && obd.charge.value() != Obd.NONE;
            if (known != evKnown) { evKnown = known; handler.post(this::build); }
            else if (known) for (TextView t : new TextView[]{evBig, evCell}) if (t != null) t.setText(obdText('S'));
        }
        String kinds = obd.known() && !mapSide().equals("obd") ? obdShown() : "";
        String[] values = new String[kinds.length()];
        StringBuilder said = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            values[i] = obdText(kinds.charAt(i));
            said.append(i > 0 ? ", " : "").append(obdName(kinds.charAt(i))).append(' ').append(values[i]);
        }
        if (gauge != null) gauge.setEngine(obd.rpm == Obd.NONE || mapSide().equals("obd") ? null : obdText('R'), kinds, kinds.isEmpty() ? null : values);
        if (obdRow != null) {
            obdRow.setVisibility(kinds.isEmpty() ? View.GONE : View.VISIBLE);
            obdRow.set(kinds, values);
            obdRow.setContentDescription(said);
        }
        for (java.util.Map.Entry<Character, TextView> c : obdCells.entrySet()) c.getValue().setText(obdText(c.getKey()));
    }

    /** Everything the car answers. A value on trial only if the driver chose it. */
    private void fillPanel() {
        if (!obd.chosen()) obdPanel.say(Lang.t("ข้อมูลจากรถ", "Car data"), Lang.t("แตะเพื่อเชื่อมกล่อง OBD2", "Tap to connect an OBD2 adapter"));
        else obdPanel.say(obd.state == Obd.ON ? Lang.t("รอค่าจากรถ", "Waiting for the car") : Lang.t("กล่อง OBD2", "OBD2 adapter"), obd.state == Obd.ON ? Lang.t("สตาร์ทรถเพื่อดูค่า", "Start the engine to see values") : obdState());
        String own = prefs.getString("obdShow", "");
        StringBuilder kinds = new StringBuilder(), said = new StringBuilder();
        List<String> names = new ArrayList<>(), values = new ArrayList<>();
        boolean on = obd.known();
        for (char k : EnginePanel.KINDS.toCharArray()) {
            Obd.Slot s = obdSlot(k);
            String v = obdText(k);
            if (!on || v.equals("--") && (s == null || !s.answers) || s != null && s.trial && own.indexOf(k) < 0) continue;
            kinds.append(k);
            names.add(k == 'S' ? Lang.t("แบตขับเคลื่อน", "Drive battery") : k == 'T' ? Lang.t("ความร้อนแบต", "Battery heat") : k == 'O' ? Lang.t("เลขไมล์", "Odometer") : k == 'V' ? Lang.t("แบตเตอรี่", "Battery") : obdName(k));
            values.add(v);
            said.append(names.get(names.size() - 1)).append(' ').append(v).append(", ");
        }
        if (on && obd.rpm != Obd.NONE) said.append(obdName('R')).append(' ').append(obdText('R'));
        obdPanel.set(on ? obd.rpm : Obd.NONE, kinds.toString(), names.toArray(new String[0]), values.toArray(new String[0]));
        obdPanel.setContentDescription(said.length() > 0 ? said : Lang.t("ข้อมูลจากรถ", "Car data"));
    }

    private void obdChanged() {
        if (look == null) return;
        if (page == OBD && !updateShown) build(); else showObd();
    }

    /** Shows the next care item. With nothing to switch between, opens the page. */
    private void nextCare() {
        List<Care.Item> set = new ArrayList<>();
        for (Care.Item i : care.items) if (i.set) set.add(i);
        if (set.size() < 2) { go(CARE); return; }
        Care.Item now = picked != null ? picked : care.urgent(odo(), warnDays());
        picked = set.get((set.indexOf(now) + 1) % set.size());
        pickedAt = SystemClock.uptimeMillis();
        fillStrip();
        handler.removeCallbacks(unpick);
        handler.postDelayed(unpick, PICK_MS);
    }

    /** The item the driver picked, but one that is nearly due always comes back after a while. */
    private void fillStrip() {
        int odo = odo(), warn = warnDays();
        Care.Item i = care.urgent(odo, warn);
        if (picked != null && (!picked.set || !care.items.contains(picked)
                || i.soon(odo, warn) && SystemClock.uptimeMillis() - pickedAt >= PICK_MS)) picked = null;
        if (picked != null) i = picked;
        strip.removeAllViews();
        strip.addView(text(i == null ? Lang.t("ตั้งค่าดูแลรถ", "Set up car care") : i.name + (i.rest(odo) < 0 ? "" : Lang.t(" เหลืออีก", " in")), 20, look.ink, false), size(0, -2, 1));
        strip.addView(text(i == null ? Lang.t("เริ่ม", "Start") : i.left(odo), 20, i != null && i.soon(odo, warn) ? look.warn : look.ink, true));
    }

    /** The distance grew while a page is open. Never rebuild the care page under someone who is typing. */
    private void odoMoved() {
        if (look == null || odo() == shownOdo) return;
        if (strip != null) { shownOdo = odo(); fillStrip(); }
        else if (page == CARE && !updateShown && !(getCurrentFocus() instanceof EditText)) build();
    }

    // ---- A break after each hour of driving ----

    private void rest() {
        restLeft = 60;
        String s = restTitle() + "\n" + restText();
        if (!started || !homeShown()) { say(s); say(s); } // Twice, for one is gone after 3.5 seconds.
        showRest(); // Behind another app too, so it is there when the driver comes back.
    }

    private String restTitle() { return Lang.t("พักกินกาแฟก่อนไหม", "Time for a coffee break?"); }

    private String restText() {
        int h = session.hours();
        return Lang.t("ขับมา " + h + " ชั่วโมงแล้ว", "You have driven for " + h + (h == 1 ? " hour" : " hours"));
    }

    private void endRest() {
        restLeft = 0;
        showRest();
    }

    private View holdMusic(View music, float w, float h) {
        musicHold = new FrameLayout(this);
        musicHold.setTag(new float[]{w, h});
        musicHold.addView(music, new FrameLayout.LayoutParams(-1, -1));
        showRest();
        return musicHold;
    }

    private void showRest() {
        if (musicHold == null) return;
        boolean on = restLeft > 0 && session != null;
        while (musicHold.getChildCount() > 1) musicHold.removeViewAt(1);
        musicHold.getChildAt(0).setVisibility(on ? View.INVISIBLE : View.VISIBLE);
        if (!on) return;
        float[] at = (float[]) musicHold.getTag();
        boolean line = at[1] < 160, low = at[1] < 280; // One row, or the button below the words.
        LinearLayout card = box(!line);
        card.setGravity(Gravity.CENTER);
        card.setPadding(px(24), px(line ? 0 : 16), px(24), px(line ? 0 : 16));
        card.setClickable(true); // The music below must not get the taps.
        backdrop.applyGlass(card, 30, 0);
        LinearLayout top = box(!line && !low);
        top.setGravity(Gravity.CENTER);
        boolean narrow = low && at[0] < 350;
        int cup = line ? 48 : narrow ? 44 : low ? 54 : 92;
        top.addView(icon(R.drawable.ic_coffee, look.accent), size(cup, cup, 0));
        gap(top, narrow ? 12 : line || low ? 18 : 20);
        LinearLayout words = box(true);
        TextView title = text(restTitle(), narrow ? 23 : 25, look.ink, true), about = text(restText(), 20, look.dim, false);
        title.setSingleLine(false);
        for (TextView t : new TextView[]{title, about}) {
            t.setGravity(line || low ? Gravity.START : Gravity.CENTER);
            words.addView(t, size(-1, -2, 0));
        }
        top.addView(words, line || low ? size(0, -2, 1) : size(-1, -2, 0));
        card.addView(top, line ? size(0, -2, 1) : size(-1, -2, 0));
        gap(card, line ? 18 : low ? 16 : 26);
        card.addView(pill(Lang.t("รับทราบ", "Got it"), look.accent, look.onAccent, v -> endRest()), line ? size(150, 64, 0) : size(-1, 64, 0));
        musicHold.addView(card, new FrameLayout.LayoutParams(-1, -1));
        if (!prefs.getString("motion", "full").equals("off")) { card.setAlpha(0); card.animate().alpha(1).setDuration(400); }
    }

    private View musicCard(float w, float h) {
        boolean big = h > 500, narrow = w < 340, low = h < 280;
        playInk = 0xFF07243C;
        FrameLayout card = new FrameLayout(this);
        card.setBackground(round(0xFF07243C, 30));
        card.setClipToOutline(true);
        art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        card.addView(art, new FrameLayout.LayoutParams(-1, -1));
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, low ? new int[]{0x8007243C, 0xD907243C, 0xF507243C} : new int[]{0x0007243C, 0xD907243C, 0xF507243C}));
        card.addView(shade, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout in = box(true);
        in.setGravity(low ? Gravity.CENTER_VERTICAL : Gravity.BOTTOM);
        in.setPadding(px(narrow ? 22 : 28), 0, px(narrow ? 22 : 28), px(low ? 0 : 20));
        in.setOnClickListener(v -> openPlayer());
        song = text("", big ? 38 : 27, 0xFFFFFFFF, true);
        artist = text("", big ? 24 : 19, 0xFFCFE4F4, false);
        in.addView(song);
        in.addView(artist);
        gap(in, big ? 20 : 12);
        songBar = new Bar(0x47FFFFFF, 0xFFFFFFFF);
        in.addView(songBar, size(-1, 6, 0));
        gap(in, big ? 20 : 12);
        LinearLayout keys = box(false);
        keys.setGravity(Gravity.CENTER_VERTICAL);
        keys.setPadding(px(narrow ? 0 : 16), 0, px(narrow ? 0 : 16), 0);
        int side = big ? 100 : 72, mid = big ? 120 : 80;
        keys.addView(round(R.drawable.ic_prev, Lang.t("เพลงก่อนหน้า", "Previous track"), side, side / 2, 0, 0xFFFFFFFF, v -> control(-1)), size(side, side, 0));
        keys.addView(new Space(this), size(0, 1, 1));
        play = round(R.drawable.ic_play, Lang.t("เล่นหรือหยุด", "Play or pause"), mid, mid / 2, 0xFFFFFFFF, 0xFF07243C, v -> control(0));
        keys.addView(play, size(mid, mid, 0));
        keys.addView(new Space(this), size(0, 1, 1));
        keys.addView(round(R.drawable.ic_next, Lang.t("เพลงถัดไป", "Next track"), side, side / 2, 0, 0xFFFFFFFF, v -> control(1)), size(side, side, 0));
        in.addView(keys, size(-1, -2, 0));
        if (!low) {
            gap(in, big ? 20 : 12);
            in.addView(volumeRow(), size(-1, -2, 0));
        }
        card.addView(in, new FrameLayout.LayoutParams(-1, -1));
        return card;
    }

    private View volumeRow() {
        LinearLayout vol = box(false);
        vol.setGravity(Gravity.CENTER_VERTICAL);
        mute = round(R.drawable.ic_vol, Lang.t("ปิดเสียง", "Mute"), 64, 32, 0x29FFFFFF, 0xFFFFFFFF, v -> changeVolume(AudioManager.ADJUST_TOGGLE_MUTE));
        vol.addView(mute, size(64, 64, 0));
        gap(vol, 8);
        vol.addView(round(R.drawable.ic_minus, Lang.t("ลดเสียง", "Volume down"), 64, 32, 0x29FFFFFF, 0xFFFFFFFF, v -> changeVolume(AudioManager.ADJUST_LOWER)), size(64, 64, 0));
        gap(vol, 8);
        LinearLayout level = box(true);
        volume = text("", 24, 0xFFFFFFFF, true);
        volume.setGravity(Gravity.CENTER);
        volumeBar = new Bar(0x47FFFFFF, 0xFFFFFFFF);
        level.addView(volume, size(-1, -2, 0));
        level.addView(volumeBar, size(-1, 6, 0));
        vol.addView(level, size(0, -2, 1));
        gap(vol, 8);
        vol.addView(round(R.drawable.ic_plus, Lang.t("เพิ่มเสียง", "Volume up"), 64, 32, 0x29FFFFFF, 0xFFFFFFFF, v -> changeVolume(AudioManager.ADJUST_RAISE)), size(64, 64, 0));
        return vol;
    }

    /** Song, progress, buttons and volume in the open, for the theme with the sound wave above them. */
    private View musicStage() {
        playInk = look.onAccent;
        LinearLayout l = box(true);
        l.setGravity(Gravity.BOTTOM);
        LinearLayout words = box(true);
        words.setOnClickListener(v -> openPlayer());
        song = text("", 30, look.ink, true);
        artist = text("", 20, look.ink, false);
        for (TextView t : new TextView[]{song, artist}) { t.setGravity(Gravity.CENTER); t.setShadowLayer(px(14), 0, px(2), look.shade); words.addView(t, size(-1, -2, 0)); }
        l.addView(words, size(-1, -2, 0));
        gap(l, 10);
        songBar = new Bar(look.line, look.accent);
        l.addView(songBar, size(-1, 6, 0));
        gap(l, 12);
        LinearLayout keys = box(false);
        keys.setGravity(Gravity.CENTER_VERTICAL);
        keys.addView(round(R.drawable.ic_minus, Lang.t("ลดเสียง", "Volume down"), 66, 32, look.veil, look.ink, v -> changeVolume(AudioManager.ADJUST_LOWER)), size(66, 66, 0));
        keys.addView(new Space(this), size(0, 1, 1));
        keys.addView(round(R.drawable.ic_prev, Lang.t("เพลงก่อนหน้า", "Previous track"), 74, 38, look.veil, look.ink, v -> control(-1)), size(74, 74, 0));
        gap(keys, 18);
        play = round(R.drawable.ic_play, Lang.t("เล่นหรือหยุด", "Play or pause"), 84, 42, look.accent, look.onAccent, v -> control(0));
        keys.addView(play, size(84, 84, 0));
        gap(keys, 18);
        keys.addView(round(R.drawable.ic_next, Lang.t("เพลงถัดไป", "Next track"), 74, 38, look.veil, look.ink, v -> control(1)), size(74, 74, 0));
        keys.addView(new Space(this), size(0, 1, 1));
        keys.addView(round(R.drawable.ic_plus, Lang.t("เพิ่มเสียง", "Volume up"), 66, 32, look.veil, look.ink, v -> changeVolume(AudioManager.ADJUST_RAISE)), size(66, 66, 0));
        l.addView(keys, size(-1, -2, 0));
        return l;
    }

    /** Song and buttons in one line, straight on the background. */
    private View musicLine() {
        playInk = look.onAccent;
        LinearLayout l = box(false);
        l.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout words = box(true);
        words.setOnClickListener(v -> openPlayer());
        song = text("", 27, look.ink, true);
        artist = text("", 20, look.ink, false);
        for (TextView t : new TextView[]{song, artist}) { t.setShadowLayer(px(14), 0, px(2), look.shade); words.addView(t); }
        l.addView(words, size(0, -2, 1));
        gap(l, 16);
        l.addView(round(R.drawable.ic_prev, Lang.t("เพลงก่อนหน้า", "Previous track"), 72, 36, look.veil, look.ink, v -> control(-1)), size(72, 72, 0));
        gap(l, 14);
        play = round(R.drawable.ic_play, Lang.t("เล่นหรือหยุด", "Play or pause"), 84, 42, look.accent, look.onAccent, v -> control(0));
        l.addView(play, size(84, 84, 0));
        gap(l, 14);
        l.addView(round(R.drawable.ic_next, Lang.t("เพลงถัดไป", "Next track"), 72, 36, look.veil, look.ink, v -> control(1)), size(72, 72, 0));
        return l;
    }

    /** 1 is larger, -1 smaller than usual. */
    private int menuSize() { return prefs.getString("menuSize", "normal").equals("big") ? 1 : prefs.getString("menuSize", "normal").equals("small") ? -1 : 0; }

    /** How much higher the bar is than usual. */
    private int barGrow(int rows) { return menuSize() > 0 ? rows > 1 ? 40 : 30 : menuSize() < 0 ? -16 : 0; }

    private View dock(int rows, boolean bare, float width) {
        LinearLayout bar = box(true);
        bar.setPadding(px(bare ? 0 : 12), px(8), px(bare ? 0 : 12), px(8));
        if (!bare) backdrop.applyGlass(bar, rows > 1 ? 30 : 34, 0);
        int icon = (rows > 1 ? 34 : 40) + (metal() ? 4 : 0) + (menuSize() > 0 ? rows > 1 ? 9 : 12 : menuSize() * 7);
        int words = (rows > 1 || bare ? 16 : 18) + (menuSize() > 0 ? 4 : menuSize() * 2);
        String[] ids = dockIds();
        List<View> cells = new ArrayList<>();
        for (int i = 0; i < SLOTS; i++) {
            final int n = i;
            View v = slotView(ids[i], icon, words, look.ink);
            press(v, 0, 26, x -> openSlot(ids[n], n));
            v.setOnLongClickListener(x -> { slot = n; section = "apps"; go(SETTINGS); return true; });
            cells.add(v);
        }
        View all = cell(symbol(R.drawable.ic_apps, look.ink), true, Lang.t("แอป", "Apps"), icon, words, look.ink);
        press(all, 0, 26, v -> go(APPS));
        cells.add(all);
        View screen = cell(symbol(R.drawable.ic_screen, look.ink), true, Lang.t("ทางลัด", "Shortcuts"), icon, words, look.ink);
        press(screen, 0, 26, v -> { quick = !quick || peek; peek = false; if (quick && panelOverMap()) coverMap(); build(); });
        if (Trip.shown() && prefs.getBoolean("tripHome", true) && !infoHome()) cells.add(tripButton(icon, words));
        cells.add(screen);
        if (left()) { cells.add(0, cells.remove(cells.size() - 2)); cells.add(0, cells.remove(cells.size() - 1)); } // Shortcuts and apps stay next to the driver.
        int each = (cells.size() + rows - 1) / rows;
        if (menuSize() > 0) fitNames(cells, px((width - (bare ? 0 : 24)) / each - 8), words - 4, words);
        LinearLayout line = null;
        for (int i = 0; i < cells.size(); i++) {
            if (i % each == 0) bar.addView(line = box(false), size(-1, 0, 1));
            line.addView(cells.get(i), size(0, -1, 1));
        }
        return bar;
    }

    /** The largest size at which no name is cut that was whole at the usual size. */
    private void fitNames(List<View> cells, float room, int usual, int most) {
        int size = most;
        for (View v : cells) {
            TextView t = (TextView) ((LinearLayout) v).getChildAt(1);
            String name = t.getText().toString();
            t.setTextSize(0, look.u * usual);
            if (t.getPaint().measureText(name) > room) continue;
            for (; size > usual; size--) {
                t.setTextSize(0, look.u * size);
                if (t.getPaint().measureText(name) <= room) break;
            }
        }
        for (View v : cells) ((TextView) ((LinearLayout) v).getChildAt(1)).setTextSize(0, look.u * size);
    }

    private View quickPanel() {
        FrameLayout cover = new FrameLayout(this);
        cover.setOnClickListener(v -> { quick = false; build(); });
        LinearLayout p = box(true);
        p.setClickable(true);
        p.setPadding(px(28), px(22), px(28), px(24));
        backdrop.applyGlass(p, 30, look.sheet | 0xF0000000);
        LinearLayout head = box(false);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(text(Lang.t("ทางลัด", "Shortcuts"), 27, look.ink, true), size(0, -2, 1));
        head.addView(pill(Lang.t("ปิด", "Close"), look.soft, look.ink, v -> { quick = false; build(); }), size(-2, 52, 0));
        p.addView(head, size(-1, -2, 0));
        int space = update == null ? 16 : 12;
        gap(p, space);
        if (update != null) {
            p.addView(pill(Lang.t("มีเวอร์ชันใหม่ กดเพื่ออัปเดต", "New version. Tap to update"), look.accent, look.onAccent, v -> showUpdate()), size(-1, 60, 0));
            gap(p, space);
        }
        if (!infoTheme()) {
            p.addView(mapSideRow(), size(-1, 66, 0));
            gap(p, space);
        }
        p.addView(segments("mode", "auto", true, "light", Lang.t("สว่าง", "Light"), "dark", Lang.t("มืด", "Dark"), "auto", Lang.t("อัตโนมัติ", "Auto")), size(-1, 66, 0));
        gap(p, space);
        p.addView(sliderRow(Lang.t("ความสว่างจอ", "Brightness"), brightness()), size(-1, 56, 0));
        gap(p, 8);
        p.addView(sliderRow(Lang.t("ความทึบกระจก", "Glass opacity"), glassSlider()), size(-1, 56, 0));
        gap(p, space);
        LinearLayout more = box(false);
        View[] buttons = {pill(Lang.t("เปลี่ยนธีม", "Themes"), look.soft, look.ink, v -> { section = "theme"; go(SETTINGS); }), pill(Lang.t("แบ่งจอ", "Split"), look.soft, look.ink, v -> openSplit()),
                pill(Lang.t("ตั้งค่ารถ", "Car"), look.soft, look.ink, v -> openCarSettings())};
        for (View b : buttons) {
            if (more.getChildCount() > 0) gap(more, 12);
            b.setPadding(px(6), 0, px(6), 0);
            more.addView(b, size(0, -1, 1));
        }
        p.addView(more, size(-1, 60, 0));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(px(500), -2, (left() ? Gravity.START : Gravity.END) | Gravity.BOTTOM);
        lp.setMargins(px(28), 0, px(28), px(140));
        cover.addView(p, lp);
        cover.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        return cover;
    }

    /** What the map's side shows, one tap from the home screen. The panel closes so that the driver sees it. */
    private View mapSideRow() {
        LinearLayout row = box(false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(text(Lang.t("ฝั่งแผนที่", "Map side"), 20, look.ink, false), size(150, -2, 0));
        LinearLayout l = segmentBox();
        String[] all = Trip.shown() ? new String[]{"map", Lang.t("แผนที่", "Map"), "info", Lang.t("ข้อมูล", "Info"), "obd", Lang.t("ค่ารถ", "Car"), "off", Lang.t("ซ่อน", "Hide")}
                : new String[]{"map", Lang.t("แผนที่", "Map"), "obd", Lang.t("ค่ารถ", "Car data"), "off", Lang.t("ซ่อน", "Hide")};
        for (int i = 0; i < all.length; i += 2) {
            String value = all[i];
            segment(l, all[i + 1], value.equals(mapSide()), true, v -> {
                quick = false;
                if (mapShown && !value.equals("map")) coverMap(); // Its window lies over the home screen.
                set("mapSide", value);
            });
        }
        row.addView(l, size(0, -1, 1));
        return row;
    }

    private void appsPage(LinearLayout sheet) {
        LinearLayout h = header(sheet, Lang.t("แอปทั้งหมด", "All apps"));
        TextView split = text(Lang.t("แบ่งจอ", "Split screen"), 22, look.ink, false);
        split.setGravity(Gravity.CENTER);
        backdrop.applyGlass(split, 34, 0);
        split.setOnClickListener(v -> openSplit());
        LinearLayout.LayoutParams lp = size(180, 68, 0);
        lp.rightMargin = px(12);
        h.addView(split, 1, lp);
        sheet.addView(appGrid(6 - menuSize(), apps, a -> launch(a.component), null), size(-1, 0, 1));
    }

    // ---- Two apps side by side ----

    private void openSplit() {
        if (!windowsAllowed()) { help(false); return; }
        if ("full".equals(windowResult()) || "cover".equals(windowResult())) { say(Lang.t("หน้าต่างยังใช้ไม่ได้บนจอนี้ ลองรีสตาร์ทจอ", "Windows do not work on this unit yet. Try restarting it")); return; }
        if (page != SPLIT) mapFails = false;
        picking = splitApp(0) == null ? 0 : splitApp(1) == null ? 1 : -1;
        go(SPLIT);
    }

    /** The map and a music player until the driver chooses. Null when there is none. */
    private App splitApp(int n) {
        App a = find(prefs.getString(n == 0 ? "splitA" : "splitB", ""));
        if (a != null) return a;
        if (n == 0) return mapApp();
        App music = find(musicId()), main = splitApp(0);
        if (music != null && music != main) return music;
        for (App x : apps) if (x.line == R.drawable.ic_music && x != main) return x;
        return null;
    }

    /** The main app lies where the map card is, away from the driver, unless swapped. */
    private boolean mainLeft() { return !left() ^ prefs.getBoolean("splitSwap", false); }

    private String pair(App a, App b) { return a.component.flattenToString() + "|" + b.component.flattenToString() + "|" + prefs.getInt("splitShare", 60); }

    private List<String> pairs() {
        List<String> list = new ArrayList<>();
        for (String p : prefs.getString("splitPairs", "").split("\n")) {
            String[] s = p.split("\\|");
            if (s.length == 3 && find(s[0]) != null && find(s[1]) != null) list.add(p);
        }
        return list;
    }

    private void pickFor(int n) {
        picking = n;
        if (n >= 0) coverMap();
        build();
    }

    private View splitPage() {
        LinearLayout all = box(true);
        all.setPadding(px(12), px(8), px(12), px(12));
        boolean stacked = upright(); // Side by side, two apps would be too narrow there.
        LinearLayout both = box(stacked);
        int share = prefs.getInt("splitShare", 60);
        for (int n = 0; n < 2; n++) {
            App a = splitApp(n);
            LinearLayout well = box(true);
            well.setGravity(Gravity.CENTER);
            press(well, look.soft, 20, v -> { mapFails = mapShown = false; build(); });
            ImageView pic = new ImageView(this);
            pic.setImageDrawable(a.icon);
            well.addView(pic, size(96, 96, 0));
            gap(well, 18);
            TextView name = text(a.label, 26, look.ink, true);
            name.setGravity(Gravity.CENTER);
            well.addView(name, size(-1, -2, 0));
            gap(well, 8);
            TextView hint = text(Lang.t("แตะเพื่อเปิด\nถ้าไม่ขึ้น ปิดแอปนี้จากหน้าแอปล่าสุดก่อน", "Tap to open\nIf it stays empty, close this app in recent apps first"), 19, look.dim, false);
            hint.setGravity(Gravity.CENTER);
            hint.setSingleLine(false);
            well.addView(hint, size(-1, -2, 0));
            wells[n] = well;
            int part = n == 0 ? share : 100 - share;
            both.addView(well, stacked ? size(-1, 0, part) : size(0, -1, part));
            if (n == 0) gap(both, 12);
        }
        if (!mainLeft()) mirror(both);
        all.addView(both, size(-1, 0, 1));
        gap(all, 12);
        all.addView(splitBar(share), size(-1, 80, 0));
        return all;
    }

    /**
     * Sizes the two apps. It is in the bar and not between them, because Android keeps the touches around a window for itself.
     * The windows step aside meanwhile, as resizing two live apps along would stutter.
     */
    private View sizer(int share, TextView label) {
        int[] part = {share};
        SeekBar s = slider(100 - 2 * MIN_SHARE, (mainLeft() ? share : 100 - share) - MIN_SHARE, v -> {
            int main = mainLeft() ? v + MIN_SHARE : 100 - MIN_SHARE - v;
            for (int nice : new int[]{40, 50, 60}) if (Math.abs(main - nice) == 1) main = nice; // Easy to hit while seated.
            if (main == part[0]) return;
            part[0] = main;
            label.setText(ratio(main));
            for (int n = 0; n < 2; n++) {
                int own = n == 0 ? main : 100 - main;
                ((LinearLayout.LayoutParams) wells[n].getLayoutParams()).weight = own;
                ((TextView) ((LinearLayout) wells[n]).getChildAt(4)).setText(own + "%");
            }
            wells[0].requestLayout();
        });
        s.setOnTouchListener((v, e) -> {
            int what = e.getActionMasked();
            if (what == android.view.MotionEvent.ACTION_DOWN) {
                dragging = true;
                handler.removeCallbacks(dockMap);
                coverMap();
            } else if (what == android.view.MotionEvent.ACTION_UP || what == android.view.MotionEvent.ACTION_CANCEL) {
                handler.post(() -> { dragging = false; set("splitShare", part[0]); }); // After the slider has handled it.
            }
            return false;
        });
        s.setContentDescription(Lang.t("ขนาดของสองแอป", "Size of the two apps"));
        return s;
    }

    /** As seen on screen, from left to right. */
    private String ratio(int main) { return mainLeft() ? main + ":" + (100 - main) : 100 - main + ":" + main; }

    private View splitBar(int share) {
        LinearLayout bar = box(false);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(px(10), 0, px(10), 0);
        backdrop.applyGlass(bar, 30, 0);
        LinearLayout home = box(false);
        home.setGravity(Gravity.CENTER);
        press(home, look.soft, 30, v -> go(HOME));
        home.addView(icon(R.drawable.ic_home, look.ink), size(30, 30, 0));
        gap(home, 10);
        home.addView(text(Lang.t("หน้าหลัก", "Home"), 21, look.ink, true));
        bar.addView(home, size(170, 60, 0));
        splitSpeed = text("", 30, look.ink, true);
        splitSpeed.setGravity(Gravity.CENTER);
        bar.addView(splitSpeed, size(160, -2, 0));

        LinearLayout saved = box(false);
        saved.setGravity(Gravity.CENTER);
        List<String> list = pairs();
        String now = pair(splitApp(0), splitApp(1));
        for (String p : list) {
            String[] s = p.split("\\|");
            App a = find(s[0]), b = find(s[1]);
            LinearLayout chip = box(false);
            chip.setGravity(Gravity.CENTER);
            press(chip, p.equals(now) ? look.accent : look.soft, 30, v -> {
                prefs.edit().putString("splitA", s[0]).putString("splitB", s[1]).putInt("splitShare", Integer.parseInt(s[2])).apply();
                mapFails = false;
                coverMap(); // Hides the windows of the pair before it.
                build();
            });
            chip.setOnLongClickListener(v -> { list.remove(p); set("splitPairs", TextUtils.join("\n", list)); say(Lang.t("ลบคู่นี้แล้ว", "Pair removed")); return true; });
            chip.setSelected(p.equals(now));
            chip.setContentDescription(a.label + " + " + b.label);
            for (App x : new App[]{a, b}) {
                ImageView pic = new ImageView(this);
                pic.setImageDrawable(x.icon.getConstantState() == null ? x.icon : x.icon.getConstantState().newDrawable(getResources()));
                LinearLayout.LayoutParams lp = size(34, 34, 0);
                lp.setMargins(px(3), 0, px(3), 0);
                chip.addView(pic, lp);
            }
            saved.addView(chip, size(100, 60, 0));
            gap(saved, 8);
        }
        if (list.size() < 3 && !list.contains(now)) saved.addView(pill(Lang.t("จำคู่นี้", "Save pair"), look.soft, look.ink, v -> {
            list.add(now);
            set("splitPairs", TextUtils.join("\n", list));
            say(Lang.t("จำแล้ว กดค้างที่คู่นี้เพื่อลบ", "Saved. Hold the pair to remove it"));
        }), size(-2, 60, 0));
        bar.addView(saved, size(0, -1, 1));

        TextView label = text(ratio(share), 21, look.ink, true);
        label.setGravity(Gravity.CENTER);
        bar.addView(label, size(90, -2, 0));
        bar.addView(sizer(share, label), size(230, 60, 0));
        gap(bar, 18);
        bar.addView(round(R.drawable.ic_swap, Lang.t("สลับฝั่ง", "Swap sides"), 60, 30, look.soft, look.ink, v -> set("splitSwap", !prefs.getBoolean("splitSwap", false))), size(60, 60, 0));
        gap(bar, 10);
        bar.addView(round(R.drawable.ic_apps, Lang.t("เลือกแอป", "Choose apps"), 60, 30, look.soft, look.ink, v -> pickFor(0)), size(60, 60, 0));
        if (!left()) return bar;
        mirror(bar);
        return bar;
    }

    private void splitPicker(LinearLayout sheet) {
        LinearLayout h = header(sheet, Lang.t("เลือกสองแอปที่จะเปิดคู่กัน", "Choose two apps to show together"));
        if (splitApp(0) != null && splitApp(1) != null) {
            TextView open = pill(Lang.t("เปิดแบ่งจอ", "Open"), look.accent, look.onAccent, v -> pickFor(-1));
            LinearLayout.LayoutParams lp = size(-2, 68, 0);
            lp.rightMargin = px(12);
            h.addView(open, 1, lp);
        }
        LinearLayout both = box(false);
        for (int n = 0; n < 2; n++) {
            final int at = n;
            boolean on = n == picking;
            App a = splitApp(n);
            LinearLayout one = box(false);
            one.setGravity(Gravity.CENTER_VERTICAL);
            one.setPadding(px(22), 0, px(22), 0);
            press(one, on ? look.accent : look.soft, 26, v -> pickFor(at));
            one.setSelected(on);
            if (a != null) {
                ImageView pic = new ImageView(this);
                pic.setImageDrawable(a.icon);
                one.addView(pic, size(52, 52, 0));
                gap(one, 16);
            }
            one.addView(text((at == 0 ? Lang.t("แอปหลัก: ", "Main app: ") : Lang.t("แอปรอง: ", "Second app: ")) + (a == null ? Lang.t("ยังไม่ได้เลือก", "not chosen") : a.label), 22, on ? look.onAccent : look.ink, true), size(0, -2, 1));
            both.addView(one, size(0, -1, 1));
            if (n == 0) gap(both, 12);
        }
        sheet.addView(both, size(-1, 84, 0));
        gap(sheet, 14);
        App now = splitApp(picking);
        sheet.addView(appGrid(6, first(picking == 0 ? R.drawable.ic_map : R.drawable.ic_music), null, this::pickSplit, now == null ? null : now.component.flattenToString()), size(-1, 0, 1));
    }

    private void pickSplit(String id) {
        App old = splitApp(picking), other = splitApp(1 - picking), a = find(id);
        SharedPreferences.Editor e = prefs.edit().putString(picking == 0 ? "splitA" : "splitB", id);
        // One app cannot fill both places, so choosing the other one again swaps them.
        boolean same = other != null && a != null && other.component.getPackageName().equals(a.component.getPackageName());
        if (same) e.putString(picking == 0 ? "splitB" : "splitA", old == null || old == other ? "" : old.component.flattenToString());
        else if (other != null) e.putString(picking == 0 ? "splitB" : "splitA", other.component.flattenToString());
        e.apply();
        mapFails = false;
        pickFor(1 - picking);
    }

    /** No films next to the driver: pauses a video app of the pair while the car moves. */
    private void stopVideo() {
        if (!listening || picking >= 0) return;
        try {
            for (MediaController c : sessions.getActiveSessions(new ComponentName(this, MediaAccessService.class))) {
                String from = c.getPackageName();
                for (int n = 0; n < 2; n++) {
                    App a = splitApp(n);
                    if (a == null || !a.component.getPackageName().equals(from) || !playing(c) || !isVideo(a)) continue;
                    c.getTransportControls().pause();
                    if (!videoTold) say(Lang.t("พักวิดีโอไว้ระหว่างขับ", "Video paused while driving"));
                    videoTold = true;
                }
            }
        } catch (SecurityException e) { Log.w("CarOps", "video", e); }
    }

    private static boolean isVideo(App a) {
        String s = (a.label + " " + a.component.getPackageName()).toLowerCase(Locale.ROOT);
        if (s.contains("music")) return false; // YouTube Music.
        for (String w : new String[]{"youtube", "video", "วิดีโอ", "netflix", "vlc", "tiktok", "disney", "twitch", "viu", "iqiyi", "trueid"}) if (s.contains(w)) return true;
        return false;
    }

    private interface AppAction { void run(App a); }
    private interface IdAction { void run(String id); }

    private View appGrid(int columns, List<App> list, AppAction action, IdAction pick) { return appGrid(columns, list, action, pick, null); }

    /** A scrolling grid of apps. pick makes it a chooser: those ids (our own shortcuts) come first and now is marked. */
    private View appGrid(int columns, List<App> list, AppAction action, IdAction pick, String now, String... own) {
        boolean choose = pick != null;
        GridLayout g = new GridLayout(this);
        g.setColumnCount(columns);
        for (String id : own) {
            View v = id.equals(AUTO) ? cell(symbol(R.drawable.ic_music, look.ink), true, Lang.t("อัตโนมัติ", "Auto"), 56, 19, look.ink) : slotView(id, 56, 19, look.ink);
            press(v, id.equals(now) ? look.soft : 0, 24, x -> pick.run(id));
            v.setSelected(id.equals(now));
            g.addView(v, gridCell(140));
        }
        for (App a : list) {
            View v = cell(a.icon, false, a.label, choose ? 56 : 84 + menuSize() * 16, choose ? 19 : 20 + menuSize() * 3, look.ink);
            String id = a.component.flattenToString();
            press(v, id.equals(now) ? look.soft : 0, 28, x -> { if (choose) pick.run(id); else action.run(a); });
            v.setSelected(id.equals(now));
            if (!choose) v.setOnLongClickListener(x -> { useApp(a); return true; });
            g.addView(v, gridCell(choose ? 140 : 180));
        }
        return scroll(g);
    }

    private GridLayout.LayoutParams gridCell(int height) {
        GridLayout.LayoutParams lp = new GridLayout.LayoutParams(GridLayout.spec(GridLayout.UNDEFINED), GridLayout.spec(GridLayout.UNDEFINED, 1f));
        lp.width = 0;
        lp.height = px(height);
        return lp;
    }

    // ---- Help with Android's own switches ----

    private void help(boolean music) {
        helpMusic = music;
        helpAway = false;
        go(HELP);
    }

    /** From Android 13 on, an app installed from an APK file must be unlocked before its switch works. */
    private void askMusic() {
        if (listening || Build.VERSION.SDK_INT < 33) open(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        else help(true);
    }

    /** The driver comes back from Android's settings: show what is done now. */
    private void helpBack() {
        if (!helpMusic || !listening) { build(); return; }
        say(Lang.t("เปิดสิทธิ์แล้ว คุมเพลงได้เลย", "Allowed. Music control is on"));
        go(HOME);
    }

    private void helpPage(LinearLayout sheet) {
        header(sheet, helpMusic ? Lang.t("เปิดสิทธิ์ควบคุมเพลง", "Turn on music control") : Lang.t("เปิดโหมดหน้าต่าง", "Turn on window mode"));
        LinearLayout card = box(true);
        card.setPadding(px(32), px(14), px(32), px(14));
        backdrop.applyGlass(card, 30, 0);
        LinearLayout list = box(true);
        card.addView(scroll(list), size(-1, 0, 1));
        sheet.addView(card, size(-1, 0, 1));
        if (helpMusic) accessSteps(list); else windowSteps(list);
    }

    /** Android's switch for music control. Before Android 11 there is only the list of all apps. */
    private Intent accessPage() {
        Intent own = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, new ComponentName(this, MediaAccessService.class).flattenToString());
        return Build.VERSION.SDK_INT >= 33 || Build.VERSION.SDK_INT >= 30 && getPackageManager().resolveActivity(own, 0) != null ? own : new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
    }

    private void accessSteps(LinearLayout list) {
        Intent access = accessPage();
        if (guide == null) words(list, Lang.t("CarOps ต้องเข้าถึงการแจ้งเตือนเพื่อเห็นเพลงที่เล่นอยู่ แต่ไม่อ่านข้อความแจ้งเตือน", "CarOps needs access to notifications to see what is playing. It never reads them"));
        step(list, 1, false, Lang.t("เปิดสวิตช์ให้ CarOps", "Turn on the switch for CarOps"), Lang.t("แตะสวิตช์แม้เป็นสีเทา ถ้าเปิดได้ก็เสร็จแล้ว ถ้าขึ้นว่า \"การตั้งค่าที่จำกัด\" ให้กดตกลงแล้วทำข้อ 2", "Tap it even if it is grey. If it turns on, you are done. If it says \"Restricted setting\", tap OK and go to step 2"), access);
        step(list, 2, false, Lang.t("ปลดล็อก CarOps", "Unlock CarOps"), Lang.t("กดจุดสามจุดมุมขวาบน แล้วเลือก \"อนุญาตการตั้งค่าที่จำกัด\" เมนูนี้จะมีหลังทำข้อ 1 แล้วเท่านั้น", "Tap the three dots at the top right, then \"Allow restricted settings\". It is there only after step 1"), appDetails());
        step(list, 3, false, Lang.t("เปิดสวิตช์อีกครั้ง", "Turn on the switch again"), Lang.t("รอบนี้จะเปิดได้", "This time it works"), access);
    }

    /** Android's settings scroll to this row and light it up. Older or changed ones just open the page. */
    private static Intent rowOf(String page, String key) {
        Bundle b = new Bundle();
        b.putString(":settings:fragment_args_key", key);
        return new Intent(page).putExtra(":settings:fragment_args_key", key).putExtra(":settings:show_fragment_args", b);
    }

    private void windowSteps(LinearLayout list) {
        boolean windows = windowsOn(), maker = windows || Settings.Global.getInt(getContentResolver(), Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1;
        if (!windows) prefs.edit().putInt("windowsOffIn", boot()).apply(); // Until the restart in step 3 Android puts windows in the wrong place.
        if (guide == null) words(list, Lang.t("ใช้แสดงแผนที่ในการ์ดและแบ่งจอ ทำครั้งเดียว", "For the map in its card and for split screen. You do this once"));
        step(list, 1, maker, Lang.t("เปิดตัวเลือกสำหรับนักพัฒนา", "Turn on Developer options"), Lang.t("แตะ \"หมายเลขบิลด์\" 7 ครั้ง แล้วกดย้อนกลับ ถ้าไม่เห็น เลื่อนลงสุด ถ้าเครื่องถามรหัส ให้ถามร้านที่ติดตั้ง", "Tap \"Build number\" 7 times, then press Back. Not there? Scroll to the end. If it asks for a password, ask the shop that installed the unit"), rowOf(Settings.ACTION_DEVICE_INFO_SETTINGS, "build_number"));
        step(list, 2, windows, Lang.t("เปิดหน้าต่างรูปแบบอิสระ", "Turn on freeform windows"), Lang.t("เปิดสวิตช์ \"เปิดใช้หน้าต่างรูปแบบอิสระ\" แล้วกดย้อนกลับ ถ้าไม่เห็น ค่อย ๆ เลื่อนหา", "Turn on \"Enable freeform windows\", then press Back. Not there? Scroll down slowly"), maker ? rowOf(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "enable_freeform_support") : null);
        step(list, 3, false, Lang.t("รีสตาร์ทจอ", "Restart the unit"), Lang.t("กดรีสตาร์ทที่ตัวเครื่อง แค่ดับรถอาจไม่พอ", "Use the unit's own restart. Turning the car off may not be enough"), null);
        words(list, Lang.t("ถ้าทำไม่ได้ CarOps ยังใช้ได้ แผนที่และแอปอื่นจะเปิดเต็มจอ", "If this does not work, you can still use CarOps. The map and other apps open full screen"));
    }

    // ---- The car's CAN bus ----

    private String canName() {
        String make = CarBox.make(car.code);
        return make.isEmpty() ? Lang.t("รถรหัส ", "Car ") + CarBox.number(car.code) : make;
    }

    /** One line for Settings. */
    private String canCar() {
        switch (car.state()) {
            case CarData.NO_SERVICE: return Lang.t("จอนี้ยังไม่รองรับ", "Not supported on this unit yet");
            case CarData.NOT_SET: return Lang.t("จอยังไม่ได้ตั้งกล่อง CAN", "No CAN box is set on this unit");
            default: return canName() + Lang.t("  รู้เองจากที่จอตั้งไว้", "  Found from the unit's own setting");
        }
    }

    private String wheelNote() {
        String use = prefs.getString("wheelUse", AUTO);
        if (use.equals("off")) return Lang.t("ปิดไว้ ถนนโค้งตาม GPS", "Off. The road bends with GPS");
        if (use.equals("on")) return Lang.t("ใช้พวงมาลัยเสมอ", "Always uses the wheel");
        if (wheelUsed()) return car.proven() ? Lang.t("ใช้อยู่ รถนี้ลองแล้ว", "In use. This car is tested") : Lang.t("ใช้อยู่ ตรงกับ GPS แล้ว", "In use. It agrees with GPS");
        return Lang.t("กำลังเทียบกับ GPS ในโค้งซ้ายและขวา ", "Comparing with GPS in corners both ways, ") + (votesRight * votesLeft < 0 ? 0 : Math.abs(votesRight + votesLeft)) + "/8";
    }

    private String canState() { return car.state() + " " + car.code + " " + wheelNote() + car.trip + " " + car.average + " " + car.trialTrip + " " + car.trialAverage; }

    /** The wheel moves all the time. The rows are only made again when something in them has changed. */
    private void canTick() {
        handler.removeCallbacks(canTicks);
        if (page != CAN || guide != null || updateShown || canWheel == null) return;
        if (!canState().equals(canNow)) { build(); return; }
        float wheel = car.wheel * prefs.getInt("wheelSign", 1);
        canWheel.turn(wheel);
        int d = Float.isNaN(wheel) ? 0 : Math.round(wheel);
        canAngle.setText(Float.isNaN(wheel) ? "--" : d == 0 ? Lang.t("ตรง", "Straight") : (d > 0 ? Lang.t("ขวา ", "Right ") : Lang.t("ซ้าย ", "Left ")) + Math.abs(d) + "°");
        canCaption.setText(car.state() < CarData.WAITING ? Lang.t("ไม่มีข้อมูลจากรถ", "No data from the car") : Float.isNaN(wheel) ? Lang.t("หมุนพวงมาลัยดู", "Turn the wheel to see") : Lang.t("พวงมาลัยของรถ", "The car's wheel"));
        handler.postDelayed(canTicks, 200);
    }

    private void canPage(LinearLayout sheet) {
        boolean tall = upright();
        int state = car.state();
        canNow = canState();
        header(sheet, Lang.t("CAN bus ของรถ", "The car's CAN bus"));
        LinearLayout body = box(tall), left = box(true);
        left.setBackground(round(look.dark ? 0x1AFFFFFF : 0xFFE6EFF6, 36));
        left.setGravity(Gravity.CENTER_HORIZONTAL);
        left.setPadding(px(20), px(18), px(20), px(24));
        canWheel = new WheelView(this, look, still());
        left.addView(canWheel, size(-1, 0, 1));
        gap(left, 8);
        canAngle = text("--", 32, look.ink, true);
        left.addView(canAngle, size(-2, -2, 0));
        gap(left, 6);
        canCaption = text("", 20, look.dim, false);
        left.addView(canCaption, size(-2, -2, 0));
        body.addView(left, tall ? size(-1, 0, 1) : size(400, -1, 0));
        gap(body, 28);
        LinearLayout side = box(true), card = box(true), list = box(true);
        card.setPadding(px(28), px(6), px(28), px(6));
        backdrop.applyGlass(card, 30, 0);
        card.addView(scroll(list), size(-1, 0, 1));
        side.addView(card, size(-1, 0, 1));
        if (state == CarData.NO_SERVICE) {
            String family = CarBox.family(this);
            words(list, family.isEmpty() ? Lang.t("จอนี้ไม่มีบริการ CAN ที่ CarOps รู้จัก ถนนจะโค้งตาม GPS แทน", "This unit has no CAN service that CarOps knows. The road bends with GPS instead")
                    : Lang.t("จอนี้เป็นตระกูล " + family + " ซึ่ง CarOps ยังอ่าน CAN ไม่ได้ ถนนจะโค้งตาม GPS แทน", "This is a " + family + " unit. CarOps cannot read its CAN data yet. The road bends with GPS instead"));
            words(list, Lang.t("ถ้าอยากให้รองรับ ถ่ายรูปหน้านี้ส่งมา พร้อมบอกรุ่นรถและรุ่นจอ", "To ask for it, send a photo of this page with the models of the car and the unit"));
        } else if (state == CarData.NOT_SET) {
            words(list, Lang.t("จอนี้อ่าน CAN ได้ แต่ยังไม่ได้ตั้งว่าเป็นกล่องและรถอะไร ถ้ารถมีกล่อง CAN ให้ร้านที่ติดตั้งจอเลือกให้\nCarOps ไม่แก้ค่านี้ เพราะถ้าเลือกผิด ปุ่มพวงมาลัยหรือกล้องถอยอาจใช้ไม่ได้",
                    "This unit can read CAN data, but no box and car are set. If the car has a CAN box, ask the shop to set it. CarOps never changes this: a wrong choice can stop the wheel buttons or the reversing camera"));
        } else {
            String box = CarBox.box(car.code);
            TextView now = text(state == CarData.ON ? Lang.t("ต่อแล้ว", "Connected") : Lang.t("รอรถส่งข้อมูล", "Waiting for the car"), 21, state == CarData.ON ? look.accent : look.dim, true);
            row(list, canName(), (box.isEmpty() ? "" : Lang.t("กล่อง ", "Box: ") + box + "  ") + Lang.t("รู้เองจากที่จอตั้งไว้", "Found from the unit's setting"), now, -2, -2);
            row(list, Lang.t("ถนนโค้งตามพวงมาลัย", "Road follows the wheel"), wheelNote(), segments("wheelUse", AUTO, false, AUTO, Lang.t("อัตโนมัติ", "Auto"), "on", Lang.t("เปิด", "On"), "off", Lang.t("ปิด", "Off")), -2, 66);
            row(list, Lang.t("ทิศพวงมาลัย", "Wheel direction"), Lang.t("ถ้ารูปหมุนกลับทางกับมือ ให้กดสลับ", "Swap it if the picture turns the other way"), pill(Lang.t("สลับ", "Swap"), look.soft, look.ink, v -> {
                votesRight = votesLeft = 0;
                prefs.edit().putInt("wheelSign", -prefs.getInt("wheelSign", 1)).apply();
                canTick();
            }), -2, 64);
            boolean trial = !car.proven() && (car.trialAverage > 0 || car.trialTrip > 0);
            float average = trial ? car.trialAverage : car.average, trip = trial ? car.trialTrip : car.trip;
            String how = trial ? Lang.t("ค่าทดลอง เทียบกับหน้าปัดก่อน ยังไม่ขึ้นหน้าแรก", "On trial: compare it with the dial. Not on the home page yet") : Lang.t("แสดงใต้ความเร็วที่หน้าแรก", "Shown under the speed on the home page");
            if (trial || car.proven()) row(list, Lang.t("สิ้นเปลืองเฉลี่ย", "Average fuel use"), how, text(average > 0 ? String.format(Locale.US, "%.1f", average) + Lang.t(" กม./ล.", " km/L") : "--", 25, look.ink, true), -2, -2);
            if (trial || car.proven()) row(list, Lang.t("ทริป A", "Trip A"), how, text(trip > 0 ? distance(trip) + Lang.t(" กม.", " km") : "--", 25, look.ink, true), -2, -2);
        }
        row(list, Lang.t("กล่อง OBD2", "OBD2 adapter"), obd.chosen() ? obdState() : Lang.t("ความร้อน รอบเครื่อง และแบตเตอรี่", "Temperatures, engine speed and battery"), pill(obd.chosen() ? Lang.t("ดู", "View") : Lang.t("ตั้งค่า", "Set up"), look.soft, look.ink, v -> go(OBD)), -2, 64);
        gap(side, 14);
        side.addView(sendRow(Lang.t("อ่านอย่างเดียว ไม่สั่งอะไรรถ รูปหน้านี้ไม่มีข้อมูลส่วนตัว", "Only reads, never controls the car. This page shows nothing private"), (state >= CarData.WAITING ? "CAN " + CarBox.number(car.code) + "   " : "") + unitLine()), size(-1, -2, 0));
        body.addView(side, tall ? size(-1, 0, 1.45f) : size(0, -1, 1));
        sheet.addView(body, size(-1, 0, 1));
    }

    // ---- The OBD2 adapter ----

    private static final String OBD_ORDER = "CGSTVL";

    private static String obdName(char kind) {
        switch (kind) {
            case 'C': return Lang.t("น้ำหล่อเย็น", "Coolant");
            case 'G': return Lang.t("น้ำมันเกียร์", "Gearbox fluid");
            case 'L': return Lang.t("น้ำมันเครื่อง", "Engine oil");
            case 'S': return Lang.t("ไฟในแบตขับเคลื่อน", "Drive battery charge");
            case 'T': return Lang.t("อุณหภูมิแบตขับเคลื่อน", "Drive battery temperature");
            case 'V': return Lang.t("แบตเตอรี่ 12 โวลต์", "12 V battery");
            case 'R': return Lang.t("รอบเครื่อง", "Engine speed");
            case 'O': return Lang.t("เลขไมล์จากรถ", "Odometer from the car");
            default: return Lang.t("ไฟเครื่องยนต์", "Check engine");
        }
    }

    private String obdNote(char kind) {
        Obd.Slot s = obdSlot(kind);
        if (s != null && obd.blind && obd.state == Obd.ON) return Lang.t("กล่อง OBD2 ตัวนี้อ่านค่านี้ไม่ได้ ต้องใช้รุ่นที่รองรับ", "This adapter cannot read it. It takes a better one");
        if (s != null && s.answers && s.trial) return Lang.t("ค่าทดลอง ยังไม่ยืนยันกับรถปีนี้ ให้เทียบก่อนเชื่อ", "On trial: not confirmed for this year. Compare it first");
        if (s != null && !s.answers && obd.state == Obd.ON) return obd.toTry > 0 ? Lang.t("กำลังลองถามรถ", "Asking the car") : Lang.t("รถคันนี้ไม่ตอบค่านี้", "This car does not answer");
        switch (kind) {
            case 'C': return Lang.t("อุณหภูมิเครื่องยนต์", "Engine temperature");
            case 'G': case 'L': return Lang.t("อุณหภูมิ", "Temperature");
            case 'S': return Lang.t("ของรถไฟฟ้าหรือไฮบริด", "Of an electric car or a hybrid");
            case 'T': return Lang.t("ของรถไฟฟ้าหรือไฮบริด", "Of an electric car or a hybrid");
            case 'V': return Lang.t("วัดที่ช่อง OBD2", "Measured at the OBD2 socket");
            case 'R': return Lang.t("อยู่ข้างความเร็วที่หน้าแรก", "Next to the speed on the home page");
            case 'O': return Lang.t("แตะเพื่อใช้เลขนี้ในดูแลรถ", "Tap to use it for car care");
            default: return Lang.t("จำนวนโค้ดที่รถเก็บไว้ CarOps ไม่ลบโค้ด", "Codes the car has stored. CarOps never clears them");
        }
    }

    private String obdCarName() {
        String[] p = obd.car().split("\\|", -1);
        if (p.length < 3) return obd.car().isEmpty() ? Lang.t("รถของคุณ", "Your car") : Lang.t("รถที่ไม่มีในรายการ", "A car that is not listed");
        String name = p[1].isEmpty() ? p[0] : p[1].startsWith(p[0]) ? p[1] : p[0] + " " + p[1];
        return p[2].isEmpty() ? name : name + " " + p[2];
    }

    private String obdCarNote() {
        if (obd.car().isEmpty()) return obd.detecting == Obd.UNKNOWN ? Lang.t("รถไม่บอกว่าเป็นรุ่นไหน เลือกเองได้", "The car does not say what it is. Choose it yourself")
                : obd.state == Obd.ON ? Lang.t("กำลังดูว่าเป็นรถอะไร", "Finding out what car this is") : Lang.t("จะรู้เองเมื่อรถตอบ หรือเลือกเอง", "Found when the car answers, or choose it yourself");
        if (obd.car().equals("-")) return Lang.t("อ่านเฉพาะค่าที่รถทุกยี่ห้อมี", "Only values that every make has");
        if (obd.car().contains("||")) return Lang.t("รู้แค่ยี่ห้อ เลือกรุ่นเพื่อให้อ่านได้ตรงขึ้น", "Only the make is known. Choose the model for better readings");
        return prefs.getBoolean("obdCarFound", false) ? Lang.t("รู้จากเลขตัวถัง ถ้าไม่ตรงให้เปลี่ยน", "Found from the car's number. Change it if it is wrong") : Lang.t("เลือกเอง", "Chosen by you");
    }

    /** A value with a switch for the home screen. */
    private void obdValue(LinearLayout list, char kind) {
        String shown = obdShown(), own = prefs.getString("obdShow", null), now = own == null ? shown : own;
        boolean on = now.indexOf(kind) >= 0;
        LinearLayout both = box(false);
        both.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = text("", 27, look.ink, true);
        obdCells.put(kind, t);
        both.addView(t);
        gap(both, 24);
        both.addView(pill(Lang.t("หน้าแรก", "Home"), on ? look.accent : look.soft, on ? look.onAccent : look.dim, v -> {
            if (!on && shown.length() >= 3 && now.length() >= 3) { say(Lang.t("หน้าแรกแสดงได้ 3 ค่า เอาออกหนึ่งค่าก่อน", "The home page has room for 3. Take one off first")); return; }
            set("obdShow", on ? now.replace(String.valueOf(kind), "") : now + kind);
        }), size(-2, 60, 0));
        row(list, obdName(kind), obdNote(kind), both, -2, 64);
        t.setSelected(on);
    }

    private void pickCar() {
        String[] p = obd.car().split("\\|", -1);
        pickMake = p.length < 3 ? "" : p[0];
        pickModel = null;
        go(OBD_CAR);
    }

    /** Make, then model, then year. The last tap goes back. */
    private void obdCarPage(LinearLayout sheet) {
        header(sheet, Lang.t("เลือกรถ", "Choose the car"));
        LinearLayout card = box(true);
        card.setPadding(px(32), px(14), px(32), px(20));
        backdrop.applyGlass(card, 30, 0);
        LinearLayout list = box(true);
        card.addView(scroll(list), size(-1, 0, 1));
        sheet.addView(card, size(-1, 0, 1));
        java.util.Map<String, java.util.Map<String, List<ObdCars.Ask>>> all = ObdCars.all(this);
        if (pickModel == null) {
            row(list, Lang.t("ให้แอปดูเอง", "Let the app find out"), Lang.t("อ่านยี่ห้อจากเลขตัวถัง เลขนี้ไม่ถูกเก็บหรือส่งไปไหน", "Reads the make from the car's number, which is not stored or sent"),
                    pill(Lang.t("ตรวจ", "Find"), look.accent, look.onAccent, v -> { obd.detect(); go(OBD); }), -2, 64);
            List<String> makes = new ArrayList<>(all.keySet());
            makes.add("");
            chips(list, Lang.t("ยี่ห้อ", "Make"), makes, pickMake.isEmpty() ? null : pickMake, Lang.t("ไม่มีในนี้", "Not here"), m -> {
                if (m.isEmpty()) { obd.setCar("-"); go(OBD); return; }
                pickMake = m;
                if (all.get(m).size() < 2) pickModel = ""; // Nothing is known about its models.
                build();
                if (pickModel == null && scroller != null) { ScrollView at = scroller; at.post(() -> at.fullScroll(View.FOCUS_DOWN)); }
            });
            if (all.containsKey(pickMake)) {
                List<String> models = new ArrayList<>(all.get(pickMake).keySet());
                models.remove("");
                models.add("");
                chips(list, Lang.t("รุ่นของ ", "Models by ") + pickMake, models, null, Lang.t("รุ่นอื่น", "Another"), m -> {
                    pickModel = m;
                    if (m.isEmpty()) { obd.setCar(pickMake + "||"); go(OBD); } else build();
                });
            }
            return;
        }
        if (pickModel.isEmpty()) { // A make without a list of its own.
            words(list, Lang.t("ยังไม่มีข้อมูลเฉพาะของ ", "There is no data yet for ") + pickMake + Lang.t(" แอปจะอ่านค่าที่รถทุกยี่ห้อมี เช่น น้ำหล่อเย็น รอบเครื่อง และแบตเตอรี่", ". The app reads what every make has, such as coolant, engine speed and battery"));
            list.addView(pill(Lang.t("ใช้แบบนี้", "Use this"), look.accent, look.onAccent, v -> { obd.setCar(pickMake + "||"); go(OBD); }), size(-2, 64, 0));
            return;
        }
        List<String> years = new ArrayList<>();
        for (int y = java.time.LocalDate.now().getYear() + 1, last = y - 22; y > last; y--) years.add(String.valueOf(y));
        years.add("");
        String[] p = obd.car().split("\\|", -1);
        String now = p.length == 3 && p[0].equals(pickMake) && p[1].equals(pickModel) ? p[2] : null;
        chips(list, Lang.t("ปีของ ", "Year of the ") + pickModel, years, now, Lang.t("ไม่แน่ใจ", "Not sure"), y -> { obd.setCar(pickMake + "|" + pickModel + "|" + y); go(OBD); });
    }

    /** Big buttons in rows. The empty one is named by the caller. */
    private void chips(LinearLayout list, String title, List<String> names, String chosen, String none, java.util.function.Consumer<String> then) {
        TextView t = text(title, 23, look.ink, true);
        LinearLayout.LayoutParams lp = size(-1, -2, 0);
        lp.topMargin = px(18);
        lp.bottomMargin = px(12);
        list.addView(t, lp);
        int across = upright() ? 4 : 6;
        LinearLayout line = null;
        for (int i = 0; i < names.size() || i % across > 0; i++) {
            if (i % across == 0) {
                if (i > 0) gap(list, 12);
                line = box(false);
                list.addView(line, size(-1, 72, 0));
            } else gap(line, 12);
            if (i >= names.size()) { line.addView(new Space(this), size(0, 1, 1)); continue; }
            String n = names.get(i);
            boolean on = n.equals(chosen);
            TextView b = pill(n.isEmpty() ? none : n, on ? look.accent : look.soft, on ? look.onAccent : look.ink, v -> then.accept(n));
            b.setPadding(px(8), 0, px(8), 0);
            b.setSelected(on);
            line.addView(b, size(0, -1, 1));
        }
    }

    private String obdState() {
        switch (obd.state) {
            case Obd.ON: return obd.blind ? Lang.t("ต่อแล้ว อ่านได้แค่ค่าพื้นฐาน กล่องรุ่นนี้อ่านความร้อนเกียร์กับเลขไมล์ไม่ได้", "Connected. This adapter reads only the basics, not gearbox temperature or odometer") : Lang.t("ต่อแล้ว", "Connected");
            case Obd.SILENT: return Lang.t("ต่อกล่องแล้ว แต่รถยังไม่ตอบ ลองสตาร์ทรถ", "The adapter answers, the car does not. Start the engine");
            case Obd.FAILED: return Lang.t("ต่อไม่ได้ เช็กว่าเสียบอยู่ และไม่มีแอปอื่นใช้กล่องนี้", "Cannot connect. Is it plugged in, and not in use by another app?");
            default: return Lang.t("กำลังต่อ", "Connecting");
        }
    }

    private void obdPage(LinearLayout sheet) {
        header(sheet, Lang.t("กล่อง OBD2", "OBD2 adapter"));
        LinearLayout card = box(true);
        card.setPadding(px(32), px(14), px(32), px(14));
        backdrop.applyGlass(card, 30, 0);
        LinearLayout list = box(true);
        card.addView(scroll(list), size(-1, 0, 1));
        sheet.addView(card, size(-1, 0, 1));
        if (obd.chosen()) {
            row(list, prefs.getString("obdName", "OBD2"), obdState(), pill(Lang.t("เลิกใช้", "Remove"), look.soft, look.ink, v -> obd.forget()), -2, 64);
            row(list, obdCarName(), obdCarNote(), pill(obd.car().isEmpty() ? Lang.t("เลือกรถ", "Choose") : Lang.t("เปลี่ยน", "Change"), look.soft, look.ink, v -> pickCar()), -2, 64);
            boolean on = obd.state == Obd.ON, electric = obd.charge.answers && obd.coolant == Obd.NONE;
            for (char k : OBD_ORDER.toCharArray()) {
                Obd.Slot s = obdSlot(k);
                boolean missing = s != null && !s.answers && on && obd.toTry == 0; // Most cars have no drive battery. Only the gearbox is worth a line that says no.
                if (k == 'C' ? !electric : s == null || s.possible && (k == 'G' || !missing)) obdValue(list, k);
            }
            for (char k : new char[]{'R', 'O', 'E'}) {
                if (k == 'O' && !obd.odo.possible || k == 'R' && electric) continue;
                TextView t = k != 'O' ? text("", 27, look.ink, true) : pill("", look.soft, look.ink, v -> {
                    if (obd.odo.value() == Obd.NONE) return;
                    setOdo(obd.odo.value());
                    say(Lang.t("ใช้เลขไมล์นี้แล้ว", "Odometer set"));
                });
                obdCells.put(k, t);
                row(list, obdName(k), obdNote(k), t, -2, k != 'O' ? -2 : 64);
            }
            if (on) row(list, Lang.t("ลองถามรถใหม่", "Ask the car again"), Lang.t("ถ้าบางค่ายังไม่ขึ้น ให้ติดเครื่องแล้วลองอีกครั้ง", "If something is missing, start the engine and try again"), pill(Lang.t("ลองใหม่", "Try again"), look.soft, look.ink, v -> obd.tryAgain()), -2, 64);
            words(list, Lang.t("รายการรหัสของแต่ละรุ่นมาจากโครงการ OBDb (CC BY-SA 4.0) แอปอ่านค่าอย่างเดียว ไม่สั่งอะไรรถ", "The list of cars comes from the OBDb project (CC BY-SA 4.0). The app only reads and never changes anything in the car"));
            showObd();
            return;
        }
        words(list, Lang.t("เสียบกล่อง ELM327 แบบบลูทูธที่ช่อง OBD2 แล้วสตาร์ทรถ CarOps อ่านค่าอย่างเดียว ไม่สั่งอะไรรถ", "Plug a Bluetooth ELM327 adapter into the OBD2 socket and start the engine. CarOps only reads. It never changes anything in the car"));
        if (!obd.hasBluetooth()) { words(list, Lang.t("เครื่องนี้ไม่มีบลูทูธที่แอปใช้ได้", "This unit has no Bluetooth that apps can use")); return; }
        boolean on = obd.bluetoothOn(), may = obd.missing().length == 0;
        row(list, Lang.t("ค้นหากล่อง", "Find the adapter"), !on ? Lang.t("เปิดบลูทูธก่อน", "Turn on Bluetooth first") : obd.searching ? Lang.t("กำลังค้นหา", "Searching") : Lang.t("ชื่อมักเป็น OBDII", "It is usually called OBDII"),
                pill(on ? Lang.t("ค้นหา", "Search") : Lang.t("เปิด", "Open"), look.accent, look.onAccent, v -> {
                    if (!on) open(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
                    else if (!may) requestPermissions(obd.missing(), ASK_BLUETOOTH);
                    else obd.search();
                }), -2, 64);
        boolean seen = false;
        for (android.bluetooth.BluetoothDevice d : obd.found) seen |= Obd.likely(d);
        if (!seen && on && may && obd.searched && !obd.searching) hiddenRows(list); // Above the phones and televisions.
        for (android.bluetooth.BluetoothDevice d : new ArrayList<>(obd.found))
            row(list, String.valueOf(Obd.name(d)), Obd.likely(d) ? Lang.t("น่าจะเป็นกล่อง OBD2", "Looks like an OBD2 adapter") : Lang.t("อุปกรณ์บลูทูธ", "Bluetooth device"), pill(Lang.t("เลือก", "Choose"), look.soft, look.ink, v -> obd.choose(d)), -2, 64);
        if (seen && on && may && obd.searched && !obd.searching) hiddenRows(list);
    }

    private void hiddenRows(LinearLayout list) {
        row(list, Lang.t("ไม่เห็นกล่องในรายการ", "The adapter is not in the list"), Lang.t("จอบางรุ่นซ่อนกล่องราคาถูก ลองต่อตรงได้", "Some units hide cheap adapters. Try to connect directly"),
                pill(Lang.t("ลองต่อ", "Try"), look.soft, look.ink, v -> obd.chooseHidden()), -2, 64);
        row(list, Lang.t("ใส่ที่อยู่บลูทูธเอง", "Type the Bluetooth address"), Lang.t("ถ้าลองต่อแล้วไม่ติด ดูที่อยู่ได้จากแอปสแกนบลูทูธในมือถือ", "If that fails. A Bluetooth scanner app on a phone shows the address"),
                pill(Lang.t("ใส่", "Type"), look.soft, look.ink, v -> typeAddress()), -2, 64);
    }

    private void typeAddress() {
        asking = true;
        coverMap();
        EditText e = new EditText(this);
        e.setSingleLine();
        e.setHint("AA:BB:CC:11:22:33");
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        new AlertDialog.Builder(this, dialogTheme()).setTitle(Lang.t("ที่อยู่บลูทูธของกล่อง", "The adapter's Bluetooth address")).setView(e)
                .setPositiveButton(Lang.t("ต่อ", "Connect"), (d, w) -> {
                    if (!obd.chooseAddress(e.getText().toString())) say(Lang.t("ต้องมีตัวเลขและตัวอักษร A ถึง F รวม 12 ตัว", "It has 12 digits or letters A to F"));
                }).setNegativeButton(Lang.t("ยกเลิก", "Cancel"), null)
                .setOnDismissListener(d -> { asking = false; if (page == HOME) dockMapSoon(); }).show();
        e.requestFocus();
    }

    private TextView words(LinearLayout list, String s) {
        TextView t = text(s, 20, look.dim, false);
        t.setSingleLine(false);
        t.setLineSpacing(0, 1.15f);
        LinearLayout.LayoutParams lp = size(-1, -2, 0);
        lp.topMargin = lp.bottomMargin = px(14);
        list.addView(t, lp);
        return t;
    }

    private void step(LinearLayout list, int n, boolean done, String name, String how, Intent go) {
        LinearLayout r = box(false);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, px(18), 0, px(18));
        TextView mark = text(done ? "✓" : String.valueOf(n), 24, done ? look.onAccent : look.ink, true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(round(done ? look.accent : look.soft, 28));
        r.addView(mark, size(56, 56, 0));
        gap(r, 24);
        LinearLayout words = box(true);
        words.addView(text(name, 25, look.ink, true));
        TextView t = text(how, 20, look.dim, false);
        t.setSingleLine(false);
        t.setLineSpacing(0, 1.15f);
        words.addView(t);
        r.addView(words, size(0, -2, 1));
        if (done || go != null) {
            gap(r, 24);
            TextView b = done ? text(Lang.t("เสร็จแล้ว", "Done"), 21, look.dim, false) : pill(Lang.t("เปิด", "Open"), look.accent, look.onAccent, v -> helpAway = open(go.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK))); // Or it shows the page of the last step again.
            if (!done) b.setContentDescription(name);
            r.addView(b, size(-2, done ? -2 : 68, 0));
        }
        list.addView(r, size(-1, -2, 0));
        View line = new View(this);
        line.setBackgroundColor(look.soft);
        list.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, px(1))));
    }

    // ---- Settings ----

    private void settingsPage(LinearLayout sheet) {
        header(sheet, Lang.t("ตั้งค่า", "Settings"));
        LinearLayout body = box(false);
        LinearLayout nav = box(true);
        for (String[] s : sections) {
            boolean on = s[0].equals(section) || s[0].equals("road") && section.equals("paint");
            TextView t = pill(s[1], on ? look.accent : 0, on ? look.onAccent : look.ink, v -> { section = s[0]; make = ""; build(); });
            t.setGravity(Gravity.CENTER_VERTICAL);
            t.setSelected(on);
            LinearLayout.LayoutParams lp = upright() ? size(-1, 84, 0) : size(-1, 0, 1);
            lp.bottomMargin = px(8);
            nav.addView(t, lp);
        }
        body.addView(nav, size(270, -1, 0));
        gap(body, 24);
        LinearLayout card = box(true);
        card.setPadding(px(32), px(14), px(32), px(14));
        backdrop.applyGlass(card, 30, 0);
        fillSection(card);
        body.addView(card, size(0, -1, 1));
        sheet.addView(body, size(-1, 0, 1));
    }

    private void fillSection(LinearLayout c) {
        switch (section) {
            case "look":
                LinearLayout looks = box(true);
                c.addView(scroll(looks), size(-1, 0, 1));
                c = looks;
                row(c, Lang.t("พวงมาลัยอยู่ฝั่ง", "Steering wheel"), Lang.t("ปุ่มที่ใช้บ่อยจะอยู่ใกล้คนขับ", "Keeps the main buttons near the driver"), segments("side", "right", false, "left", Lang.t("ซ้าย", "Left"), "right", Lang.t("ขวา", "Right")), -2, 66);
                row(c, Lang.t("ขนาดเมนู", "Menu size"), Lang.t("แถบแอปบนหน้าหลัก และหน้าแอปทั้งหมด", "The app bar on the home screen, and All apps"), segments("menuSize", "normal", false, "small", Lang.t("เล็ก", "Small"), "normal", Lang.t("ปกติ", "Normal"), "big", Lang.t("ใหญ่", "Large")), -2, 66);
                row(c, Lang.t("ไอคอน", "Icons"), Lang.t("โลหะเรียบ หรือลายเส้น", "Smooth metal, or lines"), iconChoice(), -2, 66);
                row(c, Lang.t("หน้าปัดความเร็ว", "Speedometer"), Lang.t("ธีมถนนกับโล่งใช้ตัวเลขล้วน", "Not in My road or Minimal"), segments("dial", AUTO, false, AUTO, Lang.t("ตามธีม", "By theme"), "ticks", Lang.t("ขีด", "Marks"), "metal", Lang.t("โลหะ", "Metal"), "glow", Lang.t("วงแสง", "Ring"), "line", Lang.t("เส้นแสง", "Line")), -2, 66);
                row(c, Lang.t("เข็มทิศ", "Compass"), Lang.t("ใช้ทิศจาก GPS ตอนรถวิ่ง", "Uses the GPS heading while you drive"), toggle("compass"), 104, 60);
                row(c, Lang.t("โหมดสี", "Colour mode"), Lang.t("อัตโนมัติ: มืดช่วง 18:00 ถึง 06:00", "Auto: dark from 18:00 to 06:00"), segments("mode", "auto", false, "light", Lang.t("สว่าง", "Light"), "dark", Lang.t("มืด", "Dark"), "auto", Lang.t("อัตโนมัติ", "Auto")), -2, 66);
                row(c, Lang.t("ความสว่างหน้าจอ", "Screen brightness"), canBright() ? Lang.t("ปรับความสว่างของจอรถ", "Adjusts the car screen") : Lang.t("ต้องเปิดสิทธิ์ก่อน แตะแถบเพื่อเปิด", "Needs permission. Tap the slider to allow"), brightness(), 440, 56);
                row(c, Lang.t("ความทึบของกระจก", "Glass opacity"), Lang.t("ดูผลที่หน้าแรก ทึบขึ้นจะอ่านง่ายตอนแดดแรง", "Home page only. Higher suits bright sun"), glassSlider(), 440, 56);
                row(c, Lang.t("แสงพื้นหลังตามความเร็ว", "Background glow follows speed"), Lang.t("ใช้กับพื้นหลังมาตรวัดและวงแหวน", "For the gauge and rings backgrounds"), toggle("glow"), 104, 60);
                row(c, Lang.t("พื้นหลังเคลื่อนไหว", "Moving background"), Lang.t("เบาๆ จะขยับช้าลงและไม่มีฟ้าแลบ", "Gentle is slower and has no lightning"), motion(), -2, 66);
                row(c, Lang.t("โหมดไลท์", "Lite mode"), Lang.t("เปิดเมื่อจอหน่วง ใช้แรมน้อยลง แต่ภาพรถคมน้อยลงและขยับถี่น้อยลง", "Turn on if the screen lags. Less memory, less sharp car, fewer frames"), toggle("lowMemory", false), 104, 60);
                break;
            case "theme": themes(c); break;
            case "road": roadSettings(c); break;
            case "paint": paintSettings(c); break;
            case "bg": backgrounds(c); break;
            case "apps": appEditor(c); break;
            case "care":
                LinearLayout drives = box(true);
                c.addView(scroll(drives), size(-1, 0, 1));
                c = drives;
                if (Trip.shown()) {
                    LinearLayout kinds = segmentBox();
                    for (String[] p : powers) segment(kinds, p[1], p[0].equals(power()), false, v -> { usePower(p); build(); });
                    row(c, Lang.t("รถใช้พลังงาน", "The car runs on"), ev() ? Lang.t("แสดงแบตและที่ชาร์จ", "Shows battery and chargers") : Lang.t("แสดงราคาและปั๊มให้ตรงกับรถ", "Shows the right price and stations"), kinds, -2, 66);
                }
                row(c, Lang.t("จับเวลาขับรถ", "Driving time"), Lang.t("นับตั้งแต่สตาร์ทรถ และชวนพักทุก 1 ชั่วโมง", "Counts from when the car starts. Suggests a break every hour"), toggle("driveTime"), 104, 60);
                row(c, Lang.t("เล่นเพลงเมื่อสตาร์ทรถ", "Play music when the car starts"), listening ? musicStart() : Lang.t("ต้องเปิดสิทธิ์ควบคุมเพลงก่อน", "Needs the music control permission first"),
                        listening ? toggle("playStart", false) : pill(Lang.t("เปิดสิทธิ์", "Allow"), look.soft, look.ink, v -> askMusic()), listening ? 104 : -2, listening ? 60 : 64);
                row(c, Lang.t("เตือนเมื่อขับเร็วเกิน", "Speeding alert"), Lang.t("ตัวเลขความเร็วเปลี่ยนเป็นสีแดง", "The speed turns red"), toggle("alert"), 104, 60);
                int limit = prefs.getInt("limit", 90);
                row(c, Lang.t("เตือนที่ความเร็ว", "Alert at"), Lang.t("วัดจาก GPS อาจต่างจากหน้าปัดรถ", "From GPS, may differ from the car's dial"), stepper(limit + Lang.t(" กม./ชม.", " km/h"), 170, null,
                        d -> set("limit", Math.max(30, Math.min(GaugeView.MAX, limit + d * 5)))), -2, 64);
                row(c, Lang.t("แสดงบนหน้าหลัก", "Show on home screen"), Lang.t("โชว์รายการที่ใกล้ครบกำหนดที่สุด", "Shows the item due soonest"), toggle("careHome"), 104, 60);
                row(c, Lang.t("เตือนล่วงหน้า", "Remind me early"), Lang.t("สำหรับรายการที่นับตามวันที่", "For items due on a date"), segments("warnDays", "30", false, "7", Lang.t("7 วัน", "7 days"), "15", Lang.t("15 วัน", "15 days"), "30", Lang.t("30 วัน", "30 days")), -2, 66);
                row(c, Lang.t("CAN bus ของรถ", "The car's CAN bus"), canCar(), pill(Lang.t("ดู", "View"), look.soft, look.ink, v -> go(CAN)), -2, 64);
                row(c, Lang.t("กล่อง OBD2", "OBD2 adapter"), obd.chosen() ? obdState() : Lang.t("ความร้อนเครื่องและเกียร์ ไฟแบต และเลขไมล์จากรถ", "Temperatures, voltage and odometer from the car"), pill(obd.chosen() ? Lang.t("ดู", "View") : Lang.t("ตั้งค่า", "Set up"), look.soft, look.ink, v -> go(OBD)), -2, 64);
                row(c, Lang.t("รายการดูแลรถ", "Car care items"), Lang.t("ทั้งหมด ", "Total: ") + care.items.size() + Lang.t(" รายการ", ""), pill(Lang.t("จัดการ", "Manage"), look.soft, look.ink, v -> go(CARE)), -2, 64);
                break;
            case "map":
                row(c, Lang.t("แอปแผนที่", "Map app"), mapName(), pill(Lang.t("เลือกแอป", "Choose app"), look.soft, look.ink, v -> { slot = MAP_SLOT; section = "apps"; build(); }), -2, 64);
                row(c, Lang.t("ฝั่งแผนที่บนหน้าหลัก", "The map's side of the home screen"), infoTheme() ? Lang.t("ธีมข้อมูลไม่มีฝั่งแผนที่", "The information theme has no map side") : mapSide().equals("info") ? Lang.t("พลังงานและเหตุบนถนน แผนที่เปิดเต็มจอ", "Energy and roads. The map opens full screen") : mapSide().equals("obd") ? Lang.t("แสดงค่าจากกล่อง OBD2 แผนที่เปิดเต็มจอ", "The map opens full screen") : mapSide().equals("off") ? Lang.t("ส่วนอื่นขยายแทน เปิดแผนที่ได้จากหน้าแอป", "Open the map from the apps page") : Lang.t("แสดงแผนที่ ค่าจากรถ หรือซ่อน", "Map, car data or nothing"),
                        Trip.shown() ? segments("mapSide", "map", false, "map", Lang.t("แผนที่", "Map"), "info", Lang.t("ข้อมูล", "Info"), "obd", Lang.t("ค่ารถ", "Car"), "off", Lang.t("ซ่อน", "Hide"))
                                : segments("mapSide", "map", false, "map", Lang.t("แผนที่", "Map"), "obd", Lang.t("ค่าจากรถ OBD2", "Car data (OBD2)"), "off", Lang.t("ซ่อน", "Hide")), -2, 66);
                if (mapSide().equals("map")) row(c, Lang.t("แสดงแผนที่ในการ์ด", "Show map in the card"), mapGone() ? Lang.t("เครื่องนี้ปิดหน้าต่างแผนที่เอง ปิดแล้วเปิดสวิตช์เพื่อลองใหม่", "This unit closes the map window. Turn off and on to try again") : windowsAllowed() && !windowFits() ? Lang.t("หน้าต่างของจอนี้ไม่พอดีการ์ด ดูเหตุผลที่ ระบบ > ตรวจเครื่อง", "Windows do not fit the card on this unit. See System > System check") : windowsAllowed() ? Lang.t("ถ้าปิด แผนที่จะเปิดเต็มจอเมื่อแตะการ์ด", "If off, tapping the card opens the map full screen") : Lang.t("เครื่องนี้ยังไม่ได้เปิดโหมดหน้าต่าง", "Window mode is off on this unit"),
                        windowsAllowed() ? toggle("embed") : pill(Lang.t("วิธีเปิด", "How to"), look.soft, look.ink, v -> help(false)), windowsAllowed() ? 104 : -2, windowsAllowed() ? 60 : 64);
                row(c, Lang.t("แสดงอากาศ", "Show weather"), Lang.t("ส่งตำแหน่งโดยประมาณไปที่ Open-Meteo", "Sends your approximate location to Open-Meteo"), toggle("wx"), 104, 60);
                if (Trip.shown()) row(c, Lang.t("พลังงานและถนนบนหน้าหลัก", "Energy and roads on the home screen"), Lang.t("ปุ่มในแถบแอป จุดแดงคือมีเหตุใกล้รถ", "A button in the app bar. A red dot means trouble near the car"), toggle("tripHome"), 104, 60);
                row(c, Lang.t("แสดงค่าฝุ่น PM2.5", "Show PM2.5 dust"), Dust.known(prefs) ? Dust.value(prefs) + " " + Dust.text(prefs) + ", " + Dust.source(prefs) : Lang.t("เฉลี่ย 24 ชม. จากสถานีวัดของ Air4Thai ที่ใกล้รถที่สุด", "24-hour average from the nearest Air4Thai station"), toggle("pm"), 104, 60);
                break;
            default:
                LinearLayout list = box(true);
                c.addView(scroll(list), size(-1, 0, 1));
                c = list;
                row(c, Lang.t("เวอร์ชัน", "Version"), Update.current(this) + (update == null ? "" : Lang.t(" มีเวอร์ชันใหม่ ", ", new: ") + update.version), pill(update == null ? Lang.t("ตรวจอัปเดต", "Check for updates") : Lang.t("อัปเดต", "Update"), update == null ? look.soft : look.accent, update == null ? look.ink : look.onAccent, v -> checkUpdate(true)), -2, 64);
                row(c, Lang.t("ตัวช่วยตั้งค่า", "Setup guide"), Lang.t("หน้าหลัก แผนที่ เพลง และสิทธิ์ต่าง ๆ", "Home screen, map, music and permissions"), pill(Lang.t("เปิด", "Open"), look.soft, look.ink, v -> openGuide("end")), -2, 64);
                row(c, Lang.t("ตรวจเครื่อง", "System check"), Lang.t("GPS ไม่ขึ้น แผนที่หาย เพลงไม่ทำงาน เริ่มที่นี่", "No GPS, no map or no music? Start here"), pill(Lang.t("ตรวจ", "Check"), look.soft, look.ink, v -> openDiag()), -2, 64);
                row(c, Lang.t("ช่วยเหลือและติดต่อ", "Help and contact"), Lang.t("ถามคนทำ แจ้งปัญหา ดูโค้ด", "Ask the developer, report a problem, see the code"), pill(Lang.t("เปิด", "Open"), look.soft, look.ink, v -> go(CONTACT)), -2, 64);
                row(c, Lang.t("ตำแหน่ง", "Location"), drive.allowed() ? Lang.t("เปิดสิทธิ์แล้ว", "Allowed") : Lang.t("ใช้กับความเร็วและอากาศ", "Used for speed and weather"), pill(drive.allowed() ? Lang.t("ดูสิทธิ์", "View") : Lang.t("เปิดสิทธิ์", "Allow"), look.soft, look.ink, v -> {
                    if (drive.allowed()) open(appDetails()); else askLocation();
                }), -2, 64);
                row(c, Lang.t("ควบคุมเพลง", "Music control"), listening ? Lang.t("เปิดสิทธิ์แล้ว", "Allowed") : Lang.t("ให้เห็นชื่อเพลงและกดเปลี่ยนเพลงได้", "Shows the song and lets you change it"), pill(listening ? Lang.t("ดูสิทธิ์", "View") : Lang.t("เปิดสิทธิ์", "Allow"), look.soft, look.ink,
                        v -> askMusic()), -2, 64);
                row(c, Lang.t("ตั้งค่าของจอรถ", "Car unit settings"), Lang.t("เสียง หน้าจอ Wi-Fi และบลูทูธ", "Sound, display, Wi-Fi and Bluetooth"), pill(Lang.t("เปิด", "Open"), look.soft, look.ink, v -> openCarSettings()), -2, 64);
                row(c, Lang.t("ที่มาของรถและภาพ", "Cars and pictures by"), Lang.t("ผู้สร้างโมเดลรถและสัญญาอนุญาต", "The makers of the car models, and licences"), pill(Lang.t("ดู", "View"), look.soft, look.ink, v -> credits()), -2, 64);
                row(c, Lang.t("หน้าหลักเดิม", "Original home screen"), Lang.t("คืนแผนที่ให้เต็มจอ แล้วสลับไปใช้ launcher ที่มากับเครื่อง", "Makes the map full size again, then lets you choose the launcher of the unit"), pill(Lang.t("เปลี่ยน", "Change"), look.soft, look.ink,
                        v -> giveBack(() -> open(new Intent(Settings.ACTION_HOME_SETTINGS)))), -2, 64);
        }
    }

    private void row(LinearLayout card, String name, String sub, View control, int w, int h) {
        LinearLayout r = box(false);
        r.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout words = box(true);
        words.addView(text(name, 23, look.ink, false));
        words.addView(text(sub, 18, look.dim, false));
        r.addView(words, size(0, -2, 1));
        gap(r, 24);
        control.setContentDescription(name);
        r.addView(control, size(w, h, 0));
        card.addView(r, size(-1, 100, 0));
        View line = new View(this);
        line.setBackgroundColor(look.soft);
        card.addView(line, new LinearLayout.LayoutParams(-1, Math.max(1, px(1))));
    }

    private void backgrounds(LinearLayout c) {
        c.addView(text(Lang.t("หกแบบแรกขยับได้ ใช้กับธีมไหนก็ได้", "The first six move. Use any of them with any theme"), 21, look.ink, false));
        String now = background();
        for (int r = 0; r * 4 < scenes.length; r++) {
            gap(c, 8);
            LinearLayout line = box(false);
            for (int i = 0; i < 4; i++) {
                String[] s = scenes[r * 4 + i];
                boolean on = s[0].equals(now), mine = s[0].equals("photo"), moves = LiveView.SCENES.contains(s[0]);
                LinearLayout item = box(true);
                FrameLayout frame = new FrameLayout(this);
                GradientDrawable ring = round(look.soft, 22);
                if (on) ring.setStroke(px(4), look.accent);
                frame.setBackground(ring);
                frame.setPadding(px(6), px(6), px(6), px(6));
                ImageView pic = new ImageView(this);
                pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
                pic.setBackground(round(look.soft, 18));
                pic.setClipToOutline(true);
                if (moves) pic.setImageBitmap(thumb(s[0]));
                else if (!mine) pic.setImageResource(getResources().getIdentifier("scene_" + s[0] + (look.dark ? "_dark" : "_light"), "drawable", getPackageName()));
                else if (photo != null) pic.setImageBitmap(photo);
                else {
                    pic.setImageDrawable(tinted(R.drawable.ic_image, look.ink));
                    pic.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                }
                frame.addView(pic, new FrameLayout.LayoutParams(-1, -1));
                item.addView(frame, size(-1, 0, 1));
                TextView t = text(s[1], 20, look.ink, false);
                t.setGravity(Gravity.CENTER);
                item.addView(t, size(-1, -2, 0));
                item.setSelected(on);
                item.setContentDescription(Lang.t("พื้นหลัง ", "Background: ") + s[1]);
                item.setOnClickListener(v -> {
                    if (moves && liveFails) retryLive();
                    if (!mine) set("bg", s[0]);
                    else if (photo != null && !on) set("bg", "photo");
                    else pickPhoto();
                });
                if (i > 0) gap(line, 16);
                line.addView(item, size(0, -1, 1));
            }
            c.addView(line, upright() ? size(-1, 200, 0) : size(-1, 0, 1));
        }
    }

    /** One page chooses every app: the slots of the app bar, the map card and the music card. */
    private void appEditor(LinearLayout c) {
        c.addView(text(Lang.t("แตะช่องที่จะเปลี่ยน แล้วแตะแอปที่ต้องการ", "Tap a slot, then tap the app you want"), 21, look.ink, false));
        gap(c, 12);
        LinearLayout line = box(false);
        String[] ids = dockIds();
        for (int i = 0; i <= MUSIC_SLOT; i++) {
            final int n = i;
            boolean on = i == slot;
            int color = on ? look.onAccent : look.ink;
            App a = i == MAP_SLOT ? mapApp() : i == MUSIC_SLOT ? find(musicId()) : null;
            View v = i < SLOTS ? slotView(ids[i], 42, 17, color)
                    : cell(a != null ? a.icon : symbol(i == MAP_SLOT ? R.drawable.ic_map : R.drawable.ic_music, color), a == null, i == MAP_SLOT ? Lang.t("แผนที่", "Map") : Lang.t("เพลง", "Music"), 42, 17, color);
            press(v, on ? look.accent : look.soft, 24, x -> { slot = n; build(); });
            v.setSelected(on);
            if (i > 0) gap(line, i == SLOTS ? 26 : 8);
            line.addView(v, size(0, -1, 1));
        }
        c.addView(line, size(-1, 112, 0));
        gap(c, 14);
        String about = slot == MAP_SLOT ? Lang.t("แอปในการ์ดแผนที่บนหน้าหลัก", "The app in the map card on the home screen")
                : slot == MUSIC_SLOT ? Lang.t("แอปของการ์ดเพลง อัตโนมัติคือแอปที่กำลังเล่น", "The music card. Auto means whichever app is playing")
                : Lang.t("ช่องที่ ", "Slot ") + (slot + 1) + Lang.t(" บนแถบแอป", " of the app bar");
        c.addView(text(about, 21, look.ink, true));
        View grid;
        if (slot == MAP_SLOT) {
            App a = mapApp();
            grid = appGrid(6, first(R.drawable.ic_map), null, id -> set("nav", id.substring(0, id.indexOf('/'))), a == null ? null : a.component.flattenToString());
        } else if (slot == MUSIC_SLOT) grid = appGrid(6, first(R.drawable.ic_music), null, id -> set("music", id), musicId(), AUTO);
        else grid = appGrid(6, apps, null, this::assign, ids[slot], OWN_SETTINGS, CAR_SETTINGS, SPLIT_APPS);
        c.addView(grid, size(-1, 0, 1));
    }

    /** All apps, the likely ones first. */
    private List<App> first(int line) {
        List<App> list = new ArrayList<>();
        for (App a : apps) if (a.line == line) list.add(a);
        for (App a : apps) if (a.line != line) list.add(a);
        return list;
    }

    /** Held down in the list of all apps: where should it go? */
    private void useApp(App a) {
        String id = a.component.flattenToString();
        String[] ids = dockIds(), choices = new String[SLOTS + 3];
        for (int i = 0; i < SLOTS; i++) {
            App old = find(ids[i]);
            String now = old != null ? old.label : OWN_SETTINGS.equals(ids[i]) ? Lang.t("ตั้งค่า", "Settings") : CAR_SETTINGS.equals(ids[i]) ? Lang.t("ตั้งค่ารถ", "Car settings") : SPLIT_APPS.equals(ids[i]) ? Lang.t("แบ่งจอ", "Split screen") : Lang.t("ว่าง", "empty");
            choices[i] = Lang.t("แถบแอป ช่อง ", "App bar, slot ") + (i + 1) + Lang.t("  (ตอนนี้: ", "  (now: ") + now + ")";
        }
        choices[MAP_SLOT] = Lang.t("ใช้ในการ์ดแผนที่", "Use in the map card");
        choices[MUSIC_SLOT] = Lang.t("ใช้กับการ์ดเพลง", "Use for the music card");
        choices[SLOTS + 2] = Lang.t("ข้อมูลแอป หรือถอนการติดตั้ง", "App info, or uninstall");
        new AlertDialog.Builder(this, dialogTheme()).setTitle(a.label).setItems(choices, (d, n) -> {
            if (n < SLOTS) { slot = n; assign(id); }
            else if (n == MAP_SLOT) set("nav", a.component.getPackageName());
            else if (n == MUSIC_SLOT) set("music", id);
            else { open(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", a.component.getPackageName(), null))); return; }
            say(Lang.t("บันทึกแล้ว", "Saved"));
        }).show();
    }

    private int dialogTheme() { return look.dark ? android.R.style.Theme_Material_Dialog_Alert : android.R.style.Theme_Material_Light_Dialog_Alert; }

    // ---- Themes and the moving background ----

    private String background() {
        String bg = prefs.getString("bg", "gauge");
        return !liveFails || !LiveView.SCENES.contains(bg) ? bg : bg.equals("rings") ? "gauge" : "plain";
    }

    /** Text lies straight on these pictures, so it must suit them and not the colour mode. */
    private boolean darkPicture(String bg) {
        if (moving(bg)) feed();
        return bg.equals("road") || bg.equals("sky") && (scene.hour < 7 || scene.hour >= 17.2f || scene.code > 48);
    }

    private static boolean moving(String bg) { return LiveView.SCENES.contains(bg); }

    private void retryLive() {
        prefs.edit().remove("liveTries").apply();
        liveFails = !LiveView.supported(this);
        if (liveFails) say(Lang.t("เครื่องนี้แสดงพื้นหลังแบบขยับไม่ได้", "This unit cannot show moving backgrounds"));
    }

    /** Keeps one moving background through every rebuild of the screen, so it never blinks. */
    private void useLive(boolean on, String bg, boolean home) {
        if (!on) { dropLive(); return; }
        boolean low = lowMemory();
        if (live != null && (low != live.low || low && !bg.equals(scene.scene))) dropLive(); // A new one holds no pictures of the last scene.
        scene.scene = bg;
        scene.dark = look.dark;
        scene.left = left();
        scene.motion = prefs.getString("motion", "full");
        scene.car = prefs.getString("car", "civic");
        scene.colour = prefs.getString("carColour", "grey");
        scene.night = prefs.getString("nightSky", "city");
        feed();
        if (live == null) {
            prefs.edit().putInt("liveTries", prefs.getInt("liveTries", 0) + 1).commit(); // Must be on disk before anything can go wrong.
            live = new LiveView(this, scene, pictures, b -> {
                shot = b;
                shotScene = scene.scene;
                prefs.edit().remove("liveTries").apply(); // A picture came out, so it works here.
                if (backdrop != null) backdrop.setShot(b);
            }, () -> { liveFails = true; build(); }, low, low ? lowLevel() : LiveView.START, n -> prefs.edit().putInt("lowLevel", n).apply());
            stage.addView(live, 0, new FrameLayout.LayoutParams(-1, -1));
        }
        live.changed();
        live.show(home && started);
    }

    private void dropLive() {
        if (live == null) return;
        live.show(false);
        stage.removeView(live);
        live = null;
    }

    /** Only by the driver's choice, so that no unit that runs well looks any different. */
    private boolean lowMemory() { return prefs.getBoolean("lowMemory", false); }

    /** The width this unit could keep up with last time. Tried anew after ten times, in case it was only busy. */
    private int lowLevel() {
        int uses = prefs.getInt("lowUses", 0) + 1;
        if (uses > 10) prefs.edit().remove("lowLevel").putInt("lowUses", 1).apply(); else prefs.edit().putInt("lowUses", uses).apply();
        return prefs.getInt("lowLevel", LiveView.START);
    }

    /** Tells the moving background what the car, the clock and the weather are doing. */
    private void feed() {
        String air = prefs.getString("roadAir", AUTO), time = prefs.getString("roadTime", AUTO);
        boolean known = System.currentTimeMillis() - prefs.getLong("wxTime", 0) < Weather.KEEP_MS;
        int code = known ? prefs.getInt("wxCode", 1) : 1;
        if (!air.equals(AUTO)) code = air.equals("dry") ? 0 : air.equals("wet") ? 53 : air.equals("rain") ? 63 : air.equals("storm") ? 95 : 45;
        scene.code = code;
        scene.air = Road.airFor(code);
        java.time.LocalTime t = java.time.LocalTime.now();
        scene.hour = time.equals(AUTO) ? t.toSecondOfDay() / 3600f : Float.parseFloat(time);
        scene.share = prefs.getBoolean("glow", true) ? Math.min(1, Math.max(0, drive.speed) / (float) GaugeView.MAX) : 0;
        long left = demoUntil - SystemClock.uptimeMillis();
        if (left > 0 && drive.speed <= 5) {
            float s = (DRIVE_MS - left) / 1000f;
            scene.speed = s < 38 ? Math.min(90, s * 9) : 0;
            scene.steer = s < 6 || s > 36 ? 0 : (float) Math.sin((s - 6) * .42f) * 110;
            handler.removeCallbacks(demo);
            handler.postDelayed(demo, 60);
            return;
        }
        demoUntil = 0;
        scene.speed = drive.speed;
        scene.steer = steer();
    }

    private final Runnable demo = this::feed;

    /** The real wheel when the car sends it, else the bend that GPS sees. */
    private float steer() {
        float wheel = car.wheel, bend = Math.max(-.95f, Math.min(.95f, drive.bend / .012f));
        float seen = (float) (35 * Math.log((1 + bend) / (1 - bend))); // Undoes the tanh in Road.step().
        if (Float.isNaN(wheel) || !wheelUsed()) return seen;
        return Math.abs(wheel) < 8 ? 0 : wheel * prefs.getInt("wheelSign", 1);
    }

    /** A car that nobody has checked has to agree with GPS in a few real corners first. The driver can also decide. */
    private boolean wheelUsed() {
        String use = prefs.getString("wheelUse", AUTO);
        return use.equals("on") || use.equals(AUTO) && (car.proven() || prefs.getInt("wheelProven", 0) == car.code);
    }

    /** Cars differ in which way counts up, so compare with GPS in real corners and remember the answer. Corners both ways have to agree: a stuck value fits only one. */
    private void learnWheel() {
        float wheel = car.wheel;
        int side = Float.isNaN(wheel) || Math.abs(wheel) <= 25 ? 0 : wheel > 0 ? 1 : -1;
        if (side != wheelSide) { wheelSide = side; sideSince = SystemClock.elapsedRealtime(); wheelOdd = 0; }
        if (side == 0 || drive.speed <= 12 || SystemClock.elapsedRealtime() - sideSince < 2500) return; // GPS sees a corner a moment after the hands do.
        if (Math.abs(drive.bend) > .006f) {
            wheelOdd = 0;
            int vote = drive.bend * side > 0 ? 1 : -1;
            if (drive.bend > 0) votesRight = Math.max(-4, Math.min(4, votesRight + vote)); else votesLeft = Math.max(-4, Math.min(4, votesLeft + vote));
        } else if (drive.speed > 40 && Math.abs(drive.bend) < .0005f && Math.abs(wheel) > 60) { // Turned, but the car goes straight on: not a steering angle.
            wheelOdd++;
        }
        boolean odd = wheelOdd >= 12; // About five seconds.
        if (!odd && (Math.abs(votesRight) < 4 || Math.abs(votesLeft) < 4)) return;
        if (!odd && votesRight == votesLeft) prefs.edit().putInt("wheelSign", votesRight > 0 ? 1 : -1).putInt("wheelProven", car.code).apply();
        else prefs.edit().remove("wheelProven").apply();
        votesRight = votesLeft = wheelOdd = 0;
    }

    /** A small picture from the app itself: backgrounds, cars and the album cover. */
    private Bitmap thumb(String name) {
        return thumbs.computeIfAbsent(name, n -> {
            try (java.io.InputStream in = getAssets().open("thumb/" + n + ".webp")) { return BitmapFactory.decodeStream(in); } catch (java.io.IOException e) { return null; }
        });
    }

    private View motion() {
        return segments("motion", "full", false, "full", Lang.t("เต็มที่", "Full"), "gentle", Lang.t("เบาๆ", "Gentle"), "off", Lang.t("ปิด", "Off"));
    }

    private void themes(LinearLayout c) {
        c.addView(text(Lang.t("แตะเพื่อใช้ เปลี่ยนทั้งการวางและพื้นหลัง", "Tap to use. Changes the layout and the background"), 21, look.ink, false));
        String now = theme().id;
        for (int r = 0; r < 2; r++) {
            gap(c, 10);
            LinearLayout line = box(false);
            for (int i = 0; i < 4; i++) {
                if (i > 0) gap(line, 16);
                if (r * 4 + i >= Theme.ALL.length || Theme.ALL[r * 4 + i].id.equals("info") && !Trip.shown()) { line.addView(new Space(this), size(0, -1, 1)); continue; }
                Theme t = Theme.ALL[r * 4 + i];
                boolean on = t.id.equals(now);
                LinearLayout item = box(true);
                FrameLayout frame = new FrameLayout(this);
                GradientDrawable ring = round(look.soft, 22);
                if (on) ring.setStroke(px(4), look.accent);
                frame.setBackground(ring);
                frame.setPadding(px(6), px(6), px(6), px(6));
                Theme.Thumb pic = new Theme.Thumb(this, t, thumb(t.background), look, left(), mapSide());
                pic.setBackground(round(look.soft, 18));
                pic.setClipToOutline(true);
                frame.addView(pic, new FrameLayout.LayoutParams(-1, -1));
                item.addView(frame, size(-1, 0, 1));
                TextView name = text(t.name, 20, look.ink, on);
                name.setGravity(Gravity.CENTER);
                item.addView(name, size(-1, -2, 0));
                item.setSelected(on);
                item.setContentDescription(Lang.t("ธีม ", "Theme: ") + t.name);
                item.setOnClickListener(v -> {
                    if (liveFails) retryLive();
                    prefs.edit().putString("theme", t.id).putString("bg", t.background).apply();
                    enter = true;
                    go(HOME);
                });
                line.addView(item, size(0, -1, 1));
            }
            c.addView(line, upright() ? size(-1, 370, 0) : size(-1, 0, 1));
        }
        row(c, Lang.t("พื้นหลังเคลื่อนไหว", "Moving background"), Lang.t("เบาๆ จะขยับช้าลงและไม่มีฟ้าแลบ", "Gentle is slower and has no lightning"), motion(), -2, 66);
    }

    /** The cars to choose from: a make, then id and name of each of its cars, oldest first where there are several of one model. */
    private static final String[][] MAKES = {
            {"Honda", "civicfd", "Civic FD", "civicfb", "Civic FB", "civic", "Civic FC", "civicfk", "Civic FK", "civicfe", "Civic FE", "accord9", "Accord G9", "accord10", "Accord G10", "city", "City", "jazz", "Jazz", "hrv19", "HR-V 2019", "hrv", "HR-V 2025", "crv", "CR-V", "stepwgn", "StepWGN", "ev", "Honda e"},
            {"Toyota", "camry09", "Camry 2009", "camry12", "Camry 2012", "camry18", "Camry 2018", "camry24", "Camry 2024", "ativ", "Yaris Ativ", "yarishb", "Yaris", "cross", "Corolla Cross", "yaris", "Yaris Cross", "prius12", "Prius 2012", "prius23", "Prius 2023", "fortuner", "Fortuner", "revo", "Hilux Revo", "estima12", "Estima 2012", "estima18", "Estima 2018"},
            {"Mitsubishi", "spacewagon", "Space Wagon", "lancerex", "Lancer EX", "pajero", "Pajero Sport", "xforce", "XForce", "triton", "Triton"}, {"Isuzu", "dmax", "D-Max"}, {"Nissan", "march", "March", "tiida", "Tiida"}, {"Mazda", "suv", "CX-5"}, {"Suzuki", "swift", "Swift"},
            {"Ford", "pickup", "Ranger Raptor", "everest18", "Everest 2018", "everest24", "Everest 2024"}, {"MG", "mgzs", "ZS"}, {"Changan", "lumin", "Lumin"}, {"NETA", "netax", "X"}, {"Omoda", "omoda24", "C5 EV 2024", "omoda", "C5 EV 2026"},
            {"ORA", "goodcat", "Good Cat"}, {null, "sport", null}};
    private String make = ""; // The make whose cars are showing. Empty: that of the chosen car.

    private static String makeOf(String car) {
        for (String[] m : MAKES) for (int i = 1; i < m.length; i += 2) if (m[i].equals(car)) return String.valueOf(m[0]);
        return "Honda";
    }

    private void roadSettings(LinearLayout c) {
        LinearLayout list = box(true);
        c.addView(scroll(list), size(-1, 0, 1));
        String[] colours = {"grey", "white", "black", "red", "blue"}, said = {Lang.t("เทา", "Grey"), Lang.t("ขาว", "White"), Lang.t("ดำ", "Black"), Lang.t("แดง", "Red"), Lang.t("น้ำเงิน", "Blue")};
        int[] paint = {0xFF7D848B, 0xFFEEF0F1, 0xFF15181B, 0xFFA3141C, 0xFF1D4F9E};
        String car = prefs.getString("car", "civic"), colour = prefs.getString("carColour", "grey");
        if (make.isEmpty()) make = makeOf(car);
        LinearLayout tabs = segmentBox();
        String[] cars = MAKES[0];
        for (String[] m : MAKES) {
            String id = String.valueOf(m[0]);
            if (id.equals(make)) cars = m;
            segment(tabs, m[0] == null ? Lang.t("อื่นๆ", "Other") : m[0], id.equals(make), false, v -> { make = id; build(); });
        }
        HorizontalScrollView makes = new HorizontalScrollView(this); // A narrow window shows part of them.
        makes.setHorizontalScrollBarEnabled(false);
        makes.setHorizontalFadingEdgeEnabled(true);
        makes.setFadingEdgeLength(px(70));
        makes.setClipToOutline(true);
        makes.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View v, Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), px(33)); }
        });
        makes.addView(tabs, new FrameLayout.LayoutParams(-2, px(66)));
        list.addView(makes, size(-1, 66, 0));
        makes.post(() -> { for (int i = 0; i < tabs.getChildCount(); i++) if (tabs.getChildAt(i).isSelected()) makes.scrollTo(tabs.getChildAt(i).getLeft() - px(60), 0); });
        gap(list, 14);
        LinearLayout line = null;
        int n = cars.length / 2;
        for (int i = 0; i < n; i++) {
            if (i % 5 == 0) {
                if (i > 0) gap(list, 12);
                line = box(false);
                list.addView(line, size(-1, 132, 0));
            }
            String id = cars[1 + 2 * i], name = cars[2 + 2 * i] == null ? Lang.t("สปอร์ต", "Sports car") : cars[2 + 2 * i];
            boolean on = id.equals(car);
            LinearLayout chip = box(true);
            chip.setGravity(Gravity.CENTER);
            ImageView pic = new ImageView(this);
            pic.setImageBitmap(thumb("car-" + id));
            chip.addView(pic, size(-1, 0, 1));
            TextView t = text(name, 19, on ? look.onAccent : look.ink, on);
            t.setGravity(Gravity.CENTER);
            chip.addView(t, size(-1, -2, 0));
            chip.setPadding(px(8), px(8), px(8), px(10));
            press(chip, on ? look.accent : look.soft, 24, v -> set("car", id));
            chip.setSelected(on);
            chip.setContentDescription((cars[0] == null ? "" : cars[0] + " ") + name);
            if (i % 5 > 0) gap(line, 12);
            line.addView(chip, size(0, -1, 1));
        }
        for (int i = n; i % 5 > 0; i++) { // Keeps every car as wide as the others.
            gap(line, 12);
            line.addView(new Space(this), size(0, 1, 1));
        }
        gap(list, 12);
        LinearLayout paints = box(false);
        paints.setGravity(Gravity.CENTER_VERTICAL);
        for (int i = 0; i < colours.length; i++) {
            String id = colours[i];
            boolean on = id.equals(colour);
            View dot = new View(this);
            GradientDrawable o = new GradientDrawable();
            o.setShape(GradientDrawable.OVAL);
            o.setColor(paint[i]);
            o.setStroke(px(on ? 5 : 2), on ? look.accent : look.line);
            dot.setBackground(o);
            dot.setSelected(on);
            dot.setContentDescription(Lang.t("สี", "Colour: ") + said[i]);
            dot.setOnClickListener(v -> set("carColour", id));
            paints.addView(dot, size(60, 60, 0));
            gap(paints, 16);
        }
        View own = new OwnDot(CarPaint.rgb(prefs.getString("carPaint", "#000000")), CarPaint.own(colour), prefs.contains("carPaint"));
        own.setSelected(CarPaint.own(colour));
        own.setContentDescription(Lang.t("เลือกสีเอง", "Colour: your own"));
        int now = java.util.Arrays.asList(colours).indexOf(colour);
        own.setOnClickListener(v -> {
            String start = prefs.getString("carPaint", CarPaint.name(now < 0 ? paint[4] : paint[now])); // The first time, go on from the colour the car has.
            prefs.edit().putString("carPaint", start).putString("carColour", start).apply();
            section = "paint";
            build();
        });
        paints.addView(own, size(60, 60, 0));
        paints.addView(new Space(this), size(0, 1, 1));
        boolean road = background().equals("road");
        paints.addView(pill(road ? Lang.t("ลองขับ 45 วินาที", "Test drive, 45 seconds") : Lang.t("ใช้พื้นหลังถนน", "Use the road background"), look.accent, look.onAccent, v -> {
            if (!road) { if (liveFails) retryLive(); set("bg", "road"); return; }
            if (drive.speed > 5) { say(Lang.t("รถวิ่งอยู่ ถนนขยับตามรถจริงแล้ว", "You are driving, so the road already moves with the car")); return; }
            demoUntil = SystemClock.uptimeMillis() + DRIVE_MS;
            go(HOME);
            feed();
        }), size(-2, 64, 0));
        list.addView(paints, size(-1, 72, 0));
        row(list, Lang.t("อากาศบนถนน", "Weather on the road"), Lang.t("ตามจริง: ใช้อากาศตรงที่รถอยู่", "Real: the weather where the car is"), segments("roadAir", AUTO, false, AUTO, Lang.t("ตามจริง", "Real"), "dry", Lang.t("แห้ง", "Dry"), "wet", Lang.t("เปียก", "Wet"), "rain", Lang.t("ฝน", "Rain"), "storm", Lang.t("พายุ", "Storm"), "fog", Lang.t("หมอก", "Fog")), -2, 66);
        row(list, Lang.t("เวลาบนถนน", "Time on the road"), Lang.t("ตามจริง: แสงเปลี่ยนตามนาฬิกา", "Real: the light follows the clock"), segments("roadTime", AUTO, false, AUTO, Lang.t("ตามจริง", "Real"), "6.4", Lang.t("เช้า", "Dawn"), "12", Lang.t("เที่ยง", "Noon"), "17.6", Lang.t("เย็น", "Evening"), "21", Lang.t("กลางคืน", "Night")), -2, 66);
        row(list, Lang.t("ฟ้ากลางคืน", "Night sky"), Lang.t("ฉากหลังตอนกลางคืนที่ฝนไม่ตก", "What you see on a clear night"), segments("nightSky", "city", false, "city", Lang.t("เมือง", "City"), "stars", Lang.t("ดาว", "Stars"), "moon", Lang.t("พระจันทร์", "Moon")), -2, 66);
        row(list, Lang.t("พื้นหลังเคลื่อนไหว", "Moving background"), Lang.t("รถจอด ถนนจะหยุดเองเสมอ", "The road always stops when the car stops"), motion(), -2, 66);
    }

    /** The driver's own colour: the car as it will look, and three sliders. */
    private void paintSettings(LinearLayout c) {
        float[] hsv = new float[3];
        Color.colorToHSV(0xFF000000 | CarPaint.rgb(prefs.getString("carPaint", "#1D4F9E")), hsv);
        LinearLayout top = box(false);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(text(Lang.t("สีรถของคุณ", "Your own colour"), 26, look.ink, true), size(0, -2, 1));
        top.addView(pill(Lang.t("เสร็จ", "Done"), look.accent, look.onAccent, v -> { section = "road"; build(); }), size(-2, 64, 0));
        c.addView(top, size(-1, 76, 0));
        PaintView pic = new PaintView();
        c.addView(pic, size(-1, 0, 1));
        Tint[] tints = {new Tint(), new Tint(), new Tint()};
        String[] names = {Lang.t("สี", "Colour"), Lang.t("ความสด", "Strength"), Lang.t("ความสว่าง", "Brightness")};
        int[] most = {360, 100, 100}, at = {Math.round(hsv[0]), Math.round(hsv[1] * 100), Math.round(hsv[2] * 100)};
        SeekBar[] bars = new SeekBar[3];
        Runnable show = () -> {
            int rgb = Color.HSVToColor(hsv);
            pic.paint(rgb);
            tints[0].set(0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000);
            tints[1].set(Color.HSVToColor(new float[]{hsv[0], 0, hsv[2]}), Color.HSVToColor(new float[]{hsv[0], 1, hsv[2]}));
            tints[2].set(0xFF000000, Color.HSVToColor(new float[]{hsv[0], hsv[1], 1}));
            int[] knobs = {Color.HSVToColor(new float[]{hsv[0], 1, 1}), rgb, rgb};
            for (int i = 0; i < 3; i++) if (bars[i] != null) ((GradientDrawable) bars[i].getThumb()).setColor(knobs[i]);
        };
        for (int i = 0; i < 3; i++) {
            int n = i;
            SeekBar s = bars[i] = slider(most[i], at[i], v -> {
                hsv[n] = n == 0 ? v % 360 : v / 100f;
                if (n == 0 && hsv[1] < .15f) { // On white, grey or black this slider would do nothing.
                    hsv[1] = .8f;
                    hsv[2] = Math.max(.6f, hsv[2]);
                    for (int k = 1; k < 3; k++) bars[k].setProgress(Math.round(hsv[k] * 100));
                }
                show.run();
                String rgb = CarPaint.name(Color.HSVToColor(hsv));
                prefs.edit().putString("carPaint", rgb).putString("carColour", rgb).apply();
            });
            s.setProgressDrawable(tints[i]);
            c.addView(sliderRow(names[i], s), size(-1, 72, 0));
        }
        show.run();
    }

    /** A slider's track that shows what it changes. */
    private final class Tint extends Drawable {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int[] colours = {0, 0};
        void set(int... c) { colours = c; shade(); invalidateSelf(); }
        private void shade() {
            Rect b = getBounds();
            p.setShader(new android.graphics.LinearGradient(b.left + px(22), 0, Math.max(b.left + px(22) + 1, b.right - px(22)), 0, colours, null, android.graphics.Shader.TileMode.CLAMP));
        }
        @Override protected void onBoundsChange(Rect b) { shade(); }
        @Override public void draw(android.graphics.Canvas c) {
            Rect b = getBounds();
            float r = px(10), y = b.exactCenterY();
            c.drawRoundRect(b.left, y - r, b.right, y + r, r, r, p);
        }
        @Override public void setAlpha(int a) {}
        @Override public void setColorFilter(android.graphics.ColorFilter f) {}
        @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
    }

    /** All colours in a ring, and the chosen one in it. */
    private final class OwnDot extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int rgb;
        private final boolean on, chosen;
        OwnDot(int rgb, boolean on, boolean chosen) { super(MainActivity.this); this.rgb = 0xFF000000 | rgb; this.on = on; this.chosen = chosen; }
        @Override protected void onDraw(android.graphics.Canvas c) {
            float m = getWidth() / 2f, edge = on ? px(8) : 0;
            if (on) {
                p.setStyle(android.graphics.Paint.Style.STROKE);
                p.setStrokeWidth(px(5));
                p.setColor(look.accent);
                c.drawCircle(m, m, m - px(2.5f), p);
                p.setStyle(android.graphics.Paint.Style.FILL);
            }
            p.setShader(new android.graphics.SweepGradient(m, m, new int[]{0xFFF0483E, 0xFFF5B83D, 0xFF5CC46A, 0xFF35B8D6, 0xFF4A6CF0, 0xFFB954E0, 0xFFF0483E}, null));
            c.drawCircle(m, m, m - edge, p);
            p.setShader(null);
            if (!chosen) return;
            p.setColor(rgb);
            c.drawCircle(m, m, m - edge - px(on ? 6 : 9), p);
        }
    }

    /** The chosen car in any colour, at once. */
    private final class PaintView extends View {
        private final String car = prefs.getString("car", "civic");
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG);
        private int[] white, black, mixed;
        private Bitmap pic;
        private int rgb;

        PaintView() {
            super(MainActivity.this);
            setContentDescription(Lang.t("ตัวอย่างสีรถ", "Your car in this colour"));
            pictures.execute(() -> {
                try {
                    int[] w = part("white"), b = part("black");
                    handler.post(() -> { white = w; black = b; paint(rgb); });
                } catch (java.io.IOException | RuntimeException | OutOfMemoryError e) { Log.w("CarOps", "colour preview", e); }
            });
        }

        /** The car straight from behind: the seventh of the pictures on its sheet. */
        private int[] part(String colour) throws java.io.IOException {
            byte[] sheet = CarSheet.read(getAssets(), car + "-" + colour + ".webp");
            android.graphics.BitmapRegionDecoder d = android.graphics.BitmapRegionDecoder.newInstance(sheet, 0, sheet.length, false);
            Bitmap b = d.decodeRegion(new Rect(2 * 780 + LEFT, 600 + TOP, 2 * 780 + LEFT + WIDE, 600 + TOP + HIGH), null);
            d.recycle();
            int[] out = new int[WIDE * HIGH];
            b.getPixels(out, 0, WIDE, 0, 0, WIDE, HIGH);
            b.recycle();
            for (int i = 0; i < out.length; i++) { // The shadow is wider than this part, so let it fade out towards the edges.
                int x = i % WIDE, edge = Math.min(Math.min(x, WIDE - 1 - x), HIGH - 1 - i / WIDE);
                if (edge < 60) out[i] = out[i] & 0xFFFFFF | (out[i] >>> 24) * edge / 60 << 24;
            }
            return out;
        }

        void paint(int rgb) {
            this.rgb = rgb;
            if (white == null) return;
            if (pic == null) { pic = Bitmap.createBitmap(WIDE, HIGH, Bitmap.Config.ARGB_8888); mixed = new int[WIDE * HIGH]; }
            CarPaint.mix(white, black, mixed, mixed.length, rgb, 1.5f - .3f * CarPaint.pale(CarPaint.name(rgb))); // As bright as on the road by day.
            pic.setPixels(mixed, 0, WIDE, 0, 0, WIDE, HIGH);
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            if (pic == null) return;
            float k = Math.min(getWidth() / (float) WIDE, getHeight() / (float) HIGH), x = (getWidth() - WIDE * k) / 2, y = (getHeight() - HIGH * k) / 2;
            c.drawBitmap(pic, null, new android.graphics.RectF(x, y, x + WIDE * k, y + HIGH * k), p);
        }
    }
    private static final int LEFT = 60, TOP = 55, WIDE = 660, HIGH = 490;

    private void credits() {
        String text;
        try (java.io.InputStream in = getAssets().open("credits.txt")) {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
            text = out.toString("UTF-8");
        } catch (java.io.IOException e) { return; }
        new AlertDialog.Builder(this, dialogTheme()).setTitle(Lang.t("ที่มาของรถและภาพ", "Cars and pictures")).setMessage(text).setPositiveButton(Lang.t("ปิด", "Close"), null).show();
    }

    private void assign(String id) {
        String[] ids = dockIds();
        for (int i = 0; i < SLOTS; i++) if (id.equals(ids[i])) ids[i] = ids[slot]; // Swap instead of showing it twice.
        ids[slot] = id;
        set("dock", TextUtils.join("\n", ids));
    }

    // ---- Car care ----

    private void setOdo(int km) {
        prefs.edit().putFloat("metres", 0).apply(); // Count the next kilometre from here.
        set("odo", km);
    }

    private int odo() { return prefs.getInt("odo", 0); }
    private int warnDays() { return Integer.parseInt(prefs.getString("warnDays", "30")); }

    private void carePage(LinearLayout sheet) {
        LinearLayout head = header(sheet, Lang.t("ดูแลรถ", "Car care"));
        LinearLayout miles = box(false);
        miles.setGravity(Gravity.CENTER_VERTICAL);
        miles.addView(text(car.counts() ? Lang.t("เลขไมล์ (นับจากรถ)", "Odometer (from the car)") : Lang.t("เลขไมล์", "Odometer"), 20, look.dim, false));
        gap(miles, 14);
        miles.addView(pill(odo() == 0 ? Lang.t("แตะเพื่อกรอก", "Tap to enter") : Care.num(odo()) + Lang.t(" กม.", " km"), look.soft, look.ink,
                v -> askNumber(Lang.t("เลขไมล์ตอนนี้ (กม.)", "Current odometer (km)"), odo(), this::setOdo)), size(-2, 60, 0));
        gap(miles, 20);
        head.addView(miles, 1, size(-2, -2, 0));

        selected = Math.max(0, Math.min(selected, care.items.size() - 1));
        LinearLayout body = box(false);
        LinearLayout left = box(true), list = box(true);
        TextView[] names = new TextView[care.items.size()];
        for (int i = 0; i < care.items.size(); i++) {
            final int n = i;
            Care.Item it = care.items.get(i);
            boolean soon = it.soon(odo(), warnDays());
            LinearLayout r = box(true);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(px(24), 0, px(24), 0);
            GradientDrawable bg = round(look.glass(), 24);
            if (n == selected) bg.setStroke(px(3), look.accent);
            r.setBackground(new RippleDrawable(ColorStateList.valueOf(look.soft), bg, null));
            r.setSelected(n == selected);
            r.setOnClickListener(v -> { selected = n; build(); });
            LinearLayout line = box(false);
            line.setGravity(Gravity.CENTER_VERTICAL);
            names[i] = text(it.name, 23, look.ink, true);
            line.addView(names[i]);
            gap(line, 14);
            line.addView(text(it.dueText(), 18, look.dim, false), size(0, -2, 1));
            line.addView(text(it.left(odo()), 23, soon ? look.warn : it.set ? look.ink : look.dim, true));
            r.addView(line, size(-1, -2, 0));
            gap(r, 8);
            Bar bar = new Bar(look.soft, soon ? look.warn : look.accent);
            bar.set(it.set ? it.used(odo()) : 0);
            r.addView(bar, size(-1, 7, 0));
            LinearLayout.LayoutParams lp = size(-1, 86, 0);
            lp.bottomMargin = px(10);
            list.addView(r, lp);
        }
        left.addView(scroll(list), size(-1, 0, 1));
        gap(left, 12);
        left.addView(pill(Lang.t("+ เพิ่มรายการ", "+ Add item"), look.soft, look.ink, v -> edit(() -> {
            Care.Item it = care.add(Lang.t("รายการใหม่", "New item"), false, 10000);
            it.last = odo();
            selected = care.items.size() - 1;
        })), size(-1, 66, 0));
        body.addView(left, size(0, -1, 1));
        gap(body, 24);
        LinearLayout card = box(true);
        card.setPadding(px(26), px(22), px(26), px(22));
        backdrop.applyGlass(card, 30, 0);
        if (!care.items.isEmpty()) editor(card, care.items.get(selected), names[selected]);
        body.addView(card, size(460, -1, 0));
        sheet.addView(body, size(-1, 0, 1));
    }

    private void editor(LinearLayout c, Care.Item it, TextView label) {
        EditText name = new EditText(this);
        name.setText(it.name);
        name.setSingleLine();
        name.setContentDescription(Lang.t("ชื่อรายการ", "Item name"));
        name.setTextColor(look.ink);
        name.setTypeface(Look.face(this, false));
        name.setTextSize(0, px(23));
        name.setBackground(round(look.soft, 20));
        name.setPadding(px(20), 0, px(20), 0);
        name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int d) {}
            @Override public void afterTextChanged(Editable s) { it.name = s.toString(); label.setText(it.name); care.save(); }
        });
        c.addView(name, size(-1, 58, 0));
        gap(c, 14);
        LinearLayout type = segmentBox();
        segment(type, Lang.t("วันที่", "Date"), it.byDate, true, v -> edit(() -> it.byDate = true));
        segment(type, Lang.t("ระยะทาง", "Distance"), !it.byDate, true, v -> edit(() -> it.byDate = false));
        c.addView(type, size(-1, 60, 0));
        gap(c, 14);
        if (it.byDate) {
            LocalDate d = it.due;
            step(c, Lang.t("วัน", "Day"), "" + d.getDayOfMonth(), null, n -> due(it, d.plusDays(n)));
            step(c, Lang.t("เดือน", "Month"), Care.month(d), null, n -> due(it, d.plusMonths(n)));
            step(c, Lang.t("ปี", "Year"), "" + Care.year(d), null, n -> due(it, d.plusYears(n)));
        } else {
            step(c, Lang.t("ทำล่าสุดที่", "Last done at"), Care.num(it.last), v -> askNumber(Lang.t("ทำล่าสุดที่เลขไมล์ (กม.)", "Last done at odometer (km)"), it.last, n -> edit(() -> { it.last = n; it.set = true; })),
                    n -> edit(() -> { it.last = Math.max(0, it.last + n * 500); it.set = true; }));
            step(c, Lang.t("ทำทุกๆ (กม.)", "Every (km)"), Care.num(it.every), v -> askNumber(Lang.t("ทำทุกๆ กี่กิโลเมตร", "Repeat every how many km"), it.every, n -> edit(() -> it.every = Math.max(1000, n))),
                    n -> edit(() -> it.every = Math.max(1000, it.every + n * 1000)));
        }
        c.addView(new Space(this), size(-1, 0, 1));
        c.addView(pill(!it.byDate ? Lang.t("ทำแล้ววันนี้ เริ่มนับใหม่", "Done today, start again") : it.set ? Lang.t("ต่ออายุแล้ว เลื่อนไปอีก 1 ปี", "Renewed, move on 1 year") : Lang.t("ใช้วันที่นี้", "Use this date"), look.accent, look.onAccent, v -> {
            if (!it.byDate && odo() == 0) { say(Lang.t("กรอกเลขไมล์ด้านบนก่อน", "Enter the odometer above first")); return; }
            edit(() -> {
                if (!it.byDate) it.last = odo();
                else if (it.set) it.due = it.due.plusYears(1);
                it.set = true;
            });
        }), size(-1, 70, 0));
        gap(c, 12);
        LinearLayout last = box(false);
        TextView back = pill(Lang.t("เลิกทำ", "Undo"), look.soft, look.ink, v -> { if (undo != null) { care.load(undo); undo = null; care.save(); build(); } });
        back.setEnabled(undo != null);
        back.setAlpha(undo != null ? 1 : .45f);
        last.addView(back, size(0, 56, 1));
        gap(last, 10);
        last.addView(pill(Lang.t("ลบรายการ", "Delete item"), look.soft, look.warn, v -> edit(() -> care.items.remove(it))), size(0, 56, 1));
        c.addView(last, size(-1, -2, 0));
    }

    private void due(Care.Item it, LocalDate d) { edit(() -> { it.due = d; it.set = true; }); }

    /** Applies a change to the list, keeping the previous state for one undo. */
    private void edit(Runnable change) {
        undo = care.toJson();
        change.run();
        care.save();
        build();
    }

    private void step(LinearLayout c, String name, String value, View.OnClickListener type, IntConsumer by) {
        LinearLayout r = box(false);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(text(name, 20, look.ink, false), size(0, -2, 1));
        r.addView(stepper(value, 124, type, by));
        c.addView(r, size(-1, 66, 0));
    }

    private void askNumber(String title, int now, IntConsumer done) {
        asking = true;
        coverMap();
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(7)});
        if (now > 0) e.setText(String.valueOf(now));
        e.setSelectAllOnFocus(true);
        new AlertDialog.Builder(this, dialogTheme())
                .setTitle(title).setView(e).setNegativeButton(Lang.t("ยกเลิก", "Cancel"), null)
                .setPositiveButton(Lang.t("บันทึก", "Save"), (d, w) -> { if (e.length() > 0) done.accept(Integer.parseInt(e.getText().toString())); })
                .setOnDismissListener(d -> { asking = false; if (page == HOME) dockMapSoon(); }).show();
        e.requestFocus();
    }

    // ---- Apps ----

    private void loadApps() {
        worker.execute(() -> {
            PackageManager pm = getPackageManager();
            List<App> found = new ArrayList<>();
            for (ResolveInfo r : pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)) {
                if (r.activityInfo.packageName.equals(getPackageName())) continue;
                App a = new App();
                a.label = r.loadLabel(pm).toString();
                a.component = new ComponentName(r.activityInfo.packageName, r.activityInfo.name);
                a.icon = r.loadIcon(pm);
                a.line = lineIcon(a);
                found.add(a);
            }
            Collator order = Collator.getInstance(Lang.locale());
            Collections.sort(found, (x, y) -> order.compare(x.label, y.label));
            runOnUiThread(() -> { apps.clear(); apps.addAll(found); if (listening) connectMedia(); build(); });
        });
    }

    private static int lineIcon(App a) {
        String s = (a.label + " " + a.component.getPackageName()).toLowerCase(Locale.ROOT);
        for (Object[] k : KNOWN) for (int i = 1; i < k.length; i++) if (s.contains((String) k[i])) return (int) k[0];
        return 0;
    }

    private String[] dockIds() {
        String saved = prefs.getString("dock", null);
        String[] ids = new String[SLOTS];
        if (saved != null) {
            String[] s = saved.split("\n", -1);
            for (int i = 0; i < SLOTS; i++) ids[i] = i < s.length ? s[i] : "";
            return ids;
        }
        for (int i = 0; i < SLOTS - 1; i++) {
            ids[i] = "";
            for (App a : apps) if (a.line == (int) KNOWN[i][0]) { ids[i] = a.component.flattenToString(); break; }
        }
        ids[SLOTS - 1] = OWN_SETTINGS;
        for (int i = 0; i < SLOTS; i++) if (ids[i].isEmpty()) { ids[i] = CAR_SETTINGS; break; } // Use a slot without a matching app.
        return ids;
    }

    private App find(String id) {
        for (App a : apps) if (a.component.flattenToString().equals(id)) return a;
        return null;
    }

    /** The chosen music app, or AUTO. A removed app counts as AUTO. */
    private String musicId() {
        String id = prefs.getString("music", AUTO);
        return find(id) == null ? AUTO : id;
    }

    private View slotView(String id, int iconSize, int textSize, int color) {
        if (CAR_SETTINGS.equals(id)) return cell(symbol(R.drawable.ic_car, color), true, Lang.t("ตั้งค่ารถ", "Car settings"), iconSize, textSize, color);
        if (OWN_SETTINGS.equals(id)) return cell(symbol(R.drawable.ic_settings, color), true, Lang.t("ตั้งค่า", "Settings"), iconSize, textSize, color);
        if (SPLIT_APPS.equals(id)) return cell(symbol(R.drawable.ic_split, color), true, Lang.t("แบ่งจอ", "Split screen"), iconSize, textSize, color);
        App a = find(id);
        if (a == null) return cell(symbol(R.drawable.ic_plus, color), true, Lang.t("เลือกแอป", "Choose app"), iconSize, textSize, color);
        return a.line != 0 ? cell(symbol(a.line, color), true, a.label, iconSize, textSize, color) : cell(a.icon, false, a.label, iconSize, textSize, color);
    }

    private void openSlot(String id, int n) {
        App a = find(id);
        if (OWN_SETTINGS.equals(id)) go(SETTINGS);
        else if (CAR_SETTINGS.equals(id)) openCarSettings();
        else if (SPLIT_APPS.equals(id)) openSplit();
        else if (a != null) launch(a.component);
        else { slot = n; section = "apps"; go(SETTINGS); }
    }

    private void launch(ComponentName c) {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(c);
        if (c.getPackageName().equals(mapPackage())) { openFull(i); return; } // The card has the small map already. Home puts it back there.
        String app = c.getPackageName();
        if (!windowsAllowed()) { open(i); return; }
        int task = prefs.getInt("task:" + app, 0);
        java.util.Set<String> halves = windowed();
        if (halves.contains(app) && task > 0) { // It was half of a pair, and Android keeps it a window. Make that as large as our screen, then no window at all.
            if (!open(i)) return;
            Rect all = onScreen(stage);
            moveTask(task, all);
            handler.postDelayed(() -> moveTask(task, all, FULL), 250);
            halves.remove(app);
            prefs.edit().putStringSet("windowed", halves).apply();
            return;
        }
        openNoted(i, app, null, null);
    }

    /** Apps that are half of a pair. Kept over a restart, because Android keeps their windows too. */
    private java.util.Set<String> windowed() { return new java.util.HashSet<>(prefs.getStringSet("windowed", java.util.Collections.emptySet())); }

    /** Notes the task number before it, so that this app can become a window later. Opens it anyway if the probe is slow. Then gets the number of its task if that is a new one, or 0. */
    private void openNoted(Intent i, String app, Bundle how, IntConsumer then) {
        leave();
        boolean[] done = {false};
        Runnable late = () -> { if (!done[0]) { done[0] = true; if (open(i, how) && then != null) then.accept(0); } };
        handler.postDelayed(late, 400);
        probe(before -> {
            if (done[0]) return;
            done[0] = true;
            handler.removeCallbacks(late);
            openedApp = app;
            openedAfter = before;
            openedProbe = probes;
            if (!open(i, how)) openedApp = null;
            else if (then != null) then.accept(before + 1);
        });
    }

    /** Another app is about to open: a map that is on its way would land on top of it. */
    private void leave() {
        handler.removeCallbacks(dockMap);
        placing++;
        leftAt = SystemClock.uptimeMillis();
    }

    private boolean open(Intent i) { return open(i, null); }

    private boolean open(Intent i, Bundle how) {
        leave();
        mapDockedAt = 0;
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED), how);
            return true;
        } catch (RuntimeException e) { // Not installed, or not exported by the vendor.
            leftAt = 0;
            say(Lang.t("เปิดไม่ได้บนเครื่องนี้", "Can't open this on this unit"));
            return false;
        }
    }

    /** Any app can lie in the map card. The first versions saved only "google" or "waze". */
    private String mapPackage() {
        String s = prefs.getString("nav", "google");
        return s.equals("google") ? "com.google.android.apps.maps" : s.equals("waze") ? "com.waze" : s;
    }

    private App mapApp() {
        for (App a : apps) if (a.component.getPackageName().equals(mapPackage())) return a;
        return null;
    }

    private String mapName() {
        App a = mapApp();
        return a != null ? a.label : mapPackage().equals("com.waze") ? "Waze" : mapPackage().startsWith("com.google") ? "Google Maps" : Lang.t("แผนที่", "Map");
    }

    private void openMaps() {
        Intent i = getPackageManager().getLaunchIntentForPackage(mapPackage());
        if (i == null) { say(Lang.t("ไม่เจอในเครื่อง: ", "Not found: ") + mapName()); return; }
        mapFails = mapGone(); // Try again: maps may have been closed since.
        if (!canDock()) { openFull(i); return; }
        go(HOME);
        mapShown = false;
        leftAt = 0;
        dockMapSoon();
    }

    /** Android reopens a map that was a window as that same window, so ask for the whole screen. It listens only when a size comes with it. */
    private void openFull(Intent i) {
        if (!windowsAllowed()) { open(i); return; }
        int task = mapTask();
        Rect all = onScreen(stage);
        openNoted(i, mapPackage(), full(all), fresh -> {
            if (task > 0) moveTask(task, all, FULL);
            if (fresh > 0 && fresh != task) moveTask(fresh, all, FULL); // Even a new task gets the old small size back.
        });
    }

    private static Bundle full(Rect all) {
        Bundle b = ActivityOptions.makeBasic().setLaunchBounds(all).toBundle();
        b.putInt("android.activity.windowingMode", FULL);
        return b;
    }

    /**
     * Android keeps the size of the map window for good, also without CarOps and after a restart, and then the factory home screen opens
     * maps small. So before the driver leaves, show every app that was a window once in full.
     */
    private void giveBack(Runnable then) {
        if (leaving) return;
        leaving = true;
        java.util.List<Intent> all = new ArrayList<>();
        java.util.Set<String> names = windowed();
        names.add(mapPackage());
        if (Build.VERSION.SDK_INT >= 29) for (String app : names) { // Also with window mode off: some units keep the windows all the same.
            Intent i = getPackageManager().getLaunchIntentForPackage(app);
            if (i != null) all.add(i);
        }
        giveBack(all, then);
    }

    private void giveBack(java.util.List<Intent> left, Runnable then) {
        if (!leaving) return;
        if (left.isEmpty()) { leaving = false; then.run(); return; }
        Intent i = left.remove(0);
        Rect all = onScreen(stage);
        boolean[] done = {false};
        Runnable next = () -> { if (!done[0]) { done[0] = true; giveBack(left, then); } };
        int from = placing;
        Runnable late = () -> { if (from == placing) next.run(); else leaving = false; }; // Should Android not run a probe, the driver must still get out.
        handler.postDelayed(late, 2000);
        probe(before -> {
            handler.removeCallbacks(late);
            if (done[0] || !leaving) return;
            if (!open(i, full(all))) { next.run(); return; }
            int mine = placing;
            Runnable quiet = () -> { if (mine == placing) next.run(); else leaving = false; };
            handler.postDelayed(quiet, 4000);
            probe(after -> {
                handler.removeCallbacks(quiet);
                if (done[0] || !leaving) return;
                int task = after - before == 2 ? before + 1 : prefs.getInt("task:" + i.getComponent().getPackageName(), 0);
                if (task > 0) moveTask(task, all, FULL);
                java.util.ArrayDeque<Integer> tries = new java.util.ArrayDeque<>();
                for (int n = before - 1; n > 0 && tries.size() < 40; n--) if (n != getTaskId() && n != getTaskId() - 1) tries.add(n);
                handler.postDelayed(() -> { // We are covered once the app is full. If not, its number is unknown, as in huntMap().
                    if (mine != placing) leaving = false; else if (started) enlarge(tries, all, mine, next); else next.run();
                }, 1500);
            });
        });
    }

    private void enlarge(java.util.ArrayDeque<Integer> tries, Rect all, int mine, Runnable next) {
        if (mine != placing) leaving = false;
        if (!leaving) return;
        if (tries.isEmpty()) { handler.postDelayed(next, 500); return; }
        moveTask(tries.poll(), all, FULL);
        handler.postDelayed(() -> enlarge(tries, all, mine, next), 100);
    }

    /** 3-install.cmd turns on Android's window support; some units have it built in. */
    private boolean windowsAllowed() { return windowsOn() && prefs.getInt("windowsOffIn", -1) != boot(); }

    private int boot() { return Settings.Global.getInt(getContentResolver(), Settings.Global.BOOT_COUNT, 0); }

    private boolean windowsOn() {
        return Settings.Global.getInt(getContentResolver(), "enable_freeform_support", 0) == 1
                || getPackageManager().hasSystemFeature(PackageManager.FEATURE_FREEFORM_WINDOW_MANAGEMENT);
    }

    private boolean canDock() { return windowsAllowed() && windowFits() && !mapFails && mapInCard(); }

    /** fit: a window of the right size. off: a window somewhere else. cover: smaller, yet a full-screen app to Android. full: no window. null: not known. */
    private String windowResult() {
        if (prefs.getBoolean("mapStays", false)) return "fit"; // The map itself has been there.
        String[] p = prefs.getString("winTest", "").split("[|]");
        if (p.length < 4 || !p[0].equals(system())) return null;
        if (p[1].equals("size")) return null; // From an older version: look again.
        return p[1].equals("fit") || p[2].equals("" + boot()) ? p[1] : null; // A restart can change a bad answer.
    }

    /** Of the unit's own software: an update of that can change how windows work. */
    private static String system() { return Integer.toHexString(Build.FINGERPRINT.hashCode()); }

    private String windowSizes() {
        String[] p = prefs.getString("winTest", "").split("[|]");
        return p.length < 4 ? "" : "(" + p[3] + ")";
    }

    private static String spot(Rect r) { return r.width() + "x" + r.height() + " @" + r.left + "," + r.top; }

    private boolean windowFits() {
        String r = windowResult();
        return r == null || r.equals("fit");
    }

    /** Android makes no window narrower than this, whatever we ask for. */
    private int windowMin() {
        android.content.res.Resources r = android.content.res.Resources.getSystem();
        int id = r.getIdentifier("default_minimal_size_resizable_task", "dimen", "android");
        int min = id != 0 ? r.getDimensionPixelSize(id) : Math.round(220 * r.getDisplayMetrics().density);
        return Math.max(min, prefs.getInt("winMin", 0)) + 2; // For rounding.
    }

    /** The width of the map card, in design units, that such a window needs. 0 if there is no window, or if the other parts would become too narrow. */
    private float mapNeeds() {
        float need = canDock() ? windowMin() / look.u + 25 : 0;
        return need > MAP_MOST ? 0 : need;
    }

    private void testWindow(Rect card) {
        testing = true;
        int mine = placing;
        Rect at = new Rect(card);
        at.inset(12, 12); // Android shifts a new window that would exactly cover one that is still closing, and the map comes next.
        Runnable silent = () -> { // The unit did not show it, or another app came up. Go on as before the test existed.
            testing = false;
            WindowTest.report = null;
            windowGuess = true;
            dockMapSoon();
        };
        WindowTest.report = (window, got) -> {
            handler.removeCallbacks(silent);
            testing = false;
            mapAfter = SystemClock.uptimeMillis() + 700;
            if (got == null || mine != placing || page != HOME || !started && window) { // No answer. A few times at most: this may be how the unit is.
                if (++windowStops >= 3) windowGuess = true;
                dockMapSoon();
                return;
            }
            int slack = Math.max(24, at.width() / 12);
            boolean whole = got.width() >= root.getWidth() * .95f && got.height() >= root.getHeight() * .9f;
            boolean there = Math.abs(got.left - at.left) <= slack && Math.abs(got.top - at.top) <= slack && Math.abs(got.bottom - at.bottom) <= slack;
            int right = at.left + Math.max(at.width(), windowMin());
            boolean fits = there && Math.abs(got.right - right) <= slack && right <= card.right + 14;
            if (window && there && !fits && got.width() > windowMin() && got.width() < root.getWidth() / 2) { // This unit wants windows wider still. Give it a wider card and look again.
                prefs.edit().putInt("winMin", got.width()).apply();
                build();
                return;
            }
            String r = window ? fits ? "fit" : "off" : whole ? "full" : "cover"; // Up to 2027.01.02.1125 "off" was "size", also for a window that was only a little too wide.
            Log.i("CarOps", "window test: " + r + ", asked " + at.toShortString() + ", got " + got.toShortString());
            if (!r.equals("fit") && ++windowTries < 2) { dockMapSoon(); return; } // Once more, to be sure.
            prefs.edit().putString("winTest", system() + "|" + r + "|" + boot() + "|" + spot(at) + " > " + spot(got)).apply();
            if (r.equals("fit")) dockMapSoon(); else build();
        };
        Bundle b = ActivityOptions.makeCustomAnimation(this, 0, 0).setLaunchBounds(at).toBundle();
        b.putInt("android.activity.windowingMode", FREEFORM);
        handler.postDelayed(silent, 3500);
        try {
            startActivity(new Intent(this, WindowTest.class).putExtra("color", look.dark ? 0xFF14191D : 0xFFE9EDF0).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION), b);
        } catch (RuntimeException e) {
            Log.e("CarOps", "window test", e);
            handler.removeCallbacks(silent);
            silent.run();
        }
    }

    private void stopDocking() {
        mapFails = true;
        handler.post(this::build); // Brings back the button that opens maps in full.
    }

    private boolean startMap(Intent i, Rect at) {
        Bundle b = ActivityOptions.makeCustomAnimation(this, 0, 0).setLaunchBounds(at).toBundle();
        b.putInt("android.activity.windowingMode", FREEFORM);
        try {
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), b);
            mapOut = true;
            return true;
        } catch (RuntimeException e) {
            Log.e("CarOps", "map window", e);
            stopDocking();
            return false;
        }
    }

    private static Rect onScreen(View v) {
        int[] p = new int[2];
        v.getLocationOnScreen(p);
        return new Rect(p[0], p[1], p[0] + v.getWidth(), p[1] + v.getHeight());
    }

    private void dockMapSoon() {
        handler.removeCallbacks(dockMap);
        // Once for several causes at the same time. The window keeps its first size, so wait until the unit's own bars
        // have settled; right after start-up they come late.
        long settle = SystemClock.elapsedRealtime() < 90000 ? 6000 : 600;
        // Android shifts a new window that would exactly cover one that is still closing.
        handler.postDelayed(dockMap, Math.max(mapReturns > 0 ? 1200 : 120, resizedAt + settle - SystemClock.uptimeMillis()));
    }

    /** In some themes the shortcuts open where the map lies. */
    private boolean panelOverMap() {
        return mapWell != null && onScreen(mapWell).right > root.getWidth() - px(540);
    }

    private void dockMapNow() {
        if (hunt != null || search != 0) return;
        if (parkedAt != 0) {
            long wait = parkedAt + Parked.HOLD_MS + 500 - SystemClock.uptimeMillis();
            if (wait > 0) { handler.postDelayed(dockMap, wait); return; }
            parkedAt = 0;
        }
        if (leftAt != 0) { // Another app is opening. Wait for it, and stay away while it is in front.
            long wait = leftAt + 3000 - SystemClock.uptimeMillis();
            if (wait > 0) { handler.postDelayed(dockMap, wait); return; }
            if (!top) return;
            leftAt = 0;
        }
        if (page == SPLIT) { dockSplit(); return; }
        if (testing) return;
        if (mapAfter > SystemClock.uptimeMillis()) { handler.postDelayed(dockMap, mapAfter - SystemClock.uptimeMillis()); return; }
        if (!started || asking || quick && panelOverMap() || page != HOME || mapWell == null || mapWell.getWidth() == 0 || !canDock()) return;
        Rect at = onScreen(mapWell);
        if (mapShown && at.equals(mapAt)) return;
        Intent i = getPackageManager().getLaunchIntentForPackage(mapPackage());
        if (i == null) return;
        if (windowResult() == null && !windowGuess) { testWindow(at); return; }
        place(mapPackage(), i, at, null);
        mapAt.set(at);
        mapShown = true;
        long docked = mapDockedAt = SystemClock.uptimeMillis();
        handler.postDelayed(() -> { if (mapShown && !top && mapDockedAt == docked) { mapReturns = hunts = 0; prefs.edit().putBoolean("mapStays", true).apply(); } }, 5000);
    }

    private void dockSplit() {
        if (!started || asking || dragging || mapFails || wells[0] == null || wells[0].getWidth() == 0) return;
        Rect a = onScreen(wells[0]), b = onScreen(wells[1]);
        String one = splitApp(0).component.getPackageName(), two = splitApp(1).component.getPackageName();
        if (mapShown && a.equals(wellsAt[0]) && b.equals(wellsAt[1]) && (one + two).equals(splitShown)) return;
        Intent i = getPackageManager().getLaunchIntentForPackage(one), j = getPackageManager().getLaunchIntentForPackage(two);
        if (i == null || j == null) return;
        wellsAt[0].set(a);
        wellsAt[1].set(b);
        splitShown = one + two;
        mapShown = true;
        mapDockedAt = SystemClock.uptimeMillis();
        java.util.Set<String> halves = windowed();
        if (halves.add(one) | halves.add(two)) prefs.edit().putStringSet("windowed", halves).apply();
        place(two, j, b, () -> {
            if (page != SPLIT || picking >= 0 || dragging || !mapShown) return;
            mapDockedAt = SystemClock.uptimeMillis();
            place(one, i, a, null);
        });
    }

    /** One step at a time: Android does not run a probe that already has another app above it. */
    private void place(String app, Intent i, Rect at, Runnable then) {
        int mine = placing;
        int[] first = new int[1];
        first[0] = probe(before -> {
            if (mine != placing || !startMap(i, at)) return; // The driver went to another page or app meanwhile.
            boolean sure = probes == first[0]; // No other probe in between, so the numbers are about this app.
            probe(after -> {
                lastProbe = before;
                notMaps.add(before);
                notMaps.add(after);
                if (sure) foundTask(app, before, after, at, mine);
                if (then != null && mine == placing) handler.postDelayed(then, 300); // After shrinkMap(), which brings this app to the front.
            });
        });
    }

    private int probe(IntConsumer found) {
        TaskProbe.FOUND.put(++probes, found);
        startActivity(new Intent(this, TaskProbe.class).putExtra("n", probes).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_MULTIPLE_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION));
        return probes;
    }

    /** A gap of two means that maps got a new task between the probes. */
    private void foundTask(String app, int before, int after, Rect at, int mine) {
        int task = prefs.getInt("task:" + app, 0);
        if (after - before == 2) {
            prefs.edit().putInt("task:" + app, before + 1).apply();
            shrinkMap(before + 1, at, page, mine); // Android shifts a new window that would exactly cover an older one, even one that Back is just closing.
        } else if (after - before == 1 && task > 0) {
            // It was open already, perhaps in full or in the place of another theme. The first call makes it a window, the second sets its size.
            int on = page;
            shrinkMap(task, at, on, mine);
            handler.postDelayed(() -> shrinkMap(task, at, on, mine), 250);
        } else if (after - before == 1 && page == HOME && !mapLost && drive.speed <= 5) { // Other apps show for a moment: not on the road.
            handler.postDelayed(() -> { // Should it be open in full, then it covers us by now and huntMap() is at work.
                if (mine == placing && page == HOME && started && hunt == null && mapTask() == 0) findMap(before, at, mine);
            }, 1200);
        }
    }

    /**
     * The map is a window already, but CarOps was installed again or its data cleared, so its number is lost and it would keep the place of an
     * older theme. Asks each of the latest tasks to fill the screen, which other apps do anyway. One that takes the front from us exists, and if
     * the map then covers us, it is the map.
     */
    private void findMap(int before, Rect at, int mine) {
        Intent map = getPackageManager().getLaunchIntentForPackage(mapPackage());
        if (map == null) return;
        int my = search = ++searches;
        mapShown = false;
        mapDockedAt = 0;
        java.util.ArrayDeque<Integer> left = new java.util.ArrayDeque<>();
        for (int n = before - 1; n > 0 && left.size() < 40; n--) if (n != getTaskId() && n != getTaskId() - 1 && !notMaps.contains(n)) left.add(n);
        inFront(my, mine, 15, () -> tryMap(left, map, at, my, mine));
    }

    /** Not when the driver went on to something else. */
    private boolean searching(int my, int mine) {
        if (search == my && mine != placing) search = 0;
        return search == my;
    }

    private void tryMap(java.util.ArrayDeque<Integer> left, Intent map, Rect at, int my, int mine) {
        if (!searching(my, mine)) return;
        if (left.isEmpty()) { mapFound(0, at); return; }
        int n = left.poll();
        Rect all = onScreen(stage);
        moveTask(n, all, FULL);
        handler.postDelayed(() -> {
            if (!searching(my, mine)) return;
            if (top) { tryMap(left, map, at, my, mine); return; }
            inFront(my, mine, 15, () -> {
                try {
                    startActivity(new Intent(map).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION)); // As it is now: with a size, Android 14 would make it a window again.
                } catch (RuntimeException e) { search = 0; return; }
                covered(my, mine, 20, yes -> {
                    if (yes) mapFound(n, at); else inFront(my, mine, 15, () -> tryMap(left, map, at, my, mine));
                });
            });
        }, 120);
    }

    private void mapFound(int task, Rect at) {
        search = 0;
        if (task > 0) prefs.edit().putInt("task:" + mapPackage(), task).apply();
        mapLost = task == 0; // Its X still helps: the next map gets a number.
        Log.i("CarOps", "map task " + task);
        if (task > 0) moveTask(task, at); // Lets us see the light again: onStart() puts it in its card.
        else dockMapSoon();
    }

    /** Brings us to the front, then goes on. */
    private void inFront(int my, int mine, int tries, Runnable then) {
        if (!searching(my, mine)) return;
        if (top && started) { then.run(); return; }
        if (tries == 0) { search = 0; return; } // Another app wants to be there.
        if (tries % 5 == 0) comeToFront();
        handler.postDelayed(() -> inFront(my, mine, tries - 1, then), 100);
    }

    private void covered(int my, int mine, int tries, java.util.function.Consumer<Boolean> then) {
        if (!searching(my, mine)) return;
        if (!started || tries == 0) { then.accept(!started); return; }
        handler.postDelayed(() -> covered(my, mine, tries - 1, then), 100);
    }

    /**
     * Something else opened maps, for example the unit itself when the car started, so its task has a number we do not know and it covers us.
     * Android tells nobody that number. But it can only be one of the latest, a wrong one does nothing, and with the right one maps becomes
     * a window, which lets us see the light again: onStart().
     */
    private void huntMap() {
        if (++hunts > 2) { stopDocking(); return; }
        java.util.Set<Integer> known = new java.util.HashSet<>(notMaps);
        known.add(getTaskId());
        known.add(getTaskId() - 1); // Android 11 has a number for the group around a task too, and Home would come up.
        for (java.util.Map.Entry<String, ?> e : prefs.getAll().entrySet())
            if (e.getKey().startsWith("task:") && !e.getKey().equals("task:" + mapPackage()) && e.getValue() instanceof Integer) known.add((Integer) e.getValue());
        java.util.ArrayDeque<Integer> left = new java.util.ArrayDeque<>();
        for (int n = lastProbe - 1; n > 0 && left.size() < 40; n--) if (!known.contains(n)) left.add(n);
        Rect at = new Rect(mapAt);
        int mine = placing;
        hunt = new Runnable() {
            @Override public void run() {
                if (mine != placing) { hunt = null; return; } // The driver opened something.
                if (left.isEmpty()) { hunt = null; stopDocking(); return; }
                notMaps.add(hunted = left.poll());
                moveTask(hunted, at);
                handler.postDelayed(this, 150); // A hit shows after about 50 ms.
            }
        };
        hunt.run();
    }

    /** We can be seen again: the last number was right, unless the driver pressed Home. */
    private void huntEnds() {
        handler.removeCallbacks(hunt);
        int task = hunted;
        handler.postDelayed(() -> {
            hunt = null;
            if (started && !top) notMaps.remove(task);
            if (started && !top) prefs.edit().putInt("task:" + mapPackage(), task).apply();
            dockMapSoon();
        }, 300);
    }

    private int mapTask() { return prefs.getInt("task:" + mapPackage(), 0); }

    private void shrinkMap(int task, Rect at, int on, int mine) {
        if (mine != placing || page != on || on != HOME && on != SPLIT || on == SPLIT && (picking >= 0 || dragging || !at.equals(wellsAt[0]) && !at.equals(wellsAt[1]))) return;
        moveTask(task, at);
    }

    private void moveTask(int task, Rect at) { moveTask(task, at, FREEFORM); }

    private void moveTask(int task, Rect at, int mode) {
        Bundle b = ActivityOptions.makeBasic().setLaunchBounds(at).toBundle();
        b.putInt("android.activity.windowingMode", mode);
        try { getSystemService(ActivityManager.class).moveTaskToFront(task, 0, b); } catch (RuntimeException e) { Log.e("CarOps", "map size", e); }
    }

    /** Other pages use the whole screen, so bring our own window above the map. */
    private void coverMap() {
        placing++;
        if (!mapShown && !mapOut) return;
        mapShown = mapOut = false;
        mapDockedAt = 0;
        comeToFront();
        handler.postDelayed(() -> { if (started && !top && leftAt == 0 && page != HOME && page != SPLIT) comeToFront(); }, 700); // The map came up all the same.
    }

    private void comeToFront() {
        startActivity(new Intent(this, MainActivity.class).putExtra("stay", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    /** Prefers the unit maker's settings app, which has the car options, over plain Android settings. */
    private void openCarSettings() {
        Intent unit = new Intent("com.spd.action.settingui"); // The Q11's own settings app.
        if (getPackageManager().resolveActivity(unit, 0) != null) { open(unit); return; }
        for (App a : apps) {
            String s = a.label.toLowerCase(Locale.ROOT);
            if ((s.contains("setting") || s.contains("ตั้งค่า")) && !a.component.getPackageName().equals("com.android.settings")) { launch(a.component); return; }
        }
        open(new Intent(Settings.ACTION_SETTINGS));
    }

    private Intent appDetails() { return new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)); }

    private void askLocation() {
        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, ASK_LOCATION);
    }

    private void say(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }

    // ---- Wallpaper photo ----

    private File photoFile() { return new File(getFilesDir(), "wallpaper.jpg"); }

    private void pickPhoto() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK_PHOTO);
        } catch (RuntimeException e) { say(Lang.t("เครื่องนี้ไม่มีแอปเลือกรูป", "This unit has no app for choosing photos")); }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        if (code == ASK_HOME) {
            homeAsked = !isHome(); // The next try opens Android's own list instead.
            checkGuide();
        }
        if (code != PICK_PHOTO || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        worker.execute(() -> {
            try {
                Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), uri), (d, info, s) -> {
                    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    float k = Math.max(2000f / info.getSize().getWidth(), 1200f / info.getSize().getHeight());
                    if (k < 1) d.setTargetSize(Math.max(1, Math.round(info.getSize().getWidth() * k)), Math.max(1, Math.round(info.getSize().getHeight() * k)));
                });
                try (FileOutputStream out = new FileOutputStream(photoFile())) { b.compress(Bitmap.CompressFormat.JPEG, 92, out); }
                runOnUiThread(() -> { photo = b; set("bg", "photo"); });
            } catch (Exception e) { runOnUiThread(() -> say(Lang.t("เปิดรูปนี้ไม่ได้", "Can't open this photo"))); }
        });
    }

    // ---- Live values ----

    private void showTime() {
        if (clock == null) return;
        Date now = new Date();
        clock.setText(new SimpleDateFormat("HH:mm", Locale.US).format(now));
        String day = new SimpleDateFormat("EEEE", Lang.locale()).format(now), number = new SimpleDateFormat(monthShort ? "d MMM" : "d MMMM", Lang.locale()).format(now);
        boolean known = dateWeather && System.currentTimeMillis() - prefs.getLong("wxTime", 0) < Weather.KEEP_MS;
        String air = known ? prefs.getInt("wxTemp", 0) + "° " + Weather.text(prefs.getInt("wxCode", 3)) : "";
        String line = dateLine && dateShort ? day + " " + number + (known ? ", " + prefs.getInt("wxTemp", 0) + "°" : "") : dateLine ? day + Lang.t("ที่ ", ", ") + number + (known ? "\n" + air : "") : day + "\n" + number + (known ? "\n" + air : "");
        date.setText(dateDust && Dust.known(prefs) ? TextUtils.concat(line, dateLine && !dateShort && known ? "     " : "\n", dust()) : line);
    }

    private void showCar() {
        odoMoved();
        fillFacts();
        if (gauge == null) return;
        int meter = prefs.getInt("meter", 0);
        String km = Lang.t(" กม.", " km");
        if (car.trip < 0) gauge.setCar(car.average, null, null);
        else if (meter == 1) gauge.setCar(car.average, distance(prefs.getFloat("tripB", 0) / 1000), Lang.t("ทริป B", "Trip B") + km);
        else if (meter == 2) gauge.setCar(car.average, odo() == 0 ? "--" : String.valueOf(odo()), "ODO" + km);
        else gauge.setCar(car.average, distance(car.trip), Lang.t("ทริป A", "Trip A") + km);
    }

    private static String distance(float km) { return String.format(Locale.US, km < 1000 ? "%.1f" : "%.0f", km); }

    /** The car does not send trip B or the odometer, so CarOps keeps both and the driver can correct them. */
    private boolean editMeter() {
        int meter = prefs.getInt("meter", 0);
        if (meter == 1) askNumber(Lang.t("ทริป B (กม.) ใส่ 0 เพื่อเริ่มใหม่", "Trip B (km), 0 to start again"), Math.round(prefs.getFloat("tripB", 0) / 1000),
                n -> { prefs.edit().putFloat("tripB", n * 1000f).apply(); showCar(); });
        else if (meter == 2) askNumber(Lang.t("เลขไมล์ตอนนี้ (กม.)", "Current odometer (km)"), odo(), this::setOdo);
        else say(Lang.t("ทริป A มาจากรถ รีเซ็ตได้ที่หน้าปัดรถ", "Trip A comes from the car. Reset it on the dashboard."));
        return true;
    }

    private void showSpeed() {
        odoMoved();
        feed();
        refreshTrip();
        int v = drive.speed;
        if (splitSpeed != null) {
            splitSpeed.setText((v < 0 ? "--" : String.valueOf(v)) + Lang.t(" กม./ชม.", " km/h"));
            splitSpeed.setTextColor(prefs.getBoolean("alert", true) && v > prefs.getInt("limit", 90) ? 0xFFE5484D : look.ink);
        }
        if (gauge == null) return;
        gauge.setSpeed(v, prefs.getBoolean("alert", true) && v > prefs.getInt("limit", 90));
        backdrop.setSpeed(prefs.getBoolean("glow", true) ? Math.min(1, Math.max(0, v) / (float) GaugeView.MAX) : 0);
        boolean moving = !Float.isNaN(drive.bearing);
        if (compass != null) compass.set(drive.facing, moving);
        if (arrow != null) arrow.setRotation(moving ? drive.bearing : 0);
        if (heading != null) heading.setText(moving ? Lang.t("มุ่งหน้าทิศ", "Heading ") + CompassView.name(drive.bearing) : mapWaits() ? Lang.t("แสดงตรงนี้หลังรีสตาร์ทจอ", "Shows here after a restart") : Lang.t("แตะเพื่อเปิด", "Tap to open"));
        if (drive.where() != null && (needWeather() || needDust())) refreshWeather();
    }

    private boolean weatherKnown() { return System.currentTimeMillis() - prefs.getLong("wxTime", 0) < Weather.KEEP_MS; }

    private void showWeather() {
        if (wxTemp == null) return;
        wxDust.setVisibility(Dust.known(prefs) ? View.VISIBLE : View.GONE);
        if (Dust.known(prefs)) wxDust.setText(dust());
        boolean ok = weatherKnown();
        int code = prefs.getInt("wxCode", 3);
        wxIcon.setImageDrawable(tinted(ok ? Weather.icon(code) : R.drawable.ic_cloud, look.ink));
        wxTemp.setText(ok ? prefs.getInt("wxTemp", 0) + "°" : "--");
        wxText.setText(ok ? Weather.text(code) : drive.allowed() ? Lang.t("รอข้อมูลอากาศ", "Waiting for weather") : Lang.t("ยังไม่ได้เปิดตำแหน่ง", "Location is off"));
        wxRange.setText(ok ? prefs.getInt("wxMin", 0) + Lang.t("° ถึง ", "° to ") + prefs.getInt("wxMax", 0) + "°" : Lang.t("แตะเพื่อดูว่าติดอะไร", "Tap to see why"));
    }

    /** The dot has the colour of the level, the words stay readable on every background. */
    private CharSequence dust() {
        android.text.SpannableString s = new android.text.SpannableString("● PM2.5 " + Dust.value(prefs));
        s.setSpan(new android.text.style.ForegroundColorSpan(Dust.colour(prefs)), 0, 1, 0);
        return s;
    }

    private void tellDust() {
        if (Dust.known(prefs)) say("PM2.5 " + Dust.value(prefs) + Lang.t(" มคก./ลบ.ม. เฉลี่ย 24 ชม. ", " µg/m³, 24-hour average. ") + Dust.text(prefs) + "\n" + Dust.source(prefs));
    }

    private long lastTry = -60_000;

    private boolean needWeather() { return prefs.getBoolean("wx", true) && !Weather.fresh(prefs, drive.where()); }

    private boolean needDust() { return prefs.getBoolean("pm", true) && !Dust.fresh(prefs, drive.where()); }

    private void refreshWeather() {
        if (fetching || drive.where() == null || !needWeather() && !needDust()
                || SystemClock.elapsedRealtime() - lastTry < 60_000) { showWeather(); return; }
        fetching = true;
        lastTry = SystemClock.elapsedRealtime();
        android.location.Location at = drive.where();
        boolean weather = needWeather(), dust = needDust();
        worker.execute(() -> {
            if (weather) try { Weather.fetch(prefs, at); } catch (Exception e) { android.util.Log.w("CarOps", "weather", e); }
            if (dust) try { Dust.fetch(prefs, at); } catch (Exception e) { android.util.Log.w("CarOps", "dust", e); }
            runOnUiThread(() -> { fetching = false; showWeather(); if (look != null) { showTime(); feed(); } });
        });
    }

    private void changeVolume(int how) {
        if (how != AudioManager.ADJUST_TOGGLE_MUTE && audio.isStreamMute(AudioManager.STREAM_MUSIC)) {
            audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0);
        }
        audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, how, 0);
        showVolume();
    }

    private void showVolume() {
        if (volume == null) return;
        boolean off = audio.isStreamMute(AudioManager.STREAM_MUSIC);
        int v = audio.getStreamVolume(AudioManager.STREAM_MUSIC), max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        volume.setText(off ? Lang.t("ปิด", "Off") : String.valueOf(v));
        volume.setContentDescription(off ? Lang.t("ปิดเสียงอยู่", "Muted") : Lang.t("ระดับเสียง ", "Volume ") + v + Lang.t(" จาก ", " of ") + max);
        volumeBar.set(off ? 0 : v / (float) max);
        mute.setImageDrawable(tinted(off ? R.drawable.ic_mute : R.drawable.ic_vol, off ? 0xFF07243C : 0xFFFFFFFF));
        mute.setBackground(ripple(off ? 0xFFFFFFFF : 0x29FFFFFF, 32));
        mute.setContentDescription(off ? Lang.t("เปิดเสียง", "Unmute") : Lang.t("ปิดเสียง", "Mute"));
    }

    // ---- Music ----

    private void connectMedia() {
        ComponentName me = new ComponentName(this, MediaAccessService.class);
        try {
            if (!listening) {
                sessions.addOnActiveSessionsChangedListener(sessionListener, me);
                listening = true;
            }
            useSession(sessions.getActiveSessions(me));
        } catch (SecurityException e) { listening = false; setController(null); }
    }

    private void useSession(List<MediaController> list) {
        MediaController best = null;
        if (list != null) for (MediaController c : list) if (fromPlayer(c) && (best == null || playing(c) && !playing(best))) best = c;
        setController(best);
    }

    /** On the Q11 the music, Bluetooth and radio screens play through a separate package. */
    private boolean fromPlayer(MediaController c) {
        String id = musicId(), from = c.getPackageName();
        if (id.equals(AUTO)) return true;
        String app = id.substring(0, id.indexOf('/'));
        return from.equals(app) || from.equals(engine(app));
    }

    private static String engine(String app) { return app.equals("com.spd.spdmedia") ? "com.spd.media" : app.equals("com.spd.bt") ? "com.android.bluetooth" : app.equals("com.spd.spdradio") ? "com.spd.radio" : app; }

    /** The package that should play: the chosen app, or else the one that played last. Empty when neither is known. */
    private String player() {
        String id = musicId();
        return id.equals(AUTO) ? prefs.getString("lastPlayer", "") : engine(id.substring(0, id.indexOf('/')));
    }

    private String playerName() {
        App chosen = find(musicId());
        if (chosen != null) return chosen.label;
        for (App a : apps) if (engine(a.component.getPackageName()).equals(player())) return a.label;
        return "";
    }

    private String musicStart() {
        String name = playerName();
        if (name.isEmpty()) return Lang.t("เล่นเพลงสักครั้งก่อน CarOps จะจำแอปนั้นไว้", "Play some music once, and CarOps remembers the app");
        if (!starter.can(player())) return name + Lang.t(" เล่นเองเบื้องหลังไม่ได้", " cannot start in the background");
        return name + Lang.t(" เล่นต่อในการ์ดเพลง ไม่เปิดหน้าแอป", " goes on in the music card. Its own screen stays closed");
    }

    /** The car has started. The music goes on in its card, and nothing covers Home. */
    private void playOn() {
        musicDue = false;
        if (starter.busy() || !prefs.getBoolean("playStart", false) || !listening || player().isEmpty() || !starter.can(player())) return;
        starter.play(player(), true, plays -> showMedia());
        showMedia();
    }

    private void setController(MediaController c) {
        if (media != null) media.unregisterCallback(mediaCallback);
        media = c;
        if (media != null) media.registerCallback(mediaCallback);
        showMedia();
    }

    private static boolean playing(MediaController c) {
        PlaybackState s = c == null ? null : c.getPlaybackState();
        return s != null && s.getState() == PlaybackState.STATE_PLAYING;
    }

    private void control(int what) {
        if (starter.busy()) { starter.stop(); showMedia(); if (what == 0) return; }
        if (media == null && what == 0 && listening && !player().isEmpty() && starter.can(player())) {
            String name = playerName();
            starter.play(player(), false, plays -> { showMedia(); if (!plays && started) say(name + Lang.t(" ยังไม่เล่น แตะชื่อเพลงเพื่อเปิดแอป", " does not play yet. Tap its name to open it")); });
            showMedia();
            return;
        }
        if (media == null) { openPlayer(); return; }
        MediaController.TransportControls t = media.getTransportControls();
        if (what < 0) t.skipToPrevious();
        else if (what > 0) t.skipToNext();
        else if (playing(media)) t.pause();
        else t.play();
    }

    private void openPlayer() {
        if (!listening) { askMusic(); return; }
        App chosen = find(musicId());
        if (chosen != null) { launch(chosen.component); return; }
        Intent i = media == null ? null : getPackageManager().getLaunchIntentForPackage(media.getPackageName());
        if (i != null) { open(i); return; }
        for (App a : apps) if (a.line == R.drawable.ic_music) { launch(a.component); return; }
        go(APPS);
    }

    private void showMedia() {
        if (song == null) return;
        MediaMetadata m = media == null ? null : media.getMetadata();
        String name = m == null ? null : m.getString(MediaMetadata.METADATA_KEY_TITLE);
        String by = m == null ? null : m.getString(MediaMetadata.METADATA_KEY_ARTIST);
        App chosen = find(musicId());
        song.setText(!listening ? Lang.t("เปิดปุ่มควบคุมเพลง", "Turn on music control") : !TextUtils.isEmpty(name) ? name : chosen != null ? chosen.label : Lang.t("ยังไม่ได้เล่นเพลง", "Nothing playing"));
        artist.setText(starter.busy() && !playing(media) ? Lang.t("กำลังเริ่มเล่นเพลง", "Starting the music") : !listening ? Lang.t("แตะเพื่อให้สิทธิ์", "Tap to allow") : TextUtils.isEmpty(by) ? Lang.t("แตะเพื่อเปิดแอปเพลง", "Tap to open music") : by);
        Bitmap b = m == null ? null : m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (b == null && m != null) b = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art != null) { if (b != null) art.setImageBitmap(b); else if (thumb("album") != null) art.setImageBitmap(thumb("album")); else art.setImageResource(R.drawable.scene_wave_dark); }
        scene.playing = playing(media);
        if (scene.playing && !media.getPackageName().equals(prefs.getString("lastPlayer", ""))) prefs.edit().putString("lastPlayer", media.getPackageName()).apply();
        play.setImageDrawable(tinted(playing(media) ? R.drawable.ic_pause : R.drawable.ic_play, playInk));
        showProgress();
    }

    private void showProgress() {
        if (songBar == null) return;
        MediaMetadata m = media == null ? null : media.getMetadata();
        PlaybackState s = media == null ? null : media.getPlaybackState();
        long total = m == null ? 0 : m.getLong(MediaMetadata.METADATA_KEY_DURATION);
        if (s == null || total <= 0) { songBar.set(0); return; }
        float at = s.getPosition();
        if (playing(media)) at += (SystemClock.elapsedRealtime() - s.getLastPositionUpdateTime()) * s.getPlaybackSpeed();
        songBar.set(at / total);
    }

    // ---- Building blocks ----

    private int px(float v) { return look.px(v); }

    private LinearLayout box(boolean vertical) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(vertical ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        l.setBaselineAligned(false);
        return l;
    }

    /** Sizes in design units; -1 fills, -2 wraps, 0 with a weight shares what is left. */
    private LinearLayout.LayoutParams size(int w, int h, float weight) {
        return new LinearLayout.LayoutParams(w > 0 ? px(w) : w, h > 0 ? px(h) : h, weight);
    }

    private void gap(LinearLayout l, int units) { l.addView(new Space(this), new LinearLayout.LayoutParams(px(units), px(units))); }

    private TextView text(String s, float size, int color, boolean strong) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(0, look.u * size);
        t.setTextColor(color);
        t.setTypeface(Look.face(this, strong));
        t.setSingleLine();
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setIncludeFontPadding(false);
        return t;
    }

    private GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(px(radius));
        return g;
    }

    private Drawable ripple(int color, float radius) {
        return new RippleDrawable(ColorStateList.valueOf(look.dark ? 0x40FFFFFF : 0x30000000), color == 0 ? null : round(color, radius), round(0xFFFFFFFF, radius));
    }

    private void press(View v, int color, float radius, View.OnClickListener l) {
        v.setBackground(ripple(color, radius));
        v.setOnClickListener(l);
    }

    private boolean metal() { return prefs.getString("icons", "metal").equals("metal"); }

    /** An app or menu symbol in the chosen set. On the accent colour the line version is used, as the lit part would vanish. */
    private Drawable symbol(int line, int color) {
        return color == look.onAccent || !metal() ? getDrawable(line) : metalIcon(line);
    }

    private Drawable metalIcon(int line) {
        int id = getResources().getIdentifier("metal_" + getResources().getResourceEntryName(line).substring(3) + (look.dark ? "_dark" : "_light"), "drawable", getPackageName());
        return getDrawable(id == 0 ? line : id);
    }

    /** Chooses between the metal and the line symbols by showing both. */
    private View iconChoice() {
        LinearLayout l = box(false);
        String now = prefs.getString("icons", "metal");
        for (String set : new String[]{"metal", "line"}) {
            boolean on = set.equals(now);
            LinearLayout b = box(false);
            b.setGravity(Gravity.CENTER);
            for (int res : new int[]{R.drawable.ic_car, R.drawable.ic_music, R.drawable.ic_settings}) {
                ImageView v = new ImageView(this);
                v.setImageDrawable(set.equals("metal") ? metalIcon(res) : tinted(res, look.ink));
                LinearLayout.LayoutParams lp = size(36, 36, 0);
                lp.setMargins(px(7), 0, px(7), 0);
                b.addView(v, lp);
            }
            GradientDrawable back = round(look.soft, 24);
            if (on) back.setStroke(px(3), look.accent);
            b.setBackground(back);
            b.setSelected(on);
            b.setContentDescription(set.equals("metal") ? Lang.t("ไอคอนโลหะ", "Metal icons") : Lang.t("ไอคอนลายเส้น", "Line icons"));
            b.setOnClickListener(v -> set("icons", set));
            if (l.getChildCount() > 0) gap(l, 12);
            l.addView(b, size(186, 66, 0));
        }
        return l;
    }

    private Drawable tinted(int res, int color) {
        Drawable d = getDrawable(res).mutate();
        d.setTint(color);
        return d;
    }

    private ImageView icon(int res, int color) {
        ImageView v = new ImageView(this);
        v.setImageDrawable(tinted(res, color));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);
        return v;
    }

    private ImageView round(int res, String label, int size, int iconSize, int bg, int color, View.OnClickListener l) {
        ImageView v = icon(res, color);
        int pad = px((size - iconSize) / 2f);
        v.setPadding(pad, pad, pad, pad);
        v.setContentDescription(label);
        press(v, bg, size / 2f, l);
        return v;
    }

    private TextView pill(String s, int bg, int color, View.OnClickListener l) {
        TextView t = text(s, 21, color, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(28), 0, px(28), 0);
        press(t, bg, bg == look.accent || bg == 0 ? 24 : 34, l);
        return t;
    }

    private View cell(Drawable d, boolean tint, String name, int iconSize, int textSize, int color) {
        LinearLayout l = box(true);
        l.setGravity(Gravity.CENTER);
        l.setPadding(px(4), 0, px(4), 0);
        ImageView v = new ImageView(this);
        if (tint && !(d instanceof BitmapDrawable)) { d = d.mutate(); d.setTint(color); }
        v.setImageDrawable(d);
        l.addView(v, size(iconSize, iconSize, 0));
        TextView t = text(name, textSize, color, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, px(iconSize > 50 ? 10 : 5), 0, 0);
        l.addView(t, size(-1, -2, 0));
        l.setContentDescription(name);
        return l;
    }

    private LinearLayout header(LinearLayout sheet, String title) {
        LinearLayout h = box(false);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.addView(text(title, 34, look.ink, true), size(0, -2, 1));
        TextView close = text(Lang.t("ปิด", "Close"), 22, look.ink, false);
        close.setGravity(Gravity.CENTER);
        backdrop.applyGlass(close, 34, 0);
        close.setOnClickListener(v -> go(HOME));
        h.addView(close, size(120, 68, 0));
        sheet.addView(h, size(-1, 68, 0));
        gap(sheet, 20);
        return h;
    }

    private View scroll(View v) {
        ScrollView s = new ScrollView(this);
        s.setVerticalFadingEdgeEnabled(true);
        s.addView(v, new FrameLayout.LayoutParams(-1, -2));
        scroller = s;
        return s;
    }

    private LinearLayout segmentBox() {
        LinearLayout l = box(false);
        l.setPadding(px(5), px(5), px(5), px(5));
        l.setBackground(round(look.soft, 33));
        return l;
    }

    private void segment(LinearLayout l, String name, boolean on, boolean stretch, View.OnClickListener act) {
        TextView t = text(name, 20, on ? look.onAccent : look.ink, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(stretch ? 4 : 26), 0, px(stretch ? 4 : 26), 0);
        t.setSelected(on);
        press(t, on ? look.accent : 0, 28, act);
        l.addView(t, stretch ? size(0, -1, 1) : size(-2, -1, 0));
    }

    /** options: value, label, value, label... saved under key. */
    private LinearLayout segments(String key, String fallback, boolean stretch, String... options) {
        LinearLayout l = segmentBox();
        String now = prefs.getString(key, fallback);
        for (int i = 0; i < options.length; i += 2) {
            String value = options[i];
            segment(l, options[i + 1], value.equals(now), stretch, v -> set(key, value));
        }
        return l;
    }

    private View toggle(String key) { return toggle(key, true); }

    private View toggle(String key, boolean normal) {
        boolean on = prefs.getBoolean(key, normal);
        FrameLayout f = new FrameLayout(this);
        f.setPadding(px(6), px(6), px(6), px(6));
        press(f, on ? look.accent : look.soft, 30, v -> set(key, !on));
        View knob = new View(this);
        knob.setBackground(round(0xFFFFFFFF, 24));
        f.addView(knob, new FrameLayout.LayoutParams(px(48), px(48), (on ? Gravity.END : Gravity.START) | Gravity.CENTER_VERTICAL));
        if (Build.VERSION.SDK_INT >= 30) f.setStateDescription(on ? Lang.t("เปิด", "On") : Lang.t("ปิด", "Off"));
        return f;
    }

    private View stepper(String value, int width, View.OnClickListener type, IntConsumer by) {
        LinearLayout l = box(false);
        l.setGravity(Gravity.CENTER_VERTICAL);
        l.addView(round(R.drawable.ic_minus, Lang.t("ลด", "Decrease"), 58, 28, look.soft, look.ink, v -> by.accept(-1)), size(58, 58, 0));
        gap(l, 8);
        TextView t = text(value, 22, look.ink, true);
        t.setGravity(Gravity.CENTER);
        if (type != null) press(t, 0, 20, type);
        l.addView(t, size(width, 58, 0));
        gap(l, 8);
        l.addView(round(R.drawable.ic_plus, Lang.t("เพิ่ม", "Increase"), 58, 28, look.soft, look.ink, v -> by.accept(1)), size(58, 58, 0));
        return l;
    }

    private View sliderRow(String name, View slider) {
        LinearLayout r = box(false);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.addView(text(name, 20, look.ink, false), size(150, -2, 0));
        slider.setContentDescription(name);
        r.addView(slider, size(0, -1, 1));
        return r;
    }

    private SeekBar slider(int max, int value, IntConsumer moved) {
        SeekBar s = new SeekBar(this);
        GradientDrawable track = round(look.soft, 4), done = round(look.accent, 4);
        LayerDrawable bar = new LayerDrawable(new Drawable[]{track, new ClipDrawable(done, Gravity.START, ClipDrawable.HORIZONTAL)});
        bar.setId(0, android.R.id.background);
        bar.setId(1, android.R.id.progress);
        for (int i = 0; i < 2; i++) { bar.setLayerHeight(i, px(8)); bar.setLayerGravity(i, Gravity.CENTER_VERTICAL | Gravity.FILL_HORIZONTAL); }
        s.setProgressDrawable(bar);
        GradientDrawable thumb = round(look.accent, 22);
        thumb.setStroke(px(4), 0xFFFFFFFF);
        thumb.setSize(px(44), px(44));
        s.setThumb(thumb);
        s.setThumbOffset(0);
        s.setSplitTrack(false);
        s.setPadding(0, 0, 0, 0);
        s.setBackground(null);
        s.setMax(max);
        s.setProgress(value);
        s.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar b, int v, boolean user) { if (user) moved.accept(v); }
            @Override public void onStartTrackingTouch(SeekBar b) {}
            @Override public void onStopTrackingTouch(SeekBar b) {}
        });
        return s;
    }

    private View glassSlider() {
        return slider(10, look.glassLevel, v -> {
            look.glassLevel = v;
            prefs.edit().putInt("glass", v).apply();
            backdrop.refresh();
        });
    }

    private boolean canBright() { return Settings.System.canWrite(this); }

    private View brightness() {
        int now = Settings.System.getInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, 200);
        SeekBar s = slider(245, Math.max(0, Math.min(245, now - 10)), v -> { // Never below 10, so the screen cannot go black.
            if (!canBright()) return;
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
            Settings.System.putInt(getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, v + 10);
        });
        if (!canBright()) s.setOnTouchListener((v, e) -> {
            if (e.getAction() == android.view.MotionEvent.ACTION_UP) open(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
            return true;
        });
        return s;
    }

    /** A thin rounded progress line. */
    private final class Bar extends View {
        private final android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final int track, color;
        private float share;

        Bar(int track, int color) { super(MainActivity.this); this.track = track; this.color = color; }

        void set(float v) {
            v = Math.max(0, Math.min(1, v));
            if (v != share) { share = v; invalidate(); }
        }

        @Override protected void onDraw(android.graphics.Canvas c) {
            float h = getHeight(), r = h / 2;
            p.setColor(track);
            c.drawRoundRect(0, 0, getWidth(), h, r, r, p);
            if (share <= 0) return;
            p.setColor(color);
            c.drawRoundRect(0, 0, Math.max(h, getWidth() * share), h, r, r, p);
        }
    }
}
