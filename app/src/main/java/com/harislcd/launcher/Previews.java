package com.harislcd.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Pictures of scenes drawn in code (the dynamic layouts' and backgrounds' previews, and the scenery behind a static
 * theme), made once: kept in memory while the app runs and on disk until the app is next installed, so the unit's slow chip
 * draws each one only once. Drawn off the main thread, one at a time.
 */
final class Previews {
    private Previews() {}

    interface Maker { Bitmap make(); }

    private static final LruCache<String, Bitmap> MEM = new LruCache<String, Bitmap>(14 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private static java.util.concurrent.ExecutorService worker;

    /** Shows the picture called id in view: at once if it is ready, else as soon as it is read or drawn. */
    static void show(ImageView view, Context c, String id, Maker maker) {
        Bitmap b = MEM.get(id);
        view.setTag(R.id.preview_id, id);
        if (b != null) { view.setImageBitmap(b); return; }
        view.setImageDrawable(null);
        Context app = c.getApplicationContext();
        if (worker == null) worker = java.util.concurrent.Executors.newSingleThreadExecutor();
        worker.execute(() -> {
            // 2.35: a card whose page has closed, or that now shows another picture, is skipped (the whole queue of a
            // first Backgrounds page used to run on after it closed and the home screen's background waited behind it)
            if (!id.equals(view.getTag(R.id.preview_id))) return;
            Context vc = view.getContext();
            if (vc instanceof android.app.Activity && ((android.app.Activity) vc).isDestroyed() && MEM.get(id) == null) return;
            Bitmap made = MEM.get(id);
            if (made == null) made = load(app, id, maker);
            if (made == null) return;
            MEM.put(id, made);
            final Bitmap done = made;
            view.post(() -> { if (id.equals(view.getTag(R.id.preview_id))) view.setImageBitmap(done); });
        });
    }

    /** Pictures are kept until the app is installed again (a new version, or the same one reinstalled). */
    private static String stamp;

    private static String stamp(Context app) {
        if (stamp == null) {
            try { stamp = Long.toString(app.getPackageManager().getPackageInfo(app.getPackageName(), 0).lastUpdateTime, 36); }
            catch (Exception e) { stamp = Integer.toString(BuildConfig.VERSION_CODE); }
        }
        return stamp;
    }

    private static Bitmap load(Context app, String id, Maker maker) {
        File dir = new File(app.getCacheDir(), "previews");
        String stamp = stamp(app);
        File f = new File(dir, stamp + "-" + id.replaceAll("[^A-Za-z0-9_.-]", "_") + ".webp");
        if (f.exists()) {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inPreferredConfig = Bitmap.Config.RGB_565;
            Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
            if (b != null) return b;
        }
        Bitmap b;
        try { b = maker.make(); }
        catch (Throwable e) { Diag.err("previews", "draw " + id, e); return null; }
        try {
            if (!dir.isDirectory()) dir.mkdirs();
            File[] old = dir.listFiles();      // pictures of an earlier install are not used again
            if (old != null) for (File o : old) if (!o.getName().startsWith(stamp + "-")) o.delete();
            try (FileOutputStream out = new FileOutputStream(f)) { b.compress(Bitmap.CompressFormat.WEBP, 88, out); }
        } catch (Exception e) { Diag.err("previews", "save " + id, e); }
        return b;
    }

    /** A dynamic layout as it looks with a background. */
    static void layout(ImageView v, Context c, String layout, String world, boolean dark) {
        String pose = ThemeStore.carPose(layout);
        String arr = ThemeStore.arrangement(layout);
        boolean car = ThemeStore.flag(c, "f_car", true);           // 2.35: as the home screen shows it
        show(v, c, "lay-" + arr + "-" + pose + "-" + world + (dark ? "-d" : "-l") + (car ? "" : "-nocar"),
                () -> SceneView.preview(c.getApplicationContext(), world, pose, arr, dark, 480, 243, car));
    }

    /** A background on its own: the scenery a static theme shows behind its layout. */
    /** The same, softly blurred (2.32: behind the car of a static theme, so the car stands out). */
    static void stillBlurred(ImageView v, Context c, String world, boolean dark, int w, int h) {
        Context app = c.getApplicationContext();
        show(v, c, "blur-" + world + (dark ? "-d-" : "-l-") + w + "x" + h, () -> {
            Bitmap b = ThemeStore.isReal(world) ? RealArt.still(app, world, dark, w, h)
                    : SceneView.preview(app, world, "back", null, dark, w, h, false);
            return b == null ? null : blur(b);
        });
    }

    /**
     * A soft blur: a quarter-size copy, three box blurs (close to a Gaussian), shown scaled back up by the ImageView.
     * About a 20 px radius on the full picture, enough to take the detail away while the scene stays recognisable.
     */
    static Bitmap blur(Bitmap src) {
        int w = Math.max(1, src.getWidth() / 4), h = Math.max(1, src.getHeight() / 4);
        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
        if (small != src) src.recycle();
        if (small.getConfig() != Bitmap.Config.ARGB_8888 || !small.isMutable()) {
            Bitmap m = small.copy(Bitmap.Config.ARGB_8888, true);
            small.recycle();
            small = m;
        }
        int[] px = new int[w * h], tmp = new int[w * h];
        small.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) { boxH(px, tmp, w, h, 3); boxH(tmp, px, h, w, 3); }   // rows, then columns (transposed)
        small.setPixels(px, 0, w, 0, 0, w, h);
        return small;
    }

    /** One box blur along rows, written transposed (so a second call blurs the columns and turns it back). */
    private static void boxH(int[] in, int[] out, int w, int h, int r) {
        float div = 2 * r + 1;
        for (int y = 0; y < h; y++) {
            int row = y * w, rs = 0, gs = 0, bs = 0;
            for (int i = -r; i <= r; i++) {
                int p = in[row + Math.max(0, Math.min(w - 1, i))];
                rs += (p >> 16) & 255; gs += (p >> 8) & 255; bs += p & 255;
            }
            for (int x = 0; x < w; x++) {
                out[x * h + y] = 0xFF000000 | (Math.round(rs / div) << 16) | (Math.round(gs / div) << 8) | Math.round(bs / div);
                int a = in[row + Math.min(w - 1, x + r + 1)], d = in[row + Math.max(0, x - r)];
                rs += ((a >> 16) & 255) - ((d >> 16) & 255);
                gs += ((a >> 8) & 255) - ((d >> 8) & 255);
                bs += (a & 255) - (d & 255);
            }
        }
    }

    static void still(ImageView v, Context c, String world, boolean dark, int w, int h) {
        show(v, c, "still-" + world + (dark ? "-d-" : "-l-") + w + "x" + h,
                () -> ThemeStore.isReal(world) ? RealArt.still(c.getApplicationContext(), world, dark, w, h)      // the photo itself
                        : SceneView.preview(c.getApplicationContext(), world, "back", null, dark, w, h, false));
    }
}
