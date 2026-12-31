package com.harislcd.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/**
 * 2.31: the welcome when the car starts and the goodbye when it is switched off, drawn in code over black.
 *
 * Welcome (about 6.5 s): a chrome ring with the car's make (2.33; or the owner's initial or own picture) glows in, narrows into a line of light across the
 * screen, the line lifts the car out of the dark, its headlamps come on, and the greeting appears under it; then it
 * all fades and the home screen shows. Goodbye (about 7 s): the car comes up with its lamps lit, the lamps blink twice
 * as when the doors lock, the day's drive shows under it, and everything fades to black.
 */
final class WelcomeView extends View {
    static final int WELCOME = 0, GOODBYE = 1;

    private final int mode;
    private final String initial, title, line;
    private final Bitmap car, lamps;
    private final String word;                       // the make in chrome letters in the ring, or "" (2.33)
    private Bitmap logoPic;                          // or the owner's own picture
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private long start = -1;
    private Runnable done;
    private boolean finished;

    WelcomeView(Context c, int mode, String name, String line) {
        super(c);
        this.mode = mode;
        String n = name == null ? "" : name.trim();
        String lg = Welcome.logo(c);
        initial = !"initial".equals(lg) || n.isEmpty() ? "" : n.substring(0, 1).toUpperCase(java.util.Locale.ROOT);
        word = "make".equals(lg) ? Welcome.make(c).toUpperCase(java.util.Locale.ROOT) : "";
        if ("pic".equals(lg)) {
            try { logoPic = BitmapFactory.decodeFile(Welcome.ownLogo(c).getPath()); } catch (Throwable e) { logoPic = null; }
        }
        if (mode == WELCOME) title = n.isEmpty() ? greeting() : greeting() + ", " + n;
        else title = n.isEmpty() ? "Goodbye" : "Goodbye, " + n;
        this.line = line;
        String key = ThemeStore.carKey(ThemeStore.theme(c));
        car = load(c, "car_" + key, "car_nordic");
        lamps = load(c, "lights_" + key, "lights_nordic");
        setBackgroundColor(Color.BLACK);
        setClickable(true);
        setFocusable(true);
        setOnClickListener(v -> finish());          // a tap skips it
        setContentDescription(title);
        // full screen while it plays: the bars come back by themselves when this view is taken away
        setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    /** "Good morning" before noon, "Good afternoon" to 5 PM, then "Good evening"; "Welcome" in the small hours. */
    static String greeting() {
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        return h < 4 ? "Welcome" : h < 12 ? "Good morning" : h < 17 ? "Good afternoon" : "Good evening";
    }

    private static Bitmap load(Context c, String name, String fallback) {
        int id = c.getResources().getIdentifier(name, "drawable", c.getPackageName());
        if (id == 0) id = c.getResources().getIdentifier(fallback, "drawable", c.getPackageName());
        if (id == 0) return null;
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inScaled = false;
            return BitmapFactory.decodeResource(c.getResources(), id, o);
        } catch (Throwable e) { return null; }
    }

    void onDone(Runnable r) { done = r; }

    long length() { return mode == WELCOME ? 6600 : 7200; }

