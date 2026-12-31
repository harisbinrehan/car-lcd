package com.harislcd.launcher;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.widget.Toast;

import java.util.Locale;

/**
 * What is playing, for the home screen's Now Playing and the full-screen music page (2.31; until 2.30 this was in
 * MainActivity). Finds the player that is playing (or was last), its song even where the session gives none (Android
 * Auto's host, com.carletter.car), sends it previous / next / play-pause, and opens its own screen.
 */
final class Player {
    private Player() {}

    static final String PKG_AUTO = "com.imotor.phoneconnect";   // Android Auto / phone link
    static final String PKG_MUSIC = "com.imotor.music";

    /** One look at a player: what the screens show. */
    static final class Track {
        MediaController controller;             // null: nothing playing
        String title = "Nothing playing", sub = "Tap play to open Music", app = "", artist = "";
        boolean playing, hasTitle;
        MediaMetadata md;
        long duration = -1;                     // ms, -1 if the player does not say
        String key() { return title + "|" + sub + "|" + playing; }

        /** Where the song is now (ms), worked out from the player's last report; -1 if unknown. */
        long position() {
            if (controller == null) return -1;
            PlaybackState st = controller.getPlaybackState();
            if (st == null || st.getPosition() < 0) return -1;
            long p = st.getPosition();
            if (st.getState() == PlaybackState.STATE_PLAYING) {
                long since = SystemClock.elapsedRealtime() - st.getLastPositionUpdateTime();
                p += (long) (since * (st.getPlaybackSpeed() == 0 ? 1 : st.getPlaybackSpeed()));
            }
            if (duration > 0 && p > duration) p = duration;
            return p;
        }
    }

    static ComponentName listener(Context c) { return new ComponentName(c, MediaListener.class); }

    /** The best player: whatever is playing wins; else the first that could be started (an error state is skipped). */
    static MediaController pick(Context c) {
        MediaSessionManager sessions = (MediaSessionManager) c.getSystemService(Context.MEDIA_SESSION_SERVICE);
        if (sessions == null) return null;
        MediaController best = null;
        try {
            int bestScore = -1;
            for (MediaController m : sessions.getActiveSessions(listener(c))) {
                PlaybackState st = m.getPlaybackState();
                int state = st == null ? PlaybackState.STATE_NONE : st.getState();
                int score = state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING ? 3
                        : state == PlaybackState.STATE_PAUSED ? 2
                        : state == PlaybackState.STATE_ERROR ? 0 : 1;
                if (score > bestScore) { bestScore = score; best = m; }
            }
            if (bestScore == 0) best = null;
            Diag.logChange("np-access", "now-playing access ok");
        } catch (SecurityException e) {
            Diag.logChange("np-access", "no now-playing access (notification listener not allowed)");
            return null;
        }
        return best;
    }

