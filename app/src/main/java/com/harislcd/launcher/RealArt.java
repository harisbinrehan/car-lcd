package com.harislcd.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

/**
 * The Real backgrounds' photos (2.20): reading them, and the still picture of one (the scenery behind a static theme,
 * the cards of the background picker). The moving scenes put them behind the road themselves (SceneView.drawPhoto).
 */
final class RealArt {
    private RealArt() {}

    /** The day or night photo of a real background, or null if this build does not carry it. */
    static Bitmap load(Context c, String key, boolean dark) {
        int id = 0;
        if (dark) id = c.getResources().getIdentifier(key + "_n", "drawable", c.getPackageName());
        if (id == 0) id = c.getResources().getIdentifier(key, "drawable", c.getPackageName());
        if (id == 0) return null;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inScaled = false;
        o.inPreferredConfig = Bitmap.Config.RGB_565;
        try { return BitmapFactory.decodeResource(c.getResources(), id, o); }
        catch (OutOfMemoryError e) { Diag.err("real", "load " + key, e); return null; }
    }

    /** The photo filling w x h: the landmark kept in view, centred across, the sky above it and the ground below. */
    static Bitmap still(Context c, String key, boolean dark, int w, int h) {
        Bitmap ph = load(c, key, dark);
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        Canvas cv = new Canvas(out);
        if (ph == null) { cv.drawColor(dark ? 0xFF101420 : 0xFFDDE6EE); return out; }
        float[] g = ThemeStore.realGeo(key, dark);
        if (g == null) g = new float[]{0.1f, 0.85f, 0.5f};
        float pw = ph.getWidth(), phh = ph.getHeight();
        float s = Math.max(w / pw, h / phh);
        float left = clamp(w * 0.5f - g[2] * pw * s, w - pw * s, 0);
        // the landmark a little above the middle, as the layouts keep their panels at the edges
        float mid = (g[0] + g[1]) * 0.5f * phh * s;
        float top = clamp(h * 0.42f - mid, h - phh * s, 0);
        cv.drawBitmap(ph, null, new RectF(left, top, left + pw * s, top + phh * s), new Paint(Paint.FILTER_BITMAP_FLAG));
        ph.recycle();
        return out;
    }

    static float clamp(float v, float lo, float hi) { return v < lo ? lo : v > hi ? hi : v; }
}
