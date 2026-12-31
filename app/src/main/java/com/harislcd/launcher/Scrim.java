package com.harislcd.launcher;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * 2.35 (the owner: the background "is slightly blurred, it should be actual"; the themes look "forcibly fitted"): what
 * lies over the photo or world behind a static theme. Up to 2.34 one flat veil of the theme's screen colour, 45%, lay over
 * the whole picture so the words standing straight on it stayed readable, and it made every photo look washed out. Now the
 * picture keeps a light veil only, and the theme's own screen colour comes back, softly feathered, just under the words,
 * icons and dials that stand on the picture with no card of their own. Cards already carry their own background.
 */
final class Scrim {
    private Scrim() {}

    /** The things that stand straight on the picture (no card or opaque background between them and it). */
    static List<Rect> loose(View root, View content) {
        List<Rect> out = new ArrayList<>();
        int[] base = new int[2];
        content.getLocationInWindow(base);
        walk(root, false, out, base, content.getWidth() * content.getHeight());
        return out;
    }

    private static void walk(View v, boolean covered, List<Rect> out, int[] base, int area) {
        if (v.getVisibility() != View.VISIBLE || v.getWidth() == 0 || v.getHeight() == 0) return;
        if (v instanceof SceneView || v instanceof BackdropView || v instanceof CarView) return;
        long size = (long) v.getWidth() * v.getHeight();
        boolean opaque = size < area * 0.8f && solid(v.getBackground());
        if (opaque) covered = true;
        boolean group = v instanceof ViewGroup;
        boolean leaf = !group || ((v.isClickable() || v.isFocusable()) && size < area * 0.2f);
        if (leaf) {
            if (covered) return;
            boolean thing = v instanceof TextView || v instanceof ImageView || v instanceof GaugeView
                    || v instanceof DialClockView || v.isClickable();
            if (!thing || size > area * 0.3f) return;
            if (v instanceof TextView && ((TextView) v).getText().length() == 0 && !(v instanceof DotText)) return;
            int[] at = new int[2];
            v.getLocationInWindow(at);
            int l = at[0] - base[0], t = at[1] - base[1];
            if (v instanceof TextView) {                     // the words themselves, not the whole width of a wide view
                TextView tv = (TextView) v;
                android.text.Layout lay = tv.getLayout();
                if (lay != null && lay.getLineCount() > 0) {
                    float wmax = 0;
                    for (int i = 0; i < lay.getLineCount(); i++) wmax = Math.max(wmax, lay.getLineWidth(i));
                    int tw = Math.min(v.getWidth(), Math.round(wmax) + tv.getTotalPaddingLeft() + tv.getTotalPaddingRight());
                    int g = tv.getGravity() & android.view.Gravity.HORIZONTAL_GRAVITY_MASK;
                    int x = g == android.view.Gravity.RIGHT || g == android.view.Gravity.END ? v.getWidth() - tw
                            : g == android.view.Gravity.CENTER_HORIZONTAL ? (v.getWidth() - tw) / 2 : 0;
                    out.add(new Rect(l + x, t, l + x + tw, t + v.getHeight()));
                    return;
                }
            }
            out.add(new Rect(l, t, l + v.getWidth(), t + v.getHeight()));
            return;
        }
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) walk(g.getChildAt(i), covered, out, base, area);
    }

    /** Does this background hide what is behind it (a card), or is it see-through (a ripple, a focus ring, nothing)? */
    static boolean solid(Drawable d) {
        if (d == null) return false;
        Bitmap b = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888);
        Rect keep = new Rect(d.getBounds());
        try {
            d.setBounds(0, 0, 24, 24);
            d.draw(new Canvas(b));
        } catch (Exception e) {
            return false;
        } finally {
            d.setBounds(keep);
        }
        int[] px = new int[24 * 24];
        b.getPixels(px, 0, 24, 0, 0, 24, 24);
        b.recycle();
        long a = 0;
        for (int p : px) a += p >>> 24;
        return a / px.length > 100;
    }

    /**
     * The overlay at a quarter of w x h (shown stretched, so it is soft): {@code baseA} of the colour everywhere, up to
     * {@code padA} under each loose thing, its edges fading out over about 20 dp.
     */
    static Bitmap make(int w, int h, List<Rect> loose, int color, int baseA, int padA, float density) {
        int sw = Math.max(1, w / 4), sh = Math.max(1, h / 4);
        Bitmap m = Bitmap.createBitmap(sw, sh, Bitmap.Config.ALPHA_8);
        Canvas c = new Canvas(m);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setColor(0xFF000000);
        float pad = 14 * density / 4f, rad = 16 * density / 4f;
        for (Rect r : loose)
            c.drawRoundRect(new RectF(r.left / 4f - pad, r.top / 4f - pad, r.right / 4f + pad, r.bottom / 4f + pad), rad, rad, p);
        byte[] a = new byte[sw * sh];
        java.nio.ByteBuffer buf = java.nio.ByteBuffer.wrap(a);
        m.copyPixelsToBuffer(buf);
        m.recycle();
        int[] v = new int[sw * sh], t = new int[sw * sh];
        for (int i = 0; i < a.length; i++) v[i] = a[i] & 255;
        int r = Math.max(1, Math.round(5 * density / 4f));
        for (int pass = 0; pass < 3; pass++) { box(v, t, sw, sh, r); box(t, v, sh, sw, r); }
        int[] px = new int[sw * sh];
        int rgb = color & 0x00FFFFFF;
        for (int i = 0; i < px.length; i++) {
            int k = Math.min(255, v[i] * 3);                              // full strength inside, feathered at the edge
            int al = baseA + (padA - baseA) * k / 255;
            px[i] = (al << 24) | rgb;
        }
        Bitmap out = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, sw, 0, 0, sw, sh);
        return out;
    }

    /** One box blur along rows, written transposed (a second call does the columns and turns it back). */
    private static void box(int[] in, int[] out, int w, int h, int r) {
        int div = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w, s = 0;
            for (int i = -r; i <= r; i++) s += in[row + Math.max(0, Math.min(w - 1, i))];
            for (int x = 0; x < w; x++) {
                out[x * h + y] = s / div;
                s += in[row + Math.min(w - 1, x + r + 1)] - in[row + Math.max(0, x - r)];
            }
        }
    }
}
