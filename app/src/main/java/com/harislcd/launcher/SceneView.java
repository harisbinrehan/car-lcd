package com.harislcd.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/**
 * The moving world of the Drive themes (2.15): the car stands on a road that runs past it. Driving forward, the
 * road markings, trees, lamps and everything else stream past the car and away into the distance; reversing,
 * they come back towards it, the reversing lights shine on the road behind and the guide lines of a reversing
 * camera appear. Parked, the road stands still but the world stays alive (clouds, birds, rain, snow, petals...).
 *
 * The camera was fitted to the car picture (its four tyre contact corners, see tools/gen/scene_fit.py), so the
 * road lies exactly under the car's wheels. Everything is drawn in code: the sky, the far landscape and the road
 * once into a bitmap, the moving things every frame (about 30 a second while driving, 15 when parked).
 *
 * android:tag = "front" makes a second, see-through copy that sits above the car and draws only the rain, snow
 * or petals that fall in front of it; it follows the scene behind it.
 */
public class SceneView extends View {

    // ---------- the worlds ----------
    static final int HIGHWAY = 0, METRO = 1, COAST = 2, DUNES = 3, ALPINE = 4, KARAKORAM = 5, MONSOON = 6, SAKURA = 7, NEON = 8;

    /** Theme key to world; -1 if the theme has no moving scene. */
    static int worldOf(String theme) {
        switch (theme) {
            case "highway": return HIGHWAY;
            case "metro": return METRO;
            case "coast": return COAST;
            case "dunes": return DUNES;
            case "alpine": return ALPINE;
            case "karakoram": return KARAKORAM;
            case "monsoon": return MONSOON;
            case "sakura": return SAKURA;
            case "neon": return NEON;
            default: return -1;
        }
    }

    // ---------- the camera (metres; picture pixels of the 587 x 330 car picture) ----------
    // The car stands at the origin facing +Z, on the plane y = 0. The camera stands ahead of it, to its right.
    private static final float CX = 5.093f, CY = 1.226f, CZ = 12.342f;
    private static final float FOCAL = 2056.8f, PX0 = -370.0f, PY0 = 195.8f, PIC_W = 587f;
    private static final float FX, FY, FZ, RX, RZ, UX, UY, UZ;
    static {
        float fx = -3f - CX, fy = 0.5f - CY, fz = 3f - CZ;          // looking at (-3, 0.5, 3)
        float n = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= n; fy /= n; fz /= n;
        float rx = -fz, rz = fx;                                    // f x up
        float m = (float) Math.sqrt(rx * rx + rz * rz);
        rx /= m; rz /= m;
        FX = fx; FY = fy; FZ = fz; RX = rx; RZ = rz;
        UX = -rz * fy; UY = rz * fx - rx * fz; UZ = rx * fy;       // r x f
    }
    private static final float NEAR = 0.8f;

    /** Road layout across (X): far edge, lane line, near edge. The car drives in the near lane. */
    private static final float ROAD_FAR = -5.6f, ROAD_NEAR = 2.2f, LANE = -1.75f;

    // ---------- state ----------
    private final int world;
    private final boolean dark, front;
    private SceneView back;                 // for the front copy: the scene whose particles it shares
    private float F, X0, Y0, horizon;       // screen projection, set from where the car is
    private int w, h;
    private Bitmap bg;
    private final RectF carBox = new RectF();
    private boolean carBoxGiven;

    private double dist;                    // metres driven (the world's offset)
    private float vel;                      // metres a second on screen, + forward, - reverse
    private float targetVel;
    private boolean reversing;
    private int kmh;
    private float time;                     // seconds since start
    private long lastNanos;

    // demo drive (tap the scene): 0 off, 1 forward, 2 reverse
    private int demo;
    private long demoUntil;

    // ---------- paint and scratch ----------
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rf = new RectF();
    private final float[] cam = new float[3];
    private final float[] inX = new float[8], inY = new float[8], inZ = new float[8];
    private final float[] cX = new float[16], cY = new float[16], cZ = new float[16];
    private float psx, psy, pk, pdepth;    // the last projected point: screen x, y, pixels per metre, depth
    private Bitmap glow;                    // a soft white dot, tinted when drawn
    private Path headPath, revPath;
    private Paint headPaint, revPaint;

    // objects of one frame, drawn far to near
    private static final int MAXO = 420;
    private final float[] oDepth = new float[MAXO], oX = new float[MAXO], oY = new float[MAXO], oK = new float[MAXO];
    private final float[] oWX = new float[MAXO], oWZ = new float[MAXO];
    private final int[] oType = new int[MAXO], oSeed = new int[MAXO], oOrder = new int[MAXO];
    private int oN;

    // ---------- colours of the world ----------
    private int skyTop, skyBot, groundFar, groundNear, road, roadEdge, dash, haze;
    private int leaf, leafHi, leafLo, trunk, rock, snow, water, waterHi, accent, accent2;
    private int farLayer, particles, traffic, clouds;
    private boolean sun, stars, lampsLit, wet, lampsDay;
    private float sideA = 0, sideB = 0;     // a band beyond the road (sea, beach, river): from X = sideA to sideB
    private int sideColor, side2Color;

    // far layer kinds
    private static final int FL_HILLS = 0, FL_CITY = 1, FL_SEA = 2, FL_DUNES = 3, FL_ALPS = 4, FL_PEAKS = 5, FL_FUJI = 6, FL_NEON = 7;
    // particle kinds
    private static final int P_NONE = 0, P_RAIN = 1, P_SNOW = 2, P_PETALS = 3, P_FIREFLY = 4, P_DUST = 5;
    // object kinds
    private static final int T_ROUND = 0, T_PINE = 1, T_POPLAR = 2, T_PALM = 3, T_CACTUS = 4, T_CHERRY = 5, T_BUSH = 6,
            T_LAMP = 7, T_BUILDING = 8, T_ROCK = 9, T_POLE = 10, T_NEONPALM = 11, T_POST = 12, T_GLINT = 13, T_VEHICLE = 14,
            T_HOUSE = 15, T_SIGN = 16;

    /** A row of things beside the road: what, where across (X from..to), how far apart, how often present, how tall. */
    private static final class Layer {
        final int type; final float x0, x1, gap, chance, h0, h1;
        Layer(int type, float x0, float x1, float gap, float chance, float h0, float h1) {
            this.type = type; this.x0 = x0; this.x1 = x1; this.gap = gap; this.chance = chance; this.h0 = h0; this.h1 = h1;
        }
    }
    private Layer[] layers = new Layer[0];

    // particles (screen space): x, y, size/depth 0..1, phase
    private static final int MAXP = 170;
    private final float[] ptX = new float[MAXP], ptY = new float[MAXP], ptZ = new float[MAXP], ptA = new float[MAXP];
    private int ptN;

    // clouds (screen space)
    private final float[] clX = new float[7], clY = new float[7], clS = new float[7];
    private int clN;
    // birds
    private float birdX = -1, birdY, birdV;
    private float nextBirds = 6f;
    // lightning
    private float flash, nextFlash = 5f;
    private final float[] bolt = new float[24];
    // traffic: road position, lane, kind (0 car, 1 truck), colour seed
    private final float[] tA = new float[4], tLane = new float[4], tV = new float[4];
    private final int[] tKind = new int[4], tSeed = new int[4];
    private int tN;
    private float nextCar = 3f;

    private CarView carView;
    private float bob;

    public SceneView(Context c) { this(c, null); }

    public SceneView(Context c, AttributeSet a) {
        this(c, a, ThemeStore.theme(c), isNight(c));
    }

    /** For the Themes page preview, which draws a scene that is not the one in use. */
    SceneView(Context c, AttributeSet a, String theme, boolean dark) {
        super(c, a);
        this.world = Math.max(0, worldOf(theme));
        this.dark = dark;
        this.front = a != null && "front".equals(String.valueOf(getTag()));
        textP.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        textP.setTextAlign(Paint.Align.CENTER);
        setWillNotDraw(false);
        if (!front) {
            setupWorld();
            setClickable(true);
            setFocusable(false);
        }
    }

