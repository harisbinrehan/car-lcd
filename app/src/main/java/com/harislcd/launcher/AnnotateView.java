package com.harislcd.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;

/**
 * The drawing surface of Annotate (2.21, the owner: "if I slide with the finger ... it will write like magic pencil, like
 * ... Google Meet"): ink drawn with a finger over the home screen. Pens: a plain pen, a see-through marker, the magic
 * pencil (glowing ink that fades away a moment after the finger lifts), neon (glowing ink that stays), rainbow (the colour
 * runs through the spectrum along the line) and an eraser that takes away whole lines it touches.
 * Finished lines are kept in one picture, so a frame draws that picture and only the line being drawn.
 * The whiteboard (the owner: "an option to open a white board ... it will not fade automatically"): a plain board in one
 * of BOARDS covers the screen and nothing fades on it, the magic pencil included, until Clear.
 */
final class AnnotateView extends View {

    static final int PEN = 0, MARKER = 1, MAGIC = 2, NEON = 3, RAINBOW = 4, ERASER = 5;
    static final String[] TOOLS = {"Pen", "Marker", "Magic pencil", "Neon", "Rainbow", "Eraser"};
    static final int[] COLOURS = {0xFFFFFFFF, 0xFFFFD60A, 0xFFFF3B30, 0xFF34C759, 0xFF0A84FF, 0xFFFF2D92, 0xFFFF9F0A, 0xFF1C1C1E};
    static final String[] COLOUR_NAMES = {"White", "Yellow", "Red", "Green", "Blue", "Pink", "Orange", "Black"};
    static final String[] SIZES = {"Thin", "Medium", "Thick"};
    static final int[] BOARDS = {0xFFFFFFFF, 0xFF1C1C1E, 0xFF2E4A3A, 0xFF14284A, 0xFFFFF6DC};
    static final String[] BOARD_NAMES = {"White", "Black", "Chalkboard", "Navy", "Cream"};
    private static final float[] SIZE_DP = {3.5f, 6.5f, 11f};
    private static final long MAGIC_HOLD = 700, MAGIC_FADE = 1100;

    private static final class Stroke {
        final int tool, colour;
        final float width;
        final Path path = new Path();
        final List<float[]> pts = new ArrayList<>();
        long lifted = -1;
        Stroke(int tool, int colour, float width) { this.tool = tool; this.colour = colour; this.width = width; }
    }

    private final List<Stroke> strokes = new ArrayList<>();   // finished, kept (not magic)
    private final List<Stroke> fading = new ArrayList<>();    // magic lines on their way out
    private Stroke current;
    private Bitmap ink;
    private Canvas inkC;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final float density;
    int tool = PEN, colour = COLOURS[0], size = 1;
    int board;                                                 // the whiteboard's colour; 0: no board, the screen shows
    private float lastX, lastY;

    AnnotateView(Context c) {
        super(c);
        density = c.getResources().getDisplayMetrics().density;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        if (android.os.Build.VERSION.SDK_INT < 28) setLayerType(LAYER_TYPE_SOFTWARE, null);   // the glow needs it there
    }

    boolean isEmpty() { return strokes.isEmpty() && fading.isEmpty() && current == null; }

    void undo() {
        if (!strokes.isEmpty()) { strokes.remove(strokes.size() - 1); rebake(); }
    }

    void clear() {
        strokes.clear();
        fading.clear();
        current = null;
        rebake();
    }

