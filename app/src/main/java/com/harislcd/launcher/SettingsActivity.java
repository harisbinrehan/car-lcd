package com.harislcd.launcher;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

/**
 * Car LCD's own settings (the Settings tile on the home screen still opens the unit's settings). Opened from
 * the Themes page. Deleted themes, the driving aids, the look, the phone hotspot, updates and bug reports.
 */
public class SettingsActivity extends AppCompatActivity {

    // switch key, label, what it does, on by default
    static final Object[][] SWITCHES = {
            {"f_dim", "Night dimming", "With the car's lights on and the car moving, everything but the speed and the clock dims.", true},
            {"f_focus", "Driving focus", "Above 10 km/h, Apps, Themes and Settings step aside and Now Playing gets bigger.", true},
            {"f_fade", "Smooth changes", "Theme and light / dark changes fade over instead of jumping.", true},
            {"f_glow", "Album-art glow", "A soft light along the bottom of the screen in the colour of the song's artwork.", true},
            {"f_map", "Map on the Android Auto tile", "A live map of where you are inside the Android Auto tile (a tap still "
                    + "opens Android Auto). The map comes from OpenStreetMap over the internet and is kept on the unit.", true},
            {"f_aa_big", "Big Android Auto map", "In the Glass layouts: the map fills the space right of the car and "
                    + "takes the Android Auto tile's place in the dock. Needs the map above.", false},
            {"f_car", "The car on the home screen", "In every theme and moving layout. Off, the background shows whole and "
                    + "sharp; on, a static theme's photo is softly blurred behind the car so the car stands out.", true},
            {"f_dust", "Dust and spray on the road", "In the moving backgrounds: the dust, snow or water the wheels throw "
                    + "up, sand blowing across the road and dust in the desert air.", true},
            {"f_chime", "Speed warning sound", "A short chime when the car goes over the speed limit above.", false},
            {"f_annotate", "Pen button", "A round pen on the home screen: tap it and draw on the screen with a finger, like "
                    + "Google Meet's annotate. Drag it to put it anywhere.", true},
    };
    static final int[] LIMITS = {0, 60, 80, 100, 120, 140};

