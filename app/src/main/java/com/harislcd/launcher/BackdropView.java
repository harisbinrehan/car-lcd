package com.harislcd.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.Random;

/**
 * A theme's signature background, drawn in code in the theme's own colours (so it costs nothing in the download and
 * follows light and dark by itself). Drawn once into a bitmap when the size is known; nothing moves, so it costs
 * nothing per frame either. android:tag names the pattern:
 *   blobs (Glass), rays (Halo), stars (Nocturne), waves (Wave), ripples (Lagoon), topo (Trail), shapes (Tonal),
 *   horizon (Panorama), sunset (Dusk), embers (Campfire), grid (Outrun), hex (Apex), dots (Dot), hud (Pilot),
 *   sunburst (Chrono), beams (Velocity), arcs (Cockpit).
 */
public class BackdropView extends View {
    private Bitmap cache;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final int fg, accent, accent2, hair;
    private final boolean dark;

    public BackdropView(Context c) { this(c, null); }

    public BackdropView(Context c, AttributeSet a) {
        super(c, a);
        fg = ThemeStore.color(c, R.attr.cFg);
        accent = ThemeStore.color(c, R.attr.cAccent);
        accent2 = ThemeStore.color(c, R.attr.cAccent2);
        hair = ThemeStore.color(c, R.attr.cHair);
        dark = (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setFocusable(false);
    }

    private static int alpha(int color, float a) { return (color & 0x00FFFFFF) | (Math.round(Math.max(0, Math.min(1, a)) * 255) << 24); }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (cache != null) { cache.recycle(); cache = null; }
        if (w <= 0 || h <= 0) return;
        try {
            cache = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            paint(new Canvas(cache), w, h, getTag() == null ? "" : getTag().toString());
        } catch (OutOfMemoryError e) {
            cache = null;   // a plain background is better than no home screen
            Diag.log("backdrop", "no memory for the pattern");
        }
    }

    @Override
    protected void onDraw(Canvas c) { if (cache != null) c.drawBitmap(cache, 0, 0, null); }