    @Override
    protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (w <= 0 || h <= 0) return;
        if (ink != null) ink.recycle();
        try {
            ink = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            inkC = new Canvas(ink);
        } catch (OutOfMemoryError e) { ink = null; inkC = null; }
        rebake();
    }

    private void rebake() {
        if (ink != null) {
            ink.eraseColor(Color.TRANSPARENT);
            for (Stroke s : strokes) drawStroke(inkC, s, 1f);
        }
        invalidate();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                getParent().requestDisallowInterceptTouchEvent(true);
                if (tool == ERASER) { erase(x, y); return true; }
                current = new Stroke(tool, colour, SIZE_DP[size] * density * (tool == MARKER ? 3.2f : 1f));
                current.path.moveTo(x, y);
                current.pts.add(new float[]{x, y});
                lastX = x; lastY = y;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (tool == ERASER) {
                    for (int i = 0; i < e.getHistorySize(); i++) erase(e.getHistoricalX(i), e.getHistoricalY(i));
                    erase(x, y);
                    return true;
                }
                if (current == null) return true;
                for (int i = 0; i < e.getHistorySize(); i++) addPoint(e.getHistoricalX(i), e.getHistoricalY(i));
                addPoint(x, y);
                invalidate();
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (current != null) {
                    if (current.pts.size() == 1) current.path.lineTo(x + 0.1f, y + 0.1f);   // a tap leaves a dot
                    if (current.tool == MAGIC && board == 0) { current.lifted = SystemClock.uptimeMillis(); fading.add(current); }
                    else { strokes.add(current); if (inkC != null) drawStroke(inkC, current, 1f); }
                    current = null;
                    invalidate();
                }
                return true;
        }
        return false;
    }

    /** Smooth lines: each new point is reached by a curve through the middle of the last step. */
    private void addPoint(float x, float y) {
        if (Math.abs(x - lastX) < 1.5f && Math.abs(y - lastY) < 1.5f) return;
        current.path.quadTo(lastX, lastY, (x + lastX) / 2f, (y + lastY) / 2f);
        current.pts.add(new float[]{x, y});
        lastX = x; lastY = y;
    }

    private void erase(float x, float y) {
        float r = 22 * density;
        boolean gone = false;
        for (int i = strokes.size() - 1; i >= 0; i--) {
            Stroke s = strokes.get(i);
            float rr = r + s.width / 2f;
            for (float[] q : s.pts) {
                if ((q[0] - x) * (q[0] - x) + (q[1] - y) * (q[1] - y) < rr * rr) { strokes.remove(i); gone = true; break; }
            }
        }
        if (gone) rebake();
    }

    @Override
    protected void onDraw(Canvas c) {
        if (board != 0) c.drawColor(board);
        if (ink != null) c.drawBitmap(ink, 0, 0, bmp);
        else for (Stroke s : strokes) drawStroke(c, s, 1f);
        long now = SystemClock.uptimeMillis();
        for (int i = fading.size() - 1; i >= 0; i--) {
            Stroke s = fading.get(i);
            long age = now - s.lifted;
            if (age > MAGIC_HOLD + MAGIC_FADE) { fading.remove(i); continue; }
            float a = age < MAGIC_HOLD ? 1f : 1f - (age - MAGIC_HOLD) / (float) MAGIC_FADE;
            drawStroke(c, s, a * a);
        }
        if (current != null) drawStroke(c, current, 1f);
        if (!fading.isEmpty()) postInvalidateOnAnimation();
    }

    private void drawStroke(Canvas c, Stroke s, float alpha) {
        p.setMaskFilter(null);
        p.setShader(null);
        switch (s.tool) {
            case MARKER:
                p.setStrokeCap(Paint.Cap.SQUARE);
                p.setStrokeWidth(s.width);
                p.setColor(s.colour);
                p.setAlpha(Math.round(110 * alpha));
                c.drawPath(s.path, p);
                p.setStrokeCap(Paint.Cap.ROUND);
                break;
            case MAGIC:
            case NEON:
                // a glow in the colour, then a bright core: ink that seems to give off light
                p.setStrokeWidth(s.width * 3.2f);
                p.setMaskFilter(new BlurMaskFilter(s.width * 1.6f, BlurMaskFilter.Blur.NORMAL));
                p.setColor(s.colour);
                p.setAlpha(Math.round(200 * alpha));
                c.drawPath(s.path, p);
                p.setMaskFilter(null);
                p.setStrokeWidth(s.width * 0.9f);
                // on a light board a white core would vanish: the core keeps the colour there
                p.setColor(board != 0 && light(board) ? s.colour : mix(s.colour, 0xFFFFFFFF, s.tool == MAGIC ? 0.75f : 0.55f));
                p.setAlpha(Math.round(255 * alpha));
                c.drawPath(s.path, p);
                break;
            case RAINBOW: {
                p.setStrokeWidth(s.width);
                float len = 0;
                float[] hsv = {0, 0.85f, 1f};
                for (int i = 1; i < s.pts.size(); i++) {
                    float[] a = s.pts.get(i - 1), b = s.pts.get(i);
                    len += (float) Math.hypot(b[0] - a[0], b[1] - a[1]);
                    hsv[0] = (len / (220 * density) * 360f) % 360f;
                    p.setColor(Color.HSVToColor(Math.round(255 * alpha), hsv));
                    c.drawLine(a[0], a[1], b[0], b[1], p);
                }
                if (s.pts.size() == 1) { p.setColor(Color.HSVToColor(hsv)); c.drawPoint(s.pts.get(0)[0], s.pts.get(0)[1], p); }
                break;
            }
            default:
                p.setStrokeWidth(s.width);
                p.setColor(s.colour);
                p.setAlpha(Math.round(255 * alpha));
                c.drawPath(s.path, p);
        }
    }

    /** Is a colour light (dark ink shows on it). */
    static boolean light(int c) { return Color.red(c) * 0.299f + Color.green(c) * 0.587f + Color.blue(c) * 0.114f > 150; }

    private static int mix(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) + (Color.red(b) - Color.red(a)) * t),
                Math.round(Color.green(a) + (Color.green(b) - Color.green(a)) * t),
                Math.round(Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t));
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (ink != null) { ink.recycle(); ink = null; inkC = null; }
    }
}
