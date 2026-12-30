package com.harislcd.launcher;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

/**
 * The backgrounds of one layout (2.19, the owner: "we can change the background of each layout"): for a dynamic layout
 * the worlds its car drives through, for a static theme its own background or one of the worlds as a still scenery.
 * Two sections since 2.20 (the owner: "current one as animated and new one as real"): Animated, the worlds drawn in
 * code, and Real, photographs of the places (RealPhotos). A tap keeps the choice for that layout and puts it to use.
 */
public class BackgroundsActivity extends AppCompatActivity {

    static final String LAYOUT = "layout";
    private static final int PER_ROW = 4;

    private String key, chosen;
    private boolean dynamic, dark, real;
    private LinearLayout list;
    private TextView tabAnimated, tabReal;

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        String layout = getIntent().getStringExtra(LAYOUT);
        if (layout == null || ThemeStore.label(layout) == null) layout = ThemeStore.theme(this);
        key = layout;
        setTheme(ThemeStore.style(this, ThemeStore.theme(this)));
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        dynamic = ThemeStore.isDrive(key);
        dark = SceneView.isNight(this);
        chosen = ThemeStore.background(this, key);
        // the Real photos come first (2.21, the owner: "real should be by default"), unless an animated one is in use
        real = savedInstanceState != null ? savedInstanceState.getBoolean("real")
                : !ThemeStore.realWorlds(this).isEmpty() && (chosen == null || ThemeStore.isReal(chosen));

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundResource(R.drawable.screen_bg);
        root.setPadding(dp(28), dp(16), dp(28), 0);
        LinearLayout head = Ui.header(this, "BACKGROUND");
        TextView which = Ui.text(this, ThemeStore.label(key) + (dynamic ? " · the world it drives through" : " · its own, or a scenery behind it"), 18, R.attr.cMuted);
        which.setPadding(dp(18), dp(4), 0, 0);
        head.addView(which, 2);
        root.addView(head);

        LinearLayout tabs = new LinearLayout(this);
        tabs.setGravity(Gravity.CENTER_VERTICAL);
        tabs.setPadding(dp(6), dp(12), 0, dp(2));
        tabAnimated = Ui.pill(this, "Animated", !real);
        tabReal = Ui.pill(this, "Real", real);
        tabs.addView(tabReal, Ui.pillParams(this, 0));
        tabs.addView(tabAnimated, Ui.pillParams(this, 12));
        TextView hint = Ui.text(this, "", 15, R.attr.cMuted);
        hint.setPadding(dp(20), 0, 0, 0);
        tabs.addView(hint, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout.LayoutParams bp = Ui.pillParams(this, 12);
        bp.setMarginEnd(dp(14));
        tabs.addView(Ui.bgTimePill(this, () -> { dark = SceneView.isNight(this); build(); }), bp);   // 2.25
        tabAnimated.setOnClickListener(v -> switchTo(false, hint));
        tabReal.setOnClickListener(v -> switchTo(true, hint));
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
        build();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("real", real);
    }

    private void setHint(TextView hint) {
        hint.setText(real ? "Photographs of the real places. ☆ keeps a favourite first."
                : "Scenes drawn in the app, by day and by night. ☆ keeps a favourite first.");
    }

    private void switchTo(boolean r, TextView hint) {
        if (r == real) return;
        real = r;
        Diag.log("themes", r ? "real backgrounds" : "animated backgrounds");
        int fg = ThemeStore.color(this, R.attr.cFg), onAccent = ThemeStore.color(this, R.attr.cOnAccent);
        int card = ThemeStore.color(this, R.attr.cCard), hair = ThemeStore.color(this, R.attr.cHair), accent = ThemeStore.color(this, R.attr.cAccent);
        tabAnimated.setTextColor(r ? fg : onAccent);
        tabAnimated.setBackground(Ui.focusable(this, r ? card : accent, 28, 1, r ? hair : accent));
        tabReal.setTextColor(r ? onAccent : fg);
        tabReal.setBackground(Ui.focusable(this, r ? accent : card, 28, 1, r ? accent : hair));
        setHint(hint);
        build();
    }

    private void build() { build(null); }

