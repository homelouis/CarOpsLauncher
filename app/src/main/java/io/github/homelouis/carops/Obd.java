package io.github.homelouis.carops;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Temperatures, voltage and odometer from an ELM327 adapter in the car's OBD2 socket. It only asks: services 01 and 22 read, and nothing here writes
 * to the car or clears a code. Without an adapter chosen by the driver nothing runs.
 */
final class Obd {
    static final int OFF = 0, CONNECTING = 1, SILENT = 2, ON = 3, FAILED = 4;
    static final int NONE = Integer.MIN_VALUE;
    private static final String TAG = "CarOpsObd";
    private static final UUID SERIAL = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    /**
     * Gearbox fluid on Hondas with 29-bit addresses: module, question, and which byte of the answer is the temperature + 40. The first comes with
     * recorded answers from a 2016 Civic, the others from related cars. Source: github.com/OBDb/Honda-Civic
     */
    private static final String[][] GEAR = {{"DA1EF1", "222301", "26"}, {"DA1EF1", "222201", "26"}, {"DA1DF1", "222201", "26"}};
    private static final String[] ODO = {"DA10F1", "222660", "43"};

    private final Context context;
    private final SharedPreferences prefs;
    private final Runnable changed, measured;
    private final Handler main = new Handler(Looper.getMainLooper());
    private volatile boolean active;
    private volatile Thread thread;
    private volatile Closeable link;
    private InputStream in;
    private OutputStream out;
    private String header = "";
    private int silences;

    volatile int state = OFF;
    /** Degrees Celsius and kilometres, or NONE. */
    volatile int coolant = NONE, gear = NONE, odo = NONE, rpm = NONE;
    /** Stored engine codes, or NONE. The warning light has its own flag. */
    volatile int codes = NONE;
    volatile boolean light;
    /** Below zero means unknown. */
    volatile float volts = -1;

    // ---- Choosing an adapter ----

