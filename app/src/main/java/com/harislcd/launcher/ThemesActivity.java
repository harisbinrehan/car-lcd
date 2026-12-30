package com.harislcd.launcher;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

/**
 * The Themes page, in two sections since 2.19 (the owner: "one static and one dynamic"): the static themes (each its
 * own layout and background) and the dynamic layouts (a world moving past the car; since 2.21 only Glass · Front and
 * Glass · Behind, two to a row). A tap on a dynamic layout opens its backgrounds (the owner: "clicking that should open
 * the backgrounds page"); a static theme's card has a background button for a scenery behind it. Every card has a star
 * (favourites come first) and a delete button; deleted ones come back with "Restore deleted themes" in Settings. The
 * theme in use cannot be deleted. At the top: the light / dark / auto / sun switch and the way to Car LCD's settings.
 */
public class ThemesActivity extends AppCompatActivity {

    static final int PICK_BACKGROUND = 7;
    private static final int PER_ROW = 4;
    private LinearLayout list;
    private String current, built = "";
    private boolean dynamic;
    private TextView tabStatic, tabDynamic, trafficPill;

    private String shownKey() {
        StringBuilder b = new StringBuilder(dynamic ? "d:" : "s:");
        for (String[] t : ThemeStore.shown(this, dynamic)) b.append(t[0]).append('=').append(ThemeStore.background(this, t[0])).append(',');
        return b.append(ThemeStore.favourites(this)).toString();
    }

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onResume() {
        super.onResume();
        Updater.continueIfWaiting(this);   // back from allowing installs
        if (list != null && !shownKey().equals(built)) buildCards(null);   // restored in Settings, or a background changed
    }

