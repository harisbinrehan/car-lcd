package com.harislcd.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.media.audiofx.Visualizer;
import android.os.SystemClock;
import android.view.View;

/**
 * 2.31: the music page's waves: a field of glowing dots seen in perspective, rolling towards the viewer. Each row is
 * the music's spectrum a moment earlier (bass in the middle, treble at the sides), so the beat travels forward
 * across the field. The spectrum comes from what the unit is playing (Android's Visualizer on the output mix, which
 * needs the record-audio permission); without it, or when the unit gives only silence, the waves swell gently with
 * a soft pulse while music plays, and lie almost still when paused.
 */
final class WaveView extends View {
    private static final int COLS = 72, ROWS = 16, BANDS = 24, HISTORY = ROWS * 2;
    private static final long FRAME_MS = 33;

    private final float[][] history = new float[HISTORY][BANDS];   // newest first
    private final float[] level = new float[BANDS];                // the spectrum now, smoothed, 0..1
    private final float[] pts = new float[COLS * 2];
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint floor = new Paint();
    private int colour, colour2;
    private boolean running, playing;
    private long lastFrame, lastStep;
    private Visualizer vis;
    private volatile float[] fresh;          // from the Visualizer's thread
    private long lastLoud;                   // when the Visualizer last gave anything but silence
    private int floorH = -1;

