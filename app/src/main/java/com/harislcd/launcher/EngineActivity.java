package com.harislcd.launcher;

import android.Manifest;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The engine, read live from an ELM327 adapter in the car's OBD port (see Obd and Elm). Three tabs: Gauges (an RPM
 * dial and a tile for every reading the car reports, with its highest this session), Check engine (stored and
 * pending trouble codes in plain words; clearing them only with the car standing still) and Warnings (engine too
 * hot, battery not charging or overcharging). The Adapter pill picks a paired Bluetooth adapter or a Wi-Fi one.
 * Refreshes four times a second.
 */
public class EngineActivity extends AppCompatActivity {

    private static final int GAUGES = 0, CODES = 1, WARNINGS = 2, ADAPTER = 3;
    private static final int RED = 0xFFE53935;
    private static final int ASK_BT = 41;
    private boolean askedOnce;

    private int tab = GAUGES;
    private TextView stateLine, adapterPill;
    private final TextView[] tabs = new TextView[3];
    private FrameLayout content;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() { refresh(); ui.postDelayed(this, 250); }
    };

    // gauges
    private RpmDial dial;
    private LinearLayout tileGrid;
    private TextView gaugeNote;
    private String tileSig = "";
    private final List<Object[]> tiles = new ArrayList<>();   // {key, value view, max view, card}
    // check engine
    private List<String> stored, pending;
    private String codesNote;
    private boolean reading;
    private TextView clearPill, clearNote;
    // warnings
    private String warnSig = "";
    private LinearLayout warnList;
    // adapter
    private String pickKind;
    private EditText hostField;
    private TextView adapterState;

    private int dp(float v) { return Ui.dp(this, v); }

    private int col(int attr) { return ThemeStore.color(this, attr); }

    @Override
    protected void attachBaseContext(Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(ThemeStore.style(this, ThemeStore.theme(this)));
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), dp(12));
        LinearLayout head = Ui.header(this, "ENGINE");
        stateLine = Ui.text(this, "", 17, R.attr.cMuted);
        stateLine.setSingleLine(true);
        stateLine.setEllipsize(android.text.TextUtils.TruncateAt.END);
        stateLine.setGravity(Gravity.END);
        head.addView(stateLine, new LinearLayout.LayoutParams(dp(520), LinearLayout.LayoutParams.WRAP_CONTENT));
        adapterPill = Ui.pill(this, "Adapter", false);
        adapterPill.setOnClickListener(v -> show(tab == ADAPTER ? GAUGES : ADAPTER));
        head.addView(adapterPill, Ui.pillParams(this, 16));
        root.addView(head);

        LinearLayout bar = new LinearLayout(this);
        bar.setPadding(0, dp(10), 0, dp(12));
        String[] names = {"Gauges", "Check engine", "Warnings"};
        for (int i = 0; i < 3; i++) {
            final int t = i;
            tabs[i] = Ui.pill(this, names[i], false);
            tabs[i].setMinWidth(dp(150));
            tabs[i].setOnClickListener(v -> show(t));
            bar.addView(tabs[i], Ui.pillParams(this, i == 0 ? 0 : 12));
        }
        root.addView(bar);
        content = new FrameLayout(this);
        root.addView(content, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        Diag.log("obd", "engine page");
        show(Obd.chosen(this) ? GAUGES : ADAPTER);
        tabs[0].requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Obd.chosen(this) && Obd.kind(this).equals("bt") && !Obd.btPermission(this)) {
            if (!askedOnce) { askedOnce = true; askBluetooth(); }   // asking pauses and resumes this page: once only
        } else Obd.start(this);
        ui.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(tick);
    }

    private void askBluetooth() {
        if (Build.VERSION.SDK_INT >= 31) requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, ASK_BT);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != ASK_BT) return;
        Diag.log("obd", "bluetooth permission " + (Obd.btPermission(this) ? "granted" : "refused"));
        if (Obd.btPermission(this)) Obd.restart(this);
        if (tab == ADAPTER) show(ADAPTER);
    }

    // ---------------------------------------------------------------- tabs

    private void show(int t) {
        View f = getCurrentFocus();
        boolean inside = false;
        for (View v = f; v != null; v = v.getParent() instanceof View ? (View) v.getParent() : null) if (v == content) { inside = true; break; }
        Object ftag = inside ? f.getTag() : null;
        tab = t;
        for (int i = 0; i < 3; i++) style(tabs[i], i == t);
        style(adapterPill, t == ADAPTER);
        content.removeAllViews();
        dial = null;
        tileGrid = null;
        gaugeNote = null;
        clearPill = null;
        clearNote = null;
        warnList = null;
        adapterState = null;
        hostField = null;
        tileSig = "";
        warnSig = "";
        if (t == GAUGES) buildGauges();
        else if (t == CODES) buildCodes();
        else if (t == WARNINGS) buildWarnings();
        else buildAdapter();
        refresh();
        // a rebuild must not throw the remote's focus back to the top of the page
        if (inside) {
            View back = ftag == null ? null : content.findViewWithTag(ftag);
            if (back != null) back.requestFocus();
            else (t == ADAPTER ? adapterPill : tabs[t]).requestFocus();
        }
    }

    private void style(TextView p, boolean on) {
        int accent = col(R.attr.cAccent);
        p.setTextColor(on ? col(R.attr.cOnAccent) : col(R.attr.cFg));
        p.setBackground(Ui.focusable(this, on ? accent : col(R.attr.cCard), 28, 1, on ? accent : col(R.attr.cHair)));
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(dp(22), dp(16), dp(22), dp(16));
        return c;
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s.toUpperCase(Locale.US), 13, R.attr.cMuted);
        t.setLetterSpacing(0.1f);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }

    /** What to do when no adapter is chosen: two lines and a pill to choose one. */
    private View noAdapter() {
        LinearLayout c = card();
        c.setPadding(dp(30), dp(26), dp(30), dp(26));
        TextView t = Ui.text(this, "Needs an ELM327 OBD adapter plugged into the car's OBD port, under the steering wheel.", 24, R.attr.cFg);
        c.addView(t);
        TextView t2 = Ui.text(this, "Pair it in the unit's Bluetooth settings, or join its Wi-Fi, then choose it here.", 20, R.attr.cMuted);
        t2.setPadding(0, dp(10), 0, dp(18));
        c.addView(t2);
        TextView go = Ui.pill(this, "Choose adapter", true);
        go.setOnClickListener(v -> show(ADAPTER));
        LinearLayout row = new LinearLayout(this);
        row.addView(go, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(60)));
        c.addView(row);
        return c;
    }

    // ---------------------------------------------------------------- gauges

    private void buildGauges() {
        if (!Obd.chosen(this)) { content.addView(noAdapter(), new FrameLayout.LayoutParams(-1, -2)); return; }
        LinearLayout row = new LinearLayout(this);
        LinearLayout left = card();
        left.setGravity(Gravity.CENTER);
        left.setPadding(dp(10), dp(10), dp(10), dp(10));
        dial = new RpmDial(this);
        left.addView(dial, new LinearLayout.LayoutParams(dp(400), dp(400)));
        row.addView(left, new LinearLayout.LayoutParams(dp(430), LinearLayout.LayoutParams.MATCH_PARENT));
        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        gaugeNote = Ui.text(this, "", 20, R.attr.cMuted);
        gaugeNote.setPadding(dp(8), dp(4), 0, dp(10));
        right.addView(gaugeNote);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        tileGrid = new LinearLayout(this);
        tileGrid.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(tileGrid);
        right.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f);
        rp.setMargins(dp(16), 0, 0, 0);
        row.addView(right, rp);
        content.addView(row, new FrameLayout.LayoutParams(-1, -1));
    }

    /** name, unit, format for each tile. */
    private static String[] info(String key) {
        switch (key) {
            case "speed": return new String[]{"Speed", "km/h", "%.0f"};
            case "coolant": return new String[]{"Coolant", "°C", "%.0f"};
            case "load": return new String[]{"Engine load", "%", "%.0f"};
            case "throttle": return new String[]{"Throttle", "%", "%.0f"};
            case "iat": return new String[]{"Intake air", "°C", "%.0f"};
            case "map": return new String[]{"Intake pressure", "kPa", "%.0f"};
            case "maf": return new String[]{"Air flow", "g/s", "%.1f"};
            case "stft": return new String[]{"Short fuel trim", "%", "%+.1f"};
            case "ltft": return new String[]{"Long fuel trim", "%", "%+.1f"};
            case "timing": return new String[]{"Ignition timing", "°", "%.1f"};
            case "fuel": return new String[]{"Fuel level", "%", "%.0f"};
            case "ambient": return new String[]{"Outside air", "°C", "%.0f"};
            case "volts": return new String[]{"Battery", "V", "%.1f"};
            case "rpm": return new String[]{"Engine speed", "rpm", "%.0f"};
            default: return new String[]{key, "", "%.1f"};
        }
    }

    private void buildTiles(List<String> keys) {
        tileGrid.removeAllViews();
        tiles.clear();
        LinearLayout line = null;
        int n = 0;
        for (String k : keys) {
            if (k.equals("rpm")) continue;   // the dial shows it
            if (n % 4 == 0) {
                line = new LinearLayout(this);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(98));
                if (n > 0) lp.setMargins(0, dp(10), 0, 0);
                tileGrid.addView(line, lp);
            }
            String[] in = info(k);
            LinearLayout c = card();
            c.setPadding(dp(14), dp(10), dp(8), dp(8));
            c.addView(label(in[0]));
            LinearLayout vr = new LinearLayout(this);
            vr.setGravity(Gravity.BOTTOM);
            TextView v = Ui.text(this, "–", 30, R.attr.cFg);
            v.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
            v.setSingleLine(true);
            v.setIncludeFontPadding(false);
            vr.addView(v);
            TextView u = Ui.text(this, " " + in[1], 16, R.attr.cMuted);
            u.setSingleLine(true);
            u.setPadding(0, 0, 0, dp(3));
            vr.addView(u);
            vr.setPadding(0, dp(4), 0, 0);
            c.addView(vr);
            TextView m = Ui.text(this, "", 14, R.attr.cMuted);
            m.setSingleLine(true);
            c.addView(m);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (n % 4 != 0) cp.setMargins(dp(12), 0, 0, 0);
            line.addView(c, cp);
            tiles.add(new Object[]{k, v, m, c});
            n++;
        }
        // keep the last row's tiles the same width as the others
        while (line != null && n % 4 != 0) {
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -1, 1f);
            cp.setMargins(dp(12), 0, 0, 0);
            line.addView(new View(this), cp);
            n++;
        }
    }

    private static String fmt(String key, double v) {
        return Double.isNaN(v) ? "–" : String.format(Locale.US, info(key)[2], v);
    }

    private void refreshGauges() {
        if (dial == null) return;
        boolean on = Obd.connected();
        List<String> keys = on ? Obd.reportedKeys() : new ArrayList<>();
        String sig = on + "|" + keys;
        if (!sig.equals(tileSig)) { tileSig = sig; buildTiles(keys); }
        dial.set(Obd.value("rpm"), Obd.value("speed"), on && Obd.reads("rpm"), on);
        if (!on) gaugeNote.setText(Obd.state() == Obd.CONNECTING ? "Connecting to the adapter…" : Obd.stateText());
        else if (keys.isEmpty()) gaugeNote.setText("Connected, but the car reports none of these readings.");
        else gaugeNote.setText("Live from the car  ·  the small line is the highest since connecting");
        for (Object[] t : tiles) {
            String k = (String) t[0];
            double v = Obd.value(k), mx = Obd.max(k);
            TextView tv = (TextView) t[1];
            tv.setText(fmt(k, v));
            boolean bad = warn(k, v) != null;
            tv.setTextColor(bad ? RED : col(R.attr.cFg));
            ((TextView) t[2]).setText(Double.isNaN(mx) ? "" : "max " + fmt(k, mx) + " " + info(k)[1]);
        }
    }

    // ---------------------------------------------------------------- check engine

    private void buildCodes() {
        if (!Obd.chosen(this)) { content.addView(noAdapter(), new FrameLayout.LayoutParams(-1, -2)); return; }
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView read = Ui.pill(this, reading ? "Reading…" : "Read codes", true);
        read.setTag("read");
        read.setOnClickListener(v -> readCodes());
        row.addView(read, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(60)));
        clearPill = Ui.pill(this, "Clear codes", false);
        clearPill.setTag("clear");
        clearPill.setOnClickListener(v -> confirmClear());
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(60));
        cp.setMargins(dp(14), 0, 0, 0);
        row.addView(clearPill, cp);
        clearNote = Ui.text(this, "", 17, R.attr.cMuted);
        clearNote.setPadding(dp(18), 0, 0, 0);
        row.addView(clearNote, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        col.addView(row);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(14), 0, dp(8));
        scroll.addView(list);
        col.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        content.addView(col, new FrameLayout.LayoutParams(-1, -1));

        if (codesNote != null) {
            TextView n = Ui.text(this, codesNote, 20, R.attr.cMuted);
            n.setPadding(dp(6), dp(6), 0, dp(10));
            list.addView(n);
        }
        if (stored == null && pending == null) {
            if (codesNote == null) {
                TextView n = Ui.text(this, "Read codes asks the car why the check-engine light is on (stored codes) and what it is "
                        + "watching but has not yet confirmed (pending codes).", 20, R.attr.cMuted);
                n.setPadding(dp(6), dp(6), 0, 0);
                list.addView(n);
            }
            return;
        }
        if (stored.isEmpty() && pending.isEmpty()) {
            TextView n = Ui.text(this, "No trouble codes. The car's computers have nothing stored or pending.", 22, R.attr.cFg);
            n.setPadding(dp(6), dp(6), 0, 0);
            list.addView(n);
            return;
        }
        for (String c : stored) list.addView(codeRow(c, true));
        for (String c : pending) if (!stored.contains(c)) list.addView(codeRow(c, false));
    }

    private View codeRow(String code, boolean isStored) {
        LinearLayout c = card();
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);
        TextView name = Ui.text(this, code, 28, R.attr.cFg);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setTextColor(isStored ? RED : col(R.attr.cAccent));
        left.addView(name);
        left.addView(label(isStored ? "Stored" : "Pending"));
        c.addView(left, new LinearLayout.LayoutParams(dp(150), LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView ex = Ui.text(this, ObdCodes.explain(code), 20, R.attr.cFg);
        c.addView(ex, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(12));
        c.setLayoutParams(lp);
        return c;
    }

    private void readCodes() {
        if (reading) return;
        if (!Obd.connected()) { Toast.makeText(this, "Not connected to the adapter", Toast.LENGTH_SHORT).show(); return; }
        reading = true;
        codesNote = null;
        if (tab == CODES) show(CODES);
        Obd.readCodes((s, p, err) -> {
            reading = false;
            if (err != null) { codesNote = "Could not read the codes: " + err; }
            else { stored = s; pending = p; codesNote = null; }
            if (tab == CODES || tab == WARNINGS) show(tab);
        });
    }

    private boolean standing() {
        double v = Obd.value("speed");
        return Obd.connected() && !Double.isNaN(v) && v == 0;
    }

    private void confirmClear() {
        if (!standing()) { Toast.makeText(this, "Stop the car first: codes are cleared only at 0 km/h", Toast.LENGTH_SHORT).show(); return; }
        new AlertDialog.Builder(this)
                .setTitle("Clear the trouble codes?")
                .setMessage("This also turns off the check-engine light and resets the readiness checks, so an emissions test "
                        + "fails until the car has been driven for a while. A fault that is still there brings its code back.")
                .setPositiveButton("Clear codes", (d, w) -> {
                    if (!standing()) { Toast.makeText(this, "The car is moving: not cleared", Toast.LENGTH_SHORT).show(); return; }
                    Obd.clearCodes((ok, err) -> {
                        Toast.makeText(this, ok ? "Codes cleared" : "Not cleared: " + err, Toast.LENGTH_LONG).show();
                        if (ok) { stored = null; pending = null; readCodes(); }
                    });
                })
                .setNegativeButton("Keep", null)
                .show();
    }

    private void refreshCodes() {
        if (clearPill == null) return;
        boolean can = standing();
        clearPill.setEnabled(can);
        clearPill.setAlpha(can ? 1f : 0.45f);
        clearNote.setText(!Obd.connected() ? Obd.stateText() : can ? "" : "Clear codes works only with the car standing still.");
    }

    // ---------------------------------------------------------------- warnings

    /** A warning in plain words for this reading, or null when it is fine (or not known). */
    private static String warn(String key, double v) {
        if (Double.isNaN(v)) return null;
        if (key.equals("coolant") && v > 105)
            return String.format(Locale.US, "Engine too hot: coolant %.0f °C. Stop when safe and let it cool; open the coolant cap only when cold.", v);
        if (key.equals("volts")) {
            double rpm = Obd.value("rpm");
            if (v < 12.0 && !Double.isNaN(rpm) && rpm > 400)
                return String.format(Locale.US, "Battery %.1f V with the engine running: it is not being charged. Have the charging checked soon.", v);
            if (v > 15.2)
                return String.format(Locale.US, "Battery %.1f V: too high, the battery is being overcharged. Have the charging checked.", v);
        }
        return null;
    }

    private void buildWarnings() {
        if (!Obd.chosen(this)) { content.addView(noAdapter(), new FrameLayout.LayoutParams(-1, -2)); return; }
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        warnList = new LinearLayout(this);
        warnList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(warnList);
        content.addView(scroll, new FrameLayout.LayoutParams(-1, -1));
    }

    private void refreshWarnings() {
        if (warnList == null) return;
        List<String[]> rows = new ArrayList<>();   // {level: bad / ok / off, words}
        if (!Obd.connected()) rows.add(new String[]{"off", "Not connected: " + Obd.stateText()});
        else {
            double c = Obd.value("coolant");
            String w = warn("coolant", c);
            if (!Obd.reads("coolant")) rows.add(new String[]{"off", "Coolant temperature: this car does not report it."});
            else if (w != null) rows.add(new String[]{"bad", w});
            else if (Double.isNaN(c)) rows.add(new String[]{"off", "Coolant temperature: waiting for a reading."});
            else rows.add(new String[]{"ok", String.format(Locale.US, "Coolant %.0f °C: fine.", c)});
            double b = Obd.value("volts");
            w = warn("volts", b);
            if (!Obd.reads("volts")) rows.add(new String[]{"off", "Battery voltage: the adapter does not report it."});
            else if (w != null) rows.add(new String[]{"bad", w});
            else if (Double.isNaN(b)) rows.add(new String[]{"off", "Battery voltage: waiting for a reading."});
            else rows.add(new String[]{"ok", String.format(Locale.US, "Battery %.1f V: fine.", b)});
            if (stored != null && !stored.isEmpty())
                rows.add(new String[]{"bad", stored.size() + (stored.size() == 1 ? " trouble code is" : " trouble codes are")
                        + " stored: see Check engine."});
        }
        StringBuilder sb = new StringBuilder();
        for (String[] r : rows) sb.append(r[0]).append(r[1]).append('\n');
        if (sb.toString().equals(warnSig)) return;
        warnSig = sb.toString();
        warnList.removeAllViews();
        for (String[] r : rows) {
            LinearLayout c = card();
            c.setOrientation(LinearLayout.HORIZONTAL);
            c.setGravity(Gravity.CENTER_VERTICAL);
            TextView mark = Ui.text(this, r[0].equals("bad") ? "!" : r[0].equals("ok") ? "✓" : "–", 30, R.attr.cFg);
            mark.setTypeface(Typeface.DEFAULT_BOLD);
            mark.setGravity(Gravity.CENTER);
            mark.setTextColor(r[0].equals("bad") ? RED : r[0].equals("ok") ? col(R.attr.cAccent) : col(R.attr.cMuted));
            c.addView(mark, new LinearLayout.LayoutParams(dp(56), LinearLayout.LayoutParams.WRAP_CONTENT));
            TextView t = Ui.text(this, r[1], 22, R.attr.cFg);
            if (r[0].equals("bad")) t.setTextColor(RED);
            if (r[0].equals("off")) t.setTextColor(col(R.attr.cMuted));
            c.addView(t, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(12));
            warnList.addView(c, lp);
        }
    }

    // ---------------------------------------------------------------- adapter

    private void buildAdapter() {
        if (pickKind == null) pickKind = Obd.kind(this).isEmpty() ? "bt" : Obd.kind(this);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(0, 0, 0, dp(16));
        scroll.addView(col);
        content.addView(scroll, new FrameLayout.LayoutParams(-1, -1));

        // the state and connect / disconnect
        LinearLayout top = card();
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        adapterState = Ui.text(this, "", 22, R.attr.cFg);
        top.addView(adapterState, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView connect = Ui.pill(this, "Connect", true);
        connect.setTag("connect");
        connect.setOnClickListener(v -> connect());
        top.addView(connect, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(60)));
        TextView disconnect = Ui.pill(this, "Disconnect", false);
        disconnect.setTag("disconnect");
        disconnect.setOnClickListener(v -> { Obd.setAuto(this, false); Obd.stop(); refresh(); });
        LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(60));
        dlp.setMargins(dp(12), 0, 0, 0);
        top.addView(disconnect, dlp);
        col.addView(top);

        LinearLayout kinds = new LinearLayout(this);
        kinds.setGravity(Gravity.CENTER_VERTICAL);
        kinds.setPadding(0, dp(16), 0, dp(12));
        kinds.addView(Ui.text(this, "Adapter type", 18, R.attr.cMuted), new LinearLayout.LayoutParams(dp(150), LinearLayout.LayoutParams.WRAP_CONTENT));
        TextView bt = Ui.pill(this, "Bluetooth", pickKind.equals("bt"));
        bt.setTag("kind_bt");
        bt.setOnClickListener(v -> { pickKind = "bt"; if (!Obd.btPermission(this)) askBluetooth(); show(ADAPTER); refocus("kind_bt"); });
        kinds.addView(bt, new LinearLayout.LayoutParams(dp(170), dp(60)));
        TextView wifi = Ui.pill(this, "Wi-Fi", pickKind.equals("wifi"));
        wifi.setTag("kind_wifi");
        wifi.setOnClickListener(v -> { pickKind = "wifi"; show(ADAPTER); refocus("kind_wifi"); });
        LinearLayout.LayoutParams wl = new LinearLayout.LayoutParams(dp(170), dp(60));
        wl.setMargins(dp(12), 0, 0, 0);
        kinds.addView(wifi, wl);
        col.addView(kinds);

        if (pickKind.equals("wifi")) buildWifi(col); else buildBluetooth(col);
    }

    private void buildBluetooth(LinearLayout col) {
        List<String[]> devs = Obd.bonded(this);
        String chosen = Obd.kind(this).equals("bt") ? Obd.btAddress(this) : "";
        if (devs == null || devs.isEmpty()) {
            String why = Obd.bluetooth(this) == null
                    ? "Android cannot see this unit's Bluetooth (it may be the unit's own module). Use a Wi-Fi adapter instead."
                    : !Obd.btPermission(this) ? "Car LCD needs permission to use Bluetooth. Tap Bluetooth above to allow it."
                    : "No paired devices. Pair the adapter in the unit's Bluetooth settings (the PIN is usually 1234 or 0000), "
                    + "then come back. If it never shows here, use a Wi-Fi adapter.";
            TextView t = Ui.text(this, why, 20, R.attr.cMuted);
            t.setPadding(dp(6), dp(4), 0, dp(14));
            col.addView(t);
            LinearLayout row = new LinearLayout(this);
            TextView open = Ui.pill(this, "Bluetooth settings", false);
            open.setOnClickListener(v -> openSystem(Settings.ACTION_BLUETOOTH_SETTINGS));
            row.addView(open, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(60)));
            col.addView(row);
            return;
        }
        // adapters that look like OBD first
        List<String[]> sorted = new ArrayList<>();
        for (String[] d : devs) if (Obd.looksObd(d[0])) sorted.add(d);
        for (String[] d : devs) if (!Obd.looksObd(d[0])) sorted.add(d);
        col.addView(label("Paired devices: choose the adapter, then Connect"));
        for (String[] d : sorted) {
            boolean obd = Obd.looksObd(d[0]), on = d[1].equals(chosen);
            LinearLayout r = new LinearLayout(this);
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(dp(20), 0, dp(20), 0);
            r.setFocusable(true);
            r.setClickable(true);
            int accent = col(R.attr.cAccent);
            r.setBackground(Ui.focusable(this, on ? accent : col(R.attr.cCard), 20, obd ? 2 : 1, obd ? accent : col(R.attr.cHair)));
            TextView n = Ui.text(this, d[0], 21, R.attr.cFg);
            n.setSingleLine(true);
            n.setEllipsize(android.text.TextUtils.TruncateAt.END);
            if (on) n.setTextColor(col(R.attr.cOnAccent));
            r.addView(n, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            TextView hint = Ui.text(this, on ? "Chosen" : obd ? "Looks like an OBD adapter" : "", 16, R.attr.cMuted);
            if (on) hint.setTextColor(col(R.attr.cOnAccent));
            else if (obd) hint.setTextColor(accent);
            r.addView(hint);
            r.setTag("dev_" + d[1]);
            r.setOnClickListener(v -> {
                Obd.chooseBluetooth(this, d[1]);
                show(ADAPTER);
                refocus("dev_" + d[1]);
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(64));
            lp.setMargins(0, dp(10), 0, 0);
            col.addView(r, lp);
        }
    }

    private void buildWifi(LinearLayout col) {
        TextView t = Ui.text(this, "Join the adapter's Wi-Fi network first (often named WiFi_OBDII, V-LINK or similar). "
                + "Most adapters use " + Obd.DEFAULT_HOST + ".", 20, R.attr.cMuted);
        t.setPadding(dp(6), 0, 0, dp(14));
        col.addView(t);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        hostField = new EditText(this);
        hostField.setText(Obd.host(this));
        hostField.setSingleLine(true);
        hostField.setTextSize(21);
        hostField.setTextColor(col(R.attr.cFg));
        hostField.setHint("address:port");
        hostField.setHintTextColor(col(R.attr.cMuted));
        hostField.setPadding(dp(18), 0, dp(18), 0);
        hostField.setBackground(Ui.focusable(this, col(R.attr.cTile), 14, 1, col(R.attr.cHair)));
        hostField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        hostField.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
        row.addView(hostField, new LinearLayout.LayoutParams(dp(420), dp(60)));
        TextView def = Ui.pill(this, "Default", false);
        def.setOnClickListener(v -> hostField.setText(Obd.DEFAULT_HOST));
        LinearLayout.LayoutParams dl = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(60));
        dl.setMargins(dp(12), 0, 0, 0);
        row.addView(def, dl);
        TextView open = Ui.pill(this, "Wi-Fi settings", false);
        open.setOnClickListener(v -> openSystem(Settings.ACTION_WIFI_SETTINGS));
        LinearLayout.LayoutParams ol = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(60));
        ol.setMargins(dp(12), 0, 0, 0);
        row.addView(open, ol);
        col.addView(row);
    }

    private void connect() {
        if (pickKind.equals("wifi")) {
            String h = hostField == null ? Obd.host(this) : hostField.getText().toString();
            if (!Obd.chooseWifi(this, h)) { Toast.makeText(this, "Type the address as 192.168.0.10:35000", Toast.LENGTH_LONG).show(); return; }
        } else {
            if (!Obd.btPermission(this)) { askBluetooth(); return; }
            if (!Obd.kind(this).equals("bt") || Obd.btAddress(this).isEmpty()) {
                Toast.makeText(this, "Choose the adapter from the list first", Toast.LENGTH_SHORT).show();
                return;
            }
        }
        Obd.setAuto(this, true);
        Obd.restart(this);
        waitGauges = true;
        refresh();
    }

    /** After Connect on the adapter tab: the gauges come up by themselves once the car answers. */
    private boolean waitGauges;

    private void refocus(String tag) {
        View v = getWindow().getDecorView().findViewWithTag(tag);
        if (v != null) v.requestFocus();
    }

    private void openSystem(String action) {
        try { startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { Toast.makeText(this, "Not available on this unit", Toast.LENGTH_SHORT).show(); }
    }

    // ---------------------------------------------------------------- every 250 ms

    private void refresh() {
        int s = Obd.state();
        if (waitGauges && (s == Obd.CONNECTED || s == Obd.ERROR)) {
            waitGauges = false;
            if (s == Obd.CONNECTED && tab == ADAPTER) { show(GAUGES); return; }
        }
        stateLine.setText(Obd.stateText());
        stateLine.setTextColor(s == Obd.CONNECTED ? col(R.attr.cAccent) : s == Obd.ERROR ? RED : col(R.attr.cMuted));
        if (adapterState != null) {
            adapterState.setText(Obd.stateText());
            adapterState.setTextColor(s == Obd.ERROR ? RED : col(R.attr.cFg));
        }
        refreshGauges();
        refreshCodes();
        refreshWarnings();
    }

    // ---------------------------------------------------------------- the RPM dial

    /** 0 to 8000 rpm over 270°, a lit arc to the engine speed, a red band from 6500; the number and the speed inside. */
    static final class RpmDial extends View {
        static final float MAX = 8000f, RED_FROM = 6500f, START = 135f, SWEEP = 270f;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF(), outer = new RectF();
        private final int fg, muted, hair, accent, accent2, glow;
        private float shown;
        private double rpm = Double.NaN, speed = Double.NaN;
        private boolean reports, connected;
        private ValueAnimator anim;

        RpmDial(Context c) {
            super(c);
            fg = ThemeStore.color(c, R.attr.cFg);
            muted = ThemeStore.color(c, R.attr.cMuted);
            hair = ThemeStore.color(c, R.attr.cHair);
            accent = ThemeStore.color(c, R.attr.cAccent);
            accent2 = ThemeStore.color(c, R.attr.cAccent2);
            glow = ThemeStore.color(c, R.attr.cGlow);
            setContentDescription("Engine speed");
        }

        private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

        void set(double rpm, double speed, boolean reports, boolean connected) {
            boolean same = (Double.compare(rpm, this.rpm) == 0) && Double.compare(speed, this.speed) == 0
                    && reports == this.reports && connected == this.connected;
            this.rpm = rpm;
            this.speed = speed;
            this.reports = reports;
            this.connected = connected;
            if (same) return;
            float to = Double.isNaN(rpm) ? 0f : (float) Math.max(0, Math.min(MAX, rpm));
            if (anim != null) anim.cancel();
            anim = ValueAnimator.ofFloat(shown, to);
            anim.setDuration(240);
            anim.setInterpolator(new LinearInterpolator());
            anim.addUpdateListener(v -> { shown = (float) v.getAnimatedValue(); invalidate(); });
            anim.start();
        }

        @Override protected void onDetachedFromWindow() { if (anim != null) anim.cancel(); super.onDetachedFromWindow(); }

        private static float ang(float v) { return START + SWEEP * v / MAX; }

        @Override
        protected void onDraw(Canvas c) {
            float s = Math.min(getWidth(), getHeight()), cx = getWidth() / 2f, cy = getHeight() / 2f;
            float band = dp(16), rad = s / 2f - band;
            r.set(cx - rad, cy - rad, cx + rad, cy + rad);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setStrokeWidth(band);
            p.setColor(hair);
            c.drawArc(r, START, SWEEP, false, p);
            // the red band at the top of the range
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setStrokeWidth(band * 0.4f);
            p.setColor(RED);
            float rr = rad + band * 0.3f;
            outer.set(cx - rr, cy - rr, cx + rr, cy + rr);
            c.drawArc(outer, ang(RED_FROM), SWEEP * (MAX - RED_FROM) / MAX, false, p);
            boolean over = shown >= RED_FROM;
            if (shown > 20) {
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(glow);
                p.setStrokeWidth(band * 2f);
                c.drawArc(r, START, SWEEP * shown / MAX, false, p);
                p.setColor(over ? RED : accent);
                p.setStrokeWidth(band);
                c.drawArc(r, START, SWEEP * shown / MAX, false, p);
            }
            // ticks every 500, numbers every 1000 (in thousands)
            float tickOut = rad - band / 2f - dp(8);
            p.setStrokeCap(Paint.Cap.BUTT);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(dp(22));
            for (int v = 0; v <= MAX; v += 500) {
                boolean major = v % 1000 == 0;
                double a = Math.toRadians(ang(v));
                float cos = (float) Math.cos(a), sin = (float) Math.sin(a), len = dp(major ? 14 : 7);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(major ? 3 : 1.5f));
                p.setColor(v >= RED_FROM ? RED : major ? fg : muted);
                c.drawLine(cx + cos * tickOut, cy + sin * tickOut, cx + cos * (tickOut - len), cy + sin * (tickOut - len), p);
                if (major) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(v >= RED_FROM ? RED : muted);
                    float tr = tickOut - len - dp(20);
                    c.drawText(String.valueOf(v / 1000), cx + cos * tr, cy + sin * tr + dp(8), p);
                }
            }
            // the number
            p.setStyle(Paint.Style.FILL);
            p.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
            p.setColor(over ? RED : fg);
            p.setTextSize(dp(76));
            String big = !connected || !reports || Double.isNaN(rpm) ? "–" : String.format(Locale.US, "%,d", Math.round(rpm));
            c.drawText(big, cx, cy + dp(10), p);
            p.setTypeface(Typeface.DEFAULT);
            p.setTextSize(dp(17));
            p.setColor(muted);
            p.setLetterSpacing(0.2f);
            c.drawText("RPM", cx, cy + dp(42), p);
            p.setLetterSpacing(0f);
            if (connected && !Double.isNaN(speed)) {
                p.setTextSize(dp(26));
                p.setColor(fg);
                c.drawText(String.format(Locale.US, "%.0f km/h", speed), cx, cy + dp(84), p);
            }
            // in the gap at the bottom: a hybrid often drives on electricity with the engine stopped
            if (connected && reports && !Double.isNaN(rpm) && rpm < 1) {
                p.setTextSize(dp(22));
                p.setColor(accent2);
                c.drawText("Engine resting", cx, cy + dp(158), p);
            }
        }
    }
}
