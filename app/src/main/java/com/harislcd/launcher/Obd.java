package com.harislcd.launcher;

import android.Manifest;
import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.io.Closeable;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.LinkedBlockingQueue;

/**
 * The link to an ELM327 OBD adapter in the car's diagnostic port, for the Engine page and the home screen. One
 * background thread connects (Bluetooth SPP to a paired adapter, or TCP to a Wi-Fi adapter), sets the adapter up
 * (Elm.init) and then reads the readings the car reports over and over, fast ones every round and slow ones every
 * fifth; when the link drops it tries again, waiting longer each time (2 s up to 30 s). Readings older than 10 s
 * count as not there (NaN), so a lost link never leaves a stale number on the screen.
 *
 * Prefs (file "carlcd"): obd_kind = "bt" / "wifi" (none = no adapter chosen), obd_bt = the paired adapter's
 * address (never logged), obd_host = "host:port" of a Wi-Fi adapter, obd_auto = connect when asked to start
 * (false after Disconnect on the Engine page).
 */
final class Obd {
    private Obd() {}

    static final int OFF = 0, CONNECTING = 1, CONNECTED = 2, NO_ADAPTER = 3, ERROR = 4;
    static final String DEFAULT_HOST = "192.168.0.10:35000";
    private static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private static final long STALE_MS = 10_000;
    private static final String[] FAST = {"rpm", "speed", "throttle", "load", "maf", "map", "timing"};
    private static final String[] SLOW = {"coolant", "iat", "stft", "ltft", "fuel", "ambient", "volts"};

    interface Codes { void done(List<String> stored, List<String> pending, String error); }

    interface Done { void done(boolean ok, String error); }

    private interface Job { void run(Elm elm) throws IOException; void fail(String why); }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ConcurrentHashMap<String, double[]> VALUES = new ConcurrentHashMap<>();   // {value, time}
    private static final ConcurrentHashMap<String, Double> MAX = new ConcurrentHashMap<>();
    private static final Set<String> REPORTED = ConcurrentHashMap.newKeySet();
    private static final LinkedBlockingQueue<Job> JOBS = new LinkedBlockingQueue<>();
    private static volatile int state = OFF, generation;
    private static volatile String text = "Off", adapter = "";
    private static volatile Closeable conn;
    private static volatile Context app;   // the application context only (start() takes it from any Context)

