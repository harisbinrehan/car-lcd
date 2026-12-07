package com.harislcd.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * An analog speedometer dial, 0 to 180 km/h over 270 degrees, in the theme's colours. The number itself is the
 * layout's txt_speed laid over the middle, so the speed warning, night dimming and the tap to the Drive page work
 * as in every other theme. android:tag picks the look:
 *   "sport"   a thick lit arc that fills up to the speed, numbers every 20
 *   "classic" a needle over a ticked dial, numbers every 20
 *   "hex"     segmented bars, no numbers (angular supercar look)
 * A red mark shows the speed warning limit when one is set.
 */
public class GaugeView extends View {
    static final float MAX = 180f, START = 135f, SWEEP = 270f;

    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();
    private float shown = 0f;
    private ValueAnimator anim;
    private int fg, muted, hair, accent, accent2, glow;
    private int limit;

    public GaugeView(Context c) { this(c, null); }

    public GaugeView(Context c, AttributeSet a) {
        super(c, a);
        fg = ThemeStore.color(c, R.attr.cFg);
        muted = ThemeStore.color(c, R.attr.cMuted);
        hair = ThemeStore.color(c, R.attr.cHair);
        accent = ThemeStore.color(c, R.attr.cAccent);
        accent2 = ThemeStore.color(c, R.attr.cAccent2);
        glow = ThemeStore.color(c, R.attr.cGlow);
        limit = ThemeStore.speedLimit(c);
    }

    private String look() { return getTag() == null ? "sport" : getTag().toString(); }

    /** Moves the dial to this speed (a short glide, not a jump). */
    public void setSpeed(float kmh) {
        limit = ThemeStore.speedLimit(getContext());   // may have changed on the settings page
        float to = Math.max(0f, Math.min(MAX, kmh));
        if (anim != null) anim.cancel();
        if (Math.abs(to - shown) < 0.5f) { shown = to; invalidate(); return; }
        anim = ValueAnimator.ofFloat(shown, to);
        anim.setDuration(600);
        anim.setInterpolator(new DecelerateInterpolator());
        anim.addUpdateListener(v -> { shown = (float) v.getAnimatedValue(); invalidate(); });
        anim.start();
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); limit = ThemeStore.speedLimit(getContext()); }

    @Override protected void onDetachedFromWindow() { if (anim != null) anim.cancel(); super.onDetachedFromWindow(); }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    private static float ang(float kmh) { return START + SWEEP * kmh / MAX; }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()), cx = getWidth() / 2f, cy = getHeight() / 2f;
        float rad = s / 2f - dp(6);
        boolean over = limit > 0 && shown > limit;
        int lit = over ? 0xFFE53935 : accent;
        String look = look();
        p.setStrokeCap(Paint.Cap.BUTT);
        if (look.equals("hex")) {
            // 36 slanted bars; the ones up to the speed light up, the last few in the second accent
            int n = 36;
            float w = dp(Math.max(6, s / 34f));
            for (int i = 0; i < n; i++) {
                float k = (i + 0.5f) / n, a = (float) Math.toRadians(START + SWEEP * k);
                boolean on = k * MAX <= shown + 0.01f && shown > 0;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(w * 0.55f);
                p.setColor(on ? (k > 0.8f ? accent2 : lit) : hair);
                float r0 = rad - w * 1.6f, r1 = rad;
                float skew = (float) Math.toRadians(4);
                c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0,
                        cx + (float) Math.cos(a + skew) * r1, cy + (float) Math.sin(a + skew) * r1, p);
            }
            limitMark(c, cx, cy, rad - w * 2.2f, rad - w * 1.7f);
            // an inner hexagon frames the number
            p.setStrokeWidth(dp(2));
            p.setColor(hair);
            path.reset();
            float hr = rad * 0.62f;
            for (int i = 0; i < 6; i++) {
                double t = Math.toRadians(60 * i);
                float x = cx + (float) Math.cos(t) * hr, y = cy + (float) Math.sin(t) * hr;
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
            c.drawPath(path, p);
            return;
        }
        float band = look.equals("sport") ? dp(Math.max(10, s / 22f)) : dp(3);
        r.set(cx - rad + band / 2, cy - rad + band / 2, cx + rad - band / 2, cy + rad - band / 2);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(band);
        p.setColor(hair);
        c.drawArc(r, START, SWEEP, false, p);
        if (look.equals("sport") && shown > 0.5f) {
            p.setColor(glow);
            p.setStrokeWidth(band * 2.2f);
            c.drawArc(r, START, SWEEP * shown / MAX, false, p);
            p.setColor(lit);
            p.setStrokeWidth(band);
            c.drawArc(r, START, SWEEP * shown / MAX, false, p);
        }
        // ticks and numbers
        float tickOut = rad - band - dp(4);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(Math.max(dp(11), s / 17f));
        for (int v = 0; v <= MAX; v += 10) {
            double a = Math.toRadians(ang(v));
            boolean major = v % 20 == 0;
            float len = major ? dp(Math.max(8, s / 30f)) : dp(Math.max(4, s / 60f));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(major ? 2.2f : 1.2f));
            p.setColor(major ? fg : muted);
            float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
            c.drawLine(cx + cos * tickOut, cy + sin * tickOut, cx + cos * (tickOut - len), cy + sin * (tickOut - len), p);
            if (major && s > dp(200)) {
                p.setStyle(Paint.Style.FILL);
                p.setColor(muted);
                float tr = tickOut - len - p.getTextSize() * 0.95f;
                c.drawText(String.valueOf(v), cx + cos * tr, cy + sin * tr + p.getTextSize() * 0.36f, p);
            }
        }
        limitMark(c, cx, cy, rad - band - dp(2), rad);
        if (look.equals("classic")) {
            double a = Math.toRadians(ang(shown));
            float len = rad - band - dp(10);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(lit);
            p.setStrokeWidth(dp(Math.max(3, s / 90f)));
            float inner = rad * 0.40f;   // starts outside the number in the middle
            c.drawLine(cx + (float) Math.cos(a) * inner, cy + (float) Math.sin(a) * inner,
                    cx + (float) Math.cos(a) * len, cy + (float) Math.sin(a) * len, p);
        }
    }

    private void limitMark(Canvas c, float cx, float cy, float r0, float r1) {
        if (limit <= 0 || limit > MAX) return;
        double a = Math.toRadians(ang(limit));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(dp(4));
        p.setColor(0xFFE53935);
        c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0, cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, p);
    }
}
