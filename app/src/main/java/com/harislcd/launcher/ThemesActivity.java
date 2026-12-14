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
 * The Themes page: a card with a preview for every theme, the light / dark / auto / sun switch and the way to
 * the Car LCD settings. Each card has a star (favourites come first) and a delete button; deleted themes come
 * back with "Restore deleted themes" in Settings. The theme in use cannot be deleted.
 */
public class ThemesActivity extends AppCompatActivity {

    private static final int PER_ROW = 5;
    private LinearLayout list;
    private String current, built = "";

    private String shownKey() {
        StringBuilder b = new StringBuilder();
        for (String[] t : ThemeStore.shown(this)) b.append(t[0]).append(',');
        return b.append(ThemeStore.favourites(this)).toString();
    }

    private int dp(float v) { return Ui.dp(this, v); }

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onResume() {
        super.onResume();
        Updater.continueIfWaiting(this);   // back from allowing installs
        if (list != null && !shownKey().equals(built)) buildCards(null);   // themes may have been restored in Settings
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        current = ThemeStore.theme(this);
        final String mode = ThemeStore.mode(this);
        setTheme(ThemeStore.style(current));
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

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(12), 0, dp(18));
        scroll.addView(list);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
        buildCards(null);
    }

    /** (Re)builds the cards; focus = "<theme>/<part>" to put the remote's focus back where it was. */
    private void buildCards(@Nullable String focus) {
        list.removeAllViews();
        built = shownKey();
        int fg = ThemeStore.color(this, R.attr.cFg), hair = ThemeStore.color(this, R.attr.cHair);
        int accent = ThemeStore.color(this, R.attr.cAccent), card = ThemeStore.color(this, R.attr.cCard);
        java.util.Set<String> favs = ThemeStore.favourites(this);
        java.util.List<String[]> shown = ThemeStore.shown(this);
        View toFocus = null;

        LinearLayout row = null;
        for (int i = 0; i < shown.size(); i++) {
            final String[] t = shown.get(i);
            if (i % PER_ROW == 0) {
                row = new LinearLayout(this);
                list.addView(row);
            }
            boolean on = t[0].equals(current), fav = favs.contains(t[0]);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(9), dp(9), dp(9), dp(4));
            tile.setBackground(Ui.focusable(this, card, 18, on ? 3 : 1, on ? accent : hair));
            tile.setFocusable(true);
            tile.setContentDescription(t[1] + " theme");
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(dp(6), dp(7), dp(6), dp(7));
            row.addView(tile, lp);

            ImageView preview = new ImageView(this);
            preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
            int res = getResources().getIdentifier("preview_" + t[0], "drawable", getPackageName());
            if (res != 0) preview.setImageResource(res);
            else if (ThemeStore.isDrive(t[0])) showDrivePreview(preview, t[0]);
            tile.addView(preview, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(112)));

            LinearLayout bar = new LinearLayout(this);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new TextView(this);
            String label = on ? t[1] + "  ✓" : t[1];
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
            bar.addView(name, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

            ImageView star = Ui.iconButton(this, fav ? R.drawable.ic_star : R.drawable.ic_star_border,
                    fav ? "Remove " + t[1] + " from favourites" : "Add " + t[1] + " to favourites");
            star.setOnClickListener(v -> {
                boolean now = ThemeStore.toggleFavourite(this, t[0]);
                Diag.log("themes", (now ? "favourite " : "not favourite ") + t[0]);
                buildCards(t[0] + "/star");
            });
            bar.addView(star, new LinearLayout.LayoutParams(dp(56), dp(56)));

            ImageView del = Ui.iconButton(this, R.drawable.ic_delete, "Delete " + t[1]);
            del.setOnClickListener(v -> confirmDelete(t));
            if (on) del.setVisibility(View.INVISIBLE);      // the theme in use stays
            bar.addView(del, new LinearLayout.LayoutParams(dp(56), dp(56)));
            tile.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(58)));

            tile.setOnClickListener(v -> {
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
        for (int i = shown.size(); row != null && i % PER_ROW != 0; i++) {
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

    // ---------- the Drive themes' previews: drawn by their own scene, not screenshots ----------

    private static final java.util.Map<String, android.graphics.Bitmap> DRIVE_PREVIEWS = new java.util.HashMap<>();
    private static java.util.concurrent.ExecutorService previewer;

    private void showDrivePreview(ImageView view, String key) {
        boolean dark = SceneView.isNight(this);
        String id = key + (dark ? "/dark" : "/light");
        android.graphics.Bitmap b = DRIVE_PREVIEWS.get(id);
        if (b != null) { view.setImageBitmap(b); return; }
        view.setTag(id);
        if (previewer == null) previewer = java.util.concurrent.Executors.newSingleThreadExecutor();
        android.content.Context app = getApplicationContext();
        previewer.execute(() -> {
            android.graphics.Bitmap made;
            try { made = SceneView.preview(app, key, dark, 480, 243); }
            catch (Throwable e) { Diag.err("themes", "preview " + key, e); return; }
            runOnUiThread(() -> {
                DRIVE_PREVIEWS.put(id, made);
                if (id.equals(view.getTag())) view.setImageBitmap(made);
            });
        });
    }
}