    // ---------------------------------------------------------------- prefs

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("carlcd", Context.MODE_PRIVATE); }

    static String kind(Context c) {
        String k = prefs(c).getString("obd_kind", "");
        return "bt".equals(k) || "wifi".equals(k) ? k : "";
    }

    static String btAddress(Context c) { return prefs(c).getString("obd_bt", ""); }

    static String host(Context c) { return prefs(c).getString("obd_host", DEFAULT_HOST); }

    static boolean chosen(Context c) {
        String k = kind(c);
        return k.equals("wifi") || (k.equals("bt") && !btAddress(c).isEmpty());
    }

    static void chooseBluetooth(Context c, String address) {
        prefs(c).edit().putString("obd_kind", "bt").putString("obd_bt", address).apply();
        Diag.log("obd", "adapter chosen: bluetooth");
    }

    /** Returns false if hostPort is not "host:port" (or just a host, then port 35000). */
    static boolean chooseWifi(Context c, String hostPort) {
        if (parse(hostPort) == null) return false;
        prefs(c).edit().putString("obd_kind", "wifi").putString("obd_host", hostPort.trim()).apply();
        Diag.log("obd", "adapter chosen: wifi");
        return true;
    }

    static void setAuto(Context c, boolean on) { prefs(c).edit().putBoolean("obd_auto", on).apply(); }

    static boolean auto(Context c) { return prefs(c).getBoolean("obd_auto", true); }

    static Object[] parse(String hostPort) {
        if (hostPort == null) return null;
        String s = hostPort.trim();
        if (s.isEmpty() || s.contains(" ") || s.contains("/")) return null;
        int port = 35000;
        int k = s.lastIndexOf(':');
        if (k >= 0) {
            try { port = Integer.parseInt(s.substring(k + 1)); } catch (NumberFormatException e) { return null; }
            s = s.substring(0, k);
        }
        if (s.isEmpty() || port < 1 || port > 65535) return null;
        return new Object[]{s, port};
    }

    /** The unit's Bluetooth as Android sees it, or null (no adapter: the unit may use its own vendor module). */
    static BluetoothAdapter bluetooth(Context c) {
        try {
            BluetoothManager m = (BluetoothManager) c.getSystemService(Context.BLUETOOTH_SERVICE);
            return m == null ? null : m.getAdapter();
        } catch (Exception e) { return null; }
    }

    static boolean btPermission(Context c) {
        return Build.VERSION.SDK_INT < 31 || c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED;
    }

    /** Paired devices as {name, address}; null when Android has no Bluetooth to offer or no permission. */
    static List<String[]> bonded(Context c) {
        BluetoothAdapter ad = bluetooth(c);
        if (ad == null || !btPermission(c)) return null;
        List<String[]> out = new ArrayList<>();
        try {
            Set<BluetoothDevice> set = ad.getBondedDevices();
            if (set != null) for (BluetoothDevice d : set) {
                String n = d.getName();
                out.add(new String[]{n == null || n.isEmpty() ? d.getAddress() : n, d.getAddress()});
            }
        } catch (SecurityException e) { return null; }
        return out;
    }

    /** Does the name look like an OBD adapter (OBDII, ELM327, V-LINK, Vgate ...). */
    static boolean looksObd(String name) {
        String n = name == null ? "" : name.toUpperCase(Locale.US);
        return n.contains("OBD") || n.contains("ELM") || n.contains("V-LINK") || n.contains("VLINK") || n.contains("VGATE")
                || n.contains("ICAR") || n.contains("KONNWEI") || n.contains("VEEPEAK");
    }

    // ---------------------------------------------------------------- API

    /** Connects (in the background) if an adapter is chosen and not already running. */
    static synchronized void start(Context c) {
        app = c.getApplicationContext();
        if (running) return;
        if (!chosen(app)) { set(generation, NO_ADAPTER, "No adapter chosen"); return; }
        if (!auto(app)) { set(generation, OFF, "Disconnected"); return; }
        final int gen = ++generation;
        MAX.clear();
        running = true;
        Thread t = new Thread(() -> loop(gen), "obd");
        t.setDaemon(true);
        t.start();
    }

    private static volatile boolean running;

    /** Stops the thread and closes the link. */
    static synchronized void stop() {
        generation++;
        running = false;
        closeConn();
        VALUES.clear();
        REPORTED.clear();
        failJobs("Disconnected");
        set(generation, OFF, "Disconnected");
        Diag.log("obd", "stop");
    }

    /** Stop, then start with the prefs as they are now (after choosing another adapter). */
    static synchronized void restart(Context c) {
        stop();
        start(c);
    }

    static int state() { return state; }

    /** The state in words: "Connected · ELM327 v1.5", "Connecting…", an error, "No adapter chosen" ... */
    static String stateText() { return text; }

    static boolean connected() { return state == CONNECTED; }

    /** The latest reading (rpm, speed, coolant, load, throttle, iat, map, maf, stft, ltft, timing, fuel, ambient, volts), or NaN. */
    static double value(String key) {
        double[] v = VALUES.get(key);
        if (v == null || System.currentTimeMillis() - (long) v[1] > STALE_MS) return Double.NaN;
        return v[0];
    }

    /** The highest reading since the link started, or NaN. */
    static double max(String key) {
        Double d = MAX.get(key);
        return d == null ? Double.NaN : d;
    }

    /** Does the car report this reading (known once connected). */
    static boolean reads(String key) { return REPORTED.contains(key); }

    /** Stored and pending trouble codes; the answer comes on the main thread. */
    static void readCodes(Codes cb) {
        if (state != CONNECTED) { MAIN.post(() -> cb.done(null, null, "Not connected to the adapter")); return; }
        JOBS.add(new Job() {
            @Override public void run(Elm elm) throws IOException {
                List<String> stored = elm.codes(3), pending = elm.codes(7);
                Diag.log("obd", "codes: stored " + stored + ", pending " + pending);
                MAIN.post(() -> cb.done(stored, pending, null));
            }
            @Override public void fail(String why) { MAIN.post(() -> cb.done(null, null, why)); }
        });
    }

    /** Mode 04: clears the codes (and turns the check-engine lamp off). The Engine page allows it only at speed 0. */
    static void clearCodes(Done cb) {
        if (state != CONNECTED) { MAIN.post(() -> cb.done(false, "Not connected to the adapter")); return; }
        JOBS.add(new Job() {
            @Override public void run(Elm elm) throws IOException {
                boolean ok = elm.clear();
                Diag.log("obd", "clear codes: " + (ok ? "done" : "refused"));
                MAIN.post(() -> cb.done(ok, ok ? null : "The car did not accept the clear"));
            }
            @Override public void fail(String why) { MAIN.post(() -> cb.done(false, why)); }
        });
    }

    // ---------------------------------------------------------------- the thread

    private static boolean alive(int gen) { return gen == generation; }

    private static void set(int gen, int s, String t) {
        if (!alive(gen)) return;
        state = s;
        text = t;
        Diag.logChange("obd", "state " + t);
    }

    private static void loop(int gen) {
        long wait = 2000;
        while (alive(gen)) {
            set(gen, CONNECTING, "Connecting…");
            String why;
            Closeable[] mine = new Closeable[1];
            try {
                Elm elm = new Elm(open(gen, mine));
                if (!alive(gen)) break;
                set(gen, CONNECTING, "Talking to the car…");
                adapter = elm.init();
                REPORTED.clear();
                for (String k : Elm.KEYS) if (elm.reports(k)) REPORTED.add(k);
                Diag.log("obd", "connected: " + adapter + ", protocol " + elm.protocol() + ", reports " + REPORTED);
                set(gen, CONNECTED, "Connected · " + adapter);
                wait = 2000;
                poll(gen, elm);
                why = "Connection lost";
            } catch (Elm.NoCar e) {
                why = e.getMessage();
            } catch (SecurityException e) {
                why = "Bluetooth permission is needed";
            } catch (IOException e) {
                why = e.getMessage() == null || e instanceof SocketTimeoutException ? "The adapter does not answer" : e.getMessage();
                Diag.log("obd", "link: " + e.getClass().getSimpleName());
            } catch (Exception e) {
                why = "Error: " + e.getClass().getSimpleName();
                Diag.err("obd", "loop", e);
            }
            closeQuietly(mine[0]);
            if (!alive(gen)) break;          // stop() has cleared everything; a new thread may be running already
            if (conn == mine[0]) conn = null;
            VALUES.clear();
            REPORTED.clear();
            failJobs(why);
            set(gen, ERROR, why + " · trying again in " + (wait / 1000) + " s");
            try { Thread.sleep(wait); } catch (InterruptedException e) { break; }
            wait = Math.min(30_000, wait * 2);
        }
    }

    private static void poll(int gen, Elm elm) throws IOException {
        int round = 0, misses = 0;
        while (alive(gen)) {
            Job j;
            while ((j = JOBS.poll()) != null) {
                try { j.run(elm); }
                catch (Elm.NoCar e) { j.fail(e.getMessage()); throw e; }
                catch (IOException e) { j.fail("The adapter did not answer"); if (!(e instanceof SocketTimeoutException)) throw e; }
            }
            boolean any = false;
            for (int pass = 0; pass < 2; pass++) {
                if (pass == 1 && round % 5 != 0) break;
                for (String k : pass == 0 ? FAST : SLOW) {
                    if (!alive(gen)) return;
                    if (!REPORTED.contains(k)) continue;
                    try {
                        double v = elm.read(k);
                        any = true;
                        if (!Double.isNaN(v)) {
                            VALUES.put(k, new double[]{v, System.currentTimeMillis()});
                            Double m = MAX.get(k);
                            if (m == null || v > m) MAX.put(k, v);
                        }
                    } catch (SocketTimeoutException e) {
                        if (++misses >= 4) throw new IOException("The adapter stopped answering");
                    }
                }
            }
            if (any) misses = 0;
            round++;
            try { Thread.sleep(40); } catch (InterruptedException e) { return; }
        }
    }

    /** Opens the socket; mine[0] holds it so only this thread closes it (stop() closes it through conn). */
    private static Elm.Link open(int gen, Closeable[] mine) throws IOException {
        Context c = app;
        if (kind(c).equals("wifi")) {
            Object[] hp = parse(host(c));
            if (hp == null) throw new IOException("The Wi-Fi adapter's address is not valid");
            Socket s = new Socket();
            mine[0] = s;
            conn = s;
            try { s.connect(new InetSocketAddress((String) hp[0], (Integer) hp[1]), 6000); }
            catch (IOException e) { throw new IOException("No Wi-Fi adapter at that address: is the unit on its Wi-Fi?"); }
            s.setTcpNoDelay(true);
            Diag.log("obd", "wifi socket open");
            return new Elm.StreamLink(s.getInputStream(), s.getOutputStream());
        }
        BluetoothAdapter ad = bluetooth(c);
        if (ad == null) throw new IOException("Android cannot see this unit's Bluetooth: use a Wi-Fi adapter");
        if (!btPermission(c)) throw new IOException("Bluetooth permission is needed");
        if (!ad.isEnabled()) throw new IOException("Bluetooth is off");
        String addr = btAddress(c);
        if (!BluetoothAdapter.checkBluetoothAddress(addr)) throw new IOException("Choose the adapter again");
        BluetoothDevice dev = ad.getRemoteDevice(addr);
        // a running device search slows a connect down; on Android 12+ that needs BLUETOOTH_SCAN, which we do not ask for
        if (Build.VERSION.SDK_INT < 31) cancelDiscovery(ad);
        BluetoothSocket s = null;
        IOException last = null;
        for (int way = 0; way < 3 && alive(gen); way++) {
            try {
                if (way == 0) s = dev.createRfcommSocketToServiceRecord(SPP);
                else if (way == 1) s = dev.createInsecureRfcommSocketToServiceRecord(SPP);
                else s = (BluetoothSocket) dev.getClass().getMethod("createRfcommSocket", int.class).invoke(dev, 1);   // many clones answer only on channel 1
                mine[0] = s;
                conn = s;
                s.connect();
                Diag.log("obd", "bluetooth socket open (way " + way + ")");
                return new Elm.StreamLink(s.getInputStream(), s.getOutputStream());
            } catch (IOException e) {
                last = e;
                closeQuietly(s);
            } catch (ReflectiveOperationException e) {
                closeQuietly(s);
            }
        }
        Diag.log("obd", "bluetooth connect failed" + (last == null ? "" : ": " + last.getClass().getSimpleName()));
        throw new IOException("The Bluetooth adapter does not connect: is it plugged in and the car on?");
    }

    @SuppressLint("MissingPermission")
    private static void cancelDiscovery(BluetoothAdapter ad) {
        try { ad.cancelDiscovery(); } catch (SecurityException ignored) { }
    }

    private static void closeConn() {
        Closeable c = conn;
        conn = null;
        closeQuietly(c);
    }

    private static void closeQuietly(Closeable c) {
        if (c == null) return;
        try { c.close(); } catch (Exception ignored) { }
    }

    private static void failJobs(String why) {
        Job j;
        while ((j = JOBS.poll()) != null) j.fail(why);
    }

    /** The keys in display order, only those the car reports. */
    static List<String> reportedKeys() {
        List<String> out = new ArrayList<>();
        for (String k : Elm.KEYS) if (REPORTED.contains(k)) out.add(k);
        return Collections.unmodifiableList(out);
    }
}