    @Override
    protected void onActivityResult(int request, int result, @Nullable Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_BACKGROUND && result == RESULT_OK) finish();   // a background was chosen and put to use
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        current = ThemeStore.theme(this);
        dynamic = savedInstanceState != null ? savedInstanceState.getBoolean("dynamic") : ThemeStore.isDrive(current);
        final String mode = ThemeStore.mode(this);
        setTheme(ThemeStore.style(this, current));
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), 0);

        LinearLayout head = Ui.header(this, "THEMES");
        // light / dark switch: applies to whichever theme is chosen
        String[] labels = {"Auto (car lights)", "Sunrise / sunset", "Light", "Dark"};
        for (int i = 0; i < ThemeStore.MODES.length; i++) {
            final String m = ThemeStore.MODES[i];
            TextView pill = Ui.pill(this, labels[i], m.equals(mode));
            head.addView(pill, Ui.pillParams(this, 10));
            pill.setOnClickListener(v -> {
                Diag.log("themes", "mode " + m);
                ThemeStore.saveMode(this, m);
                if (!ThemeStore.applyNight(this)) recreate();   // a real change recreates the page by itself
            });
        }
        TextView settings = Ui.pill(this, "Settings", false);
        settings.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_settings, 0, 0, 0);
        settings.setCompoundDrawablePadding(dp(8));
        settings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        head.addView(settings, Ui.pillParams(this, 22));
        root.addView(head);

        // the two sections
        LinearLayout tabs = new LinearLayout(this);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setPadding(dp(6), dp(12), 0, dp(2));
        tabStatic = Ui.pill(this, "Static themes", !dynamic);
        tabDynamic = Ui.pill(this, "Dynamic themes", dynamic);
        tabs.addView(tabStatic, Ui.pillParams(this, 0));
        tabs.addView(tabDynamic, Ui.pillParams(this, 12));
        TextView hint = Ui.text(this, "", 15, R.attr.cMuted);
        hint.setPadding(dp(20), 0, 0, 0);
        tabs.addView(hint, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        // 2.24: the traffic of the dynamic layouts on or off (the owner, 2026-12-18)
        trafficPill = Ui.pill(this, "", false);
        styleTraffic();
        trafficPill.setOnClickListener(v -> {
            boolean on = !ThemeStore.flag(this, "f_traffic", true);
            ThemeStore.setFlag(this, "f_traffic", on);
            Diag.log("themes", "traffic " + (on ? "on" : "off"));
            styleTraffic();
        });
        trafficPill.setVisibility(dynamic ? View.VISIBLE : View.GONE);
        // 2.25: the backgrounds at day, at night, or following light and dark (the owner, 2026-12-19)
        tabs.addView(Ui.bgTimePill(this, () -> buildCards(null)), Ui.pillParams(this, 12));
        LinearLayout.LayoutParams tp = Ui.pillParams(this, 12);
        tp.setMarginEnd(dp(14));
        tabs.addView(trafficPill, tp);
        tabStatic.setOnClickListener(v -> switchTo(false, hint));
        tabDynamic.setOnClickListener(v -> switchTo(true, hint));
        root.addView(tabs);
        setHint(hint);

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(6), 0, dp(18));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        buildCards(null);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("dynamic", dynamic);
    }

    private void setHint(TextView hint) {
        hint.setText(dynamic ? "The world moves past your car as you drive. Tap a layout to choose its background."
                : "Each theme has its own layout. The picture button puts a scenery behind it.");
    }

    private void switchTo(boolean dyn, TextView hint) {
        if (dyn == dynamic) return;
        dynamic = dyn;
        Diag.log("themes", dyn ? "dynamic section" : "static section");
        int fg = ThemeStore.color(this, R.attr.cFg), onAccent = ThemeStore.color(this, R.attr.cOnAccent);
        int card = ThemeStore.color(this, R.attr.cCard), hair = ThemeStore.color(this, R.attr.cHair), accent = ThemeStore.color(this, R.attr.cAccent);
        tabStatic.setTextColor(dyn ? fg : onAccent);
        tabStatic.setBackground(Ui.focusable(this, dyn ? card : accent, 28, 1, dyn ? hair : accent));
        tabDynamic.setTextColor(dyn ? onAccent : fg);
        tabDynamic.setBackground(Ui.focusable(this, dyn ? accent : card, 28, 1, dyn ? accent : hair));
        setHint(hint);
        trafficPill.setVisibility(dyn ? View.VISIBLE : View.GONE);
        buildCards(null);
    }

    /** The traffic pill: lit while there is traffic, with what a tap will do in its words. */
    private void styleTraffic() {
        boolean on = ThemeStore.flag(this, "f_traffic", true);
        int fg = ThemeStore.color(this, R.attr.cFg), onAccent = ThemeStore.color(this, R.attr.cOnAccent);
        int card = ThemeStore.color(this, R.attr.cCard), hair = ThemeStore.color(this, R.attr.cHair), accent = ThemeStore.color(this, R.attr.cAccent);
        trafficPill.setText(on ? "Traffic: On" : "Traffic: Off");
        trafficPill.setContentDescription(on ? "Traffic is on. Tap to switch it off" : "Traffic is off. Tap to switch it on");
        trafficPill.setTextColor(on ? onAccent : fg);
        trafficPill.setBackground(Ui.focusable(this, on ? accent : card, 28, 1, on ? accent : hair));
    }

    /** (Re)builds the cards; focus = "<theme>/<part>" to put the remote's focus back where it was. */
    private void buildCards(@Nullable String focus) {
        list.removeAllViews();
        built = shownKey();
        int fg = ThemeStore.color(this, R.attr.cFg), hair = ThemeStore.color(this, R.attr.cHair);
        int accent = ThemeStore.color(this, R.attr.cAccent), card = ThemeStore.color(this, R.attr.cCard);
        boolean dark = SceneView.isNight(this);
        java.util.Set<String> favs = ThemeStore.favourites(this);
        java.util.List<String[]> shown = ThemeStore.shown(this, dynamic);
        View toFocus = null;

        LinearLayout row = null;
        int perRow = dynamic ? 2 : PER_ROW;          // the two layouts get big cards
        for (int i = 0; i < shown.size(); i++) {
            final String[] t = shown.get(i);
            if (i % perRow == 0) {
                row = new LinearLayout(this);
                list.addView(row);
            }
            boolean on = t[0].equals(current), fav = favs.contains(t[0]);
            String bg = ThemeStore.background(this, t[0]);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(9), dp(9), dp(9), dp(4));
            tile.setBackground(Ui.focusable(this, card, 18, on ? 3 : 1, on ? accent : hair));
            tile.setFocusable(true);
            tile.setContentDescription(t[1] + (dynamic ? " layout" : " theme"));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(6), dp(7), dp(6), dp(7));
            row.addView(tile, lp);

            ImageView preview = new ImageView(this);
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (dynamic) Previews.layout(preview, this, t[0], bg, dark);
            else {
                int res = getResources().getIdentifier("preview_" + t[0], "drawable", getPackageName());
                if (res != 0) preview.setImageResource(res);
            }
            tile.addView(preview, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(dynamic ? 300 : 140)));

            LinearLayout bar = new LinearLayout(this);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout names = new LinearLayout(this);
            names.setOrientation(LinearLayout.VERTICAL);
            TextView name = new TextView(this);
            String label = on ? t[1] + "  ✓" : t[1];
            name.setText(label);
            name.setTextColor(on ? accent : fg);
            name.setTextSize(18);
            name.setSingleLine(true);
            name.setPadding(dp(4), 0, 0, 0);
            // a long name with its tick shrinks to fit its space (down to 14) rather than being cut off
            name.addOnLayoutChangeListener((v, l, tp, r, b, ol, ot, or, ob) -> {
                float avail = (r - l) - v.getPaddingLeft() - v.getPaddingRight();
                if (avail <= 0) return;
                android.graphics.Paint m = new android.graphics.Paint(name.getPaint());
                float sz = 18f, px = getResources().getDisplayMetrics().scaledDensity;
                m.setTextSize(sz * px);
                while (sz > 14f && m.measureText(label) > avail) { sz -= 0.5f; m.setTextSize(sz * px); }
                if (Math.abs(name.getTextSize() - sz * px) > 0.5f) { float fs = sz; name.post(() -> name.setTextSize(fs)); }
            });
            names.addView(name);
            String sub = bg != null ? ThemeStore.worldLabel(bg) : null;
            if (sub != null) {
                TextView s2 = Ui.text(this, sub, 14, R.attr.cMuted);
                s2.setSingleLine(true);
                s2.setEllipsize(android.text.TextUtils.TruncateAt.END);
                s2.setPadding(dp(4), dp(2), 0, 0);
                names.addView(s2);
            }
            bar.addView(names, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            if (!dynamic) {                                  // a dynamic layout's card itself opens its backgrounds
                ImageView pic = Ui.iconButton(this, R.drawable.ic_wallpaper, "Background of " + t[1]);
                if (sub != null) pic.setColorFilter(accent);          // a static theme with a scenery behind it
                pic.setOnClickListener(v -> openBackgrounds(t[0]));
                bar.addView(pic, new LinearLayout.LayoutParams(dp(54), dp(56)));
            }

            ImageView star = Ui.iconButton(this, fav ? R.drawable.ic_star : R.drawable.ic_star_border,
                    fav ? "Remove " + t[1] + " from favourites" : "Add " + t[1] + " to favourites");
            star.setOnClickListener(v -> {
                boolean now = ThemeStore.toggleFavourite(this, t[0]);
                Diag.log("themes", (now ? "favourite " : "not favourite ") + t[0]);
                buildCards(t[0] + "/star");
            });
            bar.addView(star, new LinearLayout.LayoutParams(dp(54), dp(56)));

            ImageView del = Ui.iconButton(this, R.drawable.ic_delete, "Delete " + t[1]);
            del.setOnClickListener(v -> confirmDelete(t));
            if (on) del.setVisibility(View.INVISIBLE);      // the theme in use stays
            bar.addView(del, new LinearLayout.LayoutParams(dp(54), dp(56)));
            tile.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(62)));

            tile.setOnClickListener(v -> {
                if (dynamic) { openBackgrounds(t[0]); return; }   // the background chosen there puts the layout to use
                Diag.log("themes", "theme " + t[0]);
                ThemeStore.saveTheme(this, t[0]);
                finish();   // the home screen rebuilds itself with the new theme when it comes back
            });
            if (focus != null) {
                if (focus.equals(t[0] + "/star")) toFocus = star;
                else if (focus.equals(t[0] + "/card")) toFocus = tile;
            }
        }
        // a last row that is not full gets empty places, so its cards stay the size of the others
        for (int i = shown.size(); row != null && i % perRow != 0; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
            lp.setMargins(dp(6), dp(7), dp(6), dp(7));
            row.addView(new View(this), lp);
        }
        int gone = ThemeStore.deleted(this).size();
        if (gone > 0) {
            TextView note = Ui.text(this, gone + (gone == 1 ? " theme is" : " themes are")
                    + " deleted. Bring them back with Settings › Restore deleted themes.", 15, R.attr.cMuted);
            note.setPadding(dp(8), dp(10), 0, 0);
            list.addView(note);
        }
        if (toFocus != null) toFocus.requestFocus();
    }

    private void openBackgrounds(String layout) {
        Diag.log("themes", "backgrounds of " + layout);
        startActivityForResult(new Intent(this, BackgroundsActivity.class).putExtra(BackgroundsActivity.LAYOUT, layout), PICK_BACKGROUND);
    }

    private void confirmDelete(String[] t) {
        new AlertDialog.Builder(this)
                .setTitle("Delete " + t[1] + "?")
                .setMessage("It disappears from this page. You can bring it back at any time with Settings › Restore deleted themes.")
                .setPositiveButton("Delete", (d, w) -> {
                    if (ThemeStore.delete(this, t[0])) {
                        Diag.log("themes", "deleted " + t[0]);
                        Toast.makeText(this, t[1] + " deleted", Toast.LENGTH_SHORT).show();
                        buildCards(null);
                    }
                })
                .setNegativeButton("Keep", null)
                .show();
    }
}