    final List<BluetoothDevice> found = new ArrayList<>();
    boolean searching;
    private boolean listens;
    private int pins;
    private final BroadcastReceiver radio = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) {
            BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            String a = i.getAction();
            if (BluetoothAdapter.ACTION_DISCOVERY_FINISHED.equals(a)) { searching = false; changed.run(); }
            else if (BluetoothDevice.ACTION_PAIRING_REQUEST.equals(a)) pair(d, i);
            else if (d != null && name(d) != null && !found.contains(d)) { found.add(d); sort(); changed.run(); }
        }

        /** These adapters all use one of two codes. If neither fits, the unit asks the driver as usual. */
        private void pair(BluetoothDevice d, Intent i) {
            if (d == null || !d.getAddress().equals(address()) || pins > 1 || i.getIntExtra(BluetoothDevice.EXTRA_PAIRING_VARIANT, -1) != BluetoothDevice.PAIRING_VARIANT_PIN) return;
            try {
                if (d.setPin((pins++ == 0 ? "1234" : "0000").getBytes(StandardCharsets.UTF_8))) abortBroadcast();
            } catch (RuntimeException e) { Log.w(TAG, "pin", e); }
        }
    };

    Obd(Context context, SharedPreferences prefs, Runnable changed, Runnable measured) {
        this.context = context;
        this.prefs = prefs;
        this.changed = changed;
        this.measured = measured;
    }

    String address() { return prefs.getString("obd", ""); }
    boolean chosen() { return !address().isEmpty(); }
    private BluetoothAdapter bluetooth() { BluetoothManager m = context.getSystemService(BluetoothManager.class); return m == null ? null : m.getAdapter(); }
    boolean hasBluetooth() { return bluetooth() != null; }
    boolean bluetoothOn() { return bluetooth() != null && bluetooth().isEnabled(); }

    /** From Android 12 on Bluetooth has permissions of its own. */
    String[] missing() {
        if (Build.VERSION.SDK_INT < 31) return allowed(Manifest.permission.ACCESS_FINE_LOCATION) ? new String[0] : new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION};
        return allowed(Manifest.permission.BLUETOOTH_SCAN) && allowed(Manifest.permission.BLUETOOTH_CONNECT) ? new String[0] : new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT};
    }

    private boolean allowed(String p) { return context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED; }

    static String name(BluetoothDevice d) {
        try { return d.getName(); } catch (SecurityException e) { return null; }
    }

    static boolean likely(BluetoothDevice d) {
        String n = String.valueOf(name(d)).toLowerCase(Locale.ROOT);
        return n.contains("obd") || n.contains("elm") || n.contains("vlink") || n.contains("v-link") || n.contains("viecar");
    }

    private void sort() { found.sort((a, b) -> Boolean.compare(likely(b), likely(a))); }

    void search() {
        BluetoothAdapter b = bluetooth();
        if (b == null || !b.isEnabled() || missing().length > 0) return;
        listen(true);
        found.clear();
        try {
            for (BluetoothDevice d : b.getBondedDevices()) if (name(d) != null) found.add(d);
            sort();
            if (b.isDiscovering()) b.cancelDiscovery();
            searching = b.startDiscovery();
        } catch (SecurityException e) { searching = false; }
        changed.run();
    }

    void endSearch() {
        try { if (searching && bluetooth() != null) bluetooth().cancelDiscovery(); } catch (SecurityException e) { Log.w(TAG, "search", e); }
        searching = false;
    }

    private void listen(boolean on) {
        if (on == listens) return;
        listens = on;
        if (!on) { context.unregisterReceiver(radio); return; }
        IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothDevice.ACTION_NAME_CHANGED);
        f.addAction(BluetoothAdapter.ACTION_DISCOVERY_FINISHED);
        f.addAction(BluetoothDevice.ACTION_PAIRING_REQUEST);
        f.setPriority(IntentFilter.SYSTEM_HIGH_PRIORITY - 1); // Before the unit's own question.
        context.registerReceiver(radio, f);
    }

    void choose(BluetoothDevice d) {
        endSearch();
        close();
        pins = 0;
        prefs.edit().putString("obd", d.getAddress()).putString("obdName", String.valueOf(name(d))).apply();
        listen(true);
        start();
        changed.run();
    }

    void forget() {
        close();
        prefs.edit().remove("obd").remove("obdName").apply();
        changed.run();
    }

    // ---- Life cycle, on the main thread ----

    void start() {
        active = true;
        if (thread != null || !chosen()) return;
        Thread t = new Thread(this::run, "obd");
        thread = t;
        t.start();
    }

    /** Another app is in front: keep the connection, but leave the car alone. */
    void stop() { active = false; endSearch(); }

    void close() {
        active = false;
        Thread t = thread;
        thread = null;
        if (t != null) t.interrupt();
        hangUp();
        state = OFF;
        clear();
    }

    void destroy() { endSearch(); close(); listen(false); }

    private void clear() { coolant = gear = odo = rpm = codes = NONE; light = false; volts = -1; }
    /** Something to show on the home screen. */
    boolean known() { return coolant != NONE || gear != NONE || rpm != NONE; }
    private boolean mine() { return thread == Thread.currentThread(); }
    private void to(int s) { if (mine() && state != s) { state = s; main.post(changed); } }

    // ---- The conversation, on its own thread ----

    private void run() {
        int tries = 0;
        to(CONNECTING);
        while (mine()) {
            try {
                while (mine() && !active) Thread.sleep(300);
                connect();
                tries = 0;
                talk();
            } catch (InterruptedException e) {
                return;
            } catch (IOException | RuntimeException e) {
                Log.w(TAG, "link: " + e.getMessage());
            }
            if (!mine()) return;
            hangUp();
            clear();
            // Calling all the time would take radio time from the phone and the music.
            to(++tries >= 3 ? FAILED : CONNECTING);
            main.post(measured);
            try { Thread.sleep(Math.min(60_000, 3000L << Math.min(tries, 5))); } catch (InterruptedException e) { return; }
        }
    }

    private void hangUp() {
        Closeable l = link;
        link = null;
        if (l != null) try { l.close(); } catch (IOException e) { Log.w(TAG, "close", e); }
    }

    private void connect() throws IOException {
        String a = address();
        if (a.startsWith("tcp:")) { // Adapters with Wi-Fi speak the same language. Not offered on screen yet.
            Socket s = new Socket();
            link = s;
            s.connect(new InetSocketAddress(a.substring(4, a.lastIndexOf(':')), Integer.parseInt(a.substring(a.lastIndexOf(':') + 1))), 5000);
            in = s.getInputStream();
            out = s.getOutputStream();
            return;
        }
        BluetoothAdapter b = bluetooth();
        if (b == null || !b.isEnabled()) throw new IOException("Bluetooth is off");
        try {
            BluetoothDevice d = b.getRemoteDevice(a);
            if (b.isDiscovering()) b.cancelDiscovery();
            IOException last = null;
            for (int way = 0; way < 3 && mine(); way++) {
                BluetoothSocket s = null;
                try {
                    // Cheap adapters often fail one of these: some do not list their serial port at all, but it is always channel 1.
                    s = way == 0 ? d.createRfcommSocketToServiceRecord(SERIAL) : way == 1 ? d.createInsecureRfcommSocketToServiceRecord(SERIAL)
                            : (BluetoothSocket) BluetoothDevice.class.getMethod("createRfcommSocket", int.class).invoke(d, 1);
                    link = s;
                    s.connect();
                    in = s.getInputStream();
                    out = s.getOutputStream();
                    Log.i(TAG, "connected, way " + way);
                    return;
                } catch (IOException e) {
                    last = e;
                    try { if (s != null) s.close(); } catch (IOException ignored) { Log.w(TAG, "close"); }
                } catch (ReflectiveOperationException e) { Log.w(TAG, "channel 1", e); }
            }
            throw last == null ? new IOException("no way in") : last;
        } catch (SecurityException e) { throw new IOException("not allowed"); }
    }

    private void talk() throws IOException, InterruptedException {
        header = "";
        silences = 0;
        send("ATZ", 4000);
        for (String s : new String[]{"ATE0", "ATL0", "ATS0", "ATH0", "ATSP0"}) send(s, 2000);
        Log.i(TAG, "adapter " + send("ATI", 2000));
        volts();
        String first = send("0100", 15_000);
        while (mine() && data(first, "4100") == null) { // The engine is off, or the adapter does not know this car.
            to(SILENT);
            volts();
            main.post(measured);
            pause(8000);
            first = send("0100", 15_000);
        }
        String protocol = send("ATDPN", 2000).replace("A", "");
        boolean long29 = protocol.equals("7");
        Log.i(TAG, "protocol " + protocol + ", 0100 " + flat(first));
        if (long29) send("ATST64", 2000); // Up to 0.4 s for the long answers of the gearbox.
        String all = long29 ? "DB33F1" : "";
        if (long29) for (String[] q : new String[][]{GEAR[0], GEAR[1], GEAR[2], ODO, {"DA60F1", "227022"}}) Log.i(TAG, q[0] + " " + q[1] + " " + flat(ask(q[0], q[1]))); // Once, to see what this car knows.
        to(ON);
        int way = 0, misses = 0;
        boolean works = false;
        long warmAt = 0, minuteAt = 0, voltsAt = 0;
        while (mine()) {
            while (mine() && !active) Thread.sleep(300);
            long now = SystemClock.elapsedRealtime();
            byte[] d = data(ask(all, "010C"), "410C"); // The only one that changes fast, so it is asked in every round.
            rpm = d == null || d.length < 2 ? NONE : ((d[0] & 255) << 8 | d[1] & 255) / 4;
            boolean warm = warmAt == 0 || now - warmAt > 2000, minute = minuteAt == 0 || now - minuteAt > 60_000;
            if (warm) {
                warmAt = now;
                d = data(ask(all, "0105"), "4105");
                coolant = d == null || d.length < 1 ? NONE : (d[0] & 255) - 40;
            }
            if (warm && long29 && way < GEAR.length) {
                int t = temperature(ask(GEAR[way][0], GEAR[way][1]), GEAR[way]);
                gear = t;
                if (t != NONE) works = true;
                else if (!works && coolant != NONE && ++misses >= 3) // Not while the engine is off, when nothing answers.
                    { way++; misses = 0; }
            }
            if (minute) {
                minuteAt = now;
                d = data(ask(all, "0101"), "4101");
                codes = d == null || d.length < 1 ? NONE : d[0] & 127;
                light = codes != NONE && (d[0] & 128) != 0;
                int km = long29 ? kilometres(ask(ODO[0], ODO[1])) : NONE;
                if (km != NONE) odo = km;
            }
            if (voltsAt == 0 || now - voltsAt > 5000) { voltsAt = now; volts(); }
            boolean silent = coolant == NONE && gear == NONE && rpm == NONE;
            to(silent ? SILENT : ON);
            main.post(measured);
            pause(silent ? 3000 : 150);
        }
    }

    private void pause(long ms) throws InterruptedException { Thread.sleep(ms); }

    private void volts() throws IOException, InterruptedException {
        try {
            float v = Float.parseFloat(send("ATRV", 2000).replaceAll("[^0-9.]", ""));
            volts = v > 5 && v < 30 ? v : -1;
        } catch (NumberFormatException e) { volts = -1; }
    }

    private String ask(String to, String what) throws IOException, InterruptedException {
        if (!to.isEmpty() && !to.equals(header)) {
            send("ATSH" + to, 2000);
            header = to;
        }
        return send(what, 5000);
    }

    /** One line out, and everything up to the prompt back. A Bluetooth stream has no time limit of its own. */
    private String send(String line, long most) throws IOException, InterruptedException {
        while (in.available() > 0) if (in.read() < 0) throw new IOException("closed"); // Left over from an answer that came too late.
        out.write((line + "\r").getBytes(StandardCharsets.US_ASCII));
        out.flush();
        StringBuilder s = new StringBuilder();
        long end = SystemClock.elapsedRealtime() + most;
        while (SystemClock.elapsedRealtime() < end) {
            if (!mine()) throw new InterruptedException();
            if (in.available() == 0) { Thread.sleep(8); continue; }
            int c = in.read();
            if (c < 0) throw new IOException("closed");
            if (c == '>') { silences = 0; return s.toString().trim(); }
            if (c != 0) s.append((char) c);
        }
        if (++silences >= 3) throw new IOException("no answer to " + line);
        return s.toString().trim();
    }

    private static String flat(String s) { return s.replaceAll("\\s+", " "); }

    // ---- Reading the answers ----

    /**
     * The bytes after the given start, or null. A short answer is one line. A long one is its length in hex, then numbered lines: "027", "0:6223019E48AF", "1:20...".
     */
    static byte[] data(String answer, String start) {
        StringBuilder joined = new StringBuilder();
        int length = -1;
        for (String raw : answer.split("[\\r\\n]+")) {
            String l = raw.replace(" ", "").toUpperCase(Locale.ROOT);
            int colon = l.indexOf(':');
            if (colon == 1) joined.append(l.substring(2));
            else if (l.matches("[0-9A-F]{3}")) length = Integer.parseInt(l, 16);
            else if (l.startsWith(start) && l.matches("([0-9A-F]{2})+")) return bytes(l.substring(start.length()));
        }
        String all = joined.toString();
        if (!all.startsWith(start) || !all.matches("([0-9A-F]{2})+") || length < 0 || all.length() < length * 2) return null; // A line went missing: every byte after it would be wrong.
        return bytes(all.substring(start.length(), length * 2));
    }

    private static byte[] bytes(String hex) {
        byte[] b = new byte[hex.length() / 2];
        for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        return b;
    }

    static int temperature(String answer, String[] question) {
        byte[] d = data(answer, "62" + question[1].substring(2));
        int at = Integer.parseInt(question[2]);
        if (d == null || d.length <= at) return NONE;
        int t = (d[at] & 255) - 40;
        return t > -40 && t <= 180 ? t : NONE; // 0 and 255 are what a missing sensor sends.
    }

    static int kilometres(String answer) {
        byte[] d = data(answer, "622660");
        int at = Integer.parseInt(ODO[2]);
        if (d == null || d.length < at + 3) return NONE;
        int km = (d[at] & 255) << 16 | (d[at + 1] & 255) << 8 | d[at + 2] & 255;
        return km > 0 && km < 2_000_000 ? km : NONE;
    }
}
