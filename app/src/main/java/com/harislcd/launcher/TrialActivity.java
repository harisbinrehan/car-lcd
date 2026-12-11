package com.harislcd.launcher;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

/**
 * The page shared by the three phone trials (My CarPlay, My AirPlay, Hotspot Drive): each has its own icon so
 * the owner can try them in the car side by side, keep the best and have the others removed.
 * Left: what the trial does, the steps, its buttons and a status line. Right: the sound check, which records
 * what kinds of sound the car plays while the trial runs (see PhoneSound) and goes out with "Send report".
 */
public abstract class TrialActivity extends AppCompatActivity {

    static final String PKG_LINK = "com.imotor.phoneconnect";            // the unit's phone link (CarPlay, AirPlay, AA)
    static final String PKG_MAPS = "com.google.android.apps.maps";
    static final String PKG_YT_MUSIC = "com.google.android.apps.youtube.music";

    protected TextView status;
    private TextView verdict, events, probeBtn;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 1000); }
    };

    /** Page title, e.g. "MY CARPLAY". */
    protected abstract String title();
    /** What the trial does and what it can't, in two or three sentences. */
    protected abstract String intro();
    /** Numbered steps for the car and the iPhone. */
    protected abstract String steps();
    /** Adds the trial's own buttons to the row. */
    protected abstract void addButtons(LinearLayout row);
    /** The status line, refreshed every second. */
    protected abstract String statusText();

    protected int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(ThemeStore.style(ThemeStore.theme(this)));
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        Diag.log("trial", "open " + getClass().getSimpleName());

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), dp(20));
        root.addView(Ui.header(this, title()));

        LinearLayout cols = new LinearLayout(this);
        cols.setPadding(0, dp(8), 0, 0);

        // left: the trial
        ScrollView ls = new ScrollView(this);
        ls.setVerticalScrollBarEnabled(false);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        left.setBackgroundResource(R.drawable.card_bg);
        left.setPadding(dp(24), dp(18), dp(24), dp(18));
        TextView in = Ui.text(this, intro(), 17, R.attr.cFg);
        in.setLineSpacing(0, 1.15f);
        left.addView(in);
        TextView st = Ui.text(this, steps(), 16, R.attr.cMuted);
        st.setLineSpacing(0, 1.2f);
        st.setPadding(0, dp(12), 0, 0);
        left.addView(st);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(16), 0, 0);
        addButtons(row);
        left.addView(row);
        status = Ui.text(this, "", 16, R.attr.cAccent);
        status.setPadding(0, dp(12), 0, 0);
        left.addView(status);
        ls.addView(left);
        cols.addView(ls, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.25f));

        // right: the sound check
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setBackgroundResource(R.drawable.card_bg);
        right.setPadding(dp(22), dp(18), dp(22), dp(18));
        TextView rl = Ui.text(this, "SOUND CHECK — what the car plays", 13, R.attr.cMuted);
        rl.setLetterSpacing(0.12f);
        right.addView(rl);
        verdict = Ui.text(this, "", 16, R.attr.cFg);
        verdict.setPadding(0, dp(8), 0, dp(8));
        right.addView(verdict);
        ScrollView es = new ScrollView(this);
        events = Ui.text(this, "", 14, R.attr.cMuted);
        es.addView(events);
        right.addView(es, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout rb = new LinearLayout(this);
        rb.setPadding(0, dp(10), 0, 0);
        probeBtn = Ui.pill(this, "", false);
        probeBtn.setOnClickListener(v -> {
            boolean on = !PhoneSound.probeWanted(this);
            PhoneSound.prefs(this).edit().putBoolean(PhoneSound.P_PROBE, on).apply();
            if (on) PhoneLinkService.sync(this);
            refresh();
        });
        rb.addView(probeBtn, Ui.pillParams(this, 0));
        TextView clear = Ui.pill(this, "Clear", false);
        clear.setOnClickListener(v -> { PhoneSound.clear(); refresh(); });
        rb.addView(clear, Ui.pillParams(this, 10));
        TextView rep = Ui.pill(this, "Send report", false);
        rep.setOnClickListener(v -> {
            if (!Diag.canSend()) { Toast.makeText(this, "Reports aren't set up in this build", Toast.LENGTH_LONG).show(); return; }
            if (!rep.getText().toString().equals("Send report")) return;
            rep.setText("Sending…");
            Diag.log("trial", "report from " + getClass().getSimpleName() + "; " + PhoneSound.verdict().replace('\n', ' '));
            Diag.send(this, (sent, err) -> {
                rep.setText("Send report");
                Toast.makeText(getApplicationContext(), sent != null ? "Report sent (" + sent + ")"
                        : "Couldn't send the report: " + err, Toast.LENGTH_LONG).show();
            });
        });
        rb.addView(rep, Ui.pillParams(this, 10));
        right.addView(rb);
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        rp.setMargins(dp(16), 0, 0, 0);
        cols.addView(right, rp);

        root.addView(cols, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        // the sound check runs whenever a trial is open, so a test drive is always recorded
        PhoneSound.prefs(this).edit().putBoolean(PhoneSound.P_PROBE, true).apply();
        PhoneLinkService.sync(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        PhoneLinkService.sync(this);
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
    }

    protected void refresh() {
        status.setText(statusText());
        verdict.setText(PhoneSound.verdict());
        events.setText(PhoneSound.recent());
        probeBtn.setText(PhoneSound.probeWanted(this) ? "Stop sound check" : "Start sound check");
    }

    // ---------- helpers for the trials ----------

    /** Opens an activity of another app by its class; falls back to the app's own start screen. */
    protected boolean openComponent(String pkg, String cls) {
        try {
            startActivity(new Intent(Intent.ACTION_MAIN).setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Diag.log("trial", "open " + cls);
            return true;
        } catch (Exception e) {
            Diag.err("trial", "open " + cls, e);
        }
        return openApp(pkg, false);
    }

    /** Opens an app; if it isn't installed, offers its Play Store page (when asked) and returns false. */
    protected boolean openApp(String pkg, boolean storeIfMissing) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i != null) {
            try {
                startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                Diag.log("trial", "open " + pkg);
                return true;
            } catch (Exception e) {
                Diag.err("trial", "open " + pkg, e);
            }
        }
        Diag.log("trial", pkg + " is not installed");
        if (storeIfMissing) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + pkg))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                Toast.makeText(this, "Not installed yet: install it from the Play Store, then come back", Toast.LENGTH_LONG).show();
                return false;
            } catch (Exception ignored) { }
        }
        Toast.makeText(this, "Not installed on this unit: " + pkg, Toast.LENGTH_LONG).show();
        return false;
    }

    protected boolean installed(String pkg) {
        try { getPackageManager().getPackageInfo(pkg, 0); return true; } catch (Exception e) { return false; }
    }

    protected TextView button(LinearLayout row, String label, boolean main, View.OnClickListener l) {
        TextView b = Ui.pill(this, label, main);
        b.setOnClickListener(l);
        row.addView(b, Ui.pillParams(this, row.getChildCount() == 0 ? 0 : 10));
        return b;
    }
}
