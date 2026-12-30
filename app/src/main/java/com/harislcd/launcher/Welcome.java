package com.harislcd.launcher;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.graphics.PixelFormat;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 2.31: the welcome when the car starts and the goodbye when it is switched off (see WelcomeView for what they show).
 *
 * When is "the car starts"? The unit has no ignition signal for apps, so: the app starting in the first minutes after
 * the unit boots, or the screen coming on after it was off for a while (units that sleep with the ignition instead of
 * shutting down). Prefs: `welcome` (on), `welcome_gap` (minutes the car must have been off: 0 = every start),
 * `welcome_sound` (voice / chime / own / none), `user_name` (kept on the unit only, never logged).
 *
 * And "switched off"? Android's shutdown notice, and any setting of the unit whose name says ACC (the ignition line)
 * going to 0: every such setting is listed in the diary at start, so a report shows what this unit has. The goodbye
 * needs a unit that stays on a few seconds after the key. Prefs: `goodbye` (on).
 *
 * The sounds play over the music without pausing it (no audio focus is asked for).
 */
final class Welcome {
    private Welcome() {}

    private static final Handler ui = new Handler(Looper.getMainLooper());
    private static boolean pending;                 // a welcome is owed: shown as soon as it can be
    private static long pendingAt;                  // elapsedRealtime when it was owed (a stale one is dropped)
    private static final long STALE_MS = 5 * 60_000L;
    private static String why = "";
    private static long screenOffAt = -1;           // elapsedRealtime when the screen went off
    private static View overlay;                    // the overlay window's view, when shown over another app
    private static View inActivity;                 // or the view laid over the home screen
    private static TextToSpeech tts;
    private static boolean ttsReady, ttsFailed;
    private static MediaPlayer mp;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("carlcd", Context.MODE_PRIVATE); }

    static boolean on(Context c) { return prefs(c).getBoolean("welcome", true); }
    static boolean goodbyeOn(Context c) { return prefs(c).getBoolean("goodbye", true); }
    static String name(Context c) { return prefs(c).getString("user_name", ""); }
    static String sound(Context c) { return prefs(c).getString("welcome_sound", "voice"); }
    static int gap(Context c) { return prefs(c).getInt("welcome_gap", 0); }
    static File ownSound(Context c) { return new File(c.getFilesDir(), "welcome_sound"); }

    // ---------- when ----------

    /** From App.onCreate: a boot is a start; listen for the screen and for switch-off. */
    static void init(Context app) {
        // the unit loses power with the ignition, so "how long was the car off" is the time since the app last said it
        // was alive (written every minute while the screen is on)
        if (SystemClock.elapsedRealtime() < 4 * 60_000L) {
            long off = offFor(app, "alive_at");
            if (off < 0 || off >= gap(app) * 60_000L) owe(app, "unit started");
            else Diag.log("welcome", "unit started, but the car was off only " + off / 60_000L + " min");
        }
        heartbeat(app);
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_SHUTDOWN);
        app.registerReceiver(new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent i) {
                String a = i.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(a)) {
                    screenOffAt = SystemClock.elapsedRealtime();
                    stamp(c, "alive_at");
                } else if (Intent.ACTION_SCREEN_ON.equals(a)) {
                    long off = screenOffAt < 0 ? 0 : SystemClock.elapsedRealtime() - screenOffAt;
                    screenOffAt = -1;
                    if (off >= Math.max(60_000L, gap(c) * 60_000L)) owe(c, "screen on after " + off / 60_000L + " min");
                } else if (Intent.ACTION_SHUTDOWN.equals(a)) {
                    Diag.log("welcome", "unit shutting down");
                    prefs(c).edit().putLong("alive_at", System.currentTimeMillis()).commit();
                    goodbye(c, "shutdown");
                }
            }
        }, f);
        watchAcc(app);
        if (BuildConfig.DEBUG) {
            // tests only: adb shell am broadcast -a com.harislcd.launcher.TEST_WELCOME --es what welcome|goodbye
            app.registerReceiver(new BroadcastReceiver() {
                @Override public void onReceive(Context c, Intent i) {
                    if ("goodbye".equals(i.getStringExtra("what"))) goodbye(c, "test"); else owe(c, "test");
                }
            }, new IntentFilter("com.harislcd.launcher.TEST_WELCOME"));
        }
    }

    /** Writes the time (wall clock: it must outlast a power cut) under a key. */
    private static void stamp(Context c, String key) { prefs(c).edit().putLong(key, System.currentTimeMillis()).apply(); }

    /** How long ago a stamp was written (ms), or -1 if never (or the clock was set back). */
    private static long offFor(Context c, String key) {
        long at = prefs(c).getLong(key, 0);
        long d = System.currentTimeMillis() - at;
        return at <= 0 || d < 0 ? -1 : d;
    }

    private static void heartbeat(Context c) {
        ui.postDelayed(new Runnable() {
            @Override public void run() {
                if (screenOffAt < 0) stamp(c, "alive_at");
                ui.postDelayed(this, 60_000L);
            }
        }, 0);
    }

    private static void owe(Context c, String reason) {
        if (!on(c)) return;
        pending = true;
        pendingAt = SystemClock.elapsedRealtime();
        why = reason;
        Diag.log("welcome", "owed: " + reason);
        if (MainActivity.front != null && !showing()) { show(MainActivity.front, WelcomeView.WELCOME); return; }
        // over whatever app is in front, if allowed; else the home screen shows it when it comes up
        ui.postDelayed(() -> {
            if (!pending || showing()) return;
            if (MainActivity.front != null) show(MainActivity.front, WelcomeView.WELCOME);
            else if (canOverlay(c)) showOverlay(c, WelcomeView.WELCOME);
        }, 2500);
    }

    /** From the home screen's onResume: show a welcome that is owed. */
    static void maybeShow(Activity a) {
        if (!pending || inActivity != null || overlay != null) return;
        if (!on(a)) { pending = false; return; }
        if (SystemClock.elapsedRealtime() - pendingAt > STALE_MS) {      // the car started a while ago: too late to greet
            pending = false;
            Diag.log("welcome", "owed welcome dropped (the home screen came up too late)");
            return;
        }
        show(a, WelcomeView.WELCOME);
    }

    static boolean showing() { return inActivity != null || overlay != null; }

    // ---------- switch-off: the unit's ACC settings ----------

    private static final List<String[]> accKeys = new ArrayList<>();      // {table, name}

    /** Lists the settings whose names say ACC, logs them, and watches them for a change to "off". */
    private static void watchAcc(Context c) {
        String[][] tables = {{"system", Settings.System.CONTENT_URI.toString()}, {"global", Settings.Global.CONTENT_URI.toString()},
                {"secure", Settings.Secure.CONTENT_URI.toString()}};
        StringBuilder found = new StringBuilder();
        for (String[] t : tables) {
            try (android.database.Cursor cur = c.getContentResolver().query(Uri.parse(t[1]), new String[]{"name", "value"}, null, null, null)) {
                if (cur == null) continue;
                while (cur.moveToNext()) {
                    String n = cur.getString(0);
                    if (n == null || !accName(n)) continue;
                    accKeys.add(new String[]{t[0], n});
                    found.append(' ').append(t[0]).append('/').append(n).append('=').append(cur.getString(1));
                }
            } catch (Exception e) { /* some tables refuse to be listed */ }
        }
        Diag.log("welcome", found.length() == 0 ? "no ACC setting on this unit" : "ACC settings:" + found);
        for (String[] k : accKeys) {
            Uri u = k[0].equals("system") ? Settings.System.getUriFor(k[1]) : k[0].equals("global") ? Settings.Global.getUriFor(k[1]) : Settings.Secure.getUriFor(k[1]);
            c.getContentResolver().registerContentObserver(u, false, new ContentObserver(ui) {
                @Override public void onChange(boolean selfChange) {
                    String v = read(c, k);
                    Diag.log("welcome", k[0] + "/" + k[1] + " is now " + v);
                    if (v != null && (v.equals("0") || v.equalsIgnoreCase("off") || v.equalsIgnoreCase("false"))) {
                        stamp(c, "acc_off_at");
                        goodbye(c, k[1]);
                    } else if (v != null && (v.equals("1") || v.equalsIgnoreCase("on") || v.equalsIgnoreCase("true"))) {
                        long off = offFor(c, "acc_off_at");
                        if (off < 0 || off >= gap(c) * 60_000L) owe(c, k[1] + " on");
                        else Diag.log("welcome", "key on again after " + off / 60_000L + " min: no welcome");
                    }
                }
            });
        }
    }

    /** "acc", "acc_state", "accon", "acc_status"... but not accessibility, accelerometer, account, accent, accuracy. */
    private static boolean accName(String n) {
        String l = n.toLowerCase(Locale.US);
        if (l.contains("access") || l.contains("accel") || l.contains("account") || l.contains("accent") || l.contains("accur")
                || l.contains("accept") || l.contains("accum")) return false;
        return l.matches("(^|.*[^a-z])acc([^a-z].*|on|off|state|status|power|_?det.*)?$") || l.matches("^acc.*") && l.length() <= 12;
    }

    private static String read(Context c, String[] k) {
        try {
            if (k[0].equals("system")) return Settings.System.getString(c.getContentResolver(), k[1]);
            if (k[0].equals("global")) return Settings.Global.getString(c.getContentResolver(), k[1]);
            return Settings.Secure.getString(c.getContentResolver(), k[1]);
        } catch (Exception e) { return null; }
    }

    static void goodbye(Context c, String reason) {
        if (!goodbyeOn(c)) return;
        Diag.log("welcome", "goodbye: " + reason);
        pending = false;
        if (MainActivity.front != null) show(MainActivity.front, WelcomeView.GOODBYE);
        else if (canOverlay(c)) showOverlay(c, WelcomeView.GOODBYE);
    }

    // ---------- showing ----------

    static boolean canOverlay(Context c) { return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(c); }

    /** Over the home screen (a view on top of its content). */
    static void show(Activity a, int mode) {
        hide();
        pending = false;
        WelcomeView v = new WelcomeView(a, mode, name(a), line(a, mode));
        ViewGroup decor = (ViewGroup) a.getWindow().getDecorView();
        decor.addView(v, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        v.setElevation(1000);
        v.requestFocus();
        inActivity = v;
        v.onDone(() -> {
            v.animate().alpha(0f).setDuration(250).withEndAction(() -> { decor.removeView(v); if (inActivity == v) inActivity = null; }).start();
        });
        Diag.log("welcome", (mode == WelcomeView.WELCOME ? "welcome" : "goodbye") + " shown" + (why.isEmpty() ? "" : " (" + why + ")"));
        why = "";
        play(a, mode);
    }

    /** Over another app (Android Auto, the radio...): a window of its own, with the "Display over other apps" permission. */
    static void showOverlay(Context c, int mode) {
        hide();
        pending = false;
        Context app = c.getApplicationContext();
        WindowManager wm = (WindowManager) app.getSystemService(Context.WINDOW_SERVICE);
        if (wm == null) return;
        Context themed = Scale.wrap(app);
        WelcomeView v = new WelcomeView(themed, mode, name(app), line(app, mode));
        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                Build.VERSION.SDK_INT >= 26 ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_FULLSCREEN
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT);                 // its last fade shows the app under it, not black
        try {
            wm.addView(v, lp);
        } catch (Exception e) { Diag.err("welcome", "overlay", e); return; }
        overlay = v;
        v.setOnKeyListener((x, code, e) -> { if (e.getAction() == android.view.KeyEvent.ACTION_UP) v.finish(); return true; });
        v.requestFocus();
        v.onDone(() -> v.animate().alpha(0f).setDuration(250).withEndAction(() -> {
            try { wm.removeView(v); } catch (Exception ignored) {}
            if (overlay == v) overlay = null;
        }).start());
        Diag.log("welcome", (mode == WelcomeView.WELCOME ? "welcome" : "goodbye") + " shown over another app" + (why.isEmpty() ? "" : " (" + why + ")"));
        why = "";
        play(app, mode);
    }

    static void hide() {
        if (inActivity instanceof WelcomeView) ((WelcomeView) inActivity).finish();
        if (overlay instanceof WelcomeView) ((WelcomeView) overlay).finish();
    }

    /** The small line under the greeting: the date, or the day's drive for the goodbye. */
    private static String line(Context c, int mode) {
        if (mode == WelcomeView.WELCOME)
            return new java.text.SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(new java.util.Date());
        Trip.load(c);
        long min = Trip.driveMs / 60_000L;
        double km = Trip.metres / 1000.0;
        if (min <= 0 && km < 0.1) return "See you soon";
        String t = min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min";
        return String.format(Locale.US, "Today's drive: %s  ·  %.1f km", t, km);
    }

    // ---------- the sound ----------

    static void play(Context c, int mode) {
        String s = sound(c);
        if ("none".equals(s)) return;
        if (mode == WelcomeView.GOODBYE) { chime(true); return; }
        if ("own".equals(s) && ownSound(c).length() > 0) { own(c); return; }
        if ("voice".equals(s)) { speak(c); return; }
        chime(false);
    }

    private static AudioAttributes attrs(int content) {
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(content).build();
    }

    /** "Good evening, <name>" in the unit's own voice; a chime where the unit has no voice. */
    private static void speak(Context c) {
        String n = name(c).trim();
        String words = WelcomeView.greeting() + (n.isEmpty() ? "" : ", " + n);
        if (ttsFailed) { chime(false); return; }
        if (tts != null && ttsReady) { say(words); return; }
        try {
            tts = new TextToSpeech(c.getApplicationContext(), status -> {
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true;
                    try { tts.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SPEECH)); } catch (Exception ignored) {}
                    say(words);
                } else {
                    ttsFailed = true;
                    Diag.log("welcome", "no voice on this unit, playing the chime");
                    chime(false);
                }
            });
        } catch (Exception e) { ttsFailed = true; chime(false); }
    }

    private static void say(String words) {
        ui.postDelayed(() -> {          // in time with the greeting on the screen
            try {
                int r = tts.speak(words, TextToSpeech.QUEUE_FLUSH, null, "welcome");
                if (r != TextToSpeech.SUCCESS) { Diag.log("welcome", "voice failed, chime"); chime(false); }
            } catch (Exception e) { chime(false); }
        }, 3600);
    }

    /** Whether this unit can speak (for the settings page). Calls back on the main thread. */
    static void voiceAvailable(Context c, java.util.function.Consumer<Boolean> then) {
        if (ttsReady) { then.accept(true); return; }
        if (ttsFailed) { then.accept(false); return; }
        try {
            final TextToSpeech[] t = new TextToSpeech[1];
            t[0] = new TextToSpeech(c.getApplicationContext(), status -> {
                boolean ok = status == TextToSpeech.SUCCESS;
                ui.post(() -> then.accept(ok));
                try { t[0].shutdown(); } catch (Exception ignored) {}
            });
        } catch (Exception e) { then.accept(false); }
    }

    private static void own(Context c) {
        try {
            if (mp != null) mp.release();
            mp = new MediaPlayer();
            mp.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_MUSIC));
            mp.setDataSource(ownSound(c).getAbsolutePath());
            mp.setOnCompletionListener(m -> { m.release(); if (mp == m) mp = null; });
            mp.prepare();
            mp.start();
            final MediaPlayer me = mp;
            ui.postDelayed(() -> { if (mp == me) { try { me.stop(); me.release(); } catch (Exception ignored) {} mp = null; } }, 20_000);
        } catch (Exception e) { Diag.err("welcome", "own sound", e); chime(false); }
    }

    /** Two soft bell notes made here (no sound file): rising for hello, falling for goodbye. */
    static void chime(boolean down) {
        new Thread(() -> {
            int rate = 44100;
            double[][] notes = down ? new double[][]{{880, 0}, {587.33, 0.32}} : new double[][]{{659.25, 0}, {987.77, 0.26}};
            int n = (int) (rate * 1.9);
            short[] pcm = new short[n];
            for (double[] note : notes) {
                int from = (int) (note[1] * rate);
                for (int i = from; i < n; i++) {
                    double t = (i - from) / (double) rate;
                    double env = Math.min(1, t / 0.008) * Math.exp(-t * 2.6);
                    double v = Math.sin(2 * Math.PI * note[0] * t) + 0.32 * Math.sin(2 * Math.PI * note[0] * 2.01 * t) * Math.exp(-t * 3)
                            + 0.12 * Math.sin(2 * Math.PI * note[0] * 3.02 * t) * Math.exp(-t * 6);
                    pcm[i] = (short) Math.max(-32767, Math.min(32767, pcm[i] + v * env * 7000));
                }
            }
            try {
                AudioTrack tr = new AudioTrack.Builder()
                        .setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SONIFICATION))
                        .setAudioFormat(new AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                        .setBufferSizeInBytes(n * 2).setTransferMode(AudioTrack.MODE_STATIC).build();
                tr.write(pcm, 0, n);
                tr.play();
                Thread.sleep(2100);
                tr.release();
            } catch (Exception e) { Diag.err("welcome", "chime", e); }
        }, "chime").start();
    }

    /** Copies a sound the owner picked into the app's files (the only copy kept). Seconds long, or -1. */
    static int keepOwnSound(Context c, Uri from) {
        File to = new File(c.getFilesDir(), "welcome_sound.new");     // the old sound stays until this one proves good
        try (java.io.InputStream in = c.getContentResolver().openInputStream(from); java.io.OutputStream out = new java.io.FileOutputStream(to)) {
            if (in == null) return -1;
            byte[] b = new byte[16384];
            int r, total = 0;
            while ((r = in.read(b)) > 0) { out.write(b, 0, r); total += r; if (total > 12_000_000) break; }
        } catch (Exception e) { Diag.err("welcome", "keep sound", e); to.delete(); return -1; }
        try {
            android.media.MediaMetadataRetriever m = new android.media.MediaMetadataRetriever();
            m.setDataSource(to.getAbsolutePath());
            String d = m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            m.release();
            if (d == null) { to.delete(); return -1; }
            if (!to.renameTo(ownSound(c))) { to.delete(); return -1; }
            return Math.round(Long.parseLong(d) / 1000f);
        } catch (Exception e) { to.delete(); return -1; }
    }
}
