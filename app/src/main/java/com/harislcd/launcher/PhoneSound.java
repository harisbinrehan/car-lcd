package com.harislcd.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Sound side of the three phone trials (My CarPlay, My AirPlay, Hotspot Drive).
 *
 * <p><b>Sound check.</b> Android tells any app which sounds are playing and what kind each one is (music,
 * navigation voice, notification, alert ...), though not which app plays it. While a trial runs, every change
 * is written to the diary (tag {@code sound}) and kept in a short list the trial pages show. This answers the
 * open question for My CarPlay: does the unit's CarPlay app play the iPhone's alerts as their own kind of sound
 * (then they can be silenced on their own), or mixed into the music (then nothing short of root can).
 *
 * <p><b>Quiet mode.</b> Turns the notification and system-sound volumes to 0 and keeps them there, leaving music
 * and navigation (which Android plays on the music volume) alone. The volumes from before are kept in prefs and
 * put back when quiet mode is turned off. If this unit ties those volumes to the music volume, quiet mode
 * undoes itself at once and says so, so it can never mute the music.
 *
 * <p>Silenced here does not mean played on the iPhone: the phone has already sent the sound to the car.
 */
final class PhoneSound {
    private PhoneSound() {}

    static final String P_QUIET = "quiet_on";      // quiet mode wanted (My CarPlay)
    static final String P_PROBE = "probe_on";      // sound check running (any trial)
    private static final int[] QUIET_STREAMS = {AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM};
    private static final int MAX_EVENTS = 40;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ArrayList<String> EVENTS = new ArrayList<>();
    private static final TreeMap<String, Integer> SEEN = new TreeMap<>();   // kind of sound -> times it started
    private static Object callback;              // AudioManager.AudioPlaybackCallback, API 26+
    private static String lastSignature = "";
    private static java.util.Set<String> lastKinds = new java.util.HashSet<>();

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("carlcd", Context.MODE_PRIVATE); }

    static boolean quietWanted(Context c) { return prefs(c).getBoolean(P_QUIET, false); }

    static boolean probeWanted(Context c) { return prefs(c).getBoolean(P_PROBE, false); }

    // ---------- sound check ----------

    /** Starts listening (idempotent). Call on the main thread. */
    static void startProbe(Context c) {
        if (callback != null || Build.VERSION.SDK_INT < 26) return;
        AudioManager am = audio(c);
        if (am == null) return;
        AudioManager.AudioPlaybackCallback cb = new AudioManager.AudioPlaybackCallback() {
            @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs) { record(c, configs); }
        };
        am.registerAudioPlaybackCallback(cb, MAIN);
        callback = cb;
        note("Sound check started. " + volumes(c));
        Diag.log("sound", "check started; " + volumes(c));
        record(c, am.getActivePlaybackConfigurations());
    }

    static void stopProbe(Context c) {
        if (callback == null || Build.VERSION.SDK_INT < 26) return;
        AudioManager am = audio(c);
        if (am != null) am.unregisterAudioPlaybackCallback((AudioManager.AudioPlaybackCallback) callback);
        callback = null;
        lastSignature = "";
        lastKinds = new java.util.HashSet<>();
        Diag.log("sound", "check stopped; seen " + SEEN);
        note("Sound check stopped.");
    }

    static boolean probing() { return callback != null; }

    /** Clears the on-screen list and counts (not the diary). */
    static void clear() {
        synchronized (EVENTS) { EVENTS.clear(); SEEN.clear(); }
    }

    private static void record(Context c, List<AudioPlaybackConfiguration> configs) {
        if (Build.VERSION.SDK_INT < 26) return;
        LinkedHashMap<String, Integer> now = new LinkedHashMap<>();
        for (AudioPlaybackConfiguration pc : configs) {
            AudioAttributes a = pc.getAudioAttributes();
            if (a == null) continue;
            String k = kind(a.getUsage(), a.getContentType());
            Integer n = now.get(k);
            now.put(k, n == null ? 1 : n + 1);
        }
        String sig = now.isEmpty() ? "nothing" : describe(now);
        if (sig.equals(lastSignature)) return;
        // count the kinds that were not playing a moment ago: each is a sound that started
        for (String k : now.keySet()) {
            if (!lastKinds.contains(k)) synchronized (EVENTS) {
                Integer n = SEEN.get(k);
                SEEN.put(k, n == null ? 1 : n + 1);
            }
        }
        lastSignature = sig;
        lastKinds = new java.util.HashSet<>(now.keySet());
        note("Playing: " + sig);
        Diag.log("sound", "playing: " + sig + "; " + volumes(c));
    }

    private static String describe(Map<String, Integer> m) {
        StringBuilder b = new StringBuilder();
        for (Map.Entry<String, Integer> e : m.entrySet()) {
            if (b.length() > 0) b.append(", ");
            b.append(e.getKey());
            if (e.getValue() > 1) b.append(" x").append(e.getValue());
        }
        return b.toString();
    }

    private static void note(String s) {
        String line = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "  " + s;
        synchronized (EVENTS) {
            EVENTS.add(0, line);
            while (EVENTS.size() > MAX_EVENTS) EVENTS.remove(EVENTS.size() - 1);
        }
    }

    /** Newest first, for the trial pages. */
    static String recent() {
        synchronized (EVENTS) {
            if (EVENTS.isEmpty()) return "Nothing recorded yet.";
            StringBuilder b = new StringBuilder();
            for (String s : EVENTS) b.append(s).append('\n');
            return b.toString();
        }
    }

    /** One line: which kinds of sound started since the check began, and whether any were alert-type. */
    static String verdict() {
        synchronized (EVENTS) {
            if (SEEN.isEmpty()) return "No sounds yet. Play music, let Maps speak, and have someone send you a WhatsApp.";
            int alerts = 0;
            for (String k : SEEN.keySet()) if (isAlert(k)) alerts += SEEN.get(k);
            String seen = describe(SEEN);
            if (alerts > 0)
                return "Seen: " + seen + ".\nAlerts came as their own kind of sound, so quiet mode can silence them.";
            return "Seen: " + seen + ".\nNo alert-type sound so far. If a WhatsApp rang in the car anyway, this unit mixes "
                    + "alerts into the music and quiet mode cannot separate them.";
        }
    }

    private static boolean isAlert(String kind) {
        return kind.startsWith("notification") || kind.startsWith("alert") || kind.startsWith("ringtone")
                || kind.startsWith("message") || kind.startsWith("alarm") || kind.startsWith("system sound");
    }

    static String kind(int usage, int content) {
        String u;
        switch (usage) {
            case AudioAttributes.USAGE_MEDIA: u = "music/media"; break;
            case AudioAttributes.USAGE_VOICE_COMMUNICATION: u = "call voice"; break;
            case AudioAttributes.USAGE_VOICE_COMMUNICATION_SIGNALLING: u = "call tones"; break;
            case AudioAttributes.USAGE_ALARM: u = "alarm"; break;
            case AudioAttributes.USAGE_NOTIFICATION: u = "notification"; break;
            case AudioAttributes.USAGE_NOTIFICATION_RINGTONE: u = "ringtone"; break;
            case AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_REQUEST:
            case AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_INSTANT:
            case AudioAttributes.USAGE_NOTIFICATION_COMMUNICATION_DELAYED: u = "message notification"; break;
            case AudioAttributes.USAGE_NOTIFICATION_EVENT: u = "notification (event)"; break;
            case AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY: u = "accessibility"; break;
            case AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE: u = "navigation voice"; break;
            case AudioAttributes.USAGE_ASSISTANCE_SONIFICATION: u = "system sound"; break;
            case AudioAttributes.USAGE_GAME: u = "game"; break;
            case 16: u = "voice assistant"; break;          // USAGE_ASSISTANT, API 26
            default: u = "other (" + usage + ")";
        }
        String ct;
        switch (content) {
            case AudioAttributes.CONTENT_TYPE_MUSIC: ct = "music"; break;
            case AudioAttributes.CONTENT_TYPE_SPEECH: ct = "speech"; break;
            case AudioAttributes.CONTENT_TYPE_MOVIE: ct = "movie"; break;
            case AudioAttributes.CONTENT_TYPE_SONIFICATION: ct = "beep"; break;
            default: ct = null;
        }
        return ct == null ? u : u + " [" + ct + "]";
    }

    // ---------- quiet mode ----------

    /** Silences alert volumes. Returns null when done, otherwise what stopped it (nothing is left changed then). */
    static String quietOn(Context c) {
        AudioManager am = audio(c);
        if (am == null) return "no audio service on this unit";
        SharedPreferences p = prefs(c);
        SharedPreferences.Editor e = p.edit();
        for (int s : QUIET_STREAMS) {
            String k = "quiet_vol_" + s;
            if (!p.contains(k)) e.putInt(k, am.getStreamVolume(s));   // only the first time: never save our own 0
        }
        e.apply();
        int music = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        try {
            for (int s : QUIET_STREAMS) if (am.getStreamVolume(s) != 0) am.setStreamVolume(s, 0, 0);
        } catch (SecurityException se) {
            restore(c, am);
            Diag.log("quiet", "refused: " + se.getMessage());
            return "Android wants Do Not Disturb access for this. Tap \"Allow access\", switch Car LCD on, then try again.";
        } catch (Exception ex) {
            restore(c, am);
            Diag.err("quiet", "on", ex);
            return "Android refused: " + ex.getMessage();
        }
        if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != music) {
            // this unit uses one volume for alerts and music: muting alerts muted the music too
            am.setStreamVolume(AudioManager.STREAM_MUSIC, music, 0);
            restore(c, am);
            Diag.log("quiet", "alert volume is tied to music volume on this unit; undone");
            return "On this unit the alert volume and the music volume are one control, so alerts can't be silenced "
                    + "on their own. Nothing was changed.";
        }
        StringBuilder stuck = new StringBuilder();
        for (int s : QUIET_STREAMS) if (am.getStreamVolume(s) != 0) stuck.append(streamName(s)).append(' ');
        p.edit().putBoolean(P_QUIET, true).apply();
        Diag.log("quiet", "on; " + volumes(c) + (stuck.length() > 0 ? "; could not reach 0: " + stuck : ""));
        if (stuck.length() > 0) return "Quiet mode is on, but Android keeps the " + stuck.toString().trim()
                + " volume above 0 on this unit, so some alerts may still be heard.";
        return null;
    }

    static void quietOff(Context c) {
        AudioManager am = audio(c);
        if (am != null) restore(c, am);
        prefs(c).edit().putBoolean(P_QUIET, false).apply();
        Diag.log("quiet", "off; " + (am == null ? "" : volumes(c)));
    }

    /** Called every few seconds while quiet mode is on: the unit's apps may turn alert volumes back up. */
    static void enforce(Context c) {
        if (!quietWanted(c)) return;
        AudioManager am = audio(c);
        if (am == null) return;
        for (int s : QUIET_STREAMS) {
            if (am.getStreamVolume(s) == 0) continue;
            int music = am.getStreamVolume(AudioManager.STREAM_MUSIC);
            try {
                am.setStreamVolume(s, 0, 0);
                if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != music) {   // never let this cost the music
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, music, 0);
                    quietOff(c);
                    Diag.log("quiet", "turned off: alert volume became tied to music volume");
                    return;
                }
                Diag.logChange("quiet-enforce", streamName(s) + " was turned up again; back to 0");
            } catch (Exception ex) {
                Diag.logChange("quiet-enforce", "can't hold " + streamName(s) + " at 0: " + ex);
            }
        }
    }

    private static void restore(Context c, AudioManager am) {
        SharedPreferences p = prefs(c);
        SharedPreferences.Editor e = p.edit();
        for (int s : QUIET_STREAMS) {
            String k = "quiet_vol_" + s;
            if (!p.contains(k)) continue;
            try { am.setStreamVolume(s, p.getInt(k, am.getStreamVolume(s)), 0); } catch (Exception ignored) { }
            e.remove(k);
        }
        e.apply();
    }

    static String volumes(Context c) {
        AudioManager am = audio(c);
        if (am == null) return "";
        int[] all = {AudioManager.STREAM_MUSIC, AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM,
                AudioManager.STREAM_RING, AudioManager.STREAM_ALARM};
        StringBuilder b = new StringBuilder("volumes");
        for (int s : all) b.append(' ').append(streamName(s)).append(' ')
                .append(am.getStreamVolume(s)).append('/').append(am.getStreamMaxVolume(s));
        return b.toString();
    }

    private static String streamName(int s) {
        switch (s) {
            case AudioManager.STREAM_MUSIC: return "music";
            case AudioManager.STREAM_NOTIFICATION: return "notification";
            case AudioManager.STREAM_SYSTEM: return "system";
            case AudioManager.STREAM_RING: return "ring";
            case AudioManager.STREAM_ALARM: return "alarm";
            default: return "stream " + s;
        }
    }

    private static AudioManager audio(Context c) {
        return (AudioManager) c.getApplicationContext().getSystemService(Context.AUDIO_SERVICE);
    }
}