    static boolean isNight(Context c) {
        return (c.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
    }

    // ---------- driving input ----------

    /** The car's speed (km/h, from GPS) and whether it is in reverse. */
    void setDrive(int kmh, boolean reverse) {
        this.kmh = kmh;
        if (reverse != reversing) {
            reversing = reverse;
            if (carView != null) carView.setReverse(reverse);
        }
        updateTarget();
    }

    private void updateTarget() {
        float k = demo == 1 ? 60 : demo == 2 ? 6 : kmh;
        boolean rev = demo == 2 || (demo == 0 && reversing);
        if (rev) k = Math.max(4, k);
        // geared down like the wheels: the world would be a blur at real speed
        float v = Math.min(k, 140) / 3.6f * 0.62f;
        targetVel = rev ? -v : v;
        if (carView != null) {
            carView.setSpeed(demo != 0 ? k : kmh);
            carView.setReverse(rev);
        }
    }

    boolean isReversingShown() { return demo == 2 || (demo == 0 && reversing); }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        if (front) return false;
        if (e.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (e.getAction() == MotionEvent.ACTION_UP) {
            // a tap on the scene shows what it does on the road: drive, then reverse, then stop
            demo = (demo + 1) % 3;
            demoUntil = SystemClock.uptimeMillis() + (demo == 1 ? 20000 : 12000);
            Diag.log("scene", demo == 0 ? "demo off" : demo == 1 ? "demo drive" : "demo reverse");
            updateTarget();
            performClick();
            kick();
            return true;
        }
        return super.onTouchEvent(e);
    }

    @Override public boolean performClick() { return super.performClick(); }

    // ---------- the worlds' colours and contents ----------

    private static int c(String hex) { return Color.parseColor(hex); }

    private void setupWorld() {
        boolean d = dark;
        sun = !d; stars = d; lampsLit = d; wet = false; lampsDay = true;
        haze = d ? c("#33101830") : c("#55FFFFFF");
        road = d ? c("#24272E") : c("#4A4D55");
        roadEdge = d ? c("#B8BCC4") : c("#F2F2F2");
        dash = d ? c("#D9D9D9") : c("#FFFFFF");
        trunk = d ? c("#2E241C") : c("#6B4A32");
        rock = d ? c("#3A3A44") : c("#8C8378");
        snow = d ? c("#C9D3E6") : c("#FFFFFF");
        water = d ? c("#0E2238") : c("#3F8FC9");
        waterHi = d ? c("#9FB8E0") : c("#FFFFFF");
        accent = c("#FF3FA8"); accent2 = c("#2EE6FF");
        clouds = d ? c("#2A3248") : c("#FFFFFF");
        particles = P_NONE; traffic = 0; clN = 4;
        leaf = d ? c("#1D3B2A") : c("#3F8A3A");
        leafHi = d ? c("#2B5240") : c("#69B04F");
        leafLo = d ? c("#13281D") : c("#2D6A2C");
        switch (world) {
            case HIGHWAY:   // green countryside, rows of trees, telegraph poles, white marker posts
                skyTop = d ? c("#060B1F") : c("#5AA0E6"); skyBot = d ? c("#1C2A4A") : c("#CFE6F7");
                groundFar = d ? c("#13241B") : c("#8DBF63"); groundNear = d ? c("#0C1A12") : c("#5E9A41");
                farLayer = FL_HILLS; traffic = 1; particles = d ? P_FIREFLY : P_NONE;
                layers = new Layer[]{
                        new Layer(T_ROUND, -12f, -16f, 12f, 0.8f, 4.5f, 7f),
                        new Layer(T_POLE, -9.5f, -9.5f, 40f, 1f, 6.5f, 6.5f),
                        new Layer(T_PINE, -20f, -34f, 10f, 0.6f, 6f, 9f),
                        new Layer(T_ROUND, -24f, -40f, 9f, 0.7f, 5f, 8f),
                        new Layer(T_BUSH, -6.8f, -9f, 7f, 0.5f, 0.6f, 1.1f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_ROUND, 7f, 12f, 16f, 0.7f, 4.5f, 7f),
                        new Layer(T_HOUSE, -20f, -34f, 120f, 0.6f, 4f, 6f),
                        new Layer(T_LAMP, -6.2f, -6.2f, 60f, 1f, 8f, 8f)};
                lampsDay = false;
                break;
            case METRO:     // a city avenue: towers, street lamps, a skyline
                skyTop = d ? c("#05060F") : c("#7FB2E5"); skyBot = d ? c("#2A1B3D") : c("#E6EEF6");
                groundFar = d ? c("#16161E") : c("#A9ADB5"); groundNear = d ? c("#101016") : c("#8F949C");
                farLayer = FL_CITY; traffic = 1; clN = 3;
                road = d ? c("#1C1D24") : c("#3E4048");
                layers = new Layer[]{
                        new Layer(T_BUILDING, -15f, -15f, 21f, 0.85f, 12f, 42f),
                        new Layer(T_LAMP, -6.4f, -6.4f, 26f, 1f, 8.5f, 8.5f),
                        new Layer(T_ROUND, -8.6f, -8.6f, 13f, 0.8f, 3.6f, 4.6f),
                        new Layer(T_LAMP, 3.2f, 3.2f, 26f, 1f, 8.5f, 8.5f),
                        new Layer(T_BUILDING, 9f, 9f, 24f, 0.8f, 10f, 30f)};
                break;
            case COAST:     // a coast road: the sea, a beach, palms
                skyTop = d ? c("#070C24") : c("#3FA4E8"); skyBot = d ? c("#28305A") : c("#D8F0FA");
                groundFar = d ? c("#2A2A28") : c("#E8D7A6"); groundNear = d ? c("#20201E") : c("#D9C48C");
                farLayer = FL_SEA; clN = 3;
                sideA = -12f; sideB = -9000f; sideColor = d ? c("#0B1C33") : c("#2E86C8"); side2Color = d ? c("#16314F") : c("#7FC8EA");
                layers = new Layer[]{
                        new Layer(T_PALM, -8.5f, -11f, 12f, 0.8f, 5.5f, 8f),
                        new Layer(T_GLINT, -14f, -60f, 2.2f, 0.9f, 0f, 0f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_PALM, 7f, 11f, 18f, 0.6f, 5.5f, 8f),
                        new Layer(T_BUSH, 4f, 7f, 9f, 0.5f, 0.6f, 1.1f),
                        new Layer(T_LAMP, -6.2f, -6.2f, 45f, 1f, 8f, 8f)};
                lampsDay = false;
                break;
            case DUNES:     // a desert highway: dunes, cacti, rocks, mesas
                skyTop = d ? c("#050717") : c("#3E8FD6"); skyBot = d ? c("#3A2A44") : c("#F6E2C2");
                groundFar = d ? c("#2E2420") : c("#E9C38A"); groundNear = d ? c("#231B17") : c("#DDAE6D");
                farLayer = FL_DUNES; clN = 2; particles = d ? P_NONE : P_DUST;
                road = d ? c("#262326") : c("#55504E");
                leaf = d ? c("#1F3326") : c("#4E8A45"); leafHi = d ? c("#2C4532") : c("#6EAA5C"); leafLo = d ? c("#16261C") : c("#3A6E33");
                rock = d ? c("#3B2B26") : c("#B5724A");
                layers = new Layer[]{
                        new Layer(T_CACTUS, -10f, -26f, 9f, 0.6f, 2.5f, 5f),
                        new Layer(T_ROCK, -9f, -30f, 13f, 0.6f, 1f, 3.2f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_CACTUS, 5f, 12f, 15f, 0.6f, 3f, 5.5f),
                        new Layer(T_SIGN, -8f, -8f, 230f, 1f, 2.2f, 2.2f)};
                break;
            case ALPINE:    // a mountain pass in winter: snowy pines, peaks, falling snow
                skyTop = d ? c("#050A1C") : c("#8DB6E0"); skyBot = d ? c("#24304C") : c("#EEF3F8");
                groundFar = d ? c("#A9B4C8") : c("#F4F7FB"); groundNear = d ? c("#8F9AAF") : c("#E3EAF2");
                farLayer = FL_ALPS; particles = P_SNOW; clN = 3;
                road = d ? c("#2A2D35") : c("#5A5E66");
                leaf = d ? c("#13261F") : c("#245A3E"); leafHi = d ? c("#1C3529") : c("#2F7050"); leafLo = d ? c("#0C1A15") : c("#1A4430");
                layers = new Layer[]{
                        new Layer(T_PINE, -12f, -16f, 8f, 0.8f, 5.5f, 9f),
                        new Layer(T_PINE, -22f, -40f, 7f, 0.75f, 6f, 10f),
                        new Layer(T_POST, 2.7f, 2.7f, 20f, 1f, 1f, 1f),
                        new Layer(T_PINE, 7f, 12f, 10f, 0.7f, 5.5f, 9f),
                        new Layer(T_LAMP, -6.2f, -6.2f, 55f, 1f, 8f, 8f)};
                lampsDay = false;
                break;
            case KARAKORAM: // the Karakoram Highway: brown mountains, snow peaks, the Indus, poplars, painted trucks
                skyTop = d ? c("#040818") : c("#2F86D8"); skyBot = d ? c("#232B45") : c("#CFE4F5");
                groundFar = d ? c("#2B2622") : c("#B89C7A"); groundNear = d ? c("#221E1B") : c("#A1825F");
                farLayer = FL_PEAKS; traffic = 2; clN = 3;
                sideA = -16f; sideB = -26f; sideColor = d ? c("#12263A") : c("#6FA9B8"); side2Color = d ? c("#1D3A50") : c("#A7D3DC");
                leaf = d ? c("#24331F") : c("#7FA83A"); leafHi = d ? c("#33462A") : c("#A6C94E"); leafLo = d ? c("#1A2516") : c("#5E8A2A");
                rock = d ? c("#3A322C") : c("#8E7458");
                layers = new Layer[]{
                        new Layer(T_POPLAR, -12f, -15f, 6f, 0.8f, 7f, 10.5f),
                        new Layer(T_ROCK, -12f, -15f, 10f, 0.6f, 1.2f, 3f),
                        new Layer(T_GLINT, -16.5f, -25.5f, 1.6f, 0.9f, 0f, 0f),
                        new Layer(T_HOUSE, -28f, -40f, 70f, 0.7f, 3.5f, 4.5f),
                        new Layer(T_POST, 2.7f, 2.7f, 30f, 1f, 1f, 1f),
                        new Layer(T_POPLAR, 7f, 10f, 9f, 0.6f, 7f, 10f),
                        new Layer(T_ROCK, 4f, 10f, 12f, 0.5f, 1f, 2.5f)};
                break;
            case MONSOON:   // monsoon rain: dark clouds, a wet road with reflections, lightning
                skyTop = d ? c("#05070C") : c("#5E6A78"); skyBot = d ? c("#1A2029") : c("#AAB4BF");
                groundFar = d ? c("#0F1813") : c("#5F7F55"); groundNear = d ? c("#0A120D") : c("#4C6B43");
                farLayer = FL_HILLS; particles = P_RAIN; sun = false; stars = false; wet = true; clN = 6; traffic = 1;
                road = d ? c("#16181D") : c("#2F3238");
                clouds = d ? c("#151A22") : c("#7C8794");
                leaf = d ? c("#152A1E") : c("#2E5E33"); leafHi = d ? c("#1D3628") : c("#3D7442"); leafLo = d ? c("#0E1D15") : c("#204726");
                layers = new Layer[]{
                        new Layer(T_ROUND, -12f, -16f, 11f, 0.8f, 4.5f, 7f),
                        new Layer(T_LAMP, -6.2f, -6.2f, 30f, 1f, 8f, 8f),
                        new Layer(T_ROUND, -22f, -38f, 9f, 0.7f, 5f, 8f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_ROUND, 7f, 12f, 16f, 0.7f, 4.5f, 7f)};
                lampsLit = true;     // gloomy enough for the lamps by day too
                break;
            case SAKURA:    // spring in Japan: cherry blossom avenues, a snow-capped volcano, falling petals
                skyTop = d ? c("#0A0A22") : c("#8EC5EE"); skyBot = d ? c("#33284A") : c("#FBE9F0");
                groundFar = d ? c("#1A2620") : c("#A8CF8A"); groundNear = d ? c("#121C17") : c("#8BBE6C");
                farLayer = FL_FUJI; particles = P_PETALS; clN = 3;
                layers = new Layer[]{
                        new Layer(T_CHERRY, -12f, -15f, 9f, 0.85f, 4.2f, 6f),
                        new Layer(T_CHERRY, -21f, -34f, 9f, 0.6f, 4.5f, 6.5f),
                        new Layer(T_LAMP, -6.2f, -6.2f, 40f, 1f, 6.5f, 6.5f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_CHERRY, 7f, 11f, 12f, 0.7f, 4.2f, 6f)};
                lampsDay = false;
                break;
            case NEON:      // synthwave: a neon grid to the horizon, a striped sun, glowing palms
                skyTop = d ? c("#0B0221") : c("#FFB3D9"); skyBot = d ? c("#3D0B4F") : c("#FFE3C4");
                groundFar = d ? c("#12052A") : c("#E8C8F2"); groundNear = d ? c("#090218") : c("#D9B3EE");
                farLayer = FL_NEON; sun = true; stars = d; clN = 0; lampsLit = true;
                road = d ? c("#0E0420") : c("#B79AD0");
                roadEdge = d ? c("#FF3FA8") : c("#C2187A");
                dash = d ? c("#2EE6FF") : c("#00798A");
                accent = d ? c("#FF3FA8") : c("#C2187A");
                accent2 = d ? c("#2EE6FF") : c("#00798A");
                layers = new Layer[]{
                        new Layer(T_NEONPALM, -10f, -14f, 14f, 0.9f, 5.5f, 8f),
                        new Layer(T_LAMP, -6.2f, -6.2f, 28f, 1f, 7.5f, 7.5f),
                        new Layer(T_NEONPALM, 7f, 11f, 18f, 0.8f, 5.5f, 8f)};
                break;
        }
        // seed the clouds and particles
        java.util.Random r = new java.util.Random(world * 7919L + (dark ? 1 : 0));
        for (int i = 0; i < clN; i++) { clX[i] = r.nextFloat(); clY[i] = 0.08f + r.nextFloat() * 0.5f; clS[i] = 0.6f + r.nextFloat() * 0.8f; }
        ptN = particles == P_RAIN ? 160 : particles == P_SNOW ? 120 : particles == P_PETALS ? 46 : particles == P_FIREFLY ? 26 : particles == P_DUST ? 30 : 0;
        for (int i = 0; i < ptN; i++) { ptX[i] = r.nextFloat(); ptY[i] = r.nextFloat(); ptZ[i] = r.nextFloat(); ptA[i] = r.nextFloat() * 6.28f; }
    }

    // ---------- geometry ----------

    private static int hash(int k, int salt) {
        int x = k * 0x9E3779B1 + salt * 0x85EBCA6B;
        x ^= x >>> 15; x *= 0x2C1B3C6D; x ^= x >>> 12; x *= 0x297A2D39; x ^= x >>> 15;
        return x;
    }

    private static float rnd(int k, int salt) { return (hash(k, salt) >>> 8) / 16777216f; }

    private void toCam(float x, float y, float z) {
        float dx = x - CX, dy = y - CY, dz = z - CZ;
        cam[0] = dx * RX + dz * RZ;
        cam[1] = dx * UX + dy * UY + dz * UZ;
        cam[2] = dx * FX + dy * FY + dz * FZ;
    }

    /** Projects a world point; false if it is behind the camera. Sets psx, psy, pk (pixels per metre), pdepth. */
    private boolean pt(float x, float y, float z) {
        toCam(x, y, z);
        if (cam[2] < NEAR) return false;
        pdepth = cam[2];
        pk = F / cam[2];
        psx = X0 + cam[0] * pk;
        psy = Y0 - cam[1] * pk;
        return true;
    }

    /** A flat polygon in the world (up to 8 corners, set in inX/inY/inZ), cut at the camera and projected into path. */
    private boolean poly(int n) {
        int m = 0;
        for (int i = 0; i < n; i++) {
            toCam(inX[i], inY[i], inZ[i]);
            float ax = cam[0], ay = cam[1], az = cam[2];
            int j = (i + 1) % n;
            toCam(inX[j], inY[j], inZ[j]);
            float bx = cam[0], by = cam[1], bz = cam[2];
            boolean ain = az >= NEAR, bin = bz >= NEAR;
            if (ain) { cX[m] = ax; cY[m] = ay; cZ[m] = az; m++; }
            if (ain != bin) {
                float t = (NEAR - az) / (bz - az);
                cX[m] = ax + (bx - ax) * t; cY[m] = ay + (by - ay) * t; cZ[m] = NEAR; m++;
            }
        }
        if (m < 3) return false;
        path.rewind();
        for (int i = 0; i < m; i++) {
            float k = F / cZ[i], sx = X0 + cX[i] * k, sy = Y0 - cY[i] * k;
            if (i == 0) path.moveTo(sx, sy); else path.lineTo(sx, sy);
        }
        path.close();
        return true;
    }

    private boolean groundQuad(float x0, float x1, float z0, float z1) {
        inX[0] = x0; inZ[0] = z0; inX[1] = x1; inZ[1] = z0; inX[2] = x1; inZ[2] = z1; inX[3] = x0; inZ[3] = z1;
        inY[0] = inY[1] = inY[2] = inY[3] = 0f;
        return poly(4);
    }

    private void fillGround(Canvas c, float x0, float x1, float z0, float z1, int color) {
        if (!groundQuad(x0, x1, z0, z1)) return;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        c.drawPath(path, p);
    }

    // ---------- size ----------

    /** Where the car is drawn (the Themes page preview gives it; on the home screen it is read from the car view). */
    void setCarBox(float l, float t, float r, float b) { carBox.set(l, t, r, b); carBoxGiven = true; layoutCamera(); }

    @Override
    protected void onSizeChanged(int nw, int nh, int ow, int oh) {
        super.onSizeChanged(nw, nh, ow, oh);
        w = nw; h = nh;
        if (front) return;
        if (!carBoxGiven) findCar();
        layoutCamera();
    }

    @Override
    protected void onLayout(boolean changed, int l, int t, int r, int b) {
        super.onLayout(changed, l, t, r, b);
        if (front) {
            View v = getRootView().findViewById(R.id.scene_view);
            back = v instanceof SceneView ? (SceneView) v : null;
            if (back != null) back.frontView = this;
        } else if (!carBoxGiven && changed) {
            post(() -> { findCar(); layoutCamera(); });
        }
    }

    private SceneView frontView;

    private void findCar() {
        View v = getRootView().findViewById(R.id.car_view);
        if (!(v instanceof CarView) || v.getWidth() == 0) {
            // no car yet: assume the drive layout's place for it
            float s = getResources().getDisplayMetrics().density;
            carBox.set(150 * s, 190 * s, 790 * s, 550 * s);
            return;
        }
        carView = (CarView) v;
        int[] a = new int[2], b = new int[2];
        v.getLocationInWindow(a);
        getLocationInWindow(b);
        float l = a[0] - b[0] - v.getTranslationX(), t = a[1] - b[1] - v.getTranslationY();
        carBox.set(l, t, l + v.getWidth(), t + v.getHeight());
        carView.setReverse(isReversingShown());
        carView.holdLights(dark);
    }

    private void layoutCamera() {
        if (w == 0 || carBox.width() <= 0) return;
        float s = carBox.width() / PIC_W;
        F = FOCAL * s;
        X0 = carBox.left + PX0 * s;
        Y0 = carBox.top + PY0 * s;
        pt(0, 0, -100000f);
        horizon = psy;
        buildBackground();
        buildLights();
    }

    // ---------- the still part: sky, far landscape, ground, road ----------

    private void buildBackground() {
        if (bg != null) bg.recycle();
        bg = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565);
        Canvas c = new Canvas(bg);
        Paint q = p;
        q.setStyle(Paint.Style.FILL);
        // sky
        q.setShader(new LinearGradient(0, 0, 0, horizon, skyTop, skyBot, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, horizon + 2, q);
        q.setShader(null);
        java.util.Random r = new java.util.Random(world * 31L + 5);
        if (stars) {
            for (int i = 0; i < 140; i++) {
                float x = r.nextFloat() * w, y = r.nextFloat() * horizon * 0.85f, s = 0.6f + r.nextFloat() * 1.4f;
                q.setColor(Color.argb(90 + r.nextInt(150), 255, 255, 240));
                c.drawCircle(x, y, s, q);
            }
        }
        float sunX = w * (world == NEON ? 0.62f : 0.80f), sunY = horizon * (world == NEON ? 0.62f : 0.30f);
        if (world == NEON) drawNeonSun(c, sunX, horizon);
        else if (sun) {
            q.setShader(new RadialGradient(sunX, sunY, horizon * 0.5f, Color.argb(120, 255, 250, 220), 0, Shader.TileMode.CLAMP));
            c.drawCircle(sunX, sunY, horizon * 0.5f, q);
            q.setShader(null);
            q.setColor(world == DUNES ? c("#FFF6D8") : c("#FFFBEA"));
            c.drawCircle(sunX, sunY, horizon * 0.07f, q);
        } else if (dark && world != MONSOON) {                     // the moon
            q.setShader(new RadialGradient(sunX, sunY, horizon * 0.3f, Color.argb(70, 200, 215, 255), 0, Shader.TileMode.CLAMP));
            c.drawCircle(sunX, sunY, horizon * 0.3f, q);
            q.setShader(null);
            q.setColor(c("#EDEFF5"));
            c.drawCircle(sunX, sunY, horizon * 0.055f, q);
            q.setColor(skyTop);
            q.setAlpha(200);
            c.drawCircle(sunX + horizon * 0.025f, sunY - horizon * 0.012f, horizon * 0.05f, q);
            q.setAlpha(255);
        }
        if (world == MONSOON) {                                      // a heavy layer of cloud
            for (int i = 0; i < 26; i++) {
                float x = r.nextFloat() * w, y = r.nextFloat() * horizon * 0.5f, s = horizon * (0.12f + r.nextFloat() * 0.18f);
                q.setColor(clouds);
                q.setAlpha(120 + r.nextInt(100));
                c.drawCircle(x, y, s, q);
            }
            q.setAlpha(255);
        }
        drawFarLayer(c, r);
        // ground below the horizon
        q.setShader(new LinearGradient(0, horizon, 0, h, groundFar, groundNear, Shader.TileMode.CLAMP));
        c.drawRect(0, horizon, w, h, q);
        q.setShader(null);
        if (world == NEON) drawNeonGrid(c);
        if (world == SAKURA || world == HIGHWAY || world == MONSOON) {     // fields in strips beyond the road
            for (int i = 0; i < 9; i++) {
                float x0 = -12f - i * 9f, x1 = x0 - 9f;
                int col = blend(groundFar, i % 2 == 0 ? (dark ? 0xFF000000 : 0xFFFFF4C0) : groundNear, 0.10f);
                fillGround(c, x1, x0, 40f, -3000f, col);
            }
        }
        // the band beyond the road (sea, river, beach)
        if (sideA != 0f) {
            if (world == COAST) {
                fillGround(c, -7.2f, sideA, 40f, -6000f, groundFar);
                q.setShader(new LinearGradient(0, horizon, 0, h, side2Color, sideColor, Shader.TileMode.CLAMP));
                if (groundQuad(sideB, sideA, 40f, -6000f)) c.drawPath(path, q);
                q.setShader(null);
                fillGround(c, sideA - 0.6f, sideA, 40f, -6000f, dark ? c("#5A6B7A") : c("#FFFFFF"));   // the surf line
            } else {
                fillGround(c, sideB, sideA, 40f, -6000f, sideColor);
                fillGround(c, sideA - 1.2f, sideA, 40f, -6000f, side2Color);
                fillGround(c, sideB, sideB + 1.2f, 40f, -6000f, side2Color);
            }
        }
        // shoulders and the road
        int shoulder = blend(road, groundNear, 0.55f);
        fillGround(c, ROAD_FAR - 0.9f, ROAD_FAR, 40f, -6000f, shoulder);
        fillGround(c, ROAD_NEAR, ROAD_NEAR + 0.9f, 40f, -6000f, shoulder);
        if (world == ALPINE) {
            fillGround(c, ROAD_FAR - 1.6f, ROAD_FAR - 0.3f, 40f, -6000f, snow);
            fillGround(c, ROAD_NEAR + 0.3f, ROAD_NEAR + 1.7f, 40f, -6000f, snow);
        }
        fillGround(c, ROAD_FAR, ROAD_NEAR, 40f, -6000f, road);
        if (wet) {                                                    // a sheen on the wet road
            q.setShader(new LinearGradient(0, horizon, 0, h, Color.argb(70, 200, 210, 230), 0, Shader.TileMode.CLAMP));
            if (groundQuad(ROAD_FAR, ROAD_NEAR, 40f, -6000f)) c.drawPath(path, q);
            q.setShader(null);
        }
        if (world == NEON) {
            q.setShader(null);
        }
        fillGround(c, ROAD_FAR + 0.25f, ROAD_FAR + 0.4f, 40f, -6000f, roadEdge);
        fillGround(c, ROAD_NEAR - 0.4f, ROAD_NEAR - 0.25f, 40f, -6000f, roadEdge);
        // a little haze over the far distance
        q.setShader(new LinearGradient(0, horizon - 30, 0, horizon + 40, 0, haze, Shader.TileMode.MIRROR));
        c.drawRect(0, horizon - 30, w, horizon + 40, q);
        q.setShader(null);
    }

    private static int blend(int a, int b, float t) {
        return Color.rgb(Math.round(Color.red(a) * (1 - t) + Color.red(b) * t),
                Math.round(Color.green(a) * (1 - t) + Color.green(b) * t),
                Math.round(Color.blue(a) * (1 - t) + Color.blue(b) * t));
    }

    /** Hills, mountains, a skyline... along the horizon. They are far enough away not to move. */
    private void drawFarLayer(Canvas c, java.util.Random r) {
        Paint q = p;
        float H = horizon;
        switch (farLayer) {
            case FL_HILLS: {
                ridge(c, H, H * 0.16f, 0.004f, blend(skyBot, groundFar, dark ? 0.5f : 0.45f), 3);
                ridge(c, H, H * 0.09f, 0.007f, blend(skyBot, groundFar, 0.8f), 7);
                break;
            }
            case FL_CITY: {
                // two rows of towers, the back one paler; lit windows at night
                for (int row = 0; row < 2; row++) {
                    float x = -20;
                    int col = row == 0 ? blend(skyBot, dark ? c("#1A1830") : c("#8C9AAE"), 0.7f) : (dark ? c("#100F1C") : c("#6F7D91"));
                    while (x < w) {
                        float bw = 26 + r.nextFloat() * 46, bh = H * (row == 0 ? 0.2f + r.nextFloat() * 0.45f : 0.12f + r.nextFloat() * 0.3f);
                        q.setColor(col);
                        c.drawRect(x, H - bh, x + bw, H + 1, q);
                        if (r.nextFloat() < 0.25f) c.drawRect(x + bw * 0.45f, H - bh - 18, x + bw * 0.55f, H - bh, q);   // a mast
                        if (dark) {
                            q.setColor(c("#FFD27A"));
                            for (float yy = H - bh + 5; yy < H - 4; yy += 7)
                                for (float xx = x + 4; xx < x + bw - 4; xx += 6)
                                    if (r.nextFloat() < 0.22f) c.drawRect(xx, yy, xx + 2.2f, yy + 2.8f, q);
                        }
                        x += bw + r.nextFloat() * 6;
                    }
                }
                break;
            }
            case FL_SEA: {
                // the sea meets the sky; a far headland
                q.setColor(blend(skyBot, dark ? c("#141C30") : c("#5D8FA8"), 0.6f));
                path.rewind();
                path.moveTo(w * 0.05f, H);
                path.cubicTo(w * 0.12f, H - H * 0.10f, w * 0.22f, H - H * 0.07f, w * 0.34f, H);
                path.close();
                c.drawPath(path, q);
                break;
            }
            case FL_DUNES: {
                // flat-topped mesas, then soft dunes
                q.setColor(blend(skyBot, rock, 0.55f));
                for (int i = 0; i < 4; i++) {
                    float x = r.nextFloat() * w, mw = 60 + r.nextFloat() * 140, mh = H * (0.07f + r.nextFloat() * 0.12f);
                    path.rewind();
                    path.moveTo(x - mw * 0.7f, H + 1); path.lineTo(x - mw * 0.45f, H - mh); path.lineTo(x + mw * 0.45f, H - mh);
                    path.lineTo(x + mw * 0.7f, H + 1); path.close();
                    c.drawPath(path, q);
                }
                ridge(c, H, H * 0.07f, 0.006f, blend(groundFar, skyBot, 0.25f), 11);
                break;
            }
            case FL_ALPS:
            case FL_PEAKS: {
                boolean brown = farLayer == FL_PEAKS;
                int far = blend(skyBot, brown ? c("#7E6A5A") : c("#7B8FB0"), dark ? 0.35f : 0.45f);
                int near = brown ? (dark ? c("#2C2420") : c("#8A6E54")) : (dark ? c("#1E2A40") : c("#5E7499"));
                peaks(c, H, H * (brown ? 0.75f : 0.6f), far, r, true, 5);
                peaks(c, H, H * (brown ? 0.5f : 0.4f), near, r, brown, 8);
                break;
            }
            case FL_FUJI: {
                ridge(c, H, H * 0.08f, 0.006f, blend(skyBot, groundFar, 0.55f), 5);
                float cx = w * 0.62f, top = H - H * 0.55f, base = w * 0.36f;
                q.setColor(blend(skyBot, dark ? c("#2A2E4A") : c("#6C84B0"), 0.75f));
                path.rewind();
                path.moveTo(cx - base, H + 1); path.cubicTo(cx - base * 0.5f, H - H * 0.12f, cx - base * 0.18f, top + 8, cx - base * 0.08f, top);
                path.lineTo(cx + base * 0.08f, top); path.cubicTo(cx + base * 0.18f, top + 8, cx + base * 0.5f, H - H * 0.12f, cx + base, H + 1);
                path.close();
                c.drawPath(path, q);
                q.setColor(snow);                                       // the snow cap
                path.rewind();
                path.moveTo(cx - base * 0.08f, top); path.lineTo(cx + base * 0.08f, top);
                path.lineTo(cx + base * 0.22f, top + H * 0.17f);
                for (int i = 0; i < 6; i++) path.lineTo(cx + base * (0.22f - 0.44f * (i + 0.5f) / 6f), top + H * (i % 2 == 0 ? 0.12f : 0.18f));
                path.lineTo(cx - base * 0.22f, top + H * 0.17f);
                path.close();
                c.drawPath(path, q);
                break;
            }
            case FL_NEON: {
                // wire-frame mountains
                q.setStyle(Paint.Style.STROKE);
                q.setStrokeWidth(2f);
                q.setColor(accent);
                path.rewind();
                float x = 0; path.moveTo(0, H);
                while (x < w) { x += 30 + r.nextFloat() * 50; path.lineTo(x, H - H * (0.05f + r.nextFloat() * 0.2f)); }
                c.drawPath(path, q);
                q.setStyle(Paint.Style.FILL);
                break;
            }
        }
    }

    /** A soft rolling ridge line along the horizon. */
    private void ridge(Canvas c, float base, float amp, float freq, int color, int seed) {
        path.rewind();
        path.moveTo(0, base + 1);
        for (float x = 0; x <= w + 20; x += 20) {
            float y = base - amp * (0.55f + 0.3f * (float) Math.sin(x * freq + seed) + 0.15f * (float) Math.sin(x * freq * 2.7f + seed * 3));
            path.lineTo(x, y);
        }
        path.lineTo(w + 20, base + 1);
        path.close();
        p.setColor(color);
        c.drawPath(path, p);
    }

    /** A jagged range of peaks, with snow on the tops if asked. */
    private void peaks(Canvas c, float base, float amp, int color, java.util.Random r, boolean snowy, int n) {
        float step = w / (float) n;
        float[] px = new float[n * 2 + 3], py = new float[n * 2 + 3];
        int k = 0;
        px[k] = -step * 0.5f; py[k++] = base;
        for (int i = 0; i <= n; i++) {
            float x = i * step + (r.nextFloat() - 0.5f) * step * 0.5f;
            px[k] = x; py[k++] = base - amp * (0.45f + r.nextFloat() * 0.55f);
            if (i < n) { px[k] = x + step * (0.4f + r.nextFloat() * 0.3f); py[k++] = base - amp * (0.15f + r.nextFloat() * 0.3f); }
        }
        path.rewind();
        path.moveTo(px[0], base + 1);
        for (int i = 0; i < k; i++) path.lineTo(px[i], py[i]);
        path.lineTo(w + step, base + 1);
        path.close();
        p.setColor(color);
        c.drawPath(path, p);
        if (!snowy) return;
        p.setColor(blend(snow, color, dark ? 0.35f : 0.08f));
        for (int i = 1; i < k - 1; i++) {
            if (py[i] > py[i - 1] || py[i] > py[i + 1]) continue;       // only on summits
            float depth = (base - py[i]) * 0.28f;
            path.rewind();
            path.moveTo(px[i], py[i]);
            path.lineTo(px[i] + (px[i + 1] - px[i]) * depth / Math.max(1, py[i + 1] - py[i]) * 0.9f, py[i] + depth);
            path.lineTo(px[i] + (px[i + 1] - px[i]) * 0.12f, py[i] + depth * 0.7f);
            path.lineTo(px[i], py[i] + depth * 0.95f);
            path.lineTo(px[i] - (px[i] - px[i - 1]) * 0.15f, py[i] + depth * 0.65f);
            path.lineTo(px[i] - (px[i] - px[i - 1]) * depth / Math.max(1, py[i - 1] - py[i]) * 0.9f, py[i] + depth);
            path.close();
            c.drawPath(path, p);
        }
    }

    private void drawNeonSun(Canvas c, float cx, float H) {
        float R = H * 0.42f, cy = H - R * 0.35f;
        p.setShader(new LinearGradient(0, cy - R, 0, cy + R, dark ? c("#FFE45C") : c("#FFC34D"), dark ? c("#FF2A8A") : c("#FF5FA2"), Shader.TileMode.CLAMP));
        c.save();
        c.clipRect(0, 0, w, H);
        c.drawCircle(cx, cy, R, p);
        p.setShader(null);
        p.setColor(skyBot);
        for (int i = 0; i < 6; i++) {                                // the stripes across its lower half
            float y = cy + R * (0.05f + i * 0.16f), t = 2f + i * 2.2f;
            c.drawRect(cx - R, y, cx + R, y + t, p);
        }
        c.restore();
    }

    private void drawNeonGrid(Canvas c) {
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f);
        p.setColor(accent2);
        p.setAlpha(dark ? 150 : 120);
        for (float x = -60f; x <= 30f; x += 3f) {
            if (x > ROAD_FAR - 1 && x < ROAD_NEAR + 1) continue;
            if (pt(x, 0, -3000f)) {
                float ax = psx, ay = psy;
                // the near end: as close as the camera allows
                float z = 30f;
                while (z > -50f && !pt(x, 0, z)) z -= 2f;
                if (pdepth > 0) c.drawLine(ax, ay, psx, psy, p);
            }
        }
        p.setAlpha(255);
        p.setStyle(Paint.Style.FILL);
    }