    WaveView(Context c) {
        super(c);
        dot.setStrokeCap(Paint.Cap.ROUND);
        glow.setStrokeCap(Paint.Cap.ROUND);
        setColours(Color.rgb(0x3D, 0x7B, 0xFF), Color.rgb(0x8A, 0x5C, 0xFF));
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setColours(int c, int c2) {
        colour = c;
        colour2 = c2;
        floorH = -1;
        invalidate();
    }

    void setPlaying(boolean p) { playing = p; }

    /** True when the waves follow the real sound (the Visualizer gives something). */
    boolean live() { return vis != null && SystemClock.uptimeMillis() - lastLoud < 3000; }

    void start(boolean useSound) {
        running = true;
        if (useSound && vis == null) openVisualizer();
        if (!useSound) closeVisualizer();
        postInvalidateOnAnimation();
    }

    void stop() {
        running = false;
        closeVisualizer();
    }

    private void openVisualizer() {
        try {
            Visualizer v = new Visualizer(0);                     // 0: everything the unit plays
            int[] range = Visualizer.getCaptureSizeRange();
            v.setCaptureSize(Math.max(range[0], Math.min(range[1], 512)));
            v.setDataCaptureListener(new Visualizer.OnDataCaptureListener() {
                @Override public void onWaveFormDataCapture(Visualizer x, byte[] w, int rate) {}
                @Override public void onFftDataCapture(Visualizer x, byte[] fft, int rate) { fresh = bands(fft); }
            }, Math.min(Visualizer.getMaxCaptureRate(), 20000), false, true);
            v.setEnabled(true);
            vis = v;
            Diag.logChange("waves", "waves follow the sound");
        } catch (Throwable e) {
            vis = null;
            Diag.logChange("waves", "the sound cannot be read on this unit (" + e.getClass().getSimpleName() + "), gentle waves");
        }
    }

    private void closeVisualizer() {
        if (vis == null) return;
        try { vis.setEnabled(false); vis.release(); } catch (Throwable ignored) {}
        vis = null;
    }

    /** The FFT folded into BANDS bands spaced like hearing (more for the bass), each 0..1. */
    private float[] bands(byte[] fft) {
        int n = fft.length / 2;                      // complex bins (bin 0 holds DC and Nyquist)
        float[] out = new float[BANDS];
        boolean loud = false;
        for (int b = 0; b < BANDS; b++) {
            int from = Math.max(1, (int) Math.floor(Math.pow(n, (double) b / BANDS)));
            int to = Math.max(from + 1, (int) Math.floor(Math.pow(n, (double) (b + 1) / BANDS)));
            float m = 0;
            for (int i = from; i < to && i < n; i++) {
                float re = fft[2 * i], im = fft[2 * i + 1];
                m = Math.max(m, (float) Math.hypot(re, im));
            }
            // roughly dB, mapped to 0..1, the treble lifted a little (it is quieter)
            float db = (float) (20 * Math.log10(m + 1)) * (1 + b * 0.02f);
            out[b] = Math.max(0, Math.min(1, (db - 8) / 34f));
            if (out[b] > 0.05f) loud = true;
        }
        if (loud) lastLoud = SystemClock.uptimeMillis();
        return out;
    }

    /** One step of the spectrum: the real one, else the gentle one. */
    private void step(long now) {
        float t = now / 1000f;
        float[] target = new float[BANDS];
        float[] f = fresh;
        if (f != null && live()) {
            System.arraycopy(f, 0, target, 0, BANDS);
        } else if (playing) {
            float beat = (float) Math.exp(-((t * 1.95f) % 1f) * 5f);      // a soft pulse near 117 beats a minute
            for (int b = 0; b < BANDS; b++) {
                float low = 1f - b / (float) BANDS;
                target[b] = 0.22f + 0.16f * (float) Math.sin(t * 1.7f + b * 0.55f) + 0.10f * (float) Math.sin(t * 3.1f - b * 0.9f)
                        + 0.38f * beat * low * low;
            }
        } else {
            for (int b = 0; b < BANDS; b++) target[b] = 0.05f + 0.035f * (float) Math.sin(t * 0.8f + b * 0.4f);
        }
        for (int b = 0; b < BANDS; b++) {
            float k = target[b] > level[b] ? 0.55f : 0.16f;          // quick to rise, slow to fall
            level[b] += (target[b] - level[b]) * k;
        }
        float[] last = history[HISTORY - 1];
        System.arraycopy(history, 0, history, 1, HISTORY - 1);
        System.arraycopy(level, 0, last, 0, BANDS);
        history[0] = last;
    }

    @Override
    protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        int w = getWidth(), h = getHeight();
        if (w == 0 || h == 0) return;
        if (now - lastStep >= FRAME_MS) { step(now); lastStep = now; }
        float d = getResources().getDisplayMetrics().density;
        // a soft light along the bottom in the wave colour
        if (floorH != h) {
            floor.setShader(new LinearGradient(0, h * 0.62f, 0, h,
                    new int[]{Color.TRANSPARENT, (colour & 0x00FFFFFF) | 0x33000000}, null, Shader.TileMode.CLAMP));
            floorH = h;
        }
        c.drawRect(0, h * 0.62f, w, h, floor);
        // a band along the bottom, under the controls
        float horizon = h * 0.735f, near = h * 1.06f;
        float cx = w / 2f, spread = w * 1.3f;
        for (int r = ROWS - 1; r >= 0; r--) {                        // far rows first
            float z = 1f + r * 0.42f;                                 // depth: 1 near, about 7 far
            float y0 = horizon + (near - horizon) / z;
            float[] row = history[Math.min(HISTORY - 1, r * 2)];
            float fade = 1f - r / (float) ROWS;
            float lift = (h * 0.15f) / z;
            for (int i = 0; i < COLS; i++) {
                float u = (i + 0.5f) / COLS - 0.5f;                   // -0.5 .. 0.5 across
                int band = Math.min(BANDS - 1, (int) (Math.abs(u) * 2 * BANDS));
                float a = row[band];
                // a little ripple so a quiet field is not flat
                float ripple = (float) Math.sin(i * 0.45f + r * 0.8f + now / 700f) * 0.04f;
                pts[2 * i] = cx + u * spread / z;
                pts[2 * i + 1] = y0 - (a + ripple) * lift;
            }
            int col = mix(colour2, colour, fade);
            float size = (1.1f + 2.2f * fade) * d;
            glow.setColor(col);
            glow.setAlpha(Math.round(46 * fade));
            glow.setStrokeWidth(size * 3.2f);
            c.drawPoints(pts, glow);
            dot.setColor(col);
            dot.setAlpha(Math.round(60 + 195 * fade));
            dot.setStrokeWidth(size);
            c.drawPoints(pts, dot);
        }
        if (running) {
            long wait = FRAME_MS - (SystemClock.uptimeMillis() - now);
            if (wait <= 4) postInvalidateOnAnimation(); else postInvalidateDelayed(wait);
        }
        lastFrame = now;
    }

    private static int mix(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stop();
    }
}