    /** Reads a player into a Track (the song from elsewhere when the session has none). */
    static Track read(Context c, MediaController best) {
        Track t = new Track();
        t.controller = best;
        if (best == null) return t;
        MediaMetadata md = best.getMetadata();
        t.md = md;
        CharSequence title = md == null ? null : md.getText(MediaMetadata.METADATA_KEY_TITLE);
        if (!has(title) && md != null) title = md.getText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        CharSequence a = md == null ? null : md.getText(MediaMetadata.METADATA_KEY_ARTIST);
        if (!has(a) && md != null) a = md.getText(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        String pkg = best.getPackageName();
        boolean aa = autoHost(pkg);
        t.app = aa ? "Android Auto" : appLabel(c, pkg);       // the host's own name ("CarLetter") meant nothing to the owner
        boolean hasTitle = has(title);
        if (aa) logAutoDetail(c, best, md);
        if (!hasTitle) {                                     // 2.28: the title from elsewhere (Android Auto's host gives none)
            CharSequence[] f = findTitle(c, best, md);
            if (f != null) { title = f[0]; if (!has(a)) a = f[1]; hasTitle = true; }
        }
        t.hasTitle = hasTitle;
        t.title = hasTitle ? title.toString() : t.app;
        PlaybackState ps = best.getPlaybackState();
        t.playing = ps != null && ps.getState() == PlaybackState.STATE_PLAYING;
        t.artist = has(a) ? a.toString() : "";
        t.sub = has(a) ? a + " · " + t.app : (hasTitle ? t.app : (t.playing ? "Playing" : "Tap play to start"));
        if (md != null) {
            long d = md.getLong(MediaMetadata.METADATA_KEY_DURATION);
            t.duration = d > 0 ? d : -1;
        }
        return t;
    }

    /** The unit's Android Auto: its host app (com.carletter.car, no launcher entry) or the phone-link app. */
    static boolean autoHost(String pkg) { return pkg != null && (pkg.startsWith("com.carletter") || pkg.equals(PKG_AUTO)); }

    /**
     * Previous, next, play / pause. Android Auto's host ignored these as session commands (the owner, 2026-12-24:
     * "I can not change the songs"), so it gets them as media buttons, the way the steering-wheel keys reach it: first
     * to its own session, else to whichever player Android routes media keys to. Every other player gets the commands.
     */
    static void control(Context c, MediaController p, int key) {
        if (p == null) return;
        String pkg = p.getPackageName();
        if (autoHost(pkg)) {
            long t = SystemClock.uptimeMillis();
            KeyEvent down = new KeyEvent(t, t, KeyEvent.ACTION_DOWN, key, 0);
            KeyEvent up = new KeyEvent(t, t + 40, KeyEvent.ACTION_UP, key, 0);
            boolean sent = false;
            try { sent = p.dispatchMediaButtonEvent(down) && p.dispatchMediaButtonEvent(up); } catch (Exception ignored) {}
            if (!sent) {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                if (am != null) { am.dispatchMediaKeyEvent(down); am.dispatchMediaKeyEvent(up); }
            }
            Diag.log("np", "key " + KeyEvent.keyCodeToString(key) + " to " + pkg + (sent ? "" : " (through Android's media keys)"));
        } else {
            MediaController.TransportControls tc = p.getTransportControls();
            if (key == KeyEvent.KEYCODE_MEDIA_PREVIOUS) tc.skipToPrevious();
            else if (key == KeyEvent.KEYCODE_MEDIA_NEXT) tc.skipToNext();
            else {
                PlaybackState st = p.getPlaybackState();
                if (st != null && st.getState() == PlaybackState.STATE_PLAYING) tc.pause(); else tc.play();
            }
        }
    }

    /** Whether the player lets the song be moved to a point (a tap on the progress bar). */
    static boolean canSeek(MediaController p) {
        if (p == null || autoHost(p.getPackageName())) return false;
        PlaybackState st = p.getPlaybackState();
        return st != null && (st.getActions() & PlaybackState.ACTION_SEEK_TO) != 0;
    }

    /**
     * Opens the screen of whatever is playing. A media session can belong to a background app with no
     * launcher entry (the unit's Android Auto host, com.carletter.car), so try the session's own screen
     * first, then the app's launcher entry, then Android Auto for the phone-link apps, then Music.
     */
    static void open(Context c, MediaController p) {
        if (p == null) { launch(c, PKG_MUSIC); return; }
        String pkg = p.getPackageName();
        try {
            android.app.PendingIntent pi = p.getSessionActivity();
            if (pi != null) { pi.send(); Diag.log("player", "open " + pkg + " by its own screen"); return; }
        } catch (Exception e) { Diag.err("player", "own screen of " + pkg, e); }
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) {
            try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Diag.log("player", "open " + pkg); return; }
            catch (Exception e) { Diag.err("player", "open " + pkg, e); }
        }
        if (autoHost(pkg)) {
            try {
                c.startActivity(new Intent(Intent.ACTION_MAIN).setClassName(PKG_AUTO, PKG_AUTO + ".AndroidAuto")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                Diag.log("player", "open Android Auto for " + pkg);
                return;
            } catch (Exception e) { Diag.err("player", "Android Auto for " + pkg, e); }
        }
        Diag.log("player", "no screen for " + pkg + ", opening Music");
        launch(c, PKG_MUSIC);
    }

