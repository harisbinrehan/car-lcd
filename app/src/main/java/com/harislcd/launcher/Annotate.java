package com.harislcd.launcher;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Annotate (2.21): draw on the home screen with a finger, as in Google Meet. A round pen button floats over the home
 * screen in every theme; drag it anywhere, into any corner (press and move at once, or hold it and then move); where it
 * was left is kept per theme (prefs ann_x_ / ann_y_ + the theme), else it finds a free spot itself.
 * A tap opens the drawing straight away with no controls on the screen (2.22, the owner: "it is always showing the
 * controls"): the button stays where it was, showing a controls icon, and a tap on it shows or hides the controls: a
 * bar at the top with the pens (Pen, Marker, Magic pencil, Neon, Rainbow, Eraser), Whiteboard, Undo / Clear / Done, a
 * bar at the bottom with the colours and the thickness. Done (or Back) closes the drawing and the ink goes. The bars
 * step aside from the button. The starting pen, colour and thickness are set in Car LCD settings (ann_tool, ann_colour,
 * ann_size); a choice made while drawing is kept too. The button can be switched off there (f_annotate). Whiteboard:
 * a plain board over the screen, its colour chosen in a column at the side away from the button (ann_board); nothing
 * fades on it until Clear.
 */
final class Annotate {

    private final Activity a;
    private final String theme;
    private final FrameLayout content;
    private ImageView pen;
    private FrameLayout overlay;
    private AnnotateView board;
    private LinearLayout top, bottom, boards;

    Annotate(Activity a, FrameLayout content) {
        this.a = a;
        this.content = content;
        this.theme = ThemeStore.theme(a);
        if (content != null && ThemeStore.flag(a, "f_annotate", true)) addPen();
    }

    // The content stays when the home screen is laid out again (light / dark), so the listener is taken off in release():
    // before 2.28 each rebuild added one more, each walking the whole screen after every layout.
    private android.view.ViewTreeObserver.OnGlobalLayoutListener relayout;

    /** Before the home screen is built again: lets go of the content's layout notices. */
    private final Runnable placeLater = this::placePen;   // one Runnable, so release() can take it back (2.35)

    void release() {
        if (content != null) content.removeCallbacks(placeLater);
        if (content == null || relayout == null) return;
        content.getViewTreeObserver().removeOnGlobalLayoutListener(relayout);
        content.removeCallbacks(recheck);
    }

    /** The drawing is open (the home screen's swipe and blackout leave it alone then). */
    boolean isOpen() { return overlay != null; }

    /** A touch at this point of the screen lands on the pen button. */
    boolean onPen(float rawX, float rawY) {
        if (pen == null || pen.getVisibility() != View.VISIBLE) return false;
        int[] l = new int[2];
        pen.getLocationOnScreen(l);
        return rawX >= l[0] && rawX < l[0] + pen.getWidth() && rawY >= l[1] && rawY < l[1] + pen.getHeight();
    }

    private SharedPreferences prefs() { return a.getSharedPreferences("carlcd", Activity.MODE_PRIVATE); }

    private int dp(float v) { return Ui.dp(a, v); }

    // ---------- the pen button ----------

    @SuppressLint("ClickableViewAccessibility")
    private void addPen() {
        int accent = ThemeStore.color(a, R.attr.cAccent), on = ThemeStore.color(a, R.attr.cOnAccent);
        pen = new ImageView(a);
        pen.setImageResource(R.drawable.ic_pen);
        pen.setColorFilter(on);
        pen.setPadding(dp(15), dp(15), dp(15), dp(15));
        pen.setBackground(Ui.focusable(a, accent, 30, 0, accent));
        pen.setElevation(dp(6));
        pen.setFocusable(true);
        pen.setClickable(true);
        pen.setContentDescription("Annotate: draw on the screen");
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(60), dp(60), Gravity.TOP | Gravity.START);
        content.addView(pen, lp);
        pen.setVisibility(View.INVISIBLE);
        content.postDelayed(placeLater, 350);     // after the layout has settled
        // the weather, a song title or the speed can arrive later and move the layout: the button then steps aside
        // again if something now covers it (only where the owner has not put it themselves)
        relayout = () -> {
            content.removeCallbacks(recheck);
            content.postDelayed(recheck, 300);
        };
        content.getViewTreeObserver().addOnGlobalLayoutListener(relayout);
        final int slop = ViewConfiguration.get(a).getScaledTouchSlop();
        final float[] start = new float[4];
        final boolean[] dragging = {false};
        // a press that is held before it moves (the usual way to drag on a touch screen) lifts the button: it then
        // follows the finger at once. Nothing else happens on a hold, so a slow drag never opens anything.
        final Runnable lift = () -> {
            dragging[0] = true;
            pen.animate().scaleX(1.18f).scaleY(1.18f).setDuration(120).start();
            pen.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        };
        pen.setOnTouchListener((v, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    start[0] = e.getRawX(); start[1] = e.getRawY(); start[2] = v.getX(); start[3] = v.getY();
                    dragging[0] = false;
                    v.setPressed(true);
                    v.removeCallbacks(lift);
                    v.postDelayed(lift, ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE: {
                    float dx = e.getRawX() - start[0], dy = e.getRawY() - start[1];
                    if (!dragging[0] && Math.hypot(dx, dy) > slop) { dragging[0] = true; v.removeCallbacks(lift); }
                    if (dragging[0]) {
                        v.setPressed(false);
                        v.setX(clamp(start[2] + dx, 0, content.getWidth() - v.getWidth()));
                        v.setY(clamp(start[3] + dy, 0, content.getHeight() - v.getHeight()));
                        if (overlay != null) placeBars();
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP:
                    v.setPressed(false);
                    v.removeCallbacks(lift);
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                    if (dragging[0]) {
                        float fx = v.getX() / Math.max(1, content.getWidth() - v.getWidth());
                        float fy = v.getY() / Math.max(1, content.getHeight() - v.getHeight());
                        prefs().edit().putFloat("ann_x_" + theme, fx).putFloat("ann_y_" + theme, fy).apply();
                    } else v.performClick();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    v.setPressed(false);
                    v.removeCallbacks(lift);
                    v.animate().scaleX(1f).scaleY(1f).setDuration(120).start();
                    return true;
            }
            return false;
        });
        // closed: open the drawing (no controls); open: show or hide the controls
        pen.setOnClickListener(v -> { if (overlay == null) open(false); else showBars(!barsShown); });
    }

    private final Runnable recheck = this::recheckPen;

    private void recheckPen() {
        if (pen == null || overlay != null || pen.isPressed() || pen.getVisibility() != View.VISIBLE) return;
        if (prefs().getFloat("ann_x_" + theme, -1f) >= 0) return;            // put there by the owner
        java.util.List<android.graphics.Rect> taken = new java.util.ArrayList<>();
        collect(content, taken, content.getWidth() * content.getHeight());
        int g = dp(8);
        android.graphics.Rect me = new android.graphics.Rect(Math.round(pen.getX()) - g, Math.round(pen.getY()) - g,
                Math.round(pen.getX()) + pen.getWidth() + g, Math.round(pen.getY()) + pen.getHeight() + g);
        for (android.graphics.Rect t : taken) if (android.graphics.Rect.intersects(me, t)) { placePen(); return; }
    }

    /**
     * Where the owner left it in this theme; otherwise the free place nearest the left edge a little below the middle:
     * the 37 static layouts put their controls in different places, so the button looks for a spot that touches no
     * button, text or picture of the layout.
     */
    private void placePen() {
        if (pen == null || content.getWidth() == 0) return;
        int cw = content.getWidth(), ch = content.getHeight(), pw = pen.getWidth(), ph = pen.getHeight();
        float fx = prefs().getFloat("ann_x_" + theme, -1f), fy = prefs().getFloat("ann_y_" + theme, -1f);
        if (fx < 0 || fy < 0) {
            java.util.List<android.graphics.Rect> taken = new java.util.ArrayList<>();
            collect(content, taken, cw * ch);
            int gap = dp(16), step = dp(8), bestX = dp(8), bestY = Math.round(ch * 0.52f - ph / 2f);
            long best = Long.MAX_VALUE;
            int wantX = dp(8), wantY = bestY;
            for (int y = dp(8); y + ph <= ch - dp(8); y += step) {
                for (int x = dp(8); x + pw <= cw - dp(8); x += step) {
                    long d = (long) (x - wantX) * (x - wantX) * 4 + (long) (y - wantY) * (y - wantY);   // stay near the left
                    if (d >= best) continue;
                    android.graphics.Rect r = new android.graphics.Rect(x - gap, y - gap, x + pw + gap, y + ph + gap);
                    boolean free = true;
                    for (android.graphics.Rect t : taken) if (android.graphics.Rect.intersects(r, t)) { free = false; break; }
                    if (free) { best = d; bestX = x; bestY = y; }
                }
            }
            fx = bestX / (float) Math.max(1, cw - pw);
            fy = bestY / (float) Math.max(1, ch - ph);
        }
        pen.setX(fx * (cw - pw));
        pen.setY(fy * (ch - ph));
        pen.setVisibility(View.VISIBLE);
    }

    /** The places the layout's controls, words and pictures take (not the big backgrounds behind them). */
    private void collect(View v, java.util.List<android.graphics.Rect> out, int screenArea) {
        if (v == pen || v.getVisibility() != View.VISIBLE || v.getWidth() == 0) return;
        if (v instanceof android.view.ViewGroup && !(v.isClickable() || v.isFocusable())) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), out, screenArea);
            return;
        }
        if (v instanceof SceneView || v instanceof BackdropView) return;
        boolean thing = v.isClickable() || v.isFocusable() || v instanceof TextView || v instanceof ImageView
                || v instanceof CarView || v instanceof GaugeView || v instanceof DialClockView;
        if (!thing || v.getWidth() * v.getHeight() > screenArea * 0.45f) return;
        int[] at = new int[2], base = new int[2];
        v.getLocationInWindow(at);
        content.getLocationInWindow(base);
        out.add(new android.graphics.Rect(at[0] - base[0], at[1] - base[1], at[0] - base[0] + v.getWidth(), at[1] - base[1] + v.getHeight()));
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    // ---------- drawing ----------

    void open(boolean whiteboard) {
        if (overlay != null) return;
        Diag.log("annotate", whiteboard ? "whiteboard" : "open");
        overlay = new FrameLayout(a);
        overlay.setClickable(true);
        board = new AnnotateView(a);
        board.tool = clampInt(prefs().getInt("ann_tool", AnnotateView.MAGIC), 0, AnnotateView.TOOLS.length - 1);
        board.colour = AnnotateView.COLOURS[clampInt(prefs().getInt("ann_colour", 1), 0, AnnotateView.COLOURS.length - 1)];
        board.size = clampInt(prefs().getInt("ann_size", 1), 0, AnnotateView.SIZES.length - 1);
        if (whiteboard) setBoard(true);
        overlay.addView(board, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        top = bar();
        bottom = bar();
        overlay.addView(top, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        overlay.addView(bottom, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL));
        boards = bar();
        boards.setOrientation(LinearLayout.VERTICAL);
        overlay.addView(boards, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER_VERTICAL | Gravity.START));
        barsShown = false;          // the drawing starts clean: the controls come with a tap on the button
        fillBars();
        content.addView(overlay, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        overlay.setElevation(dp(12));
        if (pen != null) {          // the pen button stays where it is, above the drawing, as the controls button
            pen.setImageResource(R.drawable.ic_tune);
            pen.setContentDescription("Drawing controls: show or hide");
            pen.setElevation(dp(16));
            pen.requestFocus();
        }
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(180).start();
    }

    private boolean barsShown;

    /** Shows or hides the drawing's controls (the pens, colours, thickness, Whiteboard, Undo, Clear, Done). */
    private void showBars(boolean on) {
        if (overlay == null) return;
        barsShown = on;
        for (View b : new View[]{top, bottom, boards}) {
            b.animate().cancel();
            boolean show = on && (b != boards || board.board != 0);
            if (show) {
                b.setVisibility(View.VISIBLE);
                b.setAlpha(0f);
                b.animate().alpha(1f).setDuration(150).start();
            } else b.setVisibility(View.GONE);
        }
        placeBars();
        if (pen != null) pen.setActivated(on);
    }

    /** Keeps the bars clear of the button, wherever the owner has put it. */
    private void placeBars() {
        if (overlay == null || pen == null) return;
        int ch = content.getHeight(), cw = content.getWidth(), m = dp(10), g = dp(8);
        float px = pen.getX(), py = pen.getY(), pw = pen.getWidth(), ph = pen.getHeight();
        int wmax = cw - 2 * m;
        top.measure(View.MeasureSpec.makeMeasureSpec(wmax, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED);
        bottom.measure(View.MeasureSpec.makeMeasureSpec(wmax, View.MeasureSpec.AT_MOST), View.MeasureSpec.UNSPECIFIED);
        boards.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        FrameLayout.LayoutParams tl = (FrameLayout.LayoutParams) top.getLayoutParams();
        int tw = top.getMeasuredWidth(), th = top.getMeasuredHeight();
        boolean hitsTop = px + pw > (cw - tw) / 2f - g && px < (cw + tw) / 2f + g && py < m + th + g;
        tl.topMargin = hitsTop ? Math.round(py + ph + g) : m;
        top.setLayoutParams(tl);
        FrameLayout.LayoutParams bl = (FrameLayout.LayoutParams) bottom.getLayoutParams();
        int bw = bottom.getMeasuredWidth(), bh = bottom.getMeasuredHeight();
        boolean hitsBottom = px + pw > (cw - bw) / 2f - g && px < (cw + bw) / 2f + g && py + ph > ch - m - bh - g;
        bl.bottomMargin = hitsBottom ? Math.round(ch - py + g) : m;
        bottom.setLayoutParams(bl);
        // the board colours go on the side away from the button
        FrameLayout.LayoutParams vl = (FrameLayout.LayoutParams) boards.getLayoutParams();
        boolean penLeft = px + pw / 2f < cw / 2f;
        vl.gravity = Gravity.CENTER_VERTICAL | (penLeft ? Gravity.END : Gravity.START);
        vl.leftMargin = m;
        vl.rightMargin = m;
        boards.setLayoutParams(vl);
    }

    /** Closes the drawing (the ink goes with it). False if it was not open. */
    boolean close() {
        if (overlay == null) return false;
        Diag.log("annotate", "close");
        final View o = overlay;
        overlay = null;
        board = null;
        barsShown = false;
        o.animate().alpha(0f).setDuration(180).withEndAction(() -> content.removeView(o)).start();
        if (pen != null) {
            pen.setImageResource(R.drawable.ic_pen);
            pen.setContentDescription("Annotate: draw on the screen");
            pen.setElevation(dp(6));
            pen.setActivated(false);
        }
        return true;
    }

    private LinearLayout bar() {
        LinearLayout b = new LinearLayout(a);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setPadding(dp(8), dp(8), dp(8), dp(8));
        int card = ThemeStore.color(a, R.attr.cCard), hair = ThemeStore.color(a, R.attr.cHair);
        b.setBackground(Ui.shape(a, (card & 0x00FFFFFF) | 0xF2000000, 36, 1, hair));
        b.setElevation(dp(8));
        return b;
    }

    private void fillBars() {
        top.removeAllViews();
        bottom.removeAllViews();
        for (int i = 0; i < AnnotateView.TOOLS.length; i++) {
            final int t = i;
            TextView pill = Ui.pill(a, AnnotateView.TOOLS[i], board.tool == i);
            pill.setOnClickListener(v -> { board.tool = t; prefs().edit().putInt("ann_tool", t).apply(); fillBars(); });
            top.addView(pill, Ui.pillParams(a, i == 0 ? 0 : 6));
        }
        top.addView(gap(14));
        TextView wb = Ui.pill(a, "Whiteboard", board.board != 0);
        wb.setOnClickListener(v -> { setBoard(board.board == 0); fillBars(); });
        top.addView(wb, Ui.pillParams(a, 0));
        top.addView(gap(14));
        TextView undo = Ui.pill(a, "Undo", false);
        undo.setOnClickListener(v -> board.undo());
        top.addView(undo, Ui.pillParams(a, 0));
        TextView clear = Ui.pill(a, "Clear", false);
        clear.setOnClickListener(v -> board.clear());
        top.addView(clear, Ui.pillParams(a, 6));
        TextView done = Ui.pill(a, "Done", true);
        done.setOnClickListener(v -> close());
        top.addView(done, Ui.pillParams(a, 6));

        top.setVisibility(barsShown ? View.VISIBLE : View.GONE);
        bottom.setVisibility(barsShown ? View.VISIBLE : View.GONE);
        int fg = ThemeStore.color(a, R.attr.cFg), hair = ThemeStore.color(a, R.attr.cHair);
        for (int i = 0; i < AnnotateView.COLOURS.length; i++) {
            final int k = i;
            boolean sel = board.colour == AnnotateView.COLOURS[i];
            View sw = new View(a);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(AnnotateView.COLOURS[i]);
            d.setStroke(dp(sel ? 4 : 1.5f), sel ? fg : hair);
            sw.setBackground(d);
            sw.setFocusable(true);
            sw.setClickable(true);
            sw.setContentDescription(AnnotateView.COLOUR_NAMES[i]);
            sw.setOnClickListener(v -> {
                board.colour = AnnotateView.COLOURS[k];
                if (board.tool == AnnotateView.ERASER) board.tool = AnnotateView.PEN;
                prefs().edit().putInt("ann_colour", k).putInt("ann_tool", board.tool).apply();
                fillBars();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(sel ? 50 : 44), dp(sel ? 50 : 44));
            lp.setMargins(dp(i == 0 ? 6 : 8), 0, 0, 0);
            bottom.addView(sw, lp);
        }
        boards.removeAllViews();
        boards.setVisibility(barsShown && board.board != 0 ? View.VISIBLE : View.GONE);
        for (int i = 0; i < AnnotateView.BOARDS.length; i++) {
            final int k = i;
            boolean sel = board.board == AnnotateView.BOARDS[i];
            View sw = new View(a);
            GradientDrawable d = new GradientDrawable();
            d.setCornerRadius(dp(10));
            d.setColor(AnnotateView.BOARDS[i]);
            d.setStroke(dp(sel ? 4 : 1.5f), sel ? fg : hair);
            sw.setBackground(d);
            sw.setFocusable(true);
            sw.setClickable(true);
            sw.setContentDescription(AnnotateView.BOARD_NAMES[i] + " board");
            sw.setOnClickListener(v -> { prefs().edit().putInt("ann_board", k).apply(); setBoard(true); fillBars(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(52), dp(40));
            lp.setMargins(0, dp(i == 0 ? 2 : 10), 0, dp(2));
            boards.addView(sw, lp);
        }
        bottom.addView(gap(18));
        for (int i = 0; i < AnnotateView.SIZES.length; i++) {
            final int k = i;
            TextView s = Ui.pill(a, AnnotateView.SIZES[i], board.size == i);
            s.setOnClickListener(v -> { board.size = k; prefs().edit().putInt("ann_size", k).apply(); fillBars(); });
            bottom.addView(s, Ui.pillParams(a, i == 0 ? 0 : 6));
        }
    }

    /** The whiteboard on (in the colour chosen last) or off; ink that would not show on it turns black or white. */
    private void setBoard(boolean on) {
        int b = on ? AnnotateView.BOARDS[clampInt(prefs().getInt("ann_board", 0), 0, AnnotateView.BOARDS.length - 1)] : 0;
        board.board = b;
        if (b != 0) {
            boolean lightBoard = AnnotateView.light(b), lightInk = AnnotateView.light(board.colour);
            if (lightBoard && lightInk) board.colour = AnnotateView.COLOURS[7];
            else if (!lightBoard && board.colour == AnnotateView.COLOURS[7]) board.colour = AnnotateView.COLOURS[0];
        }
        board.invalidate();
    }

    private View gap(int w) {
        View g = new View(a);
        g.setLayoutParams(new LinearLayout.LayoutParams(dp(w), 1));
        return g;
    }

    private static int clampInt(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
