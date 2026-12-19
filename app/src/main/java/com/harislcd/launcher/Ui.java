package com.harislcd.launcher;

import android.app.Activity;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small pieces shared by the Themes, Settings and Drive pages (all built in code, in the theme's colours). */
final class Ui {
    private Ui() {}

    static int dp(Activity a, float v) { return Math.round(v * a.getResources().getDisplayMetrics().density); }

    static GradientDrawable shape(Activity a, int fill, float radius, float stroke, int strokeColor) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(a, radius));
        if (stroke > 0) g.setStroke(dp(a, stroke), strokeColor);
        return g;
    }

    /** A background that shows a thick ring in the text colour when the remote has the view focused. */
    static Drawable focusable(Activity a, int fill, float radius, float stroke, int strokeColor) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused}, shape(a, fill, radius, 3, ThemeStore.color(a, R.attr.cFg)));
        s.addState(new int[]{}, shape(a, fill, radius, stroke, strokeColor));
        return s;
    }

    /** A rounded button with a label; on = filled with the accent colour. */
    static TextView pill(Activity a, String text, boolean on) {
        int fg = ThemeStore.color(a, R.attr.cFg), card = ThemeStore.color(a, R.attr.cCard), hair = ThemeStore.color(a, R.attr.cHair);
        int accent = ThemeStore.color(a, R.attr.cAccent), onAccent = ThemeStore.color(a, R.attr.cOnAccent);
        TextView t = new TextView(a);
        t.setText(text);
        t.setTextSize(17);
        t.setTextColor(on ? onAccent : fg);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(a, 20), 0, dp(a, 20), 0);
        t.setBackground(focusable(a, on ? accent : card, 28, 1, on ? accent : hair));
        t.setFocusable(true);
        t.setClickable(true);
        return t;
    }

    /**
     * 2.25: the pill that keeps the backgrounds at day or at night, or lets them follow light and dark: a tap goes Auto,
     * Day, Night and round again; then is run after each change (to redraw the previews).
     */
    static TextView bgTimePill(Activity a, Runnable then) {
        TextView t = pill(a, "", false);
        styleBgTime(a, t);
        t.setOnClickListener(v -> {
            String now = ThemeStore.bgTime(a);
            String next = "auto".equals(now) ? "day" : "day".equals(now) ? "night" : "auto";
            ThemeStore.setBgTime(a, next);
            Diag.log("themes", "background time " + next);
            styleBgTime(a, t);
            if (then != null) then.run();
        });
        return t;
    }

    private static void styleBgTime(Activity a, TextView t) {
        String now = ThemeStore.bgTime(a);
        boolean fixed = !"auto".equals(now);
        int fg = ThemeStore.color(a, R.attr.cFg), card = ThemeStore.color(a, R.attr.cCard), hair = ThemeStore.color(a, R.attr.cHair);
        int accent = ThemeStore.color(a, R.attr.cAccent), onAccent = ThemeStore.color(a, R.attr.cOnAccent);
        t.setText("day".equals(now) ? "Background: Day" : "night".equals(now) ? "Background: Night" : "Background: Auto");
        t.setContentDescription("day".equals(now) ? "The background stays at day. Tap to keep it at night"
                : "night".equals(now) ? "The background stays at night. Tap to let it follow light and dark"
                : "The background follows light and dark. Tap to keep it at day");
        t.setTextColor(fixed ? onAccent : fg);
        t.setBackground(focusable(a, fixed ? accent : card, 28, 1, fixed ? accent : hair));
    }

    static LinearLayout.LayoutParams pillParams(Activity a, float startMargin) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(a, 56));
        lp.setMargins(dp(a, startMargin), 0, 0, 0);
        return lp;
    }

    /** An icon the size of a finger (56 dp to touch) with a focus ring for the remote. */
    static ImageView iconButton(Activity a, int res, String description) {
        ImageView v = new ImageView(a);
        v.setImageResource(res);
        int p = dp(a, 14);
        v.setPadding(p, p, p, p);
        v.setBackgroundResource(R.drawable.focus_bg);
        v.setFocusable(true);
        v.setClickable(true);
        v.setContentDescription(description);
        return v;
    }

    /** The row at the top of a page: back arrow and title. Add more to its end. */
    static LinearLayout header(Activity a, String title) {
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView back = iconButton(a, R.drawable.ic_back, "Back");
        back.setPadding(dp(a, 8), dp(a, 8), dp(a, 8), dp(a, 8));
        back.setOnClickListener(v -> a.finish());
        head.addView(back, new LinearLayout.LayoutParams(dp(a, 64), dp(a, 64)));
        TextView t = new TextView(a);
        t.setText(title);
        t.setTextColor(ThemeStore.color(a, R.attr.cFg));
        t.setTextSize(26);
        t.setLetterSpacing(0.1f);
        t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setPadding(dp(a, 10), 0, 0, 0);
        head.addView(t);
        head.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        return head;
    }

    static TextView text(Activity a, String s, float size, int colorAttr) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(ThemeStore.color(a, colorAttr));
        return t;
    }
}