    static void launch(Context c, String pkg) {
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Diag.log("open", pkg + " is not installed");
            Toast.makeText(c, "App not installed: " + pkg, Toast.LENGTH_SHORT).show();
            return;
        }
        try { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); Diag.log("open", pkg); }
        catch (Exception e) { Diag.err("open", pkg, e); Toast.makeText(c, "Can't open that app", Toast.LENGTH_SHORT).show(); }
    }

    static boolean has(CharSequence s) { return s != null && s.toString().trim().length() > 0; }

    /** Words that mark a notification as the app's own status ("Android Auto connected"), not a song. */
    static boolean statusWords(CharSequence s) {
        String l = s.toString().toLowerCase(Locale.US);
        for (String w : new String[]{"android auto", "carletter", "car letter", "running", "connect", "service", "projection",
                "carplay", "airplay", "bluetooth", "usb", "wifi", "wi-fi", "hotspot", "tap to", "touch to"})
            if (l.contains(w)) return true;
        return false;
    }

    /**
     * The song when a player's session gives no title (Android Auto's host): the session's description, its media
     * notification or that of the phone-link app, then the queue's title. {title, artist}, or null.
     */
    static CharSequence[] findTitle(Context ctx, MediaController c, MediaMetadata md) {
        if (md != null && md.getDescription() != null && has(md.getDescription().getTitle())
                && !statusWords(md.getDescription().getTitle()))
            return new CharSequence[]{md.getDescription().getTitle(), md.getDescription().getSubtitle()};
        String own = c.getPackageName();
        for (android.service.notification.StatusBarNotification n : MediaListener.active()) {
            String p = n.getPackageName();
            if (!p.equals(own) && !autoHost(p)) continue;
            android.app.Notification no = n.getNotification();
            if (no == null || no.extras == null) continue;
            CharSequence nt = no.extras.getCharSequence(android.app.Notification.EXTRA_TITLE);
            CharSequence nx = no.extras.getCharSequence(android.app.Notification.EXTRA_TEXT);
            if (!has(nt) || statusWords(nt)) {
                // 2.35: many head-unit apps draw their notification from a layout of their own (RemoteViews), and its
                // words are in no field: the layout is built here and its texts read, the first real one the song
                java.util.List<String> t = drawnTexts(ctx, n);
                String label = appLabel(ctx, p);
                java.util.List<String> real = new java.util.ArrayList<>();
                for (String x : t) if (!statusWords(x) && !x.equals(label) && !x.matches("[0-9:/ .-]*")) real.add(x);
                if (!real.isEmpty()) return new CharSequence[]{real.get(0), real.size() > 1 ? real.get(1) : null};
                continue;
            }
            boolean media = no.extras.containsKey(android.app.Notification.EXTRA_MEDIA_SESSION)
                    || android.app.Notification.CATEGORY_TRANSPORT.equals(no.category)
                    || String.valueOf(no.extras.getString(android.app.Notification.EXTRA_TEMPLATE)).contains("MediaStyle");
            if ((media && !statusWords(nt)) || (!statusWords(nt) && !nt.toString().equals(appLabel(ctx, p))))
                return new CharSequence[]{nt, has(nx) && !statusWords(nx) ? nx : null};
        }
        CharSequence q = c.getQueueTitle();
        if (has(q) && !statusWords(q)) return new CharSequence[]{q, null};
        return null;
    }

    private static String drawnKey;
    private static java.util.List<String> drawnCache = new java.util.ArrayList<>();

    /** The words a notification's own layout shows (its RemoteViews built off screen); cached per posting. */
    static java.util.List<String> drawnTexts(Context ctx, android.service.notification.StatusBarNotification n) {
        String key = n.getKey() + "@" + n.getPostTime();
        if (key.equals(drawnKey)) return drawnCache;
        java.util.List<String> out = new java.util.ArrayList<>();
        android.app.Notification no = n.getNotification();
        if (no != null && android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            @SuppressWarnings("deprecation")
            android.widget.RemoteViews[] all = {no.bigContentView, no.contentView};
            for (android.widget.RemoteViews rv : all) {
                if (rv == null) continue;
                try {
                    android.widget.FrameLayout host = new android.widget.FrameLayout(ctx);
                    android.view.View v = rv.apply(ctx, host);
                    collectTexts(v, out);
                } catch (Throwable e) { Diag.logChange("np-auto-rv", "layout not read: " + e.getClass().getSimpleName()); }
                if (!out.isEmpty()) break;
            }
        }
        drawnKey = key;
        drawnCache = out;
        return out;
    }

    private static void collectTexts(android.view.View v, java.util.List<String> out) {
        if (v instanceof android.widget.TextView) {
            CharSequence t = ((android.widget.TextView) v).getText();
            if (t != null && t.toString().trim().length() > 0 && v.getVisibility() == android.view.View.VISIBLE)
                out.add(t.toString().trim());
        } else if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount() && out.size() < 12; i++) collectTexts(g.getChildAt(i), out);
        }
    }

    /**
     * For the diary, when Android Auto's host plays: everything its session and the notifications of the Android Auto
     * apps give, so a report shows where the song title is (only when it changes; no position, nothing personal).
     */
    private static void logAutoDetail(Context ctx, MediaController c, MediaMetadata md) {
        StringBuilder b = new StringBuilder(c.getPackageName()).append(" session:");
        if (md == null) b.append(" no metadata");
        else for (String k : md.keySet()) {
            CharSequence v = md.getText(k);
            b.append(' ').append(k.replace("android.media.metadata.", "")).append('=')
                    .append(v == null ? "-" : v.length() > 40 ? v.subSequence(0, 40) + "..." : v);
        }
        b.append(" queue=").append(c.getQueueTitle());
        PlaybackState st = c.getPlaybackState();
        if (st != null) b.append(" actions=").append(Long.toHexString(st.getActions()));
        for (android.service.notification.StatusBarNotification n : MediaListener.active()) {
            if (!autoHost(n.getPackageName()) && !n.getPackageName().equals(c.getPackageName())) continue;
            android.app.Notification no = n.getNotification();
            if (no == null || no.extras == null) continue;
            b.append(" | notice ").append(n.getPackageName()).append(": ")
                    .append(no.extras.getCharSequence(android.app.Notification.EXTRA_TITLE)).append(" / ")
                    .append(no.extras.getCharSequence(android.app.Notification.EXTRA_TEXT)).append(" [")
                    .append(no.extras.getString(android.app.Notification.EXTRA_TEMPLATE)).append(']');
            {
                java.util.List<String> t = drawnTexts(ctx, n);
                if (!t.isEmpty()) b.append(" drawn=").append(t.size() > 6 ? t.subList(0, 6) : t);
            }
        }
        Diag.logChange("np-auto", b.toString());
    }

    /** The artwork of what is playing, if the app gives one. */
    static Bitmap art(MediaMetadata md) {
        if (md == null) return null;
        for (String k : new String[]{MediaMetadata.METADATA_KEY_ALBUM_ART, MediaMetadata.METADATA_KEY_ART, MediaMetadata.METADATA_KEY_DISPLAY_ICON}) {
            Bitmap b = md.getBitmap(k);
            if (b != null && b.getWidth() > 1) return b;
        }
        return null;
    }

    static String appLabel(Context c, String pkg) {
        try {
            return String.valueOf(c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }
}
