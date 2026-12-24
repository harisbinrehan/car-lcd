package com.harislcd.launcher;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.HashSet;
import java.util.Set;

/**
 * The home screen's extras of 2.11, kept out of MainActivity: the speed warning, night dimming, driving focus,
 * the cross-fade when the theme or light / dark changes, and the glow in the colour of the album art.
 * Each can be switched off on the Car LCD settings page. MainActivity calls tick() once a second.
 */
final class HomeExtras {
    private final Activity a;
    private final TextView speed, npTitle;
    private final ImageView npArt, npPlay;
    private final View[] steppingAside;               // hidden while driving focus is on
    private final View glow;
    private final ColorStateList speedColour;
    private final float npTitlePx;
    private final int artW, artH;                     // the music symbol's own size in the art box
    private static final int RED = 0xFFE53935;

    private int kmh = 0, movingS = 0, fastS = 0, stoppedS = 0;
    private long fixAt = 0;                            // monotonic time of the last speed from GPS
    private boolean over = false, dimmed = false, focused = false;
    private ToneGenerator tone;

    // the screen as it was, carried over a recreate so the new one can fade in over it
    private static Bitmap fadeShot;

    HomeExtras(Activity a) {
        this.a = a;
        speed = a.findViewById(R.id.txt_speed);
        npTitle = a.findViewById(R.id.np_title);
        npArt = a.findViewById(R.id.np_art);
        npPlay = a.findViewById(R.id.np_play);
        steppingAside = new View[]{a.findViewById(R.id.item_apps), a.findViewById(R.id.item_theme), a.findViewById(R.id.item_settings)};
        speedColour = speed == null ? null : speed.getTextColors();
        npTitlePx = npTitle == null ? 0 : npTitle.getTextSize();
        artW = npArt == null ? 0 : npArt.getLayoutParams().width;
        artH = npArt == null ? 0 : npArt.getLayoutParams().height;

        FrameLayout content = a.findViewById(android.R.id.content);
        glow = new View(a);
        glow.setId(R.id.ambient_glow);
        glow.setAlpha(0f);
        glow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        content.addView(glow, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(a, 40), Gravity.BOTTOM));
        playFade(content);
    }

    private boolean on(String key, boolean def) { return ThemeStore.flag(a, key, def); }

    // ---------- speed warning ----------

    void setSpeed(int kmh) {
        this.kmh = kmh;
        fixAt = android.os.SystemClock.elapsedRealtime();
        if (speed == null) return;
        int limit = ThemeStore.speedLimit(a);
        boolean now = limit > 0 && (over ? kmh > limit - 3 : kmh > limit);   // a little hysteresis: no flicker at the limit
        if (now == over) return;
        over = now;
        if (over) speed.setTextColor(RED); else speed.setTextColor(speedColour);
        Diag.log("speed", over ? "over the limit of " + limit : "back under the limit");
        if (over && on("f_chime", false)) {
            try {
                if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_NOTIFICATION, 90);
                tone.startTone(ToneGenerator.TONE_PROP_BEEP2, 450);
            } catch (Exception e) { Diag.err("speed", "chime", e); }
        }
    }

    // ---------- once a second: night dimming and driving focus ----------

    void tick() {
        // no fix for a while (a tunnel, a car park): count the car as stopped rather than keep the last speed
        if (kmh > 0 && android.os.SystemClock.elapsedRealtime() - fixAt > 5000) kmh = 0;
        movingS = kmh >= 5 ? movingS + 1 : 0;
        fastS = kmh >= 10 ? fastS + 1 : 0;
        stoppedS = kmh < 3 ? stoppedS + 1 : 0;

        boolean lights = ThemeStore.lightsOn(a);
        boolean dim = on("f_dim", true) && lights && (dimmed ? stoppedS < 10 : movingS >= 3);
        if (dim != dimmed) { dimmed = dim; applyDim(); Diag.log("home", dim ? "night dimming on" : "night dimming off"); }

        boolean focus = on("f_focus", true) && (focused ? stoppedS < 5 : fastS >= 3);
        if (focus != focused) { focused = focus; applyFocus(); Diag.log("home", focus ? "driving focus on" : "driving focus off"); }
    }

    /** Everything but the speed and the clock goes down to 30%; the views' own alpha is kept in a tag. */
    private void applyDim() {
        // from the content itself: a static theme with a scenery has the picture first and its layout second (before 2.28
        // only the picture was dimmed there and every control stayed bright)
        View root = a.findViewById(android.R.id.content);
        Set<View> keep = new HashSet<>(), path = new HashSet<>();
        for (int id : new int[]{R.id.txt_speed, R.id.txt_time, R.id.txt_ampm}) {
            View k = a.findViewById(id);
            if (k == null) continue;
            keep.add(k);
            for (Object p = k.getParent(); p instanceof View; p = ((View) p).getParent()) path.add((View) p);
        }
        dimWalk(root, keep, path);
    }

    private void dimWalk(View v, Set<View> keep, Set<View> path) {
        if (keep.contains(v)) return;
        if (path.contains(v) && v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) dimWalk(g.getChildAt(i), keep, path);
            return;
        }
        Object own = v.getTag(R.id.dim_alpha);
        if (own == null) { own = v.getAlpha(); v.setTag(R.id.dim_alpha, own); }
        v.animate().alpha(dimmed ? (Float) own * 0.3f : (Float) own).setDuration(600).start();
    }

    /** Apps, Themes and Settings step aside (their places stay, so nothing jumps) and the track title grows. */
    private void applyFocus() {
        for (View v : steppingAside) {
            if (v == null) continue;
            if (focused && v.hasFocus()) v.clearFocus();
            v.setVisibility(focused ? View.INVISIBLE : View.VISIBLE);
            v.setFocusable(!focused);
        }
        if (npTitle != null) npTitle.setTextSize(TypedValue.COMPLEX_UNIT_PX, focused ? npTitlePx * 1.12f : npTitlePx);
    }

    // ---------- cross-fade ----------

    /** Keeps a picture of the screen as it is now; the screen built next fades in over it. */
    static void captureFade(Activity a) {
        if (!ThemeStore.flag(a, "f_fade", true)) return;
        View c = a.findViewById(android.R.id.content);
        if (c == null || c.getWidth() == 0) return;
        try {
            Bitmap b = Bitmap.createBitmap(c.getWidth(), c.getHeight(), Bitmap.Config.RGB_565);   // half the memory of ARGB
            c.draw(new Canvas(b));
            fadeShot = b;
        } catch (Throwable e) { fadeShot = null; Diag.log("home", "no fade: " + e); }
    }

    private void playFade(FrameLayout content) {
        Bitmap b = fadeShot;
        fadeShot = null;
        if (b == null) return;
        ImageView iv = new ImageView(a);
        iv.setImageBitmap(b);
        iv.setScaleType(ImageView.ScaleType.FIT_XY);
        content.addView(iv, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        // the old screen stays until the new one has really drawn (a moving scene builds its picture first, which takes
        // a moment on the unit), then fades out on an eased curve: no half-built frame, no jump (2.21)
        final SceneView scene = findScene(content);
        final long start = android.os.SystemClock.uptimeMillis();
        iv.postDelayed(new Runnable() {
            @Override public void run() {
                boolean ready = scene == null || scene.hasDrawn();
                if (!ready && android.os.SystemClock.uptimeMillis() - start < 2500) { iv.postDelayed(this, 40); return; }
                // an even ease in and out: a decelerating curve did most of the change in the first fifth of a second
                iv.animate().alpha(0f).setDuration(900).setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator())
                        .withEndAction(() -> { content.removeView(iv); b.recycle(); }).start();
            }
        }, 50);
    }

    private static SceneView findScene(View v) {
        if (v instanceof SceneView && !((SceneView) v).isFront()) return (SceneView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) { SceneView s = findScene(g.getChildAt(i)); if (s != null) return s; }
        }
        return null;
    }

    // ---------- album art ----------

    private String artKey = "";

    /** Called when Now Playing changes. art may be null (nothing playing, or a source with no artwork). */
    void setArt(Bitmap art, String title) {
        try {
            if (art != null && android.os.Build.VERSION.SDK_INT >= 26 && art.getConfig() == Bitmap.Config.HARDWARE)
                art = art.copy(Bitmap.Config.ARGB_8888, false);       // a hardware bitmap cannot be read pixel by pixel
            showArt(art, title);
        } catch (Exception e) { Diag.err("np", "artwork", e); }
    }

    private void showArt(Bitmap art, String title) {
        boolean glowOn = on("f_glow", true);
        String key = art == null ? "" : glowOn + title + art.getWidth() + "x" + art.getHeight() + ":" + art.getPixel(art.getWidth() / 2, art.getHeight() / 2);
        if (key.equals(artKey)) return;
        artKey = key;
        if (npArt != null) {
            if (art != null) {
                npArt.setImageBitmap(art);
                npArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
                ViewGroup.LayoutParams lp = npArt.getLayoutParams();
                lp.width = lp.height = ViewGroup.LayoutParams.MATCH_PARENT;
                npArt.setLayoutParams(lp);
                npArt.setClipToOutline(true);
                npArt.setOutlineProvider(new android.view.ViewOutlineProvider() {
                    @Override public void getOutline(View v, android.graphics.Outline o) { o.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Ui.dp(a, 14)); }
                });
            } else {
                npArt.setImageResource(R.drawable.ic_music);
                npArt.setScaleType(ImageView.ScaleType.FIT_CENTER);
                npArt.setClipToOutline(false);
                ViewGroup.LayoutParams lp = npArt.getLayoutParams();
                lp.width = artW;
                lp.height = artH;
                npArt.setLayoutParams(lp);
            }
        }
        int c = art == null || !glowOn ? 0 : vivid(art);
        if (c == 0) {
            glow.animate().alpha(0f).setDuration(800).start();
            if (npPlay != null) { npPlay.setBackgroundResource(R.drawable.np_play_bg); npPlay.setImageTintList(null); }
            return;
        }
        glow.setBackground(new GradientDrawable(GradientDrawable.Orientation.BOTTOM_TOP, new int[]{(c & 0x00FFFFFF) | 0x8C000000, c & 0x00FFFFFF}));
        glow.animate().alpha(1f).setDuration(800).start();
        if (npPlay != null) {
            // the artwork's colour for the button, the remote's focus ring kept in the text colour
            android.graphics.drawable.StateListDrawable bg = new android.graphics.drawable.StateListDrawable();
            GradientDrawable ring = new GradientDrawable();
            ring.setShape(GradientDrawable.OVAL);
            ring.setColor(c);
            ring.setStroke(Ui.dp(a, 3), ThemeStore.color(a, R.attr.cFg));
            GradientDrawable plain = new GradientDrawable();
            plain.setShape(GradientDrawable.OVAL);
            plain.setColor(c);
            bg.addState(new int[]{android.R.attr.state_focused}, ring);
            bg.addState(new int[]{}, plain);
            npPlay.setBackground(bg);
            // the play symbol in black or white, whichever stands out on that colour
            npPlay.setImageTintList(ColorStateList.valueOf(luminance(c) > 0.4 ? 0xFF111111 : Color.WHITE));
        }
    }

    /** The artwork's most colourful hue, brightened enough to glow. 0 when the picture has no real colour. */
    static int vivid(Bitmap art) {
        Bitmap s = Bitmap.createScaledBitmap(art, 24, 24, true);
        float[] hsv = new float[3];
        float[] weight = new float[12], h = new float[12], sat = new float[12];
        for (int y = 0; y < 24; y++) for (int x = 0; x < 24; x++) {
            Color.colorToHSV(s.getPixel(x, y), hsv);
            if (hsv[2] < 0.25f || hsv[1] < 0.25f) continue;
            int b = (int) (hsv[0] / 30f) % 12;
            float w = hsv[1] * hsv[2];
            weight[b] += w; h[b] += hsv[0] * w; sat[b] += hsv[1] * w;
        }
        if (s != art) s.recycle();
        int best = 0;
        for (int i = 1; i < 12; i++) if (weight[i] > weight[best]) best = i;
        if (weight[best] < 6f) return 0;                 // greyish artwork: no glow
        return Color.HSVToColor(new float[]{h[best] / weight[best], Math.max(0.55f, Math.min(0.9f, sat[best] / weight[best])), 0.92f});
    }

    private static double luminance(int c) {
        return (0.2126 * Color.red(c) + 0.7152 * Color.green(c) + 0.0722 * Color.blue(c)) / 255.0;
    }

    void release() { if (tone != null) { tone.release(); tone = null; } }
}
