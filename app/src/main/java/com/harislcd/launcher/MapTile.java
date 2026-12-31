package com.harislcd.launcher;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 2.31: a live map of where the car is, drawn inside the Android Auto tile of every layout (the tile still opens
 * Android Auto). The map pictures are OpenStreetMap's own (tile.openstreetmap.org, used lightly as its tile policy asks:
 * a named User-Agent, one request at a time, everything kept), calmed for a light tile and turned dark for a dark one,
 * kept on the unit in the cache folder (`map/`, at most about 40 MB since 2.34) and fetched only for the few squares the
 * tile shows, so a drive costs well under 1 KB a second and a road already driven costs nothing. Offline it shows what
 * it has. The car is a small arrow (a dot when standing), put in the tile's freest corner, the map turned so the car
 * sits there; the icon and the name stay readable on a soft veil of the tile's colour. Nothing about the position is
 * ever logged. Pref `f_map` (Car LCD settings) turns it off.
 */
final class MapTile extends Drawable {
    static final int ZOOM = 16;
    private static final int TILE = 256;
    private static final long CACHE_BYTES = 40L << 20;
    private static final int FALLBACK_MIN = 12, FALLBACK_KEEP = 14;

    // ---------------------------------------------------------------- one cache for the whole app

    private static final LruCache<String, Bitmap> MEM = new LruCache<String, Bitmap>(6 << 20) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static final ExecutorService NET = Executors.newSingleThreadExecutor();
    // 2.35: squares are read from the disk on their own thread, never while drawing (a decode took 5-10 ms on the unit)
    private static final ExecutorService DISK = Executors.newSingleThreadExecutor();
    private static final Set<String> READING = new HashSet<>();
    private static final Map<String, Long> NOT_KEPT = new HashMap<>();   // squares not on the disk, looked for when
    private static final Set<String> QUEUED = new HashSet<>();
    private static final Map<String, Long> FAILED = new HashMap<>();
    private static final Handler UI = new Handler(Looper.getMainLooper());
    private static boolean pruned;
    private static String agent;
    private static volatile boolean netDown;          // the last request failed (no internet), until one works

    /** Puts the map into the Android Auto tile of this screen; null if the tile is missing or the map is switched off. */
    @Nullable
    static MapTile attach(Activity a, @Nullable View tile) {
        if (tile == null || !ThemeStore.flag(a, "f_map", true)) return null;
        Drawable orig = tile.getBackground();
        MapTile m = new MapTile(a, tile, orig);
        tile.setBackground(orig == null ? m : new LayerDrawable(new Drawable[]{orig, m}));
        halo(tile, ThemeStore.color(a, R.attr.cTile), a.getResources().getDisplayMetrics().density);
        if (!pruned) { pruned = true; NET.execute(() -> prune(a.getApplicationContext())); }
        if (agent == null) {
            String v = "";
            try { v = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) {}
            agent = "CarLCD/" + v + " (Android car head-unit launcher)";
        }
        return m;
    }