    private LinearLayout page;
    private TextView net;
    private final android.os.Handler ui = new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable netTick = new Runnable() {
        @Override public void run() { if (net != null) net.setText(Hotspot.status(SettingsActivity.this)); ui.postDelayed(this, 3000); }
    };

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        setTheme(ThemeStore.style(this, ThemeStore.theme(this)));
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), 0);
        LinearLayout head = Ui.header(this, "CAR LCD SETTINGS");
        // 2.35: the home screen's Settings opens this page; the unit's own settings are one tap away here
        TextView unit = Ui.pill(this, "Unit settings", false);
        unit.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_settings, 0, 0, 0);
        unit.setCompoundDrawablePadding(dp(10));
        unit.setContentDescription("The head unit's own Android settings");
        unit.setOnClickListener(v -> openUnitSettings());
        head.addView(unit, Ui.pillParams(this, 0));
        root.addView(head);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(0, dp(4), 0, dp(24));
        scroll.addView(page);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        build();
        String focus = getIntent().getStringExtra("focus");          // back where it was after the accent changed
        if (focus != null) {
            getIntent().removeExtra("focus");
            scroll.post(() -> {
                View v = page.findViewWithTag(focus);
                if (v == null) return;
                android.graphics.Rect r = new android.graphics.Rect();
                v.getDrawingRect(r);
                page.offsetDescendantRectToMyCoords(v, r);
                scroll.scrollTo(0, Math.max(0, r.top - dp(160)));
                v.requestFocus();
            });
        }
    }

    @Override protected void onResume() { super.onResume(); ui.post(netTick); Updater.continueIfWaiting(this); }

    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(netTick); }

    private void build() {
        page.removeAllViews();
        // two columns: themes and driving on the left, look, internet and the app on the right
        LinearLayout cols = new LinearLayout(this);
        LinearLayout left = column(), right = column();
        cols.addView(left, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        rp.setMargins(dp(18), 0, 0, 0);
        cols.addView(right, rp);
        page.addView(cols);

        // ---- themes
        LinearLayout themes = card(left, "Themes");
        int gone = ThemeStore.deleted(this).size();
        TextView restore = Ui.pill(this, gone == 0 ? "No deleted themes" : "Restore deleted themes (" + gone + ")", false);
        restore.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_restore, 0, 0, 0);
        restore.setCompoundDrawablePadding(dp(10));
        restore.setEnabled(gone > 0);
        restore.setAlpha(gone > 0 ? 1f : 0.55f);
        restore.setOnClickListener(v -> {
            int n = ThemeStore.restoreAll(this);
            Diag.log("settings", "restored " + n + " themes");
            Toast.makeText(this, n + (n == 1 ? " theme is back" : " themes are back") + " on the Themes page", Toast.LENGTH_LONG).show();
            build();
        });
        // The two buttons side by side with a clear gap (2.27; they were stacked almost touching).
        LinearLayout themeBtns = new LinearLayout(this);
        themeBtns.setOrientation(LinearLayout.HORIZONTAL);
        themeBtns.setGravity(Gravity.CENTER_VERTICAL);
        themeBtns.addView(restore, Ui.pillParams(this, 0));
        themes.addView(themeBtns);
        if (RealPhotos.LIST.length > 0 || Vehicles.CREDITS.length > 0) {
            // the Real backgrounds are other people's photographs, published under licences that ask for their names
            TextView credits = Ui.pill(this, "Photo credits", false);
            credits.setOnClickListener(v -> {
                StringBuilder sb = new StringBuilder("The Real backgrounds are photographs from Wikimedia Commons, colour-graded "
                        + "for Car LCD. A photo under CC BY-SA keeps that licence.\n");
                for (String[] r : RealPhotos.LIST) sb.append("\n").append(r[1]).append(": ").append(r[3]).append("\n");
                if (Vehicles.CREDITS.length > 0) {
                    sb.append("\nThe traffic on the road: photographs from Wikimedia Commons, cut out, number plates blanked.\n");
                    for (String[] r : Vehicles.CREDITS) sb.append("\n").append(r[0]).append(": ").append(r[1]).append("\n");
                }
                sb.append("\nThe map on the Android Auto tile: \u00a9 OpenStreetMap contributors (openstreetmap.org/copyright).\n");
                new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Photo credits").setMessage(sb)
                        .setPositiveButton("OK", null).show();
            });
            themeBtns.addView(credits, Ui.pillParams(this, 16));
        }

        // ---- driving
        LinearLayout drive = card(left, "Driving");
        drive.addView(Ui.text(this, "Speed warning: the speed turns red above", 17, R.attr.cFg));
        LinearLayout limits = new LinearLayout(this);
        limits.setPadding(0, dp(10), 0, dp(6));
        int limit = ThemeStore.speedLimit(this);
        for (int i = 0; i < LIMITS.length; i++) {
            final int l = LIMITS[i];
            TextView p = Ui.pill(this, l == 0 ? "Off" : l + "", l == limit);
            p.setOnClickListener(v -> { ThemeStore.setSpeedLimit(this, l); Diag.log("settings", "speed limit " + l); build(); });
            limits.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        limits.addView(Ui.text(this, "km/h", 16, R.attr.cMuted), new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        ((LinearLayout.LayoutParams) limits.getChildAt(limits.getChildCount() - 1).getLayoutParams()).setMargins(dp(10), dp(16), 0, 0);
        drive.addView(limits);
        for (Object[] s : SWITCHES) if (s[0].equals("f_chime") || s[0].equals("f_dim") || s[0].equals("f_focus")) toggle(drive, s);
        TextView trip = Ui.pill(this, "Trip computer and parked spot", false);
        trip.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_nav, 0, 0, 0);
        trip.setCompoundDrawablePadding(dp(10));
        trip.setOnClickListener(v -> startActivity(new Intent(this, DriveActivity.class)));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(56));
        tp.setMargins(0, dp(10), 0, 0);
        drive.addView(trip, tp);

        // ---- 2.29: prayer times and the parked clock
        LinearLayout extra = card(left, "Prayer times and parked clock");
        TextView pr = Ui.pill(this, "Prayer times, Qibla and Islamic date", false);
        pr.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_prayer, 0, 0, 0);
        pr.setCompoundDrawablePadding(dp(10));
        pr.setOnClickListener(v -> startActivity(new Intent(this, PrayerActivity.class)));
        extra.addView(pr, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(56)));
        extra.addView(sub("Parked clock: a calm full-screen clock after the car has stood still this long with nobody touching the screen"));
        LinearLayout amb = new LinearLayout(this);
        int am = getSharedPreferences("carlcd", MODE_PRIVATE).getInt("ambient_min", 5);
        int[] ams = {0, 2, 5, 10, 15};
        for (int i = 0; i < ams.length; i++) {
            final int k = ams[i];
            TextView p = Ui.pill(this, k == 0 ? "Off" : k + " min", k == am);
            p.setTag("amb" + k);
            p.setOnClickListener(v -> { getSharedPreferences("carlcd", MODE_PRIVATE).edit().putInt("ambient_min", k).apply();
                Diag.log("settings", "parked clock " + k); rebuildAt("amb" + k); });
            amb.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        extra.addView(scrollRow(amb));

        // ---- 2.33: the car's make and model (home screen and welcome) and the welcome's badge
        LinearLayout carC = card(left, "Your car");
        android.content.SharedPreferences cp = getSharedPreferences("carlcd", MODE_PRIVATE);
        carC.addView(sub("Make (the welcome's badge, and the name on the home screen in Atlas, Gazette, Kumiko and Trail)"));
        LinearLayout mk = new LinearLayout(this);
        String curMake = Welcome.make(this);
        boolean listed = false;
        for (int i = 0; i < Welcome.MAKES.length; i++) {
            final String m = Welcome.MAKES[i];
            boolean on = m.equalsIgnoreCase(curMake);
            listed |= on;
            TextView p = Ui.pill(this, m, on);
            p.setTag("c_make" + m);
            p.setOnClickListener(v -> { cp.edit().putString("car_make", m).apply(); Diag.log("settings", "car make " + m); rebuildAt("c_make" + m); });
            mk.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        final String typed = listed ? "" : curMake;
        TextView other = Ui.pill(this, listed ? "Other…" : "Other: " + curMake, !listed);
        other.setTag("c_makeother");
        other.setOnClickListener(v -> askText("Make", "The car's make, e.g. Kia", typed, 20, "car_make", "c_makeother"));
        mk.addView(other, Ui.pillParams(this, 8));
        carC.addView(scrollRow(mk));
        LinearLayout md = new LinearLayout(this);
        String curModel = Welcome.model(this);
        TextView model = Ui.pill(this, curModel.isEmpty() ? "Model: not set" : "Model: " + curModel, false);
        model.setTag("c_model");
        model.setOnClickListener(v -> askText("Model", "The car's model, e.g. Vitz Hybrid", Welcome.model(this), 24, "car_model", "c_model"));
        md.addView(model, Ui.pillParams(this, 0));
        carC.addView(scrollRow(md));
        carC.addView(sub("Welcome badge (in the glowing ring when the car starts)"));
        LinearLayout lg = new LinearLayout(this);
        String curLogo = Welcome.logo(this);
        String[] lk = {"make", "initial", "pic"};
        String[] ln = {curMake, "Your initial", Welcome.ownLogo(this).exists() ? "Your picture" : "Your picture…"};
        for (int i = 0; i < lk.length; i++) {
            final String k = lk[i];
            TextView p = Ui.pill(this, ln[i], k.equals(curLogo));
            p.setTag("c_logo" + k);
            p.setOnClickListener(v -> {
                if (k.equals("pic") && !Welcome.ownLogo(this).exists()) { pickLogo(); return; }
                if (k.equals("initial") && Welcome.name(this).trim().isEmpty()) { askName(); }
                cp.edit().putString("welcome_logo", k).apply();
                rebuildAt("c_logo" + k);
            });
            lg.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        if (Welcome.ownLogo(this).exists()) {
            TextView again = Ui.pill(this, "Choose another picture", false);
            again.setOnClickListener(v -> pickLogo());
            lg.addView(again, Ui.pillParams(this, 8));
        }
        TextView seeW = Ui.pill(this, "Try the welcome", true);
        seeW.setOnClickListener(v -> Welcome.show(this, WelcomeView.WELCOME));
        lg.addView(seeW, Ui.pillParams(this, 8));
        carC.addView(scrollRow(lg));
        carC.addView(sub("The make's name is drawn in Car LCD's own chrome letters. For the maker's real emblem, save a picture of "
                + "it on the unit and choose it with Your picture (it is kept only on this unit)."));

        // ---- 2.31: the welcome when the car starts, the goodbye when it is switched off
        LinearLayout wel = card(left, "Welcome and goodbye");
        android.content.SharedPreferences wp = getSharedPreferences("carlcd", MODE_PRIVATE);
        String nm = Welcome.name(this);
        TextView name = Ui.pill(this, nm.isEmpty() ? "Your name: not set" : "Your name: " + nm, false);
        name.setTag("w_name");
        name.setOnClickListener(v -> askName());
        wel.addView(name, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(56)));
        toggle(wel, new Object[]{"welcome", "Welcome on start", "When the car starts: the badge glows in, your car rises out of the "
                + "dark with its lamps on, and a greeting plays over the music.", true});
        wel.addView(sub("When"));
        LinearLayout gaps = new LinearLayout(this);
        int gp = Welcome.gap(this);
        int[] gv = {0, 30, 120};
        String[] gn = {"Every start", "After 30 min off", "After 2 h off"};
        for (int i = 0; i < gv.length; i++) {
            final int k = gv[i];
            TextView p = Ui.pill(this, gn[i], k == gp);
            p.setTag("w_gap" + k);
            p.setOnClickListener(v -> { wp.edit().putInt("welcome_gap", k).apply(); rebuildAt("w_gap" + k); });
            gaps.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        wel.addView(scrollRow(gaps));
        wel.addView(sub("Sound"));
        LinearLayout snd = new LinearLayout(this);
        String cur = Welcome.sound(this);
        String[] sk = {"voice", "chime", "own", "none"};
        String[] sn = {"Your name spoken", "Chime (as goodbye)", "Your own sound", "None"};
        for (int i = 0; i < sk.length; i++) {
            final String k = sk[i];
            TextView p = Ui.pill(this, sn[i], k.equals(cur));
            p.setTag("w_snd" + k);
            p.setOnClickListener(v -> {
                if (k.equals("own") && Welcome.ownSound(this).length() == 0) { pickSound(); return; }
                wp.edit().putString("welcome_sound", k).apply();
                rebuildAt("w_snd" + k);
            });
            snd.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        wel.addView(scrollRow(snd));
        TextView sndNote = sub(Welcome.ownSound(this).length() > 0 ? "Your own sound is kept (up to 20 seconds plays)." : "");
        if ("voice".equals(cur)) {
            wel.addView(sub("Voice"));
            LinearLayout vr = new LinearLayout(this);
            String cv = Welcome.voice(this);
            for (int i = 0; i < Welcome.VOICE_KEYS.length; i++) {
                final String k = Welcome.VOICE_KEYS[i];
                TextView p = Ui.pill(this, Welcome.VOICE_NAMES[i], k.equals(cv));
                p.setTag("w_voice" + k);
                p.setOnClickListener(v -> {
                    wp.edit().putString("welcome_voice", k).apply();
                    Welcome.sayNow(this);                     // hear it at once
                    rebuildAt("w_voice" + k);
                });
                vr.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
                if (i == 2) { wel.addView(scrollRow(vr)); vr = new LinearLayout(this); }     // the men, then the women
            }
            wel.addView(scrollRow(vr));
            String said = "\u201c" + WelcomeView.greeting() + (nm.isEmpty() ? "" : ", " + nm) + "\u201d";
            Welcome.describeVoice(this, how -> sndNote.setText(how.isEmpty()
                    ? "This unit has no voice installed, so the chime plays instead."
                    : how.startsWith("the unit's own")
                    ? "The unit says " + said + ". It has no men's and women's voices of its own, so its voice is made deeper or lighter."
                    : how.contains("pitch changed")
                    ? "The unit says " + said + ". The unit has fewer voices than choices, so this one is a voice made deeper "
                      + "or lighter. Get more voices downloads English (India) or English (UK) in the unit's speech engine (needs internet)."
                    : "The unit says " + said + ". Tap a voice to hear it."));
            LinearLayout vb = new LinearLayout(this);
            TextView more = Ui.pill(this, "Get more voices", false);
            more.setOnClickListener(v -> {
                // the engine's own voice downloads, else Android's text-to-speech settings (no lookup first: Android 11
                // hides other apps' screens from a lookup, not from starting them)
                try { startActivity(new Intent(android.speech.tts.TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA)); }
                catch (Exception e) {
                    try { startActivity(new Intent("com.android.settings.TTS_SETTINGS")); }
                    catch (Exception e2) { android.widget.Toast.makeText(this, "This unit cannot add voices", android.widget.Toast.LENGTH_SHORT).show(); }
                }
            });
            vb.addView(more, Ui.pillParams(this, 0));
            wel.addView(scrollRow(vb));
        }
        wel.addView(sndNote);
        LinearLayout wb = new LinearLayout(this);
        TextView file = Ui.pill(this, Welcome.ownSound(this).length() > 0 ? "Choose another sound" : "Choose a sound file", false);
        file.setOnClickListener(v -> pickSound());
        wb.addView(file, Ui.pillParams(this, 0));
        TextView tryW = Ui.pill(this, "Try the welcome", true);
        tryW.setOnClickListener(v -> Welcome.show(this, WelcomeView.WELCOME));
        wb.addView(tryW, Ui.pillParams(this, 8));
        wel.addView(scrollRow(wb));
        toggle(wel, new Object[]{"goodbye", "Goodbye on switch-off", "The car's lamps blink as if locking, today's drive shows, then "
                + "the screen fades to black. Needs a unit that stays on a few seconds after the key.", true});
        LinearLayout gb = new LinearLayout(this);
        TextView tryG = Ui.pill(this, "Try the goodbye", false);
        tryG.setOnClickListener(v -> Welcome.show(this, WelcomeView.GOODBYE));
        gb.addView(tryG, Ui.pillParams(this, 0));
        boolean over = Welcome.canOverlay(this);
        TextView ov = Ui.pill(this, over ? "Shows over other apps: allowed" : "Allow it over other apps", false);
        ov.setEnabled(!over);
        ov.setAlpha(over ? 0.6f : 1f);
        ov.setOnClickListener(v -> {
            try { startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    android.net.Uri.parse("package:" + getPackageName()))); }
            catch (Exception e) { openSystem(android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION); }
        });
        gb.addView(ov, Ui.pillParams(this, 8));
        wel.addView(scrollRow(gb));
        wel.addView(sub(over ? "The welcome shows even when the car starts in Android Auto or the radio."
                : "Without this, the welcome waits for the home screen (it won't show over Android Auto)."));

        // ---- look
        LinearLayout look = card(right, "Look");
        for (Object[] s : SWITCHES) if (s[0].equals("f_car") || s[0].equals("f_fade") || s[0].equals("f_glow") || s[0].equals("f_map") || s[0].equals("f_aa_big") || s[0].equals("f_dust")) toggle(look, s);
        look.addView(sub("Accent colour (icons, buttons, dials; every theme)"));
        LinearLayout acc = new LinearLayout(this);
        String curAcc = ThemeStore.accent(this);
        boolean darkCards = ThemeStore.darkCards(this);
        for (int i = 0; i < ThemeStore.ACCENTS.length; i++) {
            Object[] ac = ThemeStore.ACCENTS[i];
            final String k = (String) ac[0];
            TextView p = Ui.pill(this, (String) ac[1], k.equals(curAcc));
            p.setTag("acc_" + k);
            // a dot of the colour it gives in this theme (the theme's own accent for "Theme's own")
            int dot = k.isEmpty() ? (curAcc.isEmpty() ? ThemeStore.color(this, R.attr.cAccent) : themeAccent())
                    : (Integer) ac[darkCards ? 3 : 2];
            android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
            d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            d.setColor(dot);
            d.setStroke(Ui.dp(this, 2), k.equals(curAcc) ? ThemeStore.color(this, R.attr.cOnAccent) : ThemeStore.color(this, R.attr.cHair));
            d.setSize(Ui.dp(this, 18), Ui.dp(this, 18));
            p.setCompoundDrawablesWithIntrinsicBounds(d, null, null, null);
            p.setCompoundDrawablePadding(Ui.dp(this, 10));
            p.setContentDescription("Accent colour " + ac[1] + (k.equals(curAcc) ? ", chosen" : ""));
            p.setOnClickListener(v -> {
                if (k.equals(ThemeStore.accent(this))) return;
                ThemeStore.setAccent(this, k);
                Diag.log("accent", k.isEmpty() ? "theme's own" : k);
                getIntent().putExtra("focus", "acc_" + k);
                recreate();                       // this page takes the new colour at once; the others when they open
            });
            acc.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        look.addView(scrollRow(acc));

        // ---- annotate: the pen on the home screen, and what it starts with
        LinearLayout ann = card(right, "Annotate");
        for (Object[] s : SWITCHES) if (s[0].equals("f_annotate")) toggle(ann, s);
        android.content.SharedPreferences ap = getSharedPreferences("carlcd", MODE_PRIVATE);
        ann.addView(sub("Pen"));
        LinearLayout tools = new LinearLayout(this);
        int tool = ap.getInt("ann_tool", AnnotateView.MAGIC);
        for (int i = 0; i < AnnotateView.ERASER; i++) {
            final int t = i;
            TextView p = Ui.pill(this, AnnotateView.TOOLS[i], i == tool);
            p.setTag("ann_tool" + i);
            p.setOnClickListener(v -> { ap.edit().putInt("ann_tool", t).apply(); rebuildAt("ann_tool" + t); });
            tools.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        ann.addView(scrollRow(tools));
        ann.addView(sub("Colour"));
        LinearLayout swatches = new LinearLayout(this);
        swatches.setGravity(Gravity.CENTER_VERTICAL);
        int colour = ap.getInt("ann_colour", 1), fgc = ThemeStore.color(this, R.attr.cFg), hairc = ThemeStore.color(this, R.attr.cHair);
        for (int i = 0; i < AnnotateView.COLOURS.length; i++) {
            final int k = i;
            View sw = new View(this);
            android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
            d.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            d.setColor(AnnotateView.COLOURS[i]);
            d.setStroke(dp(i == colour ? 4 : 1.5f), i == colour ? fgc : hairc);
            sw.setBackground(d);
            sw.setFocusable(true);
            sw.setClickable(true);
            sw.setContentDescription(AnnotateView.COLOUR_NAMES[i]);
            sw.setTag("ann_colour" + i);
            sw.setOnClickListener(v -> { ap.edit().putInt("ann_colour", k).apply(); rebuildAt("ann_colour" + k); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(48), dp(48));
            lp.setMargins(dp(i == 0 ? 0 : 10), 0, 0, 0);
            swatches.addView(sw, lp);
        }
        ann.addView(swatches);
        ann.addView(sub("Thickness"));
        LinearLayout sizes = new LinearLayout(this);
        int size = ap.getInt("ann_size", 1);
        for (int i = 0; i < AnnotateView.SIZES.length; i++) {
            final int k = i;
            TextView p = Ui.pill(this, AnnotateView.SIZES[i], i == size);
            p.setTag("ann_size" + i);
            p.setOnClickListener(v -> { ap.edit().putInt("ann_size", k).apply(); rebuildAt("ann_size" + k); });
            sizes.addView(p, Ui.pillParams(this, i == 0 ? 0 : 8));
        }
        ann.addView(sizes);
        ann.addView(sub("Whiteboard colour (Whiteboard is in the drawing controls)"));
        LinearLayout boardsRow = new LinearLayout(this);
        int boardSel = ap.getInt("ann_board", 0);
        for (int i = 0; i < AnnotateView.BOARDS.length; i++) {
            final int k = i;
            View sw = new View(this);
            android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable();
            d.setCornerRadius(dp(10));
            d.setColor(AnnotateView.BOARDS[i]);
            d.setStroke(dp(i == boardSel ? 4 : 1.5f), i == boardSel ? fgc : hairc);
            sw.setBackground(d);
            sw.setFocusable(true);
            sw.setClickable(true);
            sw.setContentDescription(AnnotateView.BOARD_NAMES[i] + " board");
            sw.setTag("ann_board" + i);
            sw.setOnClickListener(v -> { ap.edit().putInt("ann_board", k).apply(); rebuildAt("ann_board" + k); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(64), dp(44));
            lp.setMargins(dp(i == 0 ? 0 : 10), 0, 0, 0);
            boardsRow.addView(sw, lp);
        }
        ann.addView(boardsRow);

        // ---- internet through the phone
        LinearLayout inet = card(right, "Internet from the phone");
        net = Ui.text(this, Hotspot.status(this), 17, R.attr.cFg);
        inet.addView(net);
        TextView how = Ui.text(this, "Turn on the phone's hotspot and enter its name and password once. The unit then joins it "
                + "by itself whenever it can (the first time, Android asks you to allow it). With wireless Android Auto the "
                + "unit's Wi-Fi is busy with the phone, so this may only work while Android Auto is not connected; the "
                + "phone's Bluetooth internet sharing is the other way to try.", 14, R.attr.cMuted);
        how.setPadding(0, dp(6), 0, dp(10));
        inet.addView(how);
        EditText ssid = field("Hotspot name", false);
        ssid.setText(Hotspot.name(this));
        inet.addView(ssid, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        EditText pass = field(Hotspot.hasPassword(this) ? "Password (saved; type to change)" : "Password", true);
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56));
        fp.setMargins(0, dp(8), 0, 0);
        inet.addView(pass, fp);
        LinearLayout btns = new LinearLayout(this);
        btns.setPadding(0, dp(10), 0, 0);
        TextView save = Ui.pill(this, "Save and join", true);
        save.setOnClickListener(v -> {
            String err = Hotspot.save(this, ssid.getText().toString(), pass.getText().toString());
            pass.setText("");
            Toast.makeText(this, err == null ? (ssid.getText().toString().trim().isEmpty() ? "Hotspot removed"
                    : "Saved. The unit joins it when it is in range.") : "Couldn't save: " + err, Toast.LENGTH_LONG).show();
            build();
        });
        btns.addView(save, Ui.pillParams(this, 0));
        TextView wifi = Ui.pill(this, "Wi-Fi settings", false);
        wifi.setOnClickListener(v -> openSystem(android.provider.Settings.ACTION_WIFI_SETTINGS));
        btns.addView(wifi, Ui.pillParams(this, 10));
        TextView bt = Ui.pill(this, "Bluetooth settings", false);
        bt.setOnClickListener(v -> openSystem(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS));
        btns.addView(bt, Ui.pillParams(this, 10));
        inet.addView(btns);

        // ---- the app
        LinearLayout app = card(right, "App");
        LinearLayout ab = new LinearLayout(this);
        TextView ver = Ui.pill(this, "Version " + Updater.installedName(this) + "  ·  Check for updates", false);
        ver.setOnClickListener(v -> {
            ver.setText("Checking…");
            Updater.check(this, (newer, err) -> {
                ver.setText("Version " + Updater.installedName(this) + "  ·  Check for updates");
                if (isFinishing()) return;
                if (newer != null) Updater.offer(this, newer);
                else Toast.makeText(this, err != null ? "Couldn't check: " + err
                        : "You have the latest version (" + Updater.installedName(this) + ")", Toast.LENGTH_LONG).show();
            });
        });
        ab.addView(ver, Ui.pillParams(this, 0));
        // sends the app's diary (see Diag) so a bug can be looked at
        TextView rep = Ui.pill(this, "Send report", false);
        rep.setOnClickListener(v -> {
            if (!rep.getText().toString().equals("Send report")) return;   // one is already on its way
            rep.setText("Sending…");
            Diag.send(this, (sent, err) -> {
                rep.setText("Send report");
                Toast.makeText(getApplicationContext(), sent != null ? "Report sent (" + sent + ")"
                        : "Couldn't send the report: " + err, Toast.LENGTH_LONG).show();
            });
        });
        ab.addView(rep, Ui.pillParams(this, 10));
        app.addView(ab);
        // the CarPlay trial apps of 2.13, if they are still on the unit (see TrialApps)
        java.util.List<String> trial = TrialApps.find(this);
        if (!trial.isEmpty()) {
            TextView rm = Ui.pill(this, "Remove the CarPlay trial apps (" + trial.size() + ")", false);
            rm.setOnClickListener(v -> TrialApps.uninstall(this, trial));
            LinearLayout.LayoutParams rp2 = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(56));
            rp2.setMargins(0, dp(10), 0, 0);
            app.addView(rm, rp2);
        }
    }

    private static final int PICK_SOUND = 7101, PICK_LOGO = 7102;

    private void pickLogo() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PICK_LOGO);
        } catch (Exception e) {
            try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), PICK_LOGO); }
            catch (Exception e2) { Toast.makeText(this, "No app on this unit can pick a picture", Toast.LENGTH_LONG).show(); }
        }
    }

    /** A one-line text pref typed in a dialog (the car's make or model); empty puts back the default. */
    private void askText(String title, String hint, String now, int max, String key, String tag) {
        EditText e = field(hint, false);
        e.setText(now);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(24), dp(12), dp(24), 0);
        box.addView(e, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle(title).setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String t = e.getText().toString().trim();
                    if (t.length() > max) t = t.substring(0, max);
                    android.content.SharedPreferences.Editor ed = getSharedPreferences("carlcd", MODE_PRIVATE).edit();
                    if (t.isEmpty()) ed.remove(key); else ed.putString(key, t);
                    ed.apply();
                    Diag.log("settings", key + " " + t);
                    rebuildAt(tag);
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void pickSound() {
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/*"), PICK_SOUND);
        } catch (Exception e) {
            try { startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("audio/*"), PICK_SOUND); }
            catch (Exception e2) { Toast.makeText(this, "No app on this unit can pick a sound file", Toast.LENGTH_LONG).show(); }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == PICK_LOGO && resultCode == RESULT_OK && data != null && data.getData() != null) {
            if (Welcome.keepOwnLogo(this, data.getData())) {
                getSharedPreferences("carlcd", MODE_PRIVATE).edit().putString("welcome_logo", "pic").apply();
                Diag.log("settings", "own welcome badge picture");
                Toast.makeText(this, "Kept. It shows when the car starts", Toast.LENGTH_LONG).show();
                rebuildAt("c_logopic");
            } else Toast.makeText(this, "That file could not be read as a picture", Toast.LENGTH_LONG).show();
            return;
        }
        if (requestCode != PICK_SOUND || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        // 2.35: copied off the main thread (a file on a slow drive or a USB stick could freeze the page)
        android.net.Uri from = data.getData();
        Toast.makeText(this, "Reading the sound…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            int sec = Welcome.keepOwnSound(getApplicationContext(), from);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (sec == -2) { Toast.makeText(this, "That sound is too big. Pick one under 12 MB", Toast.LENGTH_LONG).show(); return; }
                if (sec < 0) { Toast.makeText(this, "That file could not be read as a sound", Toast.LENGTH_LONG).show(); return; }
                getSharedPreferences("carlcd", MODE_PRIVATE).edit().putString("welcome_sound", "own").apply();
                Diag.log("settings", "own welcome sound, " + sec + " s");
                Toast.makeText(this, sec > 20 ? "Kept. It is " + sec + " s long, so the first 20 seconds play" : "Kept. It plays when the car starts",
                        Toast.LENGTH_LONG).show();
                rebuildAt("w_sndown");
            });
        }, "own-sound").start();
    }

    private void askName() {
        EditText e = field("Your name, e.g. Ali", false);
        e.setText(Welcome.name(this));
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(dp(24), dp(12), dp(24), 0);
        box.addView(e, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)));
        new androidx.appcompat.app.AlertDialog.Builder(this).setTitle("Your name")
                .setMessage("Used for the welcome and goodbye, and kept only on this unit.")
                .setView(box)
                .setPositiveButton("Save", (d, w) -> {
                    String n = e.getText().toString().trim();
                    if (n.length() > 24) n = n.substring(0, 24);
                    getSharedPreferences("carlcd", MODE_PRIVATE).edit().putString("user_name", n).apply();
                    Diag.log("settings", n.isEmpty() ? "name cleared" : "name set");      // never the name itself
                    rebuildAt("w_name");
                })
                .setNegativeButton("Cancel", null).show();
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private TextView sub(String s) {
        TextView t = Ui.text(this, s, 16, R.attr.cMuted);
        t.setPadding(dp(4), dp(12), 0, dp(6));
        return t;
    }

    /** The pills of a row, wrapping onto a second line where the card is too narrow (2.33: before, a sideways-scrolling
     *  row ran its last pills under the card's edge). */
    private View scrollRow(LinearLayout row) {
        Ui.Flow f = new Ui.Flow(this, 8, 10);
        f.setPadding(0, dp(4), 0, dp(4));
        while (row.getChildCount() > 0) {
            View v = row.getChildAt(0);
            android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
            row.removeViewAt(0);
            f.addView(v, new android.view.ViewGroup.LayoutParams(lp == null ? android.view.ViewGroup.LayoutParams.WRAP_CONTENT : lp.width,
                    lp == null ? dp(56) : lp.height));
        }
        return f;
    }

    /** Builds the page again and puts the remote's focus back on the control with this tag. */
    /** The theme's own accent, without the chosen one laid over it. */
    private int themeAccent() {
        android.content.res.Resources.Theme t = getResources().newTheme();
        t.applyStyle(ThemeStore.style(this, ThemeStore.theme(this)), true);
        android.util.TypedValue v = new android.util.TypedValue();
        return t.resolveAttribute(R.attr.cAccent, v, true) ? v.data : ThemeStore.color(this, R.attr.cAccent);
    }

    private void rebuildAt(String tag) {
        build();
        View again = page.findViewWithTag(tag);
        if (again != null) again.requestFocus();
    }

    private void openUnitSettings() {
        Intent i = getPackageManager().getLaunchIntentForPackage("com.android.settings");
        if (i == null) i = new Intent(android.provider.Settings.ACTION_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); Diag.log("open", "unit settings"); }
        catch (Exception e) { Diag.err("open", "unit settings", e); Toast.makeText(this, "Can't open the unit's settings", Toast.LENGTH_SHORT).show(); }
    }

    private LinearLayout card(LinearLayout parent, String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(22), dp(16), dp(22), dp(18));
        c.setBackgroundResource(R.drawable.card_bg);
        TextView t = Ui.text(this, title.toUpperCase(java.util.Locale.US), 13, R.attr.cMuted);
        t.setLetterSpacing(0.16f);
        t.setPadding(0, 0, 0, dp(10));
        c.addView(t);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(12), 0, 0);
        parent.addView(c, lp);
        return c;
    }

    /** A row: name and explanation on the left, an On / Off pill on the right (the whole row is one stop for the remote). */
    private void toggle(LinearLayout parent, Object[] s) {
        final String key = (String) s[0];
        boolean on = ThemeStore.flag(this, key, (Boolean) s[3]);
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(8), dp(8), dp(8));
        row.setBackgroundResource(R.drawable.focus_bg);
        row.setFocusable(true);
        row.setClickable(true);
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.addView(Ui.text(this, (String) s[1], 18, R.attr.cFg));
        TextView d = Ui.text(this, (String) s[2], 14, R.attr.cMuted);
        d.setPadding(0, dp(2), dp(12), 0);
        words.addView(d);
        row.addView(words, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView pill = Ui.pill(this, on ? "On" : "Off", on);
        pill.setFocusable(false);
        pill.setClickable(false);
        row.addView(pill, new LinearLayout.LayoutParams(dp(84), dp(48)));
        row.setOnClickListener(v -> {
            ThemeStore.setFlag(this, key, !on);
            Diag.log("settings", key + (on ? " off" : " on"));
            build();
            View again = page.findViewWithTag(key);
            if (again != null) again.requestFocus();
        });
        row.setTag(key);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, dp(4), 0, 0);
        parent.addView(row, lp);
    }

    private EditText field(String hint, boolean secret) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setTextSize(17);
        e.setTextColor(ThemeStore.color(this, R.attr.cFg));
        e.setHintTextColor(ThemeStore.color(this, R.attr.cMuted));
        e.setPadding(dp(16), 0, dp(16), 0);
        e.setBackground(Ui.focusable(this, ThemeStore.color(this, R.attr.cTile), 14, 1, ThemeStore.color(this, R.attr.cHair)));
        e.setInputType(secret ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD : InputType.TYPE_CLASS_TEXT);
        e.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_DONE);
        return e;
    }

    private void openSystem(String action) {
        try { startActivity(new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); }
        catch (Exception e) { Toast.makeText(this, "Not available on this unit", Toast.LENGTH_SHORT).show(); }
    }
}