    private void paint(Canvas c, int w, int h, String kind) {
        Random rnd = new Random(7);
        float k = dark ? 1f : 0.7f;   // patterns are a little quieter on light screens
        p.setStyle(Paint.Style.FILL);
        switch (kind) {
            case "blobs": {
                glow(c, w * 0.18f, h * 0.25f, w * 0.38f, accent, 0.40f * k);
                glow(c, w * 0.85f, h * 0.20f, w * 0.34f, accent2, 0.34f * k);
                glow(c, w * 0.60f, h * 1.00f, w * 0.45f, 0xFFE040A0, 0.26f * k);
                break;
            }
            case "rays": {
                Path fan = new Path();
                for (int i = 0; i < 9; i++) {
                    float a0 = (float) Math.toRadians(50 + i * 9), a1 = a0 + (float) Math.toRadians(3.2);
                    fan.reset();
                    fan.moveTo(w / 2f, -h * 0.15f);
                    fan.lineTo(w / 2f + (float) Math.cos(a0) * w * 1.3f, -h * 0.15f + (float) Math.sin(a0) * w * 1.3f);
                    fan.lineTo(w / 2f + (float) Math.cos(a1) * w * 1.3f, -h * 0.15f + (float) Math.sin(a1) * w * 1.3f);
                    fan.close();
                    p.setShader(new LinearGradient(0, 0, 0, h, alpha(accent, 0.16f * k), alpha(accent, 0f), Shader.TileMode.CLAMP));
                    c.drawPath(fan, p);
                }
                p.setShader(null);
                glow(c, w / 2f, -h * 0.1f, w * 0.35f, accent2, 0.22f * k);
                break;
            }
            case "stars": {
                for (int i = 0; i < 340; i++) {
                    float x = rnd.nextFloat() * w, y = rnd.nextFloat() * h, r = dp(0.6f + rnd.nextFloat() * (i % 17 == 0 ? 2.2f : 1.1f));
                    p.setColor(alpha(i % 9 == 0 ? accent2 : i % 13 == 0 ? accent : fg, (0.30f + rnd.nextFloat() * 0.6f) * (dark ? 1f : 0.55f)));
                    c.drawCircle(x, y, r, p);
                }
                glow(c, w * 0.82f, h * 0.18f, w * 0.22f, accent, 0.18f * k);
                break;
            }
            case "waves": {
                // layered swells rising to the right, each with a crest of foam dots
                for (int layer = 0; layer < 5; layer++) {
                    float base = h * (0.70f + layer * 0.075f), amp = h * (0.06f - layer * 0.006f), len = w / (1.6f + layer * 0.5f);
                    Path wave = new Path();
                    wave.moveTo(0, h);
                    for (int x = 0; x <= w; x += 6) {
                        double t = x / len * Math.PI * 2 + layer * 1.3;
                        wave.lineTo(x, base - amp * (float) (Math.sin(t) + 0.35 * Math.sin(2 * t + 0.8)) - (w - x) * 0.04f * (4 - layer) / 4f);
                    }
                    wave.lineTo(w, h);
                    wave.close();
                    p.setColor(alpha(layer % 2 == 0 ? accent : accent2, (0.07f + layer * 0.025f) * k));
                    c.drawPath(wave, p);
                }
                break;
            }
            case "ripples": {
                p.setStyle(Paint.Style.STROKE);
                for (int i = 1; i < 22; i++) {
                    p.setStrokeWidth(dp(i % 4 == 0 ? 2f : 1f));
                    p.setColor(alpha(i % 4 == 0 ? accent2 : accent, (0.30f - i * 0.009f) * k));
                    c.drawCircle(w * 0.92f, h * 1.05f, i * dp(38), p);
                }
                break;
            }
            case "topo": {
                // contour lines of two hills
                p.setStyle(Paint.Style.STROKE);
                float[][] hills = {{w * 0.12f, h * 0.85f}, {w * 0.88f, h * 0.15f}};
                for (float[] hill : hills) {
                    for (int i = 1; i < 16; i++) {
                        Path ring = new Path();
                        float r0 = i * dp(26);
                        for (int s = 0; s <= 72; s++) {
                            double a = Math.PI * 2 * s / 72;
                            float r = r0 * (1 + 0.12f * (float) Math.sin(3 * a + i * 0.4) + 0.06f * (float) Math.cos(5 * a - i * 0.3));
                            float x = hill[0] + (float) Math.cos(a) * r * 1.35f, y = hill[1] + (float) Math.sin(a) * r;
                            if (s == 0) ring.moveTo(x, y); else ring.lineTo(x, y);
                        }
                        p.setStrokeWidth(dp(i % 5 == 0 ? 1.8f : 1f));
                        p.setColor(alpha(i % 5 == 0 ? accent : fg, (i % 5 == 0 ? 0.32f : 0.15f) * k));
                        c.drawPath(ring, p);
                    }
                }
                break;
            }
            case "shapes": {
                // two big soft shapes: a scalloped "cookie" and a pill
                Path cookie = new Path();
                float cx = w * 0.86f, cy = h * 0.22f, R = h * 0.36f;
                for (int s = 0; s <= 240; s++) {
                    double a = Math.PI * 2 * s / 240;
                    float r = R * (1 + 0.07f * (float) Math.cos(9 * a));
                    float x = cx + (float) Math.cos(a) * r, y = cy + (float) Math.sin(a) * r;
                    if (s == 0) cookie.moveTo(x, y); else cookie.lineTo(x, y);
                }
                p.setColor(alpha(accent, 0.12f * k));
                c.drawPath(cookie, p);
                c.save();
                c.rotate(-24, w * 0.12f, h * 0.9f);
                p.setColor(alpha(accent2, 0.12f * k));
                c.drawRoundRect(new RectF(-w * 0.1f, h * 0.78f, w * 0.38f, h * 1.02f), h * 0.12f, h * 0.12f, p);
                c.restore();
                break;
            }
            case "horizon": {
                p.setStyle(Paint.Style.STROKE);
                for (int i = 0; i < 14; i++) {
                    float y = h * 0.62f + i * i * dp(1.6f);
                    p.setStrokeWidth(dp(1));
                    p.setShader(new LinearGradient(0, 0, w, 0, new int[]{alpha(fg, 0), alpha(i == 0 ? accent : fg, (i == 0 ? 0.6f : 0.18f) * k), alpha(fg, 0)}, null, Shader.TileMode.CLAMP));
                    c.drawLine(0, y, w, y, p);
                }
                p.setShader(null);
                glow(c, w / 2f, h * 0.62f, w * 0.30f, accent, 0.16f * k);
                break;
            }
            case "sunset": {
                glow(c, w * 0.30f, h * 0.95f, h * 0.9f, accent, 0.42f * k);
                p.setColor(alpha(accent2, 0.24f * k));
                c.drawCircle(w * 0.30f, h * 0.98f, h * 0.30f, p);
                p.setColor(alpha(accent, 0.14f * k));
                for (int i = 0; i < 5; i++) c.drawRect(0, h * (0.90f + i * 0.022f), w, h * (0.90f + i * 0.022f) + dp(2), p);
                break;
            }
            case "embers": {
                for (int i = 0; i < 220; i++) {
                    float y = h * (float) Math.pow(rnd.nextFloat(), 0.45), x = rnd.nextFloat() * w;
                    float fade = y / h;
                    p.setColor(alpha(i % 3 == 0 ? accent2 : accent, (0.20f + 0.7f * fade) * rnd.nextFloat() * k));
                    c.drawCircle(x, y, dp(1 + rnd.nextFloat() * 2.2f * fade), p);
                }
                glow(c, w / 2f, h * 1.1f, w * 0.5f, accent, 0.20f * k);
                break;
            }
            case "grid": {
                // a striped sun sinking behind a perspective grid
                float hz = h * 0.60f, sr = h * 0.36f, sx = w / 2f;
                c.save();
                c.clipRect(0, 0, w, hz);
                p.setShader(new LinearGradient(0, hz - sr * 2, 0, hz, accent2, accent, Shader.TileMode.CLAMP));
                p.setAlpha(Math.round(255 * (dark ? 0.85f : 0.55f)));
                c.drawCircle(sx, hz, sr, p);
                p.setShader(null);
                p.setAlpha(255);
                // the stripes are cut out, so the screen's own gradient shows through them
                p.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
                for (int i = 0; i < 7; i++) {
                    float y = hz - sr * 0.08f - i * sr * 0.13f, th = sr * 0.055f * (1 - i * 0.12f);
                    c.drawRect(sx - sr, y - th, sx + sr, y, p);
                }
                p.setXfermode(null);
                c.restore();
                glow(c, sx, hz, w * 0.4f, accent, 0.25f * k);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1.4f));
                p.setColor(alpha(accent2, 0.55f * k));
                c.drawLine(0, hz, w, hz, p);
                for (int i = -16; i <= 16; i++) c.drawLine(sx + i * dp(18), hz, sx + i * w * 0.16f, h, p);
                for (int i = 1; i < 12; i++) {
                    float y = hz + (h - hz) * (float) Math.pow(i / 11f, 2.2);
                    p.setColor(alpha(accent2, (0.15f + 0.45f * i / 11f) * k));
                    c.drawLine(0, y, w, y, p);
                }
                break;
            }
            case "hex": {
                p.setStyle(Paint.Style.STROKE);
                float s = dp(46), hx = s * (float) Math.sqrt(3);
                for (int row = -1; row < h / (s * 1.5f) + 1; row++) {
                    for (int col = -1; col < w / hx + 1; col++) {
                        float x = col * hx + (row % 2 == 0 ? 0 : hx / 2), y = row * s * 1.5f;
                        float d = (float) Math.hypot((x - w * 0.5f) / w, (y - h * 0.45f) / h);   // fades towards the middle
                        float a = Math.min(1f, d * 1.6f) * 0.16f * k;
                        boolean lit = rnd.nextFloat() < 0.04f;
                        p.setStyle(lit ? Paint.Style.FILL : Paint.Style.STROKE);
                        p.setStrokeWidth(dp(1.2f));
                        p.setColor(alpha(lit ? accent : fg, lit ? a * 0.9f : a));
                        Path hp = new Path();
                        for (int i = 0; i < 6; i++) {
                            double t = Math.toRadians(60 * i - 30);
                            float px = x + (float) Math.cos(t) * s * 0.92f, py = y + (float) Math.sin(t) * s * 0.92f;
                            if (i == 0) hp.moveTo(px, py); else hp.lineTo(px, py);
                        }
                        hp.close();
                        c.drawPath(hp, p);
                    }
                }
                glow(c, w * 0.5f, h * 1.05f, w * 0.45f, accent, 0.18f * k);
                break;
            }
            case "dots": {
                float g = dp(16);
                p.setColor(alpha(fg, dark ? 0.10f : 0.08f));
                for (float y = g / 2; y < h; y += g) for (float x = g / 2; x < w; x += g) c.drawCircle(x, y, dp(1.3f), p);
                break;
            }
            case "hud": {
                p.setColor(alpha(accent, 0.05f * k));
                for (float y = 0; y < h; y += dp(4)) c.drawRect(0, y, w, y + dp(1), p);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2));
                p.setColor(alpha(accent, 0.45f * k));
                float m = dp(10), L = dp(44);
                float[][] corners = {{m, m, 1, 1}, {w - m, m, -1, 1}, {m, h - m, 1, -1}, {w - m, h - m, -1, -1}};
                for (float[] q : corners) {
                    c.drawLine(q[0], q[1], q[0] + q[2] * L, q[1], p);
                    c.drawLine(q[0], q[1], q[0], q[1] + q[3] * L, p);
                }
                // pitch ladder
                p.setStrokeWidth(dp(1.2f));
                p.setColor(alpha(accent, 0.16f * k));
                for (int i = -3; i <= 3; i++) {
                    if (i == 0) continue;
                    float y = h * 0.48f + i * dp(54), half = dp(i % 2 == 0 ? 120 : 80);
                    c.drawLine(w / 2f - half, y, w / 2f - dp(60), y, p);
                    c.drawLine(w / 2f + dp(60), y, w / 2f + half, y, p);
                }
                break;
            }
            case "sunburst": {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(1));
                float cx = w / 2f, cy = h * 0.45f, R = (float) Math.hypot(w, h);
                for (int i = 0; i < 240; i++) {
                    double a = Math.PI * 2 * i / 240;
                    p.setColor(alpha(i % 2 == 0 ? accent : fg, (i % 2 == 0 ? 0.06f : 0.03f) * k));
                    c.drawLine(cx, cy, cx + (float) Math.cos(a) * R, cy + (float) Math.sin(a) * R, p);
                }
                glow(c, cx, cy, h * 0.6f, accent, 0.10f * k);
                break;
            }
            case "beams": {
                glow(c, w / 2f, h * 0.45f, h * 0.55f, accent, 0.28f * k);
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(dp(2));
                for (int i = 0; i < 2; i++) {
                    float y = h * (0.12f + i * 0.76f);
                    p.setShader(new LinearGradient(0, 0, w, 0, new int[]{alpha(accent, 0), alpha(accent, 0.5f * k), alpha(accent2, 0.5f * k), alpha(accent2, 0)}, null, Shader.TileMode.CLAMP));
                    c.drawLine(w * 0.05f, y, w * 0.95f, y, p);
                }
                p.setShader(null);
                break;
            }
            case "arcs": {
                p.setStyle(Paint.Style.STROKE);
                for (int i = 0; i < 3; i++) {
                    p.setStrokeWidth(dp(1.4f));
                    p.setColor(alpha(i == 0 ? accent : fg, (i == 0 ? 0.35f : 0.10f) * k));
                    float r = w * (0.9f + i * 0.08f);
                    c.drawArc(new RectF(w / 2f - r, h * 0.06f + i * dp(8), w / 2f + r, h * 0.06f + i * dp(8) + r * 2), 200, 140, false, p);
                }
                glow(c, w / 2f, h * 1.1f, w * 0.4f, accent, 0.16f * k);
                break;
            }
            default:
                break;
        }
        p.setShader(null);
        p.setAlpha(255);
    }

    /** A soft round glow of a colour, fading to nothing at its edge. */
    private void glow(Canvas c, float x, float y, float r, int color, float a) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(x, y, r, new int[]{alpha(color, a), alpha(color, a * 0.4f), alpha(color, 0)}, new float[]{0, 0.5f, 1}, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, r, p);
        p.setShader(null);
    }
}