    /** Headlight and reversing-light pools on the road: fixed to the car, so worked out once. */
    private void buildLights() {
        if (glow == null) {
            glow = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888);
            Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
            g.setShader(new RadialGradient(32, 32, 32, new int[]{0xFFFFFFFF, 0x66FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
            new Canvas(glow).drawCircle(32, 32, 32, g);
        }
        // headlights: from the front bumper forward along the lane
        inX[0] = -0.75f; inZ[0] = 1.9f; inX[1] = 0.75f; inZ[1] = 1.9f; inX[2] = 3.2f; inZ[2] = 24f; inX[3] = -3.4f; inZ[3] = 24f;
        inY[0] = inY[1] = inY[2] = inY[3] = 0.01f;
        headPath = new Path();
        if (poly(4)) headPath.set(path);
        float ax = 0, ay = 0, bx = 0, by = 0;
        if (pt(0, 0, 2f)) { ax = psx; ay = psy; }
        if (pt(0, 0, 20f)) { bx = psx; by = psy; } else { bx = ax - 400; by = ay + 120; }
        headPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        headPaint.setShader(new LinearGradient(ax, ay, bx, by, Color.argb(dark ? 120 : 70, 255, 246, 214), 0, Shader.TileMode.CLAMP));
        // reversing lights: behind the car
        inX[0] = -0.85f; inZ[0] = -1.9f; inX[1] = 0.85f; inZ[1] = -1.9f; inX[2] = 2.4f; inZ[2] = -9f; inX[3] = -2.4f; inZ[3] = -9f;
        revPath = new Path();
        if (poly(4)) revPath.set(path);
        if (pt(0, 0, -2f)) { ax = psx; ay = psy; }
        if (pt(0, 0, -9f)) { bx = psx; by = psy; }
        revPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        revPaint.setShader(new LinearGradient(ax, ay, bx, by, Color.argb(dark ? 140 : 90, 255, 255, 255), 0, Shader.TileMode.CLAMP));
    }

    // ---------- every frame ----------

    private final Runnable tick = this::invalidate;

    private void kick() {
        removeCallbacks(tick);
        invalidate();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        lastNanos = 0;
        if (visibility == VISIBLE) kick(); else removeCallbacks(tick);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        removeCallbacks(tick);
    }

    @Override
    protected void onDraw(Canvas c) {
        if (front) { drawFront(c); return; }
        if (bg == null) { if (w > 0) { findCar(); layoutCamera(); } if (bg == null) { postDelayed(tick, 100); return; } }
        long now = System.nanoTime();
        float dt = lastNanos == 0 ? 0.033f : Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        step(dt);

        c.drawBitmap(bg, 0, 0, null);
        drawSky(c);
        drawMarkings(c);
        if (world == NEON) drawGridLines(c);
        collectObjects();
        drawObjects(c);
        drawCarLights(c);
        drawParticles(c, false);
        if (flash > 0f) {
            p.setColor(Color.argb(Math.round(170 * flash), 235, 240, 255));
            c.drawRect(0, 0, w, h, p);
        }
        drawBadge(c);
        if (frontView != null) frontView.invalidate();

        boolean moving = Math.abs(vel) > 0.05f || Math.abs(targetVel) > 0.05f;
        // a slow unit gets fewer frames rather than a sluggish screen: keep drawing to under half the time
        float took = (System.nanoTime() - now) / 1e6f;
        drawMs += (took - drawMs) * 0.1f;
        long delay = Math.max(moving || ptN > 0 || flash > 0 ? 33 : 66, Math.round(drawMs * 2f));
        if (getWindowVisibility() == VISIBLE) postDelayed(tick, delay);
    }

    private float drawMs = 8f;

    private void step(float dt) {
        time += dt;
        if (demo != 0 && SystemClock.uptimeMillis() > demoUntil) {
            demo = 0;
            updateTarget();
        }
        vel += (targetVel - vel) * Math.min(1f, dt * 1.6f);            // the car speeds up and slows down smoothly
        if (Math.abs(vel) < 0.02f && targetVel == 0f) vel = 0f;
        dist += vel * dt;
        // the car rocks gently on its springs while it moves
        float sp = Math.min(1f, Math.abs(vel) / 12f);
        float nb = sp * (0.9f * (float) Math.sin(time * 13.1f) + 0.6f * (float) Math.sin(time * 7.3f + 1.3f)) * getResources().getDisplayMetrics().density * 0.8f;
        if (carView != null && Math.abs(nb - bob) > 0.05f) { bob = nb; carView.setTranslationY(bob); }
        // clouds drift
        for (int i = 0; i < clN; i++) {
            clX[i] += dt * (0.004f + 0.002f * clS[i]);
            if (clX[i] > 1.25f) clX[i] -= 1.5f;
        }
        // birds now and then
        if (birdX < 0) {
            nextBirds -= dt;
            if (nextBirds < 0 && world != MONSOON && world != NEON && !dark) {
                birdX = 0.001f; birdY = 0.12f + (float) Math.random() * 0.35f; birdV = 0.035f + (float) Math.random() * 0.03f;
            }
        } else {
            birdX += dt * birdV;
            if (birdX > 1.1f) { birdX = -1; nextBirds = 12f + (float) Math.random() * 20f; }
        }
        // lightning in the monsoon
        if (world == MONSOON) {
            nextFlash -= dt;
            if (flash > 0) flash = Math.max(0f, flash - dt * 2.6f);
            if (nextFlash < 0) {
                flash = 1f;
                nextFlash = 7f + (float) Math.random() * 12f;
                float x = w * (0.4f + (float) Math.random() * 0.55f), y = 0;
                for (int i = 0; i < 12; i++) { bolt[i * 2] = x; bolt[i * 2 + 1] = y; x += ((float) Math.random() - 0.5f) * 40; y += horizon * 0.07f; }
            }
        }
        // traffic
        if (traffic != 0) stepTraffic(dt);
        stepParticles(dt);
    }

    private void drawSky(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < clN; i++) {
            float x = clX[i] * w, y = clY[i] * horizon * 0.8f, s = clS[i] * horizon * 0.09f;
            p.setColor(clouds);
            p.setAlpha(dark ? 150 : 225);
            c.drawCircle(x, y, s, p);
            c.drawCircle(x + s * 1.1f, y + s * 0.15f, s * 0.8f, p);
            c.drawCircle(x - s * 1.0f, y + s * 0.25f, s * 0.7f, p);
            c.drawCircle(x + s * 0.4f, y - s * 0.45f, s * 0.75f, p);
            rf.set(x - s * 1.6f, y + s * 0.05f, x + s * 1.8f, y + s * 0.85f);
            c.drawRoundRect(rf, s * 0.4f, s * 0.4f, p);
        }
        p.setAlpha(255);
        if (stars) {                                                    // a few stars twinkle
            for (int i = 0; i < 14; i++) {
                float a = 0.5f + 0.5f * (float) Math.sin(time * (1.3f + i * 0.21f) + i);
                p.setColor(Color.argb(Math.round(220 * a), 255, 255, 255));
                c.drawCircle(rnd(i, 3) * w, rnd(i, 4) * horizon * 0.7f, 1.6f, p);
            }
        }
        if (birdX >= 0) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f);
            p.setColor(dark ? 0xFF8090A0 : 0xFF2A3440);
            for (int i = 0; i < 5; i++) {
                float bx = birdX * w - (i % 2 == 0 ? i : -i) * 6 - i * 14, by = birdY * horizon + Math.abs(i - 2) * 9;
                float fl = 5f * (float) Math.sin(time * 9 + i);
                path.rewind();
                path.moveTo(bx - 8, by - fl); path.quadTo(bx - 3, by - 3, bx, by); path.quadTo(bx + 3, by - 3, bx + 8, by - fl);
                c.drawPath(path, p);
            }
            p.setStyle(Paint.Style.FILL);
        }
        if (world == MONSOON && flash > 0.4f) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(3f);
            p.setColor(0xFFF4F7FF);
            path.rewind();
            path.moveTo(bolt[0], bolt[1]);
            for (int i = 1; i < 12; i++) path.lineTo(bolt[i * 2], bolt[i * 2 + 1]);
            c.drawPath(path, p);
            p.setStyle(Paint.Style.FILL);
        }
    }

    /** The lane line dashes, the only marks on the road that move. */
    private void drawMarkings(Canvas c) {
        float gap = 9f, len = 3.5f;
        double start = Math.floor((dist - 700) / gap) * gap;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(dash);
        for (double a = start; a < dist + 45; a += gap) {
            float z0 = (float) (a - dist);
            if (!groundQuad(LANE - 0.09f, LANE + 0.09f, z0, z0 + len)) continue;
            c.drawPath(path, p);
        }
        if (wet) {                                                      // splashes on the wet road
            for (int i = 0; i < 18; i++) {
                float ph = (time * 1.7f + rnd(i, 9)) % 1f;
                int k = i + 18 * (int) (time * 1.7f + rnd(i, 9));
                float x = ROAD_FAR + 0.5f + rnd(k, 1) * (ROAD_NEAR - ROAD_FAR - 1f), z = -rnd(k, 2) * 60f + 8f;
                if (!pt(x, 0, z)) continue;
                float r = (0.1f + ph * 0.35f) * pk;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1.2f);
                p.setColor(Color.argb(Math.round(150 * (1 - ph)), 220, 230, 240));
                rf.set(psx - r, psy - r * 0.25f, psx + r, psy + r * 0.25f);
                c.drawOval(rf, p);
            }
            p.setStyle(Paint.Style.FILL);
        }
    }

    /** The neon grid's cross lines rush past the car. */
    private void drawGridLines(Canvas c) {
        float gap = 6f;
        double start = Math.floor((dist - 400) / gap) * gap;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f);
        p.setColor(accent2);
        for (double a = start; a < dist + 40; a += gap) {
            float z = (float) (a - dist);
            for (int s = 0; s < 2; s++) {
                float xa = s == 0 ? -60f : ROAD_NEAR + 1f, xb = s == 0 ? ROAD_FAR - 1f : 30f;
                inX[0] = xa; inZ[0] = z; inX[1] = xb; inZ[1] = z; inY[0] = inY[1] = 0f;
                toCam(xa, 0, z); float az = cam[2], ax = cam[0], ay = cam[1];
                toCam(xb, 0, z); float bz = cam[2], bx = cam[0], by = cam[1];
                if (az < NEAR && bz < NEAR) continue;
                if (az < NEAR) { float t = (NEAR - az) / (bz - az); ax += (bx - ax) * t; ay += (by - ay) * t; az = NEAR; }
                if (bz < NEAR) { float t = (NEAR - bz) / (az - bz); bx += (ax - bx) * t; by += (ay - by) * t; bz = NEAR; }
                float ka = F / az, kb = F / bz;
                p.setAlpha(Math.min(255, Math.round(60 + 4000 / Math.max(15f, Math.min(az, bz)))));
                c.drawLine(X0 + ax * ka, Y0 - ay * ka, X0 + bx * kb, Y0 - by * kb, p);
            }
        }
        p.setAlpha(255);
        p.setStyle(Paint.Style.FILL);
    }

    // ---------- things beside the road ----------

    private void collectObjects() {
        oN = 0;
        for (int li = 0; li < layers.length; li++) {
            Layer L = layers[li];
            // only as far as the thing is still a few pixels tall (the camera has a long lens: far things stay visible)
            float reach = L.type == T_GLINT ? 160f : Math.min(700f, F * Math.max(1f, L.h1) / 11f);
            long k0 = (long) Math.ceil((dist - reach) / L.gap), k1 = (long) Math.floor((dist + 60) / L.gap);
            for (long kk = k0; kk <= k1 && oN < MAXO; kk++) {
                int k = (int) kk, salt = li * 101 + world * 7;
                if (L.chance < 1f && rnd(k, salt) > L.chance) continue;
                float a = (float) (kk * L.gap + (L.type == T_POLE || L.type == T_LAMP || L.type == T_POST ? 0 : (rnd(k, salt + 1) - 0.5f) * L.gap * 0.8f));
                float z = (float) (a - dist);
                float x = L.x0 + (L.x1 - L.x0) * rnd(k, salt + 2);
                // things on the near side of the road only once they are behind the car (they would stand in front of it)
                if (x > ROAD_NEAR && z > -6f) continue;
                if (L.type == T_GLINT) {
                    if (world == KARAKORAM) { z = (float) ((a + time * 2.2f) % (L.gap * 4000) - dist); }
                }
                if (!pt(x, 0, z)) continue;
                if (psx < -400 || psx > w + 400 || psy < horizon - 5) continue;
                float ht = L.h0 + (L.h1 - L.h0) * rnd(k, salt + 3);
                if (L.type != T_GLINT && pk * Math.max(ht, 1f) < 2.5f) continue;
                if (pk * ht > h * (L.type == T_BUILDING ? 1.1f : 0.8f)) continue;     // so close it would only be a wall at the edge
                int i = oN++;
                oDepth[i] = pdepth; oX[i] = psx; oY[i] = psy; oK[i] = pk; oType[i] = L.type; oSeed[i] = hash(k, salt + 4);
                oWX[i] = x; oWZ[i] = z;
                oOrder[i] = i;
                oH[i] = ht;
                oL[i] = li;
                oKey[i] = k;
            }
        }
        // the vehicles on the road take their place among them
        for (int t = 0; t < tN && oN < MAXO; t++) {
            float z = (float) (tA[t] - dist);
            if (!pt(tLane[t], 0, z)) continue;
            if (psx < -400 || psx > w + 400) continue;
            int i = oN++;
            oDepth[i] = pdepth; oX[i] = psx; oY[i] = psy; oK[i] = pk; oType[i] = T_VEHICLE; oKey[i] = t; oOrder[i] = i;
        }
        // far to near
        for (int i = 1; i < oN; i++) {
            int v = oOrder[i]; float d = oDepth[v]; int j = i - 1;
            while (j >= 0 && oDepth[oOrder[j]] < d) { oOrder[j + 1] = oOrder[j]; j--; }
            oOrder[j + 1] = v;
        }
    }
    private final float[] oH = new float[MAXO];
    private final int[] oL = new int[MAXO], oKey = new int[MAXO];

    private void drawObjects(Canvas c) {
        for (int n = 0; n < oN; n++) {
            int i = oOrder[n];
            float x = oX[i], y = oY[i], k = oK[i], ht = oH[i];
            int s = oSeed[i];
            switch (oType[i]) {
                case T_ROUND: tree(c, x, y, k, ht, s, leaf, leafHi, leafLo); break;
                case T_CHERRY: tree(c, x, y, k, ht, s, dark ? 0xFF6B4260 : 0xFFF5B7CE, dark ? 0xFF8A5579 : 0xFFFFD6E4, dark ? 0xFF51304A : 0xFFE793B4); break;
                case T_PINE: pine(c, x, y, k, ht, s); break;
                case T_POPLAR: poplar(c, x, y, k, ht, s); break;
                case T_PALM: palm(c, x, y, k, ht, s, false); break;
                case T_NEONPALM: palm(c, x, y, k, ht, s, true); break;
                case T_CACTUS: cactus(c, x, y, k, ht, s); break;
                case T_BUSH: bush(c, x, y, k, ht, s); break;
                case T_ROCK: rock(c, x, y, k, ht, s); break;
                case T_POST: post(c, x, y, k); break;
                case T_POLE: pole(c, i, x, y, k, ht); break;
                case T_LAMP: lamp(c, i, x, y, k, ht); break;
                case T_BUILDING: building(c, i, ht, s); break;
                case T_HOUSE: house(c, i, ht, s); break;
                case T_GLINT: glint(c, x, y, k, s); break;
                case T_SIGN: sign(c, x, y, k, ht); break;
                case T_VEHICLE: { int t = oKey[i]; vehicle(c, tLane[t], (float) (tA[t] - dist), tKind[t], tSeed[t]); break; }
            }
        }
    }

    private final android.util.SparseArray<android.graphics.PorterDuffColorFilter> tints = new android.util.SparseArray<>();

    private android.graphics.PorterDuffColorFilter tint(int color) {
        android.graphics.PorterDuffColorFilter f = tints.get(color);
        if (f == null) { f = new android.graphics.PorterDuffColorFilter(color, android.graphics.PorterDuff.Mode.SRC_IN); tints.put(color, f); }
        return f;
    }

    private void fill(int color) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(color); }

    private void tree(Canvas c, float x, float y, float k, float ht, int s, int col, int hi, int lo) {
        float H = ht * k, R = H * 0.3f;
        if (H < 18f) {                                                  // far away: a simpler tree is enough
            fill(lo); c.drawCircle(x, y - H * 0.62f, R, p);
            fill(col); c.drawCircle(x - R * 0.25f, y - H * 0.7f, R * 0.7f, p);
            return;
        }
        fill(trunk);
        c.drawRect(x - H * 0.035f, y - H * 0.45f, x + H * 0.035f, y, p);
        float cy = y - H * 0.62f, j = ((s >>> 3) & 15) / 15f - 0.5f;
        fill(lo);
        c.drawCircle(x + R * 0.35f, cy + R * 0.25f, R * 0.85f, p);
        fill(col);
        c.drawCircle(x - R * 0.3f, cy + R * 0.1f, R * 0.8f, p);
        c.drawCircle(x + j * R * 0.3f, cy - R * 0.35f, R * 0.85f, p);
        fill(hi);
        c.drawCircle(x - R * 0.35f, cy - R * 0.45f, R * 0.45f, p);
        if (world == ALPINE) { fill(snow); c.drawCircle(x, cy - R * 0.9f, R * 0.4f, p); }
    }

    private void pine(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k, W = H * 0.36f;
        if (H < 18f) {
            path.rewind(); path.moveTo(x, y - H); path.lineTo(x + W * 0.9f, y - H * 0.1f); path.lineTo(x - W * 0.9f, y - H * 0.1f); path.close();
            fill(leaf); c.drawPath(path, p);
            return;
        }
        fill(trunk);
        c.drawRect(x - H * 0.03f, y - H * 0.18f, x + H * 0.03f, y, p);
        for (int t = 0; t < 4; t++) {
            float top = y - H * (0.38f + t * 0.2f), bot = y - H * (0.1f + t * 0.19f), ww = W * (1f - t * 0.2f);
            path.rewind();
            path.moveTo(x, top - H * 0.08f); path.lineTo(x + ww, bot); path.lineTo(x - ww, bot); path.close();
            fill(t % 2 == 0 ? leaf : leafLo);
            c.drawPath(path, p);
            if (world == ALPINE) {                                      // snow along each tier
                path.rewind();
                path.moveTo(x, top - H * 0.08f); path.lineTo(x + ww * 0.45f, top + (bot - top) * 0.45f);
                path.lineTo(x, top + (bot - top) * 0.3f); path.lineTo(x - ww * 0.55f, top + (bot - top) * 0.5f); path.close();
                fill(snow);
                c.drawPath(path, p);
            }
        }
    }

    private void poplar(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k, W = H * 0.11f;
        fill(trunk);
        c.drawRect(x - H * 0.02f, y - H * 0.25f, x + H * 0.02f, y, p);
        fill(leafLo);
        rf.set(x - W, y - H, x + W, y - H * 0.12f);
        c.drawOval(rf, p);
        fill(leaf);
        rf.set(x - W * 0.95f, y - H * 0.98f, x + W * 0.5f, y - H * 0.16f);
        c.drawOval(rf, p);
        fill(leafHi);
        rf.set(x - W * 0.7f, y - H * 0.93f, x - W * 0.05f, y - H * 0.45f);
        c.drawOval(rf, p);
    }

    private void palm(Canvas c, float x, float y, float k, float ht, int s, boolean neon) {
        float H = ht * k, lean = (((s >>> 5) & 15) / 15f - 0.5f) * H * 0.35f;
        float tx = x + lean, ty = y - H;
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(Math.max(1.5f, H * (neon ? 0.025f : 0.045f)));
        p.setColor(neon ? accent : trunk);
        path.rewind();
        path.moveTo(x, y); path.quadTo(x + lean * 0.2f, y - H * 0.6f, tx, ty);
        c.drawPath(path, p);
        p.setStrokeWidth(Math.max(1.5f, H * (neon ? 0.02f : 0.04f)));
        p.setColor(neon ? accent2 : leaf);
        for (int f = 0; f < 7; f++) {
            double ang = Math.PI * (0.05 + f / 6.0 * 0.9) + Math.sin(time * 1.4 + f + s) * 0.04;
            float fx = tx - (float) Math.cos(ang) * H * 0.42f, fy = ty - (float) Math.sin(ang) * H * 0.18f + H * 0.1f;
            path.rewind();
            path.moveTo(tx, ty);
            path.quadTo((tx + fx) / 2, ty - H * 0.16f * (float) Math.sin(ang), fx, fy + H * 0.12f);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    private void cactus(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k, W = H * 0.09f;
        fill(leaf);
        rf.set(x - W, y - H, x + W, y + W);
        c.drawRoundRect(rf, W, W, p);
        float ay = y - H * (0.45f + ((s >>> 4) & 7) * 0.03f);
        rf.set(x - W * 3.2f, ay - W * 0.9f, x, ay + W * 0.9f); c.drawRoundRect(rf, W, W, p);
        rf.set(x - W * 3.2f, ay - H * 0.3f, x - W * 1.4f, ay + W * 0.5f); c.drawRoundRect(rf, W, W, p);
        float by = y - H * 0.6f;
        rf.set(x, by - W * 0.9f, x + W * 3f, by + W * 0.9f); c.drawRoundRect(rf, W, W, p);
        rf.set(x + W * 1.3f, by - H * 0.26f, x + W * 3f, by + W * 0.5f); c.drawRoundRect(rf, W, W, p);
        fill(leafHi);
        rf.set(x - W * 0.5f, y - H * 0.97f, x, y - H * 0.1f);
        c.drawRoundRect(rf, W * 0.5f, W * 0.5f, p);
    }

    private void bush(Canvas c, float x, float y, float k, float ht, int s) {
        float R = ht * k * 0.6f;
        int col = world == SAKURA ? (dark ? 0xFF6B4260 : 0xFFF5B7CE) : leaf;
        fill(world == SAKURA ? col : leafLo);
        c.drawCircle(x + R * 0.5f, y - R * 0.6f, R * 0.75f, p);
        fill(col);
        c.drawCircle(x - R * 0.4f, y - R * 0.7f, R * 0.8f, p);
        fill(leafHi);
        c.drawCircle(x - R * 0.55f, y - R * 0.95f, R * 0.35f, p);
    }

    private void rock(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k, W = H * (1.2f + ((s >>> 6) & 7) * 0.1f);
        path.rewind();
        path.moveTo(x - W, y); path.lineTo(x - W * 0.7f, y - H * 0.7f); path.lineTo(x - W * 0.1f, y - H);
        path.lineTo(x + W * 0.6f, y - H * 0.75f); path.lineTo(x + W, y); path.close();
        fill(rock);
        c.drawPath(path, p);
        path.rewind();
        path.moveTo(x - W * 0.1f, y - H); path.lineTo(x + W * 0.6f, y - H * 0.75f); path.lineTo(x + W, y); path.lineTo(x + W * 0.1f, y); path.close();
        fill(blend(rock, 0xFF000000, 0.25f));
        c.drawPath(path, p);
        if (world == ALPINE || (world == KARAKORAM && H > 30)) { fill(snow); c.drawCircle(x - W * 0.15f, y - H * 0.92f, H * 0.12f, p); }
    }

    /** White marker posts with a reflector, along the near edge: the strongest clue to speed. */
    private void post(Canvas c, float x, float y, float k) {
        float H = 1.0f * k, W = Math.max(1.2f, 0.1f * k);
        fill(dark ? 0xFF9AA0A8 : 0xFFF4F4F4);
        c.drawRect(x - W, y - H, x + W, y, p);
        fill(dark ? 0xFFFF5040 : 0xFFE0352B);
        c.drawRect(x - W, y - H * 0.85f, x + W, y - H * 0.68f, p);
        if (dark) {
            glowP.setColorFilter(null);
            glowP.setAlpha(140);
            rf.set(x - W * 4, y - H * 0.95f, x + W * 4, y - H * 0.58f);
            c.drawBitmap(glow, null, rf, glowP);
        }
    }

    /** Telegraph poles with their wires, which sag from one pole to the next. */
    private void pole(Canvas c, int i, float x, float y, float k, float ht) {
        float H = ht * k, W = Math.max(1f, 0.12f * k);
        fill(dark ? 0xFF2A2420 : 0xFF6E5440);
        c.drawRect(x - W, y - H, x + W, y, p);
        c.drawRect(x - H * 0.09f, y - H * 0.93f, x + H * 0.09f, y - H * 0.9f, p);
        // the wire to the next pole (further away)
        float z2 = oWZ[i] - layers[oL[i]].gap;
        if (!pt(oWX[i], ht * 0.92f, z2)) return;
        float nx = psx, ny = psy;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1f);
        p.setColor(dark ? 0x99606A78 : 0xAA303030);
        for (int wv = -1; wv <= 1; wv += 2) {
            float ox = wv * H * 0.08f;
            path.rewind();
            path.moveTo(x + ox, y - H * 0.92f);
            path.quadTo((x + nx) / 2, (y - H * 0.92f + ny) / 2 + H * 0.06f, nx + ox * (pk / k), ny);
            c.drawPath(path, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    /** A street lamp: post, arm over the road and, when lit, a glow and a pool of light on the road. */
    private void lamp(Canvas c, int i, float x, float y, float k, float ht) {
        float H = ht * k, W = Math.max(1f, 0.09f * k);
        boolean lit = lampsLit && (dark || lampsDay || world == MONSOON);
        float side = oWX[i] < 0 ? 1f : -1f;                               // the arm reaches over the road
        float armX = oWX[i] + side * 1.8f;
        float hx = x, hy = y - H;
        if (pt(armX, ht, oWZ[i])) { hx = psx; hy = psy; }
        if (lit) {                                                       // the pool on the road first
            if (pt(armX + side * 0.6f, 0, oWZ[i])) {
                float r = 3.2f * pk;
                glowP.setColorFilter(tint(world == NEON ? accent : 0xFFFFC870));
                glowP.setAlpha(wet ? 150 : 110);
                rf.set(psx - r * 1.4f, psy - r * 0.32f, psx + r * 1.4f, psy + r * 0.32f);
                c.drawBitmap(glow, null, rf, glowP);
                if (wet) {                                               // its reflection streaks down the wet road
                    rf.set(psx - r * 0.25f, psy - r * 0.1f, psx + r * 0.25f, psy + r * 1.3f);
                    c.drawBitmap(glow, null, rf, glowP);
                }
            }
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(world == NEON ? (dark ? 0xFF6B2C8F : 0xFF8E6AAE) : dark ? 0xFF3A3E46 : 0xFF6C727C);
        p.setStrokeWidth(W * 2);
        c.drawLine(x, y, x, y - H, p);
        p.setStrokeWidth(Math.max(1f, W * 1.3f));
        path.rewind();
        path.moveTo(x, y - H * 0.97f);
        path.quadTo(x, hy, hx, hy);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        p.setStrokeCap(Paint.Cap.BUTT);
        fill(lit ? (world == NEON ? accent2 : 0xFFFFF0C8) : (dark ? 0xFF555A63 : 0xFFD8DCE2));
        rf.set(hx - k * 0.35f, hy - k * 0.08f, hx + k * 0.35f, hy + k * 0.14f);
        c.drawOval(rf, p);
        if (lit) {
            glowP.setColorFilter(tint(world == NEON ? accent2 : 0xFFFFD890));
            glowP.setAlpha(200);
            float r = Math.max(6f, k * 1.6f);
            rf.set(hx - r, hy - r, hx + r, hy + r);
            c.drawBitmap(glow, null, rf, glowP);
        }
    }

    // ---- boxes (buildings, houses, vehicles) ----
    private final float[] bx = new float[8], by = new float[8];
    private final boolean[] bOk = new boolean[8];

    /** Projects the corners of a box (x0..x1, y0..y1, z0..z1); false if any corner is behind the camera. */
    private boolean box(float x0, float x1, float y0, float y1, float z0, float z1) {
        for (int i = 0; i < 8; i++) {
            float x = (i & 1) == 0 ? x0 : x1, y = (i & 2) == 0 ? y0 : y1, z = (i & 4) == 0 ? z0 : z1;
            if (!pt(x, y, z)) return false;
            bx[i] = psx; by[i] = psy;
        }
        return true;
    }

    private void face(Canvas c, int a, int b, int d, int e, int color) {
        path.rewind();
        path.moveTo(bx[a], by[a]); path.lineTo(bx[b], by[b]); path.lineTo(bx[d], by[d]); path.lineTo(bx[e], by[e]); path.close();
        fill(color);
        c.drawPath(path, p);
    }

    /** Which faces the camera sees: +X side (toward the camera), +Z end, -Z end, top. */
    private void boxFaces(Canvas c, float x1, float z0, float z1, int side, int end, int top) {
        // corner index: bit0 x (0 = x0, 1 = x1), bit1 y (0 = bottom, 1 = top), bit2 z (0 = z0, 1 = z1)
        if (CX > x1) face(c, 1, 3, 7, 5, side);                          // the side facing the camera
        else face(c, 0, 2, 6, 4, side);                                  // things beyond the camera show their other side
        if (CZ > z1) face(c, 4, 5, 7, 6, end); else if (CZ < z0) face(c, 0, 1, 3, 2, end);
        if (CY > 0) face(c, 2, 3, 7, 6, top);
    }

    /** A point on a face of the last box, by fractions along it (for windows and stripes). */
    private float fx, fy;
    private void onSide(float u, float v) {                              // the +X side: u along z (0 = z0), v up
        float ax = bx[1] + (bx[5] - bx[1]) * u, ay = by[1] + (by[5] - by[1]) * u;
        float tx = bx[3] + (bx[7] - bx[3]) * u, ty = by[3] + (by[7] - by[3]) * u;
        fx = ax + (tx - ax) * v; fy = ay + (ty - ay) * v;
    }

    private void building(Canvas c, int i, float ht, int s) {
        float gap = layers[oL[i]].gap, x1 = oWX[i], near = x1 > 0 ? 1 : 0;
        float depthAlong = gap * (0.72f + ((s >>> 2) & 7) * 0.03f), wide = 9f + ((s >>> 9) & 7);
        float x0 = near > 0 ? x1 + wide : x1 - wide;
        if (near > 0) { float t = x0; x0 = x1; x1 = t; }
        float z1 = oWZ[i], z0 = z1 - depthAlong;
        if (!box(x0, x1, 0, ht, z0, z1)) return;
        int hue = (s >>> 12) & 3;
        int base = dark ? new int[]{0xFF1C2030, 0xFF221E2A, 0xFF1A2428, 0xFF262230}[hue]
                : new int[]{0xFFB8C4D4, 0xFFD8CBB8, 0xFF9FB4BE, 0xFFC9C1D6}[hue];
        boxFaces(c, x1, z0, z1, base, blend(base, 0xFF000000, 0.22f), blend(base, 0xFFFFFFFF, 0.15f));
        if (CX <= x1) return;
        // windows on the side facing the road
        float faceH = Math.abs(by[1] - by[3]);
        if (faceH < 24) return;
        int rows = Math.min(14, Math.max(2, Math.round(ht / 3.4f))), cols = Math.min(10, Math.max(2, Math.round(depthAlong / 3f)));
        float ww = 0.55f / cols, wh = 0.5f / rows;
        for (int rr = 0; rr < rows; rr++) {
            for (int cc = 0; cc < cols; cc++) {
                boolean on = dark ? rnd(s + rr * 31 + cc, 77) < 0.35f : true;
                if (!on) continue;
                float u = (cc + 0.25f) / cols, v = (rr + 0.3f) / rows;
                onSide(u, v); float ax = fx, ay = fy;
                onSide(u + ww, v + wh); float bx2 = fx, by2 = fy;
                fill(dark ? (rnd(s + rr * 7 + cc, 5) < 0.2f ? 0xFFBFE3FF : 0xFFFFD27A) : blend(base, 0xFF39506B, 0.55f));
                c.drawRect(Math.min(ax, bx2), Math.min(ay, by2), Math.max(ax, bx2), Math.max(ay, by2), p);
            }
        }
    }

    private void house(Canvas c, int i, float ht, int s) {
        float x1 = oWX[i], x0 = x1 - 7f, z1 = oWZ[i], z0 = z1 - 9f;
        if (!box(x0, x1, 0, ht, z0, z1)) return;
        int wall = world == KARAKORAM ? (dark ? 0xFF3A3026 : 0xFFC9A87E) : (dark ? 0xFF2E2A30 : 0xFFF2EDE4);
        boxFaces(c, x1, z0, z1, wall, blend(wall, 0xFF000000, 0.2f), blend(wall, 0xFFFFFFFF, 0.1f));
        if (world != KARAKORAM) {                                         // a pitched roof
            float rx = x1 + 0.4f, mid = (x0 + x1) / 2;
            if (pt(rx, ht, z0 - 0.4f)) { float ax = psx, ay = psy;
                if (pt(rx, ht, z1 + 0.4f)) { float bx2 = psx, by2 = psy;
                    if (pt(mid, ht + 3f, z1 + 0.4f)) { float cx2 = psx, cy2 = psy;
                        if (pt(mid, ht + 3f, z0 - 0.4f)) {
                            path.rewind(); path.moveTo(ax, ay); path.lineTo(bx2, by2); path.lineTo(cx2, cy2); path.lineTo(psx, psy); path.close();
                            fill(dark ? 0xFF3A1E1E : 0xFFB5463A);
                            c.drawPath(path, p);
                        } } } }
        }
        onSide(0.45f, 0.25f); float ax = fx, ay = fy; onSide(0.6f, 0.65f);
        fill(dark ? 0xFFFFC870 : 0xFF4A3A30);
        c.drawRect(Math.min(ax, fx), Math.min(ay, fy), Math.max(ax, fx), Math.max(ay, fy), p);
    }

    private void glint(Canvas c, float x, float y, float k, int s) {
        float a = 0.5f + 0.5f * (float) Math.sin(time * (2f + (s & 7) * 0.4f) + (s >>> 4));
        if (a < 0.35f) return;
        float L = Math.max(2f, k * (0.6f + ((s >>> 8) & 3) * 0.3f));
        p.setStrokeWidth(Math.max(1f, k * 0.06f));
        p.setColor(waterHi);
        p.setAlpha(Math.round(200 * a));
        c.drawLine(x - L, y, x + L, y, p);
        p.setAlpha(255);
    }

    private void sign(Canvas c, float x, float y, float k, float ht) {
        float H = ht * k, W = H * 0.9f;
        fill(dark ? 0xFF505862 : 0xFF8A949E);
        c.drawRect(x - k * 0.06f, y - H, x + k * 0.06f, y, p);
        fill(dark ? 0xFF0F4A2A : 0xFF13703F);
        rf.set(x - W / 2, y - H * 1.25f, x + W / 2, y - H * 0.7f);
        c.drawRoundRect(rf, k * 0.1f, k * 0.1f, p);
        if (rf.height() > 9) {
            textP.setColor(0xFFFFFFFF);
            textP.setTextSize(rf.height() * 0.42f);
            c.drawText("SLOW", rf.centerX(), rf.centerY() + rf.height() * 0.15f, textP);
        }
    }

    // ---------- traffic ----------

    private void stepTraffic(float dt) {
        nextCar -= dt;
        if (nextCar < 0 && tN < tA.length && !isReversingShown()) {
            // oncoming, on the far lane; it appears ahead of us (near the camera) and passes behind the car
            int i = tN++;
            tLane[i] = LANE - 1.85f;
            tV[i] = -(9f + (float) Math.random() * 5f);
            tA[i] = (float) dist + 60f;
            tKind[i] = traffic == 2 && Math.random() < 0.6 ? 1 : 0;
            tSeed[i] = (int) (Math.random() * 100000);
            nextCar = (Math.abs(vel) > 1 ? 4f : 9f) + (float) Math.random() * 8f;
        }
        for (int i = 0; i < tN; i++) {
            tA[i] += tV[i] * dt;
            float z = (float) (tA[i] - dist);
            if (z < -500f || z > 90f) {
                tN--;
                tA[i] = tA[tN]; tLane[i] = tLane[tN]; tV[i] = tV[tN]; tKind[i] = tKind[tN]; tSeed[i] = tSeed[tN];
                i--;
            }
        }
    }

    private static final int[] CAR_COLOURS = {0xFFC62828, 0xFF1565C0, 0xFFF5F5F5, 0xFF263238, 0xFF9E9E9E, 0xFF2E7D32, 0xFFF9A825};

    private void vehicle(Canvas c, float lane, float z, int kind, int seed) {
        boolean truck = kind == 1;
        float hw = truck ? 1.25f : 0.9f, len = truck ? 8f : 4.2f, ht = truck ? 3.6f : 1.45f;
        float x0 = lane - hw, x1 = lane + hw, z0 = z - len / 2, z1 = z + len / 2;
        int body = truck ? 0xFFE53935 : CAR_COLOURS[(seed & 0x7fffffff) % CAR_COLOURS.length];
        if (dark) body = blend(body, 0xFF000000, 0.55f);
        if (truck) {
            // the load box, painted in bands like the trucks of the Karakoram, then a cab ahead of it (at -Z)
            if (!box(x0, x1, 0.5f, ht, z0 + 2.2f, z1)) return;
            boxFaces(c, x1, z0 + 2.2f, z1, body, blend(body, 0xFF000000, 0.25f), blend(body, 0xFFFFFFFF, 0.2f));
            if (CX > x1) {
                int[] bands = dark ? new int[]{0xFF7A5A10, 0xFF0D4A6E, 0xFF1F5E2A, 0xFF6E1C4A}
                        : new int[]{0xFFFFC107, 0xFF29B6F6, 0xFF66BB6A, 0xFFEC407A};
                for (int b = 0; b < 4; b++) {
                    onSide(0.04f, 0.12f + b * 0.2f); float ax = fx, ay = fy;
                    onSide(0.96f, 0.12f + b * 0.2f); float cx2 = fx, cy2 = fy;
                    onSide(0.96f, 0.24f + b * 0.2f); float dx = fx, dy = fy;
                    onSide(0.04f, 0.24f + b * 0.2f);
                    path.rewind(); path.moveTo(ax, ay); path.lineTo(cx2, cy2); path.lineTo(dx, dy); path.lineTo(fx, fy); path.close();
                    fill(bands[(b + seed) & 3]);
                    c.drawPath(path, p);
                }
            }
            if (box(x0, x1, 0.5f, ht * 0.75f, z0, z0 + 2.1f)) { int cab = dark ? 0xFF0F2D4F : 0xFF1E88E5; boxFaces(c, x1, z0, z0 + 2.1f, cab, blend(cab, 0xFF000000, 0.25f), blend(cab, 0xFFFFFFFF, 0.2f)); }
        } else {
            if (!box(x0, x1, 0.25f, 0.95f, z0, z1)) return;
            boxFaces(c, x1, z0, z1, body, blend(body, 0xFF000000, 0.3f), blend(body, 0xFFFFFFFF, 0.15f));
            if (box(x0 + 0.1f, x1 - 0.1f, 0.95f, ht, z0 + 1.1f, z1 - 0.9f))
                boxFaces(c, x1 - 0.1f, z0 + 1.1f, z1 - 0.9f, dark ? 0xFF1A2230 : 0xFF6E8AA6, dark ? 0xFF121822 : 0xFF54708C, body);
        }
        // tail lights (its back faces the camera)
        if (pt(x0 + 0.2f, 0.75f, z1)) { float lx = psx, ly = psy, r = Math.max(2f, pk * (dark ? 0.6f : 0.18f));
            if (pt(x1 - 0.2f, 0.75f, z1)) {
                if (dark) {
                    glowP.setColorFilter(tint(0xFFFF3020));
                    glowP.setAlpha(230);
                    rf.set(lx - r, ly - r, lx + r, ly + r); c.drawBitmap(glow, null, rf, glowP);
                    rf.set(psx - r, psy - r, psx + r, psy + r); c.drawBitmap(glow, null, rf, glowP);
                } else {
                    fill(0xFFD32F2F);
                    c.drawCircle(lx, ly, r, p); c.drawCircle(psx, psy, r, p);
                }
            } }
        // wheels
        fill(0xFF101010);
        for (int wz = 0; wz < 2; wz++) {
            float zz = wz == 0 ? z0 + len * 0.18f : z1 - len * 0.18f;
            if (pt(x1, 0.35f, zz)) { float r = 0.35f * pk; rf.set(psx - r * 0.55f, psy - r, psx + r * 0.55f, psy + r); c.drawOval(rf, p); }
        }
    }

    // ---------- the car's own lights, reversing aids ----------

    private void drawCarLights(Canvas c) {
        boolean rev = isReversingShown();
        if ((dark || world == MONSOON) && !rev && headPath != null) c.drawPath(headPath, headPaint);
        if (!rev || revPath == null) return;
        c.drawPath(revPath, revPaint);
        // the guide lines of a reversing camera, on the road behind the car: red near, then yellow, then green
        float[][] seg = {{-1.9f, -3.2f}, {-3.2f, -5.4f}, {-5.4f, -8.4f}};
        int[] col = {0xFFFF3B30, 0xFFFFCC00, 0xFF34C759};
        for (int sgi = 0; sgi < 3; sgi++) {
            p.setStyle(Paint.Style.FILL);
            p.setColor(col[sgi]);
            p.setAlpha(230);
            for (int sd = -1; sd <= 1; sd += 2) {
                float xx = sd * 1.0f;
                if (groundQuad(xx - 0.07f, xx + 0.07f, seg[sgi][0], seg[sgi][1])) c.drawPath(path, p);
            }
            if (groundQuad(-1.07f, 1.07f, seg[sgi][1] + 0.07f, seg[sgi][1] - 0.07f)) c.drawPath(path, p);   // the cross line
        }
        // parking sensor waves, pulsing out from the back bumper
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3f);
        for (int r = 0; r < 3; r++) {
            float ph = (time * 0.9f + r / 3f) % 1f, rad = 0.6f + ph * 2.6f;
            p.setColor(col[Math.min(2, (int) (ph * 3))]);
            p.setAlpha(Math.round(200 * (1 - ph)));
            path.rewind();
            boolean first = true;
            for (int a = 0; a <= 12; a++) {
                double ang = Math.PI * (0.15 + 0.7 * a / 12.0);
                if (!pt((float) (Math.cos(ang) * rad * 1.2), 0.02f, -2f - (float) Math.sin(ang) * rad)) continue;
                if (first) { path.moveTo(psx, psy); first = false; } else path.lineTo(psx, psy);
            }
            c.drawPath(path, p);
        }
        p.setAlpha(255);
        p.setStyle(Paint.Style.FILL);
    }

    /** "R" while reversing, and a note while the demo drive runs. */
    private void drawBadge(Canvas c) {
        float d = getResources().getDisplayMetrics().density;
        String note = demo == 1 ? "DEMO · DRIVING" : demo == 2 ? "DEMO · REVERSING" : null;
        if (isReversingShown() && pt(0.8f, 1.9f, -2.5f)) {
            float x = psx + 30 * d, y = psy - 10 * d, r = 26 * d;
            fill(0xE6FFFFFF);
            c.drawCircle(x, y, r, p);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3 * d); p.setColor(0xFFFF3B30);
            c.drawCircle(x, y, r, p);
            p.setStyle(Paint.Style.FILL);
            textP.setColor(0xFFFF3B30);
            textP.setTextSize(30 * d);
            c.drawText("R", x, y + 11 * d, textP);
        }
        if (note != null) {
            textP.setTextSize(15 * d);
            float tw = textP.measureText(note) + 28 * d;
            float x = carBox.centerX(), y = carBox.top + 6 * d;
            fill(0xB3000000);
            rf.set(x - tw / 2, y, x + tw / 2, y + 30 * d);
            c.drawRoundRect(rf, 15 * d, 15 * d, p);
            textP.setColor(0xFFFFFFFF);
            c.drawText(note, x, y + 21 * d, textP);
        }
    }

    // ---------- rain, snow, petals, fireflies, dust ----------

    private void stepParticles(float dt) {
        float drift = vel * 0.012f;                                      // the world streams to the right going forward
        for (int i = 0; i < ptN; i++) {
            float z = ptZ[i];
            switch (particles) {
                case P_RAIN:
                    ptY[i] += dt * (1.6f + z * 1.4f);
                    ptX[i] += dt * (0.05f + drift * (0.6f + z));
                    break;
                case P_SNOW:
                    ptY[i] += dt * (0.05f + z * 0.08f);
                    ptX[i] += dt * (0.01f * (float) Math.sin(time * 1.3f + ptA[i]) + drift * (0.4f + z) * 0.8f);
                    break;
                case P_PETALS:
                    ptY[i] += dt * (0.045f + z * 0.05f);
                    ptX[i] += dt * (0.03f + 0.03f * (float) Math.sin(time * 1.1f + ptA[i]) + drift * (0.4f + z) * 0.8f);
                    break;
                case P_FIREFLY:
                    ptX[i] += dt * 0.02f * (float) Math.sin(time * 0.7f + ptA[i] * 3) + dt * drift * 0.3f;
                    ptY[i] += dt * 0.015f * (float) Math.cos(time * 0.9f + ptA[i] * 2);
                    break;
                case P_DUST:
                    ptX[i] += dt * (0.02f + drift * (0.5f + z));
                    ptY[i] += dt * 0.006f * (float) Math.sin(time + ptA[i]);
                    break;
            }
            if (particles == P_FIREFLY || particles == P_DUST) {
                if (ptX[i] > 1.05f) ptX[i] -= 1.1f; else if (ptX[i] < -0.05f) ptX[i] += 1.1f;
                if (ptY[i] > 1f) ptY[i] -= 0.4f; else if (ptY[i] < 0f) ptY[i] += 0.4f;
            } else {
                if (ptY[i] > 1.02f) { ptY[i] -= 1.06f; ptX[i] = (float) Math.random() * 1.2f - 0.1f; }
                if (ptX[i] > 1.08f) ptX[i] -= 1.16f; else if (ptX[i] < -0.08f) ptX[i] += 1.16f;
            }
        }
    }

    /** Behind the car: the farther half of the particles; the front copy draws the nearer half over the car. */
    private void drawParticles(Canvas c, boolean nearHalf) {
        if (ptN == 0) return;
        float d = getResources().getDisplayMetrics().density, drift = vel * 0.012f;
        for (int i = 0; i < ptN; i++) {
            float z = ptZ[i];
            if ((z > 0.62f) != nearHalf) continue;
            float x = ptX[i] * w, y;
            switch (particles) {
                case P_RAIN: {
                    y = ptY[i] * h;
                    float len = (10 + 18 * z) * d, slant = (0.05f + drift * (0.6f + z)) / (1.6f + z * 1.4f);
                    p.setStrokeWidth((0.8f + z) * d * 0.9f);
                    p.setColor(dark ? 0x80A8B8D0 : 0x90E8F0FA);
                    c.drawLine(x, y, x - slant * len * 3, y - len, p);
                    break;
                }
                case P_SNOW:
                    y = ptY[i] * h;
                    fill(dark ? 0xDDDDE6F5 : 0xF0FFFFFF);
                    c.drawCircle(x, y, (1.2f + z * 2.6f) * d, p);
                    break;
                case P_PETALS: {
                    y = ptY[i] * h;
                    float r = (2.5f + z * 3.5f) * d, rot = (float) Math.sin(time * 2 + ptA[i]);
                    fill(dark ? 0xCCC98CB0 : 0xEEFFC1D9);
                    rf.set(x - r, y - r * 0.5f * Math.abs(rot) - 1, x + r, y + r * 0.5f * Math.abs(rot) + 1);
                    c.drawOval(rf, p);
                    break;
                }
                case P_FIREFLY: {
                    y = horizon + ptY[i] * (h - horizon) * 0.6f;
                    float a = 0.5f + 0.5f * (float) Math.sin(time * 2.2f + ptA[i] * 5);
                    glowP.setColorFilter(tint(0xFFE8FF8A));
                    glowP.setAlpha(Math.round(220 * a));
                    float r = (5 + z * 6) * d;
                    rf.set(x - r, y - r, x + r, y + r);
                    c.drawBitmap(glow, null, rf, glowP);
                    break;
                }
                case P_DUST: {
                    y = horizon + ptY[i] * (h - horizon) * 0.5f;
                    fill(0x55FFF0D0);
                    c.drawCircle(x, y, (1 + z * 2) * d, p);
                    break;
                }
            }
        }
    }

    private void drawFront(Canvas c) {
        if (back == null || back.ptN == 0) return;
        back.drawParticlesOn(c, getWidth(), getHeight());
    }

    private void drawParticlesOn(Canvas c, int fw, int fh) {
        int sw = w, sh = h;
        w = fw; h = fh;
        drawParticles(c, true);
        w = sw; h = sh;
    }

    // ---------- the Themes page preview ----------

    /** A still picture of a Drive theme with the car on its road, for the theme's card. */
    static Bitmap preview(Context c, String theme, boolean dark, int pw, int ph) {
        SceneView v = new SceneView(c, null, theme, dark);
        float s = pw / 1280f;
        v.w = pw; v.h = ph;
        v.carBoxGiven = true;
        v.carBox.set(150 * s, 190 * s, 790 * s, 550 * s);
        v.layoutCamera();
        v.dist = 37.0;
        v.time = 4.2f;
        Bitmap out = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        cv.drawBitmap(v.bg, 0, 0, null);
        v.drawSky(cv);
        v.drawMarkings(cv);
        if (v.world == NEON) v.drawGridLines(cv);
        v.collectObjects();
        v.drawObjects(cv);
        v.drawCarLights(cv);
        int id = c.getResources().getIdentifier("car_" + ThemeStore.carKey(theme), "drawable", c.getPackageName());
        if (id != 0) {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inScaled = false;
            Bitmap car = android.graphics.BitmapFactory.decodeResource(c.getResources(), id, o);
            if (car != null) cv.drawBitmap(car, null, v.carBox, new Paint(Paint.FILTER_BITMAP_FLAG));
            if (dark) {
                int lid = c.getResources().getIdentifier("lights_" + ThemeStore.carKey(theme), "drawable", c.getPackageName());
                Bitmap lights = lid == 0 ? null : android.graphics.BitmapFactory.decodeResource(c.getResources(), lid, o);
                if (lights != null) cv.drawBitmap(lights, null, v.carBox, new Paint(Paint.FILTER_BITMAP_FLAG));
            }
        }
        v.drawParticles(cv, false);
        v.drawParticles(cv, true);
        if (v.bg != null) v.bg.recycle();
        return out;
    }
}