    private final Context app;
    private final View tile;
    private final File dir;
    private final boolean dark;
    private final int veil, accent;
    private final float density;
    private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG), mask = new Paint(Paint.ANTI_ALIAS_FLAG),
            p = new Paint(Paint.ANTI_ALIAS_FLAG), small = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Rect dst = new Rect(), src = new Rect();
    private final Path arrow = new Path(), clipPath = new Path();
    private float radius;
    private double lat = Double.NaN, lon = Double.NaN;
    private float bearing = Float.NaN;
    private boolean any, offline;

    private MapTile(Activity a, View tile, @Nullable Drawable orig) {
        app = a.getApplicationContext();
        this.tile = tile;
        density = a.getResources().getDisplayMetrics().density;
        int tileColour = ThemeStore.color(a, R.attr.cTile);
        dark = ThemeStore.darkCards(a);                  // (the tile's own colour is see-through in the glass themes)
        veil = tileColour;
        accent = ThemeStore.color(a, R.attr.cAccent);
        dir = new File(a.getCacheDir(), "map/osm");
        mask.setColor(Color.BLACK);
        bmp.setColorFilter(new android.graphics.ColorMatrixColorFilter(look(dark)));
        bmp.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
        small.setTextSize(8 * density);
        small.setTextAlign(Paint.Align.RIGHT);
        radius = 14 * density;
        if (orig != null) {
            Outline o = new Outline();
            orig.setBounds(0, 0, 400, 200);
            orig.getOutline(o);
            if (o.getRadius() > 0) radius = o.getRadius();
        }
    }

    /** A new position (and the direction of travel, NaN if not moving). */
    void setPosition(double lat, double lon, float bearing) {
        if (Double.isNaN(lat) || Double.isNaN(lon)) return;
        boolean moved = Double.isNaN(this.lat) || Math.abs(lat - this.lat) > 1e-6 || Math.abs(lon - this.lon) > 1e-6;
        boolean turned = !Float.isNaN(bearing) && (Float.isNaN(this.bearing) || Math.abs(bearing - this.bearing) > 2);
        this.lat = lat;
        this.lon = lon;
        if (!Float.isNaN(bearing)) this.bearing = bearing;
        if (moved || turned) invalidateSelf();
    }

    /** Standing still: the arrow becomes a dot again. */
    void stopped() {
        if (Float.isNaN(bearing)) return;
        bearing = Float.NaN;
        invalidateSelf();
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void draw(@NonNull Canvas c) {
        Rect b = getBounds();
        if (Double.isNaN(lat) || b.width() < 40 * density || b.height() < 30 * density) return;
        float inset = 3 * density;                       // the focus ring stays visible round it
        r.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
        float rad = Math.max(0, radius - inset);

        // where the car goes: the spot inside the tile farthest from the icon and the name
        RectF content = contentBounds(b);
        float edge = 9 * density + Math.min(rad * 0.3f, 4 * density);
        // In a big map (Atlas, 2.31) many spots are clear enough: then the one nearest the middle wins, so the car is
        // not pushed into a corner; a small tile never has that much room and keeps its freest corner.
        float roomy = 72 * density, half = (float) Math.hypot(r.width() / 2f, r.height() / 2f);
        float mx = r.right - edge, my = r.top + edge, best = -1, score = -1;
        for (int iy = 0; iy <= 6; iy++) {
            for (int ix = 0; ix <= 10; ix++) {
                float x = r.left + edge + (r.width() - 2 * edge) * ix / 10f, y = r.top + edge + (r.height() - 2 * edge) * iy / 6f;
                float cl = clearance(x, y, content);
                float d = cl >= roomy ? roomy + 20 * density * (1 - (float) Math.hypot(x - r.centerX(), y - r.centerY()) / half)
                        : cl + (x > r.centerX() ? 0.5f * density : 0);   // a tie goes right
                if (d > score) { score = d; best = cl; mx = x; my = y; }
            }
        }

        // the map squares under the tile, with the car's position at (mx, my)
        double n = 1 << ZOOM;
        double wx = (lon + 180) / 360 * n * TILE;
        double latR = Math.toRadians(Math.max(-85, Math.min(85, lat)));
        double wy = (1 - Math.log(Math.tan(latR) + 1 / Math.cos(latR)) / Math.PI) / 2 * n * TILE;
        float scale = density;                            // a map pixel per dp
        double ox = wx - (mx - r.left) / scale, oy = wy - (my - r.top) / scale;   // world pixel at the tile's left/top
        int tx0 = (int) Math.floor(ox / TILE), ty0 = (int) Math.floor(oy / TILE);
        int tx1 = (int) Math.floor((ox + r.width() / scale) / TILE), ty1 = (int) Math.floor((oy + r.height() / scale) / TILE);

        int save = c.saveLayer(r, null);
        c.drawRoundRect(r, rad, rad, mask);
        boolean drew = false;
        for (int ty = ty0; ty <= ty1; ty++) {
            for (int tx = tx0; tx <= tx1; tx++) {
                float sx = (float) (r.left + (tx * TILE - ox) * scale), sy = (float) (r.top + (ty * TILE - oy) * scale);
                dst.set(Math.round(sx), Math.round(sy), Math.round(sx + TILE * scale), Math.round(sy + TILE * scale));
                Bitmap t = tile(ZOOM, tx, ty, true);
                if (t != null) { c.drawBitmap(t, null, dst, bmp); drew = true; continue; }
                // 2.34: not here yet (offline: the unit has no internet while wireless Android Auto uses its Wi-Fi):
                // the same place from a wider square kept earlier, enlarged
                for (int z = ZOOM - 1; z >= FALLBACK_MIN; z--) {
                    int k = ZOOM - z;
                    Bitmap w = tile(z, tx >> k, ty >> k, false);
                    if (w == null) continue;
                    int sub = TILE >> k, ix = (tx - ((tx >> k) << k)) * sub, iy = (ty - ((ty >> k) << k)) * sub;
                    src.set(ix, iy, ix + sub, iy + sub);
                    c.drawBitmap(w, src, dst, bmp);
                    drew = true;
                    break;
                }
            }
        }
        if (drew) any = true;
        offline = !drew && !any;
        if (offline) {
            // 2.34 (the owner: "map is not showing"): no map kept for this place and no internet. A quiet street grid,
            // the car's arrow and a short note, so the tile says why instead of looking empty.
            c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);          // the tile's own colour shows, not the mask
            clipPath.reset();
            clipPath.addRoundRect(r, rad, rad, Path.Direction.CW);
            c.clipPath(clipPath);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f * density);
            p.setColor(dark ? 0x24FFFFFF : 0x1E000000);
            float step = 34 * density, gx = (float) (((-ox * scale) % step + step) % step), gy = (float) (((-oy * scale) % step + step) % step);
            for (float x = r.left + gx; x < r.right; x += step) c.drawLine(x, r.top, x, r.bottom, p);
            for (float y = r.top + gy; y < r.bottom; y += step) c.drawLine(r.left, y, r.right, y, p);
            p.setStyle(Paint.Style.FILL);
            c.restoreToCount(save);
        } else {

        // a veil of the tile's colour, thicker behind the icon and name
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        p.setShader(null);
        p.setColor(withAlpha(veil, dark ? 0.18f : 0.12f));
        c.drawRect(r, p);
        float cr = Math.max(content.width(), content.height()) * 0.62f + 6 * density;
        p.setShader(new RadialGradient(content.centerX(), content.centerY(), Math.max(1, cr),
                new int[]{withAlpha(veil, 0.62f), withAlpha(veil, 0.40f), withAlpha(veil, 0)},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(r, p);
        p.setShader(null);
        p.setXfermode(null);
        c.restoreToCount(save);
        }

        // the car, as large as its corner allows, kept inside the tile (its glow clipped to the tile's shape)
        float s = Math.max(4.5f * density, Math.min(7.5f * density, best / 1.9f));
        float keep = s * 1.35f + Math.min(rad * 0.3f, 4 * density);
        mx = Math.max(r.left + keep, Math.min(r.right - keep, mx));
        my = Math.max(r.top + keep, Math.min(r.bottom - keep, my));
        int clip = c.save();
        clipPath.reset();
        clipPath.addRoundRect(r, rad, rad, Path.Direction.CW);
        c.clipPath(clipPath);
        p.setStyle(Paint.Style.FILL);
        p.setColor(withAlpha(accent, 0.22f));
        c.drawCircle(mx, my, s * 1.9f, p);
        if (Float.isNaN(bearing)) {
            p.setColor(Color.WHITE);
            c.drawCircle(mx, my, s * 0.95f, p);
            p.setColor(accent);
            c.drawCircle(mx, my, s * 0.68f, p);
        } else {
            arrow.reset();
            arrow.moveTo(0, -s * 1.25f);
            arrow.lineTo(s * 0.95f, s * 1.0f);
            arrow.lineTo(0, s * 0.45f);
            arrow.lineTo(-s * 0.95f, s * 1.0f);
            arrow.close();
            c.save();
            c.translate(mx, my);
            c.rotate(bearing);
            p.setColor(Color.WHITE);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2.4f * density);
            p.setStrokeJoin(Paint.Join.ROUND);
            c.drawPath(arrow, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(accent);
            c.drawPath(arrow, p);
            c.restore();
        }
        c.restoreToCount(clip);

        // the map's credit in a corner clear of the name and the car (in full in Car LCD settings › Photo credits)
        small.setColor(dark ? 0xAAFFFFFF : 0xAA000000);
        RectF car = new RectF(mx - s * 1.4f, my - s * 1.4f, mx + s * 1.4f, my + s * 1.4f);
        float pad = 6 * density + Math.min(rad * 0.25f, 4 * density), th = 8 * density;
        String[] notes = offline && netDown ? new String[]{"Map needs internet", "No internet"} : new String[]{"\u00a9 OpenStreetMap", "\u00a9 OSM"};
        if (offline && netDown) small.setTextSize(12 * density);
        for (String credit : notes) {
            float tw = small.measureText(credit);
            if (tw > r.width() - 2 * pad) continue;
            float[][] corners = {{r.right - pad - tw, r.bottom - 4 * density}, {r.left + pad, r.bottom - 4 * density},
                    {r.right - pad - tw, r.top + 4 * density + th}, {r.left + pad, r.top + 4 * density + th}};
            for (float[] at : corners) {
                RectF box = new RectF(at[0] - 2 * density, at[1] - th, at[0] + tw + 2 * density, at[1] + 2 * density);
                if (RectF.intersects(box, content) || RectF.intersects(box, car)) continue;
                small.setTextAlign(Paint.Align.LEFT);
                c.drawText(credit, at[0], at[1], small);
                small.setTextSize(8 * density);
                return;
            }
        }
    }

    /** A soft glow of the tile's colour round the name, so it reads over the streets. */
    private static void halo(View v, int colour, float density) {
        if (v instanceof android.widget.TextView) ((android.widget.TextView) v).setShadowLayer(5 * density, 0, 0, colour);
        else if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) halo(((ViewGroup) v).getChildAt(i), colour, density);
    }

    /** The icon and the name inside the tile (their ink, not their boxes), in the drawable's coordinates. */
    private final java.util.List<float[]> parts = new java.util.ArrayList<>();   // {left, top, right, bottom, round?1:0}

    private RectF contentBounds(Rect b) {
        RectF u = new RectF();
        parts.clear();
        if (tile instanceof android.widget.TextView) ink((android.widget.TextView) tile, 0, 0, u);
        else if (tile instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) tile;
            for (int i = 0; i < g.getChildCount(); i++) {
                View ch = g.getChildAt(i);
                if (ch.getVisibility() != View.VISIBLE || ch.getWidth() == 0) continue;
                if (ch instanceof android.widget.TextView) { ink((android.widget.TextView) ch, ch.getLeft(), ch.getTop(), u); continue; }
                RectF one = new RectF(ch.getLeft(), ch.getTop(), ch.getRight(), ch.getBottom());
                boolean round = false;
                if (ch.getBackground() != null) {
                    Outline o = new Outline();
                    ch.getBackground().setBounds(0, 0, ch.getWidth(), ch.getHeight());
                    ch.getBackground().getOutline(o);
                    round = o.getRadius() >= Math.min(ch.getWidth(), ch.getHeight()) / 2f - 1;
                }
                parts.add(new float[]{one.left + b.left, one.top + b.top, one.right + b.left, one.bottom + b.top, round ? 1 : 0});
                if (u.isEmpty()) u.set(one); else u.union(one);
            }
        }
        if (u.isEmpty()) u.set(b.width() / 2f - 15 * density, b.height() / 2f - 15 * density, b.width() / 2f + 15 * density, b.height() / 2f + 15 * density);
        u.offset(b.left, b.top);
        return u;
    }

    /** How far (x, y) is from the nearest of the icon, the name and a round button (as a circle). */
    private float clearance(float x, float y, RectF content) {
        if (parts.isEmpty()) {
            float dx = Math.max(0, Math.max(content.left - x, x - content.right));
            float dy = Math.max(0, Math.max(content.top - y, y - content.bottom));
            return (float) Math.hypot(dx, dy);
        }
        float best = Float.MAX_VALUE;
        for (float[] q : parts) {
            float d;
            if (q[4] > 0) {
                float cx = (q[0] + q[2]) / 2, cy = (q[1] + q[3]) / 2, rr = Math.min(q[2] - q[0], q[3] - q[1]) / 2;
                d = Math.max(0, (float) Math.hypot(x - cx, y - cy) - rr);
            } else {
                float dx = Math.max(0, Math.max(q[0] - x, x - q[2]));
                float dy = Math.max(0, Math.max(q[1] - y, y - q[3]));
                d = (float) Math.hypot(dx, dy);
            }
            best = Math.min(best, d);
        }
        return best;
    }

    /** Adds where a TextView's words and its side / top icons are drawn (x, y: the view's place in the tile). */
    private void ink(android.widget.TextView t, float x, float y, RectF u) {
        CharSequence text = t.getText();
        android.text.Layout l = t.getLayout();
        float tw = 0, th;
        if (l != null) { for (int i = 0; i < l.getLineCount(); i++) tw = Math.max(tw, l.getLineWidth(i)); th = l.getHeight(); }
        else { tw = text == null ? 0 : t.getPaint().measureText(text.toString()); th = t.getLineHeight(); }
        Drawable[] d = t.getCompoundDrawablesRelative();
        float dw = 0, dh = 0, gap = t.getCompoundDrawablePadding();
        if (d[0] != null) { dw += d[0].getBounds().width() + gap; dh = Math.max(dh, d[0].getBounds().height()); }
        if (d[2] != null) { dw += d[2].getBounds().width() + gap; dh = Math.max(dh, d[2].getBounds().height()); }
        float top = d[1] != null ? d[1].getBounds().height() + gap : 0;
        float w = Math.max(tw + dw, d[1] != null ? d[1].getBounds().width() : 0);
        float h = Math.max(th, dh) + top;
        float availW = t.getWidth() - t.getPaddingLeft() - t.getPaddingRight();
        float availH = t.getHeight() - t.getPaddingTop() - t.getPaddingBottom();
        int g = t.getGravity();
        int hg = android.view.Gravity.getAbsoluteGravity(g, t.getLayoutDirection()) & android.view.Gravity.HORIZONTAL_GRAVITY_MASK;
        int vg = g & android.view.Gravity.VERTICAL_GRAVITY_MASK;
        float left = x + t.getPaddingLeft() + (hg == android.view.Gravity.RIGHT ? availW - w : hg == android.view.Gravity.CENTER_HORIZONTAL ? (availW - w) / 2 : 0);
        float tp = y + t.getPaddingTop() + (vg == android.view.Gravity.BOTTOM ? availH - h : vg == android.view.Gravity.CENTER_VERTICAL ? (availH - h) / 2 : 0);
        if (w <= 0 || h <= 0) return;
        RectF one = new RectF(left, tp, left + Math.min(w, availW), tp + Math.min(h, availH));
        Rect bb = getBounds();
        parts.add(new float[]{one.left + bb.left, one.top + bb.top, one.right + bb.left, one.bottom + bb.top, 0});
        if (u.isEmpty()) u.set(one); else u.union(one);
    }

    // ---------------------------------------------------------------- map squares

    /** A square at zoom z from memory or the unit; with fetch, asked for when it is not there (and its wider square). */
    @Nullable
    /**
     * The square from memory, or null: then (2.35) it is looked for on the disk on the DISK thread and the map redraws when
     * it is there; one not kept is fetched (if fetch) and not looked for again for a few seconds.
     */
    private Bitmap tile(int z, int x, int y, boolean fetch) {
        int n = 1 << z;
        if (y < 0 || y >= n) return null;
        x = ((x % n) + n) % n;
        String key = z + "/" + x + "/" + y;
        Bitmap b = MEM.get(key);
        if (b != null) return b;
        long now = SystemClock.elapsedRealtime();
        synchronized (READING) {
            if (READING.contains(key)) return null;
            Long gone = NOT_KEPT.get(key);
            if (gone != null && now - gone < (fetch ? 3_000 : 10_000)) return null;
            READING.add(key);
        }
        final int fx = x;
        final File f = new File(dir, z + "_" + x + "_" + y + ".png");
        DISK.execute(() -> {
            Bitmap got = null;
            if (f.isFile()) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inPreferredConfig = Bitmap.Config.RGB_565;
                got = BitmapFactory.decodeFile(f.getPath(), o);
                if (got != null) {
                    MEM.put(key, got);
                    //noinspection ResultOfMethodCallIgnored
                    f.setLastModified(System.currentTimeMillis());     // seen now: the trim keeps it
                } else {
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            }
            synchronized (READING) {
                READING.remove(key);
                if (got == null) NOT_KEPT.put(key, SystemClock.elapsedRealtime()); else NOT_KEPT.remove(key);
                if (NOT_KEPT.size() > 400) NOT_KEPT.clear();
            }
            if (got != null) { redraw(); return; }
            if (fetch) {
                fetch(key, f, z, fx, y);
                // the wider square too (one for about 16 of these), so a road driven while online can be shown offline
                int k = z - FALLBACK_KEEP, wx = fx >> k, wy = y >> k;
                File wf = new File(dir, FALLBACK_KEEP + "_" + wx + "_" + wy + ".png");
                if (k > 0 && !wf.isFile()) fetch(FALLBACK_KEEP + "/" + wx + "/" + wy, wf, FALLBACK_KEEP, wx, wy);
            }
        });
        return null;
    }

    private volatile boolean dead;           // 2.35: the screen it drew on is gone; queued work no longer redraws it

    /** The home screen is closing (MainActivity.onDestroy). */
    void release() { dead = true; }

    private void redraw() { if (!dead) UI.post(() -> { if (!dead) invalidateSelf(); }); }

    private void fetch(String key, File f, int z, int x, int y) {
        synchronized (QUEUED) {
            if (QUEUED.contains(key)) return;
            Long failed = FAILED.get(key);
            if (failed != null && SystemClock.elapsedRealtime() - failed < 30_000) return;
            QUEUED.add(key);
        }
        String url = "https://tile.openstreetmap.org/" + z + "/" + x + "/" + y + ".png";
        NET.execute(() -> {
            boolean ok = false;
            HttpURLConnection h = null;
            try {
                h = (HttpURLConnection) new URL(url).openConnection();
                h.setConnectTimeout(15_000);
                h.setReadTimeout(20_000);
                h.setRequestProperty("User-Agent", agent);
                String type = h.getContentType();
                if (h.getResponseCode() == 200 && type != null && type.startsWith("image/")) {
                    //noinspection ResultOfMethodCallIgnored
                    dir.mkdirs();
                    File part = new File(f.getPath() + ".part");
                    try (InputStream in = h.getInputStream(); FileOutputStream out = new FileOutputStream(part)) {
                        byte[] buf = new byte[8192];
                        int k;
                        while ((k = in.read(buf)) > 0) out.write(buf, 0, k);
                    }
                    ok = part.renameTo(f);
                    if (ok) Diag.logChange("map", "map pictures arriving");
                } else Diag.logChange("map", "map server answered " + h.getResponseCode());
            } catch (Exception e) {
                Diag.logChange("map", "no map pictures: " + e.getClass().getSimpleName());
            } finally {
                if (h != null) h.disconnect();
            }
            final boolean done = ok;
            boolean was = netDown;
            netDown = !ok;
            if (was != netDown) redraw();
            synchronized (QUEUED) {
                QUEUED.remove(key);
                if (done) FAILED.remove(key); else FAILED.put(key, SystemClock.elapsedRealtime());
            }
            if (done) {
                synchronized (READING) { NOT_KEPT.remove(key); }
                redraw();
            }
        });
    }

    /** Keeps the cache under CACHE_BYTES, the squares looked at longest ago going first. */
    private static void prune(Context c) {
        try {
            File root = new File(c.getCacheDir(), "map");
            java.util.List<File> all = new java.util.ArrayList<>();
            File[] styles = root.listFiles();
            if (styles == null) return;
            long total = 0;
            for (File s : styles) {
                File[] fs = s.listFiles();
                if (fs == null) continue;
                for (File f : fs) { all.add(f); total += f.length(); }
            }
            if (total <= CACHE_BYTES) return;
            File[] sorted = all.toArray(new File[0]);
            Arrays.sort(sorted, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (File f : sorted) {
                if (total <= CACHE_BYTES * 3 / 4) break;
                total -= f.length();
                //noinspection ResultOfMethodCallIgnored
                f.delete();
            }
            Diag.log("map", "cache trimmed");
        } catch (Exception e) {
            Diag.err("map", "prune", e);
        }
    }

    // ---------------------------------------------------------------- small things

    /** Light: the map's colours calmed to suit the themes. Dark: lightness turned round, hues kept, dimmed. */
    private static android.graphics.ColorMatrix look(boolean dark) {
        android.graphics.ColorMatrix m = new android.graphics.ColorMatrix();
        if (dark) {
            m.set(new float[]{-1, 0, 0, 0, 255, 0, -1, 0, 0, 255, 0, 0, -1, 0, 255, 0, 0, 0, 1, 0});   // invert
            android.graphics.ColorMatrix hue = new android.graphics.ColorMatrix();                    // hues back
            float c = -1f, sn = 0f, lr = 0.213f, lg = 0.715f, lb = 0.072f;                            // a turn of 180°
            hue.set(new float[]{
                    lr + c * (1 - lr) + sn * (-lr), lg + c * (-lg) + sn * (-lg), lb + c * (-lb) + sn * (1 - lb), 0, 0,
                    lr + c * (-lr) + sn * 0.143f, lg + c * (1 - lg) + sn * 0.140f, lb + c * (-lb) + sn * (-0.283f), 0, 0,
                    lr + c * (-lr) + sn * (-(1 - lr)), lg + c * (-lg) + sn * lg, lb + c * (1 - lb) + sn * lb, 0, 0,
                    0, 0, 0, 1, 0});
            m.postConcat(hue);
            android.graphics.ColorMatrix sat = new android.graphics.ColorMatrix();
            sat.setSaturation(0.45f);
            m.postConcat(sat);
            m.postConcat(new android.graphics.ColorMatrix(new float[]{0.85f, 0, 0, 0, 4, 0, 0.88f, 0, 0, 8, 0, 0, 0.95f, 0, 16, 0, 0, 0, 1, 0}));
        } else {
            m.setSaturation(0.55f);
        }
        return m;
    }

    private static int withAlpha(int c, float a) { return (Math.round(a * 255) << 24) | (c & 0xFFFFFF); }

    @Override public void setAlpha(int alpha) { }
    @Override public void setColorFilter(@Nullable ColorFilter colorFilter) { }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
