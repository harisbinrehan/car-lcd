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
 * `welcome_sound` (voice / chime / own / none; chime, the goodbye's sound, by default since 2.37), `welcome_voice` (m1..m3 men, f1..f3 women; m1 by default, the owner in
 * 2.32: "the default audio should be of man"), `user_name` (kept on the unit only, never logged).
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
    // 2.35: one engine only; work asked for while it starts waits here (before, a second engine was started over the
    // first, the greeting went to the one not ready and was not heard, and the first was never shut down)
    private static final List<Runnable> ttsWaiting = new ArrayList<>();
    private static final List<Runnable> ttsFailWaiting = new ArrayList<>();

    /** Runs ready once the speech engine is up (now if it is), or failed if there is none. On the main thread. */
    private static void withTts(Context c, Runnable ready, Runnable failed) {
        if (ttsFailed) { ui.post(failed); return; }
        if (tts != null && ttsReady) { ui.post(ready); return; }
        ttsWaiting.add(ready);
        ttsFailWaiting.add(failed);
        if (tts != null) return;                                   // starting: it runs them when it is up
        try {
            tts = new TextToSpeech(c.getApplicationContext(), status -> ui.post(() -> {
                List<Runnable> run;
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true;
                    try { tts.setAudioAttributes(attrs(AudioAttributes.CONTENT_TYPE_SPEECH)); } catch (Exception ignored) {}
                    run = new ArrayList<>(ttsWaiting);
                } else {
                    ttsFailed = true;
                    Diag.log("welcome", "no voice on this unit, playing the chime");
                    try { tts.shutdown(); } catch (Exception ignored) {}
                    tts = null;
                    run = new ArrayList<>(ttsFailWaiting);
                }
                ttsWaiting.clear();
                ttsFailWaiting.clear();
                for (Runnable r : run) r.run();
            }));
        } catch (Exception e) {
            ttsFailed = true;
            tts = null;
            List<Runnable> run = new ArrayList<>(ttsFailWaiting);
            ttsWaiting.clear();
            ttsFailWaiting.clear();
            for (Runnable r : run) ui.post(r);
        }
    }
    private static MediaPlayer mp;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("carlcd", Context.MODE_PRIVATE); }

    static boolean on(Context c) { return prefs(c).getBoolean("welcome", true); }
    static boolean goodbyeOn(Context c) { return prefs(c).getBoolean("goodbye", true); }
    static String name(Context c) { return prefs(c).getString("user_name", ""); }
    /** 2.37, the owner: "it shouldn't have the welcome note. Instead it should have the same sound as it has on the
     *  good bye": the chime (the goodbye's two falling notes) is the default, and a spoken greeting chosen before is
     *  turned into it once (`welcome_snd37`). The spoken greeting can still be picked again in Car LCD settings. */
    static String sound(Context c) {
        SharedPreferences p = prefs(c);
        if (!p.getBoolean("welcome_snd37", false)) {
            SharedPreferences.Editor e = p.edit().putBoolean("welcome_snd37", true);
            if ("voice".equals(p.getString("welcome_sound", "chime"))) e.putString("welcome_sound", "chime");
            e.apply();
        }
        return p.getString("welcome_sound", "chime");
    }
    static int gap(Context c) { return prefs(c).getInt("welcome_gap", 0); }
    static String voice(Context c) { return prefs(c).getString("welcome_voice", "m1"); }
    static final String[] VOICE_KEYS = {"m1", "m2", "m3", "f1", "f2", "f3"};
    static final String[] VOICE_NAMES = {"Man 1", "Man 2", "Man 3", "Woman 1", "Woman 2", "Woman 3"};
    static File ownSound(Context c) { return new File(c.getFilesDir(), "welcome_sound"); }

    // ---------- the car (2.33, the owner: "Why I can't set the car name?", "the welcome logo should be customizeable.
    // Major companies ... like Toyota Suzuki Honda. By default it should be Toyota") ----------
    static final String[] MAKES = {"Toyota", "Suzuki", "Honda", "Nissan", "Daihatsu", "Mitsubishi", "Mazda", "Lexus",
            "KIA", "Hyundai", "MG", "Changan", "Haval", "Proton"};
    static String make(Context c) { String m = prefs(c).getString("car_make", "Toyota").trim(); return m.isEmpty() ? "Toyota" : m; }
    static String model(Context c) { return prefs(c).getString("car_model", "Vitz Hybrid").trim(); }
    /** The welcome's badge: the make's name in chrome letters (make), the owner's initial (initial) or their own picture (pic). */
    static String logo(Context c) {
        String l = prefs(c).getString("welcome_logo", "make");
        return "pic".equals(l) && !ownLogo(c).exists() ? "make" : l;
    }
    static File ownLogo(Context c) { return new File(c.getFilesDir(), "welcome_logo.png"); }

    /** Keeps a picture the owner picked as the welcome's badge (at most 512 px, on the unit only). False if it can't be read. */
    static boolean keepOwnLogo(Context c, Uri from) {
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            try (java.io.InputStream in = c.getContentResolver().openInputStream(from)) { android.graphics.BitmapFactory.decodeStream(in, null, o); }
            if (o.outWidth <= 0 || o.outHeight <= 0) return false;
            int sample = 1;
            while (Math.max(o.outWidth, o.outHeight) / (sample * 2) >= 512) sample *= 2;
            o = new android.graphics.BitmapFactory.Options();
            o.inSampleSize = sample;
            android.graphics.Bitmap b;
            try (java.io.InputStream in = c.getContentResolver().openInputStream(from)) { b = android.graphics.BitmapFactory.decodeStream(in, null, o); }
            if (b == null) return false;
            float k = 512f / Math.max(b.getWidth(), b.getHeight());
            if (k < 1) b = android.graphics.Bitmap.createScaledBitmap(b, Math.round(b.getWidth() * k), Math.round(b.getHeight() * k), true);
            File tmp = new File(c.getFilesDir(), "welcome_logo.new");
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(tmp)) { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out); }
            return tmp.renameTo(ownLogo(c));
        } catch (Exception | OutOfMemoryError e) { Diag.err("welcome", "own logo", e); return false; }
    }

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
            if (inActivity == v) inActivity = null;          // 2.35: over at once, so a welcome owed next is not dropped
            v.animate().alpha(0f).setDuration(250).withEndAction(() -> decor.removeView(v)).start();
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
        chime(true);
    }

    private static AudioAttributes attrs(int content) {
        return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(content).build();
    }

    /** "Good evening, <name>" in the chosen voice; a chime where the unit has no voice. */
    private static void speak(Context c) { speak(c, 3600); }

    /** The greeting spoken now, in the chosen voice (the settings page, when a voice is picked). */
    static void sayNow(Context c) { speak(c, 0); }

    private static void speak(Context c, long delay) {
        Context app = c.getApplicationContext();
        String n = name(c).trim();
        // no comma before the name: the engines read one as a pause ("Good afternoon ... Haris", the owner in 2.33)
        String words = WelcomeView.greeting() + (n.isEmpty() ? "" : " " + n);
        withTts(app, () -> say(app, words, delay), () -> chime(true));
    }

    private static void say(Context c, String words, long delay) {
        ui.postDelayed(() -> {          // in time with the greeting on the screen
            try {
                useVoice(c, tts, voice(c));
                int r = tts.speak(words, TextToSpeech.QUEUE_FLUSH, null, "welcome");
                if (r != TextToSpeech.SUCCESS) { Diag.log("welcome", "voice failed, chime"); chime(true); }
            } catch (Exception e) { chime(true); }
        }, delay);
    }

    // The voices of Google's speech engine (the one on most units, the emulator's too) that are men's and women's, in
    // the order they are offered: its voice names carry no gender, so they are listed here. Only voices installed on
    // the unit are used (no network voices: the car is often offline). An engine with none of these: voices whose name
    // says male / female, else the engine's own voice made deeper or lighter.
    private static final String[] MEN = {"en-us-x-iom-local", "en-gb-x-rjs-local", "en-us-x-tpd-local", "en-gb-x-gbd-local",
            "en-us-x-iol-local", "en-gb-x-gbb-local", "en-au-x-aud-local", "en-au-x-aub-local"};
    private static final String[] WOMEN = {"en-us-x-sfg-local", "en-gb-x-gba-local", "en-us-x-tpf-local", "en-in-x-ahp-local",
            "en-us-x-iog-local", "en-gb-x-gbc-local", "en-us-x-iob-local", "en-us-x-tpc-local", "en-in-x-cxx-local",
            "en-gb-x-gbg-local", "en-au-x-aua-local", "en-au-x-auc-local"};
    private static String voiceShown = "";
    private static boolean voicesLogged;

    /** The voices this unit has of one kind, in the order above. */
    private static List<android.speech.tts.Voice> voicesOf(TextToSpeech t, boolean man) {
        List<android.speech.tts.Voice> out = new ArrayList<>();
        java.util.Set<android.speech.tts.Voice> all;
        try { all = t.getVoices(); } catch (Exception e) { all = null; }
        if (all == null) return out;
        java.util.Map<String, android.speech.tts.Voice> usable = new java.util.HashMap<>();
        StringBuilder en = new StringBuilder();
        for (android.speech.tts.Voice v : all) {
            if (v == null || v.getName() == null) continue;
            boolean inst = !v.isNetworkConnectionRequired() && (v.getFeatures() == null || !v.getFeatures().contains("notInstalled"));
            if (v.getLocale() != null && "en".equals(v.getLocale().getLanguage()))
                en.append(' ').append(v.getName()).append(inst ? "" : v.isNetworkConnectionRequired() ? "(net)" : "(not installed)");
            if (inst) usable.put(v.getName().toLowerCase(Locale.US), v);
        }
        if (!voicesLogged) { voicesLogged = true; Diag.log("welcome", "English voices:" + en); }   // what this unit's engine has
        for (String n : man ? MEN : WOMEN) { android.speech.tts.Voice v = usable.get(n); if (v != null) out.add(v); }
        for (android.speech.tts.Voice v : usable.values()) {         // other engines: a gender in the name
            String n = v.getName().toLowerCase(Locale.US);
            boolean f = n.contains("female"), m = !f && n.contains("male");
            if ((man ? m : f) && !out.contains(v) && v.getLocale() != null && "en".equals(v.getLocale().getLanguage())) out.add(v);
        }
        return out;
    }

    /** Sets the voice for a key (m1..m3, f1..f3); returns how it was found, for the settings page and the diary. */
    private static String useVoice(Context c, TextToSpeech t, String key) {
        boolean man = !key.startsWith("f");
        int i = Math.max(0, Math.min(2, key.length() > 1 ? key.charAt(1) - '1' : 0));
        List<android.speech.tts.Voice> vs = voicesOf(t, man);
        String how;
        if (i < vs.size()) {                                          // a voice of its own
            t.setVoice(vs.get(i)); t.setPitch(1f); t.setSpeechRate(1f);
            how = vs.get(i).getName();
        } else if (!vs.isEmpty()) {                                   // fewer voices than choices: one of them, a little deeper or lighter
            t.setVoice(vs.get(i % vs.size())); t.setPitch(i == 1 ? 0.88f : 1.1f); t.setSpeechRate(1f);
            how = vs.get(i % vs.size()).getName() + " (pitch changed)";
        } else {                                                      // no such voices: the engine's own voice, deeper or lighter
            try { if (t.getDefaultVoice() != null) t.setVoice(t.getDefaultVoice()); } catch (Exception ignored) {}
            float[] p = man ? new float[]{0.78f, 0.66f, 0.9f} : new float[]{1.08f, 0.98f, 1.2f};
            t.setPitch(p[i]); t.setSpeechRate(0.97f);
            how = "the unit's own voice (pitch changed)";
        }
        if (!how.equals(voiceShown)) { voiceShown = how; Diag.log("welcome", "voice " + key + ": " + how); }
        return how;
    }

    /** Whether the chosen voice is one of the unit's own men's / women's voices (for the settings page). */
    static void describeVoice(Context c, java.util.function.Consumer<String> then) {
        String key = voice(c);
        withTts(c, () -> { try { then.accept(useVoice(c, tts, key)); } catch (Exception e) { then.accept(""); } },
                () -> then.accept(""));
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
        } catch (Exception e) { Diag.err("welcome", "own sound", e); chime(true); }
    }

    /** Two soft bell notes made here (no sound file): falling, for the goodbye and (since 2.37, the owner) the welcome too;
     *  `down` false, rising, is no longer used. */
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
            while ((r = in.read(b)) > 0) {
                out.write(b, 0, r);
                total += r;
                if (total > 12_000_000) { out.close(); to.delete(); return -2; }   // 2.35: refused, not cut off
            }
        } catch (Exception e) { Diag.err("welcome", "keep sound", e); to.delete(); return -1; }
        android.media.MediaMetadataRetriever m = new android.media.MediaMetadataRetriever();
        try {
            m.setDataSource(to.getAbsolutePath());
            String d = m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (d == null) { to.delete(); return -1; }
            if (!to.renameTo(ownSound(c))) { to.delete(); return -1; }
            return Math.round(Long.parseLong(d) / 1000f);
        } catch (Exception e) { to.delete(); return -1; }
        finally { try { m.release(); } catch (Exception ignored) {} }
    }
}
