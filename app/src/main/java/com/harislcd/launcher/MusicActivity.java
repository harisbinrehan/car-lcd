package com.harislcd.launcher;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.session.MediaController;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import java.util.Locale;

/**
 * 2.31: the song filling the screen (a tap on Now Playing opens it). The artwork, the title and artist large, how far
 * the song is, previous / play-pause / next, and a button to the player's own screen; behind it all, glowing waves
 * that move with the music (WaveView). Works for every player Now Playing knows, Android Auto included (see Player).
 * Prefs: `waves_sound` (the waves follow the real sound; needs the record-audio permission, asked only from the
 * button here).
 */
public class MusicActivity extends AppCompatActivity {
    private static final int ASK_MIC = 7201;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private WaveView waves;
    private ImageView art, play;
    private TextView title, sub, open, wavesPill, tNow, tAll;
    private Bar bar;
    private View barRow;
    private MediaController player;
    private Player.Track track;
    private String shownKey = "";
    private Bitmap shownArt;
    private int accent, accent2;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(ThemeStore.style(this, ThemeStore.theme(this)));
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        accent = ThemeStore.color(this, R.attr.cAccent);
        accent2 = ThemeStore.color(this, R.attr.cAccent2);

        FrameLayout frame = new FrameLayout(this);
        frame.setBackgroundResource(R.drawable.screen_bg);
        waves = new WaveView(this);
        waves.setColours(accent, accent2);
        frame.addView(waves, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(28), dp(16), dp(28), dp(20));
        LinearLayout head = Ui.header(this, "NOW PLAYING");
        wavesPill = Ui.pill(this, "", false);
        wavesPill.setOnClickListener(v -> toggleSound());
        head.addView(wavesPill, Ui.pillParams(this, 10));
        open = Ui.pill(this, "Open Music", false);
        open.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_music, 0, 0, 0);
        open.setCompoundDrawablePadding(dp(8));
        open.setOnClickListener(v -> Player.open(this, player));
        head.addView(open, Ui.pillParams(this, 10));
        root.addView(head);

        // the artwork on the left, the song and the controls on the right
        LinearLayout body = new LinearLayout(this);
        body.setGravity(Gravity.CENTER_VERTICAL);
        body.setPadding(dp(24), 0, dp(24), dp(150));        // the waves have the bottom
        art = new ImageView(this);
        art.setScaleType(ImageView.ScaleType.CENTER_CROP);
        GradientDrawable artBg = Ui.shape(this, ThemeStore.color(this, R.attr.cCard), 28, 1, ThemeStore.color(this, R.attr.cHair));
        art.setBackground(artBg);
        art.setClipToOutline(true);
        art.setElevation(dp(10));
        art.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        body.addView(art, new LinearLayout.LayoutParams(dp(300), dp(300)));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setPadding(dp(48), 0, 0, 0);
        title = Ui.text(this, "", 40, R.attr.cFg);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setLineSpacing(0, 0.95f);
        right.addView(title);
        sub = Ui.text(this, "", 22, R.attr.cMuted);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        sub.setPadding(0, dp(8), 0, 0);
        right.addView(sub);

        LinearLayout br = new LinearLayout(this);
        br.setGravity(Gravity.CENTER_VERTICAL);
        br.setPadding(0, dp(18), 0, 0);
        tNow = Ui.text(this, "0:00", 16, R.attr.cMuted);
        tAll = Ui.text(this, "0:00", 16, R.attr.cMuted);
        bar = new Bar();
        br.addView(tNow, new LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.WRAP_CONTENT));
        br.addView(bar, new LinearLayout.LayoutParams(0, dp(40), 1f));
        tAll.setGravity(Gravity.END);
        br.addView(tAll, new LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.WRAP_CONTENT));
        barRow = br;
        right.addView(br);

        LinearLayout ctl = new LinearLayout(this);
        ctl.setGravity(Gravity.CENTER_VERTICAL);
        ctl.setPadding(0, dp(8), 0, 0);
        ImageView prev = Ui.iconButton(this, R.drawable.ic_prev, "Previous");
        prev.setPadding(dp(24), dp(24), dp(24), dp(24));
        prev.setOnClickListener(v -> press(KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        ctl.addView(prev, new LinearLayout.LayoutParams(dp(96), dp(96)));
        play = new ImageView(this);
        play.setImageResource(R.drawable.ic_play);
        play.setBackgroundResource(R.drawable.np_play_bg);
        play.setPadding(dp(34), dp(34), dp(34), dp(34));
        play.setFocusable(true);
        play.setClickable(true);
        play.setContentDescription("Play or pause");
        play.setOnClickListener(v -> {
            if (player == null) { Player.launch(this, Player.PKG_MUSIC); return; }
            press(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(dp(120), dp(120));
        pp.setMargins(dp(18), 0, dp(18), 0);
        ctl.addView(play, pp);
        ImageView next = Ui.iconButton(this, R.drawable.ic_next, "Next");
        next.setPadding(dp(24), dp(24), dp(24), dp(24));
        next.setOnClickListener(v -> press(KeyEvent.KEYCODE_MEDIA_NEXT));
        ctl.addView(next, new LinearLayout.LayoutParams(dp(96), dp(96)));
        right.addView(ctl);

        body.addView(right, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(body, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        frame.addView(root, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(frame);
        play.requestFocus();
        styleWavesPill();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Diag.log("music", "shown");
        refresh();
        ui.post(tick);
        waves.start(soundOn());
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
        waves.stop();
    }

    private int ticks;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (++ticks % 4 == 0) refresh();       // the song every second, how far it is four times a second
            position();
            styleWavesPill();
            ui.postDelayed(this, 250);
        }
    };

    private void press(int key) {
        Player.control(this, player, key);
        ui.postDelayed(this::refresh, 200);
        ui.postDelayed(this::refresh, 900);
    }

    private void refresh() {
        player = Player.pick(this);
        track = Player.read(this, player);
        waves.setPlaying(track.playing);
        play.setImageResource(track.playing ? R.drawable.ic_pause : R.drawable.ic_play);
        open.setText(player == null ? "Open Music" : "Open " + track.app);
        Bitmap b = Player.art(track.md);
        if (b != shownArt) {
            shownArt = b;
            if (b != null) {
                art.setImageBitmap(b);
                art.setPadding(0, 0, 0, 0);
                art.setColorFilter(null);
                int v = HomeExtras.vivid(b);
                waves.setColours(v != 0 ? v : accent, accent2);
            } else {
                art.setImageResource(R.drawable.ic_music);
                art.setPadding(dp(84), dp(84), dp(84), dp(84));
                art.setColorFilter(accent);
                waves.setColours(accent, accent2);
            }
        }
        String key = track.key();
        if (key.equals(shownKey)) return;
        shownKey = key;
        title.setText(track.title);
        sub.setText(track.sub);
        Diag.logChange("music", player == null ? "nothing playing" : player.getPackageName() + (track.playing ? " playing" : " paused"));
    }

    private void position() {
        if (track == null) return;
        long dur = track.duration, pos = track.position();
        boolean known = dur > 0 && pos >= 0;
        barRow.setVisibility(known ? View.VISIBLE : View.INVISIBLE);
        if (!known) return;
        tNow.setText(time(pos));
        tAll.setText(time(dur));
        bar.set(pos / (float) dur, Player.canSeek(player));
    }

    private static String time(long ms) {
        long s = ms / 1000;
        return s >= 3600 ? String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60)
                : String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    // ---------- the waves and the sound ----------

    private boolean soundOn() {
        return getSharedPreferences("carlcd", MODE_PRIVATE).getBoolean("waves_sound", false) && micAllowed();
    }

    private boolean micAllowed() {
        return Build.VERSION.SDK_INT < 23 || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void toggleSound() {
        boolean on = soundOn();
        if (!on && !micAllowed()) {
            new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Waves that follow the music")
                    .setMessage("To move with the beat, the waves read the sound the unit plays. Android calls this "
                            + "\u201crecord audio\u201d: nothing is recorded, kept or sent anywhere.")
                    .setPositiveButton("Allow", (d, w) -> requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, ASK_MIC))
                    .setNegativeButton("Not now", null).show();
            return;
        }
        getSharedPreferences("carlcd", MODE_PRIVATE).edit().putBoolean("waves_sound", !on).apply();
        Diag.log("music", "waves follow the sound " + (!on ? "on" : "off"));
        waves.start(!on);
        styleWavesPill();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != ASK_MIC) return;
        boolean ok = grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED;
        getSharedPreferences("carlcd", MODE_PRIVATE).edit().putBoolean("waves_sound", ok).apply();
        Diag.log("music", "record audio " + (ok ? "allowed" : "refused"));
        waves.start(ok);
        styleWavesPill();
    }

    private String wavesShown = "";

    private void styleWavesPill() {
        boolean on = soundOn();
        String s = !on ? "Waves: gentle" : waves.live() || track == null || !track.playing ? "Waves: follow the music" : "Waves: no sound to follow";
        if (s.equals(wavesShown)) return;
        wavesShown = s;
        wavesPill.setText(s);
        wavesPill.setContentDescription(s + ". Tap to change");
    }

    // ---------- the progress bar ----------

    /** How far the song is: a line in the accent colour; a tap or drag moves the song where the player allows it. */
    private final class Bar extends View {
        private final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float f;
        private boolean seekable;

        Bar() {
            super(MusicActivity.this);
            track.setColor(ThemeStore.color(MusicActivity.this, R.attr.cHair));
            fill.setColor(accent);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void set(float v, boolean seek) {
            v = Math.max(0, Math.min(1, v));
            seekable = seek;
            if (Math.abs(v - f) > 0.0005f) { f = v; invalidate(); }
        }

        @Override protected void onDraw(Canvas c) {
            float h = getHeight() / 2f, r = dp(3), l = dp(10), w = getWidth() - 2 * l;
            c.drawRoundRect(l, h - r, l + w, h + r, r, r, track);
            c.drawRoundRect(l, h - r, l + w * f, h + r, r, r, fill);
            c.drawCircle(l + w * f, h, dp(seekable ? 9 : 6), fill);
        }

        @Override public boolean onTouchEvent(MotionEvent e) {
            if (!seekable || track == null || MusicActivity.this.track == null) return false;
            float l = dp(10), w = getWidth() - 2 * l;
            float v = Math.max(0, Math.min(1, (e.getX() - l) / w));
            if (e.getActionMasked() == MotionEvent.ACTION_MOVE || e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                getParent().requestDisallowInterceptTouchEvent(true);
                f = v;
                invalidate();
            } else if (e.getActionMasked() == MotionEvent.ACTION_UP && player != null) {
                player.getTransportControls().seekTo((long) (v * MusicActivity.this.track.duration));
                Diag.log("music", "moved the song");
            }
            return true;
        }
    }
}
