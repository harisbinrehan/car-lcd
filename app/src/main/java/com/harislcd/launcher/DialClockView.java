package com.harislcd.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

import java.util.Calendar;

/**
 * A watch dial: a fine sunburst face, a minute track, twelve applied batons (double at 12), tapered hour and
 * minute hands and a thin seconds hand with a counterweight in the accent colour. Ticks itself once a second
 * while it is on screen. Batons and hands use the theme's accent (gold in the luxury theme) and text colour.
 */
public class DialClockView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final int fg, muted, hair, accent, accent2, card;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            invalidate();
            postDelayed(this, 1000 - System.currentTimeMillis() % 1000);
        }
    };

    public DialClockView(Context c) { this(c, null); }

    public DialClockView(Context c, AttributeSet a) {
        super(c, a);
        fg = ThemeStore.color(c, R.attr.cFg);
        muted = ThemeStore.color(c, R.attr.cMuted);
        hair = ThemeStore.color(c, R.attr.cHair);
        accent = ThemeStore.color(c, R.attr.cAccent);
        accent2 = ThemeStore.color(c, R.attr.cAccent2);
        card = ThemeStore.color(c, R.attr.cCard);
        setContentDescription("Clock");
    }

    @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); post(tick); }

    @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }

    private float dp(float v) { return v * getResources().getDisplayMetrics().density; }

    @Override
    protected void onDraw(Canvas c) {
        float cx = getWidth() / 2f, cy = getHeight() / 2f, R = Math.min(cx, cy) - dp(4);
        // case and face
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(accent);
        c.drawCircle(cx, cy, R, p);
        p.setColor(card);
        c.drawCircle(cx, cy, R * 0.955f, p);
        p.setShader(new RadialGradient(cx, cy - R * 0.3f, R, (fg & 0x00FFFFFF) | 0x10000000, 0x00000000, Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, R * 0.955f, p);
        p.setShader(null);
        // sunburst: fine rays from the centre
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(0.8f));
        p.setColor((fg & 0x00FFFFFF) | 0x0D000000);
        for (int i = 0; i < 180; i++) {
            double a = Math.PI * 2 * i / 180;
            c.drawLine(cx + (float) Math.cos(a) * R * 0.12f, cy + (float) Math.sin(a) * R * 0.12f,
                    cx + (float) Math.cos(a) * R * 0.9f, cy + (float) Math.sin(a) * R * 0.9f, p);
        }
        // minute track
        for (int i = 0; i < 60; i++) {
            double a = Math.PI * 2 * i / 60 - Math.PI / 2;
            boolean five = i % 5 == 0;
            p.setColor(five ? fg : muted);
            p.setStrokeWidth(dp(five ? 1.6f : 1f));
            float r0 = R * 0.90f, r1 = R * (five ? 0.86f : 0.875f);
            c.drawLine(cx + (float) Math.cos(a) * r0, cy + (float) Math.sin(a) * r0, cx + (float) Math.cos(a) * r1, cy + (float) Math.sin(a) * r1, p);
        }
        // applied batons
        p.setStyle(Paint.Style.FILL);
        for (int h = 0; h < 12; h++) {
            c.save();
            c.rotate(h * 30f, cx, cy);
            float w = R * (h % 3 == 0 ? 0.045f : 0.032f), top = cy - R * 0.82f, len = R * (h % 3 == 0 ? 0.17f : 0.13f);
            p.setColor(accent);
            if (h == 0) {
                c.drawRoundRect(cx - w * 1.9f, top, cx - w * 0.35f, top + len, w * 0.3f, w * 0.3f, p);
                c.drawRoundRect(cx + w * 0.35f, top, cx + w * 1.9f, top + len, w * 0.3f, w * 0.3f, p);
            } else {
                c.drawRoundRect(cx - w / 2, top, cx + w / 2, top + len, w * 0.3f, w * 0.3f, p);
            }
            c.restore();
        }
        Calendar now = Calendar.getInstance();
        float sec = now.get(Calendar.SECOND), min = now.get(Calendar.MINUTE) + sec / 60f, hr = now.get(Calendar.HOUR) + min / 60f;
        hand(c, cx, cy, hr * 30f, R * 0.50f, R * 0.075f, accent);
        hand(c, cx, cy, min * 6f, R * 0.74f, R * 0.055f, accent);
        // seconds hand with a counterweight
        c.save();
        c.rotate(sec * 6f, cx, cy);
        p.setColor(accent2);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1.8f));
        c.drawLine(cx, cy + R * 0.18f, cx, cy - R * 0.84f, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy + R * 0.16f, R * 0.028f, p);
        c.restore();
        p.setColor(accent2);
        c.drawCircle(cx, cy, R * 0.035f, p);
        p.setColor(card);
        c.drawCircle(cx, cy, R * 0.012f, p);
    }

    /** A tapered hand with a lighter centre line, like a polished leaf hand. */
    private void hand(Canvas c, float cx, float cy, float deg, float len, float w, int color) {
        c.save();
        c.rotate(deg, cx, cy);
        path.reset();
        path.moveTo(cx, cy - len);
        path.lineTo(cx + w / 2, cy - len * 0.25f);
        path.lineTo(cx + w * 0.3f, cy + w);
        path.lineTo(cx - w * 0.3f, cy + w);
        path.lineTo(cx - w / 2, cy - len * 0.25f);
        path.close();
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawPath(path, p);
        p.setColor((fg & 0x00FFFFFF) | 0x55000000);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(dp(1));
        c.drawLine(cx, cy - len * 0.95f, cx, cy - len * 0.3f, p);
        c.restore();
    }
}