    // 2.35: it ends on time even when it is not drawn (the home screen went behind Android Auto while it played); before,
    // it counted as showing until the home screen came back and every welcome owed meanwhile was dropped
    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        postDelayed(this::finish, length() + 400);
    }

    void finish() {
        if (finished) return;
        finished = true;
        if (done != null) done.run();
    }

    private static float clamp(float x) { return x < 0 ? 0 : x > 1 ? 1 : x; }
    private static float ease(float x) { x = clamp(x); return x * x * (3 - 2 * x); }
    /** 0 before a, rising to 1 at b. */
    private static float span(float t, float a, float b) { return ease((t - a) / (b - a)); }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        if (start < 0) start = now;
        float t = (now - start) / 1000f;
        if (t * 1000 >= length()) { finish(); return; }
        int w = getWidth(), h = getHeight();
        float d = getResources().getDisplayMetrics().density;
        if (mode == WELCOME) drawWelcome(c, t, w, h, d); else drawGoodbye(c, t, w, h, d);
        postInvalidateOnAnimation();
    }

    // ---------- welcome ----------

    private void drawWelcome(Canvas c, float t, int w, int h, float d) {
        float cx = w / 2f, cy = h * 0.42f;
        float fadeAll = 1 - span(t, 5.7f, 6.5f);
        // 1. the ring and the initial glow in (0 - 1.3 s), then 2. narrow into a line (1.3 - 2.0 s)
        float ringIn = span(t, 0.1f, 1.0f), squash = span(t, 1.3f, 2.0f);
        if (t < 2.1f) {
            float rad = 74 * d;
            float sy = 1 - squash * 0.97f, sx = 1 + squash * 5f;
            c.save();
            c.scale(sx, sy, cx, cy);
            int a = Math.round(255 * ringIn);
            // a soft glow behind
            p.setShader(new RadialGradient(cx, cy, rad * 2.2f, new int[]{0x553D7BFF, 0x00000000}, null, Shader.TileMode.CLAMP));
            p.setAlpha(a);
            c.drawCircle(cx, cy, rad * 2.2f, p);
            // the chrome ring: a light-to-dark-to-light sweep
            p.setShader(new LinearGradient(cx, cy - rad, cx, cy + rad,
                    new int[]{0xFFFFFFFF, 0xFF8C96A6, 0xFF3A404A, 0xFFE6EAF0, 0xFF9AA3B0},
                    new float[]{0f, 0.35f, 0.5f, 0.68f, 1f}, Shader.TileMode.CLAMP));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(7 * d);
            p.setAlpha(a);
            c.drawCircle(cx, cy, rad, p);
            p.setStyle(Paint.Style.FILL);
            if (logoPic != null) {
                // the owner's own picture, fitted inside the ring
                float box = rad * 1.5f, k = box / Math.max(logoPic.getWidth(), logoPic.getHeight());
                float bw = logoPic.getWidth() * k, bh = logoPic.getHeight() * k;
                p.setShader(null);
                p.setAlpha(a);
                r.set(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2);
                c.drawBitmap(logoPic, null, r, p);
            } else if (!word.isEmpty()) {
                // the make in chrome letters, as wide as fits inside the ring
                text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                text.setTextAlign(Paint.Align.CENTER);
                text.setLetterSpacing(0.12f);
                text.setTextSize(40 * d);
                float tw = text.measureText(word), max = rad * 1.6f;
                if (tw > max) text.setTextSize(40 * d * max / tw);
                float ts = text.getTextSize();
                text.setShader(new LinearGradient(cx, cy - ts / 2, cx, cy + ts / 2,
                        new int[]{0xFFFFFFFF, 0xFFA7B0BE, 0xFFF2F4F8}, null, Shader.TileMode.CLAMP));
                text.setAlpha(a);
                c.drawText(word, cx, cy + ts * 0.36f, text);
                text.setShader(null);
                text.setLetterSpacing(0f);
            } else if (!initial.isEmpty()) {
                text.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
                text.setTextAlign(Paint.Align.CENTER);
                text.setTextSize(86 * d);
                text.setShader(new LinearGradient(cx, cy - 40 * d, cx, cy + 40 * d,
                        new int[]{0xFFFFFFFF, 0xFFA7B0BE, 0xFFF2F4F8}, null, Shader.TileMode.CLAMP));
                text.setAlpha(a);
                c.drawText(initial, cx, cy + 30 * d, text);
                text.setShader(null);
            } else {
                // no name: a small chrome dot at the centre of the ring
                c.drawCircle(cx, cy, 10 * d, p);
            }
            p.setShader(null);
            c.restore();
        }
        // 3. the line of light (1.8 - 3.4 s) sweeps down to the car's ground and fades
        float lineA = span(t, 1.8f, 2.1f) * (1 - span(t, 3.0f, 3.6f));
        float ground = h * 0.72f;
        float ly = cy + (ground - cy) * span(t, 2.1f, 3.2f);
        if (lineA > 0) {
            float half = w * 0.42f;
            p.setShader(new LinearGradient(cx - half, 0, cx + half, 0,
                    new int[]{0x00FFFFFF, 0xFFBFD6FF, 0xFFFFFFFF, 0xFFBFD6FF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            p.setAlpha(Math.round(255 * lineA * fadeAll));
            c.drawRect(cx - half, ly - 1.5f * d, cx + half, ly + 1.5f * d, p);
            p.setShader(new LinearGradient(cx - half, 0, cx + half, 0,
                    new int[]{0x003D7BFF, 0x553D7BFF, 0x003D7BFF}, null, Shader.TileMode.CLAMP));
            c.drawRect(cx - half, ly - 14 * d, cx + half, ly + 14 * d, p);
            p.setShader(null);
        }
        // 4. the car rises out of the dark above the line (2.2 - 3.8 s), lamps on at 3.6 s
        float carIn = span(t, 2.2f, 3.8f);
        float lampsOn = span(t, 3.5f, 3.75f);
        drawCar(c, w, h, d, carIn * fadeAll, (1 - carIn) * 40 * d, lampsOn * fadeAll, carIn);
        // 5. the greeting (3.9 s on)
        drawWords(c, w, h, d, span(t, 3.9f, 4.5f) * fadeAll);
    }

    // ---------- goodbye ----------

    private void drawGoodbye(Canvas c, float t, int w, int h, float d) {
        float in = span(t, 0.0f, 1.2f), out = 1 - span(t, 5.8f, 7.0f);
        // the lamps: on, then two blinks like locking (1.8 - 3.0 s), then on until the fade
        float lamp = 1;
        if (t > 1.8f && t < 3.0f) {
            float k = (t - 1.8f) / 0.3f;
            lamp = ((int) k) % 2 == 0 ? 0.08f : 1f;
        }
        drawCar(c, w, h, d, in * out, 0, lamp * in * out, 1);
        drawWords(c, w, h, d, span(t, 1.0f, 1.8f) * out);
    }

    // ---------- shared ----------

    private void drawCar(Canvas c, int w, int h, float d, float alpha, float drop, float lampAlpha, float reveal) {
        if (car == null || alpha <= 0) return;
        float maxW = w * 0.56f, maxH = h * 0.5f;
        float s = Math.min(maxW / car.getWidth(), maxH / car.getHeight());
        float cw = car.getWidth() * s, ch = car.getHeight() * s;
        float left = (w - cw) / 2f, top = h * 0.72f - ch + drop;
        r.set(left, top, left + cw, top + ch);
        // revealed from the ground up while it rises (the line lifts it out of the dark)
        c.save();
        c.clipRect(left, top + ch * (1 - reveal), left + cw, top + ch);
        p.setAlpha(Math.round(255 * alpha));
        c.drawBitmap(car, null, r, p);
        if (lamps != null && lampAlpha > 0) {
            p.setAlpha(Math.round(255 * lampAlpha));
            c.drawBitmap(lamps, null, r, p);
        }
        c.restore();
        // a faint floor light under the car: a flat glow that fades out to every side
        c.save();
        c.scale(1f, 0.12f, w / 2f, top + ch);
        p.setShader(new RadialGradient(w / 2f, top + ch, cw * 0.6f, new int[]{0x403D7BFF, 0x003D7BFF}, null, Shader.TileMode.CLAMP));
        p.setAlpha(Math.round(255 * alpha));
        c.drawCircle(w / 2f, top + ch, cw * 0.6f, p);
        p.setShader(null);
        c.restore();
        p.setAlpha(255);
    }

    private void drawWords(Canvas c, int w, int h, float d, float alpha) {
        if (alpha <= 0) return;
        text.setTextAlign(Paint.Align.CENTER);
        text.setShader(null);
        text.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        text.setColor(0xFFF4F6FA);
        text.setAlpha(Math.round(255 * alpha));
        text.setTextSize(46 * d);
        text.setLetterSpacing(0.02f);
        float y = h * 0.72f + 64 * d;
        c.drawText(title, w / 2f, y, text);
        if (line != null && !line.isEmpty()) {
            text.setTextSize(22 * d);
            text.setColor(0xFFAEB6C2);
            text.setAlpha(Math.round(255 * alpha));
            c.drawText(line, w / 2f, y + 38 * d, text);
        }
        text.setLetterSpacing(0);
    }
}
