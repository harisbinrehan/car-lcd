package com.harislcd.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;

import androidx.appcompat.widget.AppCompatTextView;

/**
 * A TextView that shows digits as a 5 x 7 dot matrix (the clock and the speed of the dot-matrix theme). It is still
 * a TextView, so the home screen sets its text, the speed warning turns it red and night dimming leaves it alone
 * exactly as with any other theme. Characters without a dot pattern are left as a gap.
 */
public class DotText extends AppCompatTextView {
    private static final String CHARS = "0123456789:-° ";
    // each glyph: its width in dots and 7 rows, the leftmost dot being the highest bit of that width
    private static final int[] WIDTH = {5, 5, 5, 5, 5, 5, 5, 5, 5, 5, 1, 5, 4, 3};
    private static final int[][] GLYPHS = {
            {14, 17, 17, 17, 17, 17, 14}, {4, 12, 4, 4, 4, 4, 14}, {14, 17, 1, 2, 4, 8, 31}, {31, 2, 4, 2, 1, 17, 14},
            {2, 6, 10, 18, 31, 2, 2}, {31, 16, 30, 1, 1, 17, 14}, {6, 8, 16, 30, 17, 17, 14}, {31, 1, 2, 4, 8, 8, 8},
            {14, 17, 17, 14, 17, 17, 14}, {14, 17, 17, 15, 1, 2, 12}, {0, 1, 1, 0, 1, 1, 0}, {0, 0, 0, 31, 0, 0, 0},
            {6, 9, 9, 6, 0, 0, 0}, {0, 0, 0, 0, 0, 0, 0},
    };
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);

    public DotText(Context c) { super(c); }

    public DotText(Context c, AttributeSet a) { super(c, a); }

    private float cell() { return getTextSize() / 7f; }

    private float textWidth(CharSequence s) {
        float w = 0, cell = cell();
        for (int i = 0; i < s.length(); i++) {
            int k = CHARS.indexOf(s.charAt(i));
            w += (k < 0 ? 3 : WIDTH[k]) * cell + (i < s.length() - 1 ? cell : 0);
        }
        return w;
    }

    @Override
    protected void onMeasure(int wSpec, int hSpec) {
        int w = (int) Math.ceil(textWidth(getText()) + getPaddingLeft() + getPaddingRight());
        int h = (int) Math.ceil(cell() * 7 + getPaddingTop() + getPaddingBottom());
        setMeasuredDimension(resolveSize(w, wSpec), resolveSize(h, hSpec));
    }

    @Override
    public void setText(CharSequence text, BufferType type) {
        CharSequence old = getText();
        super.setText(text, type);
        if (old != null && text != null && old.length() != text.length()) requestLayout();
    }

    @Override
    protected void onDraw(Canvas c) {
        CharSequence s = getText();
        float cell = cell(), r = cell * 0.36f, y = getPaddingTop();
        int hg = getGravity() & android.view.Gravity.HORIZONTAL_GRAVITY_MASK;
        float x = hg == android.view.Gravity.CENTER_HORIZONTAL ? (getWidth() - textWidth(s)) / 2f
                : hg == android.view.Gravity.END || hg == android.view.Gravity.RIGHT ? getWidth() - getPaddingRight() - textWidth(s)
                : getPaddingLeft();
        int col = getCurrentTextColor(), faint = (col & 0x00FFFFFF) | 0x10000000;
        for (int i = 0; i < s.length(); i++) {
            int k = CHARS.indexOf(s.charAt(i));
            int w = k < 0 ? 3 : WIDTH[k];
            // digits show their unlit dots faintly, as on a real matrix panel; the colon, minus and degree do not
            boolean panel = k >= 0 && k <= 9;
            for (int row = 0; row < 7 && k >= 0; row++) {
                for (int cc = 0; cc < w; cc++) {
                    boolean on = (GLYPHS[k][row] & (1 << (w - 1 - cc))) != 0;
                    if (!on && !panel) continue;
                    dot.setColor(on ? col : faint);
                    c.drawCircle(x + cc * cell + cell / 2, y + row * cell + cell / 2, r, dot);
                }
            }
            x += w * cell + cell;
        }
    }
}