    /** Lays out the cards; {@code focus} is the key whose star should keep the focus after a star was pressed. */
    private void build(String focus) {
        list.removeAllViews();
        int fg = ThemeStore.color(this, R.attr.cFg), hair = ThemeStore.color(this, R.attr.cHair);
        int accent = ThemeStore.color(this, R.attr.cAccent), card = ThemeStore.color(this, R.attr.cCard);
        java.util.List<String[]> items = new java.util.ArrayList<>();
        if (!dynamic) items.add(new String[]{null, "Its own"});
        java.util.List<String[]> photos = ThemeStore.realWorlds(this);
        java.util.List<String[]> worlds = new java.util.ArrayList<>();
        if (real) worlds.addAll(photos);
        else java.util.Collections.addAll(worlds, ThemeStore.WORLDS);
        // favourites first (2.26), each part in its usual order
        java.util.Set<String> favs = ThemeStore.bgFavourites(this);
        for (String[] w : worlds) if (favs.contains(w[0])) items.add(w);
        for (String[] w : worlds) if (!favs.contains(w[0])) items.add(w);
        View toFocus = null;
        LinearLayout row = null;
        View first = null;
        for (int i = 0; i < items.size(); i++) {
            final String[] w = items.get(i);
            if (i % PER_ROW == 0) { row = new LinearLayout(this); list.addView(row); }
            boolean on = w[0] == null ? chosen == null : w[0].equals(chosen);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(9), dp(9), dp(9), dp(9));
            tile.setBackground(Ui.focusable(this, card, 18, on ? 3 : 1, on ? accent : hair));
            tile.setFocusable(true);
            tile.setClickable(true);
            tile.setContentDescription(w[1] + " background");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(6), dp(7), dp(6), dp(7));
            row.addView(tile, lp);

            ImageView pic = new ImageView(this);
            pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
            if (w[0] == null) {
                int res = getResources().getIdentifier("preview_" + key, "drawable", getPackageName());
                if (res != 0) pic.setImageResource(res);
            } else if (dynamic) Previews.layout(pic, this, key, w[0], dark);
            else Previews.still(pic, this, w[0], dark, 480, 243);
            tile.addView(pic, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(140)));

            LinearLayout bar = new LinearLayout(this);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new TextView(this);
            name.setText(on ? w[1] + "  ✓" : w[1]);
            name.setTextColor(on ? accent : fg);
            name.setTextSize(18);
            name.setSingleLine(true);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            name.setGravity(Gravity.CENTER_VERTICAL);
            name.setPadding(dp(4), 0, 0, 0);
            bar.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            if (w[0] != null) {                     // a star (2.26); "Its own" is not a background to keep
                boolean fav = favs.contains(w[0]);
                ImageView star = Ui.iconButton(this, fav ? R.drawable.ic_star : R.drawable.ic_star_border,
                        fav ? "Remove " + w[1] + " from favourite backgrounds" : "Add " + w[1] + " to favourite backgrounds");
                int p = dp(10);
                star.setPadding(p, p, p, p);
                star.setOnClickListener(v -> {
                    boolean now = ThemeStore.toggleBgFavourite(this, w[0]);
                    Diag.log("themes", (now ? "favourite background " : "not favourite background ") + w[0]);
                    build(w[0]);
                });
                bar.addView(star, new LinearLayout.LayoutParams(dp(48), dp(48)));
                if (w[0].equals(focus)) toFocus = star;
            }
            tile.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)));

            tile.setOnClickListener(v -> {
                Diag.log("themes", "background " + key + " = " + (w[0] == null ? "own" : w[0]));
                ThemeStore.saveBackground(this, key, w[0]);
                ThemeStore.saveTheme(this, key);
                setResult(RESULT_OK);
                finish();
            });
            if (on || first == null) first = tile;
        }
        for (int i = items.size(); row != null && i % PER_ROW != 0; i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, 1, 1f);
            lp.setMargins(dp(6), dp(7), dp(6), dp(7));
            row.addView(new View(this), lp);
        }
        if (real && photos.isEmpty()) {
            TextView none = Ui.text(this, "No photographs in this version yet.", 18, R.attr.cMuted);
            none.setPadding(dp(8), dp(16), 0, 0);
            list.addView(none);
        }
        if (toFocus != null) toFocus.requestFocus();
        else if (first != null) first.requestFocus();
    }
}
