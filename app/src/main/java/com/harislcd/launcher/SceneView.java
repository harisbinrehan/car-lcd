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
import android.graphics.BitmapShader;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;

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
    static final int HIGHWAY = 0, METRO = 1, COAST = 2, DUNES = 3, ALPINE = 4, KARAKORAM = 5, MONSOON = 6, SAKURA = 7, NEON = 8, SUNSET = 9,
            ISLAMABAD = 10, BADSHAHI = 11, MONUMENT = 12, KARACHI = 13, MINAR = 14, SWAT = 15, BOSPHORUS = 16, BLUEMOSQUE = 17,
            SUNFLOWER = 18, CHERRY = 19;

    /** Theme key to world; -1 if the theme has no moving scene. */
    static int worldOf(String theme) {
        if (ThemeStore.isReal(theme)) {                           // a real photo goes with one of the animated worlds
            String base = ThemeStore.realBase(theme);
            return base == null ? -1 : worldOf(base);
        }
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
            case "sunset": return SUNSET;
            case "islamabad": return ISLAMABAD;
            case "badshahi": return BADSHAHI;
            case "monument": return MONUMENT;
            case "karachi": return KARACHI;
            case "minar": return MINAR;
            case "swat": return SWAT;
            case "bosphorus": return BOSPHORUS;
            case "bluemosque": return BLUEMOSQUE;
            case "sunflower": return SUNFLOWER;
            case "cherry": return CHERRY;
            default: return -1;
        }
    }

    // ---------- the camera (metres; pixels of the car picture) ----------
    // The car stands at the origin facing +Z, on the plane y = 0; +X is its left side, where the kerb is. Each pose has its
    // own camera: "front" (the studio picture, fitted by scene_fit.py) stands ahead of the car on its left and looks back
    // along the road; "side" and "rear" are the cameras of the renders (CarPoses, from poses.py).
    static final int POSE_FRONT = 0, POSE_SIDE = 1, POSE_REAR = 2;
    private int pose = POSE_FRONT;
    private float CX = 5.093f, CY = 1.226f, CZ = 12.342f;
    private float FOCAL = 2056.8f, PX0 = -370.0f, PY0 = 195.8f, PIC_W = 587f;
    private float FX, FY, FZ, RX, RZ, UX, UY, UZ;

    private void setPose(String name) {
        float[] q = "front".equals(name) ? null : CarPoses.of(name);
        float tx = -3f, ty = 0.5f, tz = 3f;
        if (q != null) {
            pose = "side".equals(name) ? POSE_SIDE : "front2".equals(name) ? POSE_FRONT : POSE_REAR;
            CX = q[0]; CY = q[1]; CZ = q[2]; tx = q[3]; ty = q[4]; tz = q[5];
            FOCAL = q[6]; PX0 = q[7]; PY0 = q[8]; PIC_W = q[9];
        }
        float fx = tx - CX, fy = ty - CY, fz = tz - CZ;
        float n = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= n; fy /= n; fz /= n;
        float rx = -fz, rz = fx;                                    // f x up
        float m = (float) Math.sqrt(rx * rx + rz * rz);
        rx /= m; rz /= m;
        FX = fx; FY = fy; FZ = fz; RX = rx; RZ = rz;
        UX = -rz * fy; UY = rz * fx - rx * fz; UZ = rx * fy;       // r x f
    }

    /**
     * How far along the road (Z) to look for things to draw, given how far they reach away from the camera's end of the
     * car (far) and towards it (near). The front camera looks back along the road (-Z), the rear camera forward (+Z), the
     * side camera across it, where only a stretch on either side is in the picture.
     */
    private float zmin(float far, float near) { return pose == POSE_FRONT ? -far : pose == POSE_REAR ? -near : -Math.min(far, 130f); }
    private float zmax(float far, float near) { return pose == POSE_FRONT ? near : pose == POSE_REAR ? far : Math.min(far, 130f); }

    /** Where the drive layout puts the car (dp): left, top, width, height. Moved back (smaller, higher) in 2.17. */
    static final float CAR_L = 376f, CAR_T = 226f, CAR_W = 528f, CAR_H = 297f;
    // 2.37, the owner: "In glass front theme move the car a bit behind". Glass · Front only (the layout is shared with
    // Glass · Behind, so findCar sets the car view to this): 0.88 of the size, still centred at 640 dp, and placed so the
    // horizon stays where it was (horizon = top + width / PIC_W x 75.1 for the front camera: 293.5 dp), so the car
    // stands further down the same road.
    // 2.38: shrunk about the car's front (its number plate stays at x 485 dp, as in the layout's place), not about the
    // middle of the box: shrunk about the middle (2.37, left 408) the front moved 18 dp right, and the owner saw the car
    // "on the right side"
    static final float GF_L = 389f, GF_T = 234f, GF_W = 465f, GF_H = 262f;
    private boolean glassFront;         // the front pose outside Atlas: set from the pose name, checked in findCar
    // the car in the Atlas arrangement (2.32; layouts.py ATLAS_CAR): the middle column between the rail and the map
    static final float ATLAS_L = 193f, ATLAS_T = 96f, ATLAS_W = 622f, ATLAS_H = 350f;
    // 2.33: Atlas's middle column (layouts.py atlas(): padding 14 + rail 128 + margin 12 on the left; margin 12 + the right
    // column 400 + padding 14 on the right). On a screen wider than the unit's the column widens, so the car is centred
    // over it and the photo fitted to it from these, before anything is laid out (no second background build).
    static final float ATLAS_MID_L = 154f, ATLAS_MID_INSET = 426f, ATLAS_PHOTO_PAD = 12f;
    private float photoL = -1, photoR = -1;          // the span a photo is fitted to (Atlas), else the whole width

    private static final float NEAR = 0.8f;

    /**
     * Road layout across (X): far edge, the lines between the lanes, near edge. Since 2.19 the car (at 0) drives in the
     * middle lane of three, so it is in the middle of the road from every side (the owner): the oncoming lane beyond
     * {@code lane}, a second lane of ours beyond {@code lane2} (NaN: none). Sunset is one narrow road, the car in its
     * middle. The worlds' roadside rows were laid out for a road ending at 2.2: their near-side things move out by
     * {@code nearShift}. The city boulevards have three lanes of ours and the oncoming road beyond a median
     * ({@code oncomingX}, the lane its traffic drives in).
     */
    private float roadFar = -5.6f, roadNear = 5.6f, lane = -1.75f, lane2 = 1.75f, nearShift = 3.4f, oncomingX = -3.6f;

    // ---------- state ----------
    private final int world;
    /** A real background (2.20): the photo's key (real_<place>); world is then the animated world that goes with it. */
    private final String photoKey;
    private final boolean dark, front;
    private SceneView back;                 // for the front copy: the scene whose particles it shares
    private float F, X0, Y0, horizon;       // screen projection, set from where the car is
    private float carDepth = 12f;            // how far the car is from the camera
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
    private int skyTop, skyMid, skyLow, skyBot, groundFar, groundNear, road, roadEdge, dash, haze;
    private int leaf, leafHi, leafLo, trunk, rock, snow, water, waterHi, accent, accent2;
    private int farLayer, particles, traffic, clouds;
    private boolean boulevard;              // a city boulevard: three lanes of ours, the oncoming road beyond a median
    private int landmark;                   // the landmark at the end of the road (2.19 backgrounds), 0 none
    private boolean sun, stars, lampsLit, wet, lampsDay;
    private float sideA = 0, sideB = 0;     // a band beyond the road (sea, beach, river): from X = sideA to sideB
    private int sideColor, side2Color;

    // far layer kinds
    private static final int FL_HILLS = 0, FL_CITY = 1, FL_SEA = 2, FL_DUNES = 3, FL_ALPS = 4, FL_PEAKS = 5, FL_FUJI = 6, FL_NEON = 7, FL_VALLEY = 8;
    // particle kinds
    private static final int P_NONE = 0, P_RAIN = 1, P_SNOW = 2, P_PETALS = 3, P_FIREFLY = 4, P_DUST = 5;
    // object kinds
    private static final int T_ROUND = 0, T_PINE = 1, T_POPLAR = 2, T_PALM = 3, T_CACTUS = 4, T_CHERRY = 5, T_BUSH = 6,
            T_LAMP = 7, T_BUILDING = 8, T_ROCK = 9, T_POLE = 10, T_NEONPALM = 11, T_POST = 12, T_GLINT = 13, T_VEHICLE = 14,
            T_HOUSE = 15, T_SIGN = 16,
            // Pakistan (2.17): eucalyptus, kikar (acacia), camels, Thar mud huts, Makran sandstone, kilometre stones
            T_EUCALYPTUS = 17, T_KIKAR = 18, T_CAMEL = 19, T_HUT = 20, T_MESA = 21, T_KMSTONE = 22, T_BOULDER = 23, T_JACARANDA = 24,
            T_SUNFLOWER = 25;   // 2.25: a clump of sunflowers

    /** A row of things beside the road: what, where across (X from..to), how far apart, how often present, how tall. */
    private static final class Layer {
        final int type; final float x0, x1, gap, chance, h0, h1;
        Layer(int type, float x0, float x1, float gap, float chance, float h0, float h1) {
            this.type = type; this.x0 = x0; this.x1 = x1; this.gap = gap; this.chance = chance; this.h0 = h0; this.h1 = h1;
        }
    }
    private Layer[] layers = new Layer[0];
    private String signA = "SLOW", signB = null;           // the roadside sign's text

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
    private final float[] tA = new float[6], tLane = new float[6], tV = new float[6];
    private final boolean[] tSame = new boolean[6];           // going our way (its tail lamps face a camera behind it)
    private final int[] tKind = new int[6], tSeed = new int[6];
    private int tN;
    private float nextCar = 3f;
    private String vehTest;                             // debug builds only: vehicles parked for the tests
    private boolean trafficOn = true;                   // 2.24: the owner can switch the traffic off (Themes page, f_traffic)
    private boolean dustOn = true;                      // 2.31: and the dust, spray and blowing sand (Car LCD settings, f_dust)
    private boolean carOn = true;                       // 2.35: the car can be hidden (f_car): no beam, spray or reversing aids

    private CarView carView;
    // 2.25: the car glides. 2.15 to 2.24 shook it on its springs while moving and kicked it at every joint in the road
    // (front axle, then back); the owner on 2026-12-19: "why the car feels like moving on a bumpy road?" - "Smooth glide,
    // remove the shake and jolts". The motion comes from the road, the roadside and the traffic going past.
    // light on the car: darker in a tree's shadow, brighter under a street lamp at night
    private float shadeNow = 1f, shadeGoal = 1f, warmNow = 0f, warmGoal = 0f;

    // dust, snow or spray thrown up behind the wheels (metres, the car's own frame: it stands still, the ground runs back)
    private static final int MAXS = 90;
    private final float[] sX = new float[MAXS], sY = new float[MAXS], sZ = new float[MAXS];
    private final float[] sVX = new float[MAXS], sVY = new float[MAXS], sVZ = new float[MAXS], sAge = new float[MAXS], sLife = new float[MAXS];
    private int sN;
    private float sEmit;
    private int sprayColor;               // 0: none in this world

    /** Seconds a camera shutter stays open: marks on the ground smear by the distance they move in that time. */
    private static final float SHUTTER = 0.035f;
    private float[] lineBuf = new float[4 * 900];
    private Shader scrimTop;
    private float scrimTopH, scrimBottomH;

    public SceneView(Context c) { this(c, null); }

    public SceneView(Context c, AttributeSet a) {
        this(c, a, ThemeStore.background(c, ThemeStore.theme(c)), ThemeStore.carPose(ThemeStore.theme(c)), isNight(c));
    }

    /** For the previews, which draw a scene that is not the one in use: a world (a background key) seen from a side. */
    SceneView(Context c, AttributeSet a, String worldKey, String pose, boolean dark) {
        super(c, a);
        this.world = Math.max(0, worldOf(worldKey == null ? "highway" : worldKey));
        this.photoKey = ThemeStore.isReal(worldKey) && worldOf(worldKey) >= 0 ? worldKey : null;
        this.dark = dark;
        setPose(pose);
        glassFront = "front".equals(pose);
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

    /** Is the background at night: by light / dark mode, unless the owner keeps it at day or night (ThemeStore.bgTime). */
    static boolean isNight(Context c) {
        String t = ThemeStore.bgTime(c);
        if (!"auto".equals(t)) return "night".equals(t);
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
        float k = demo == 1 ? 70 : demo == 2 ? 6 : kmh;
        boolean rev = demo == 2 || (demo == 0 && reversing);
        if (rev) k = Math.max(4, k);
        // a little under real speed: with the motion blur on the road marks that still reads as the true pace
        float v = Math.min(k, 140) / 3.6f * 0.85f;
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
        roadFar = -5.6f; roadNear = 5.6f; lane = -1.75f; lane2 = 1.75f; nearShift = 3.4f; oncomingX = lane - 1.85f; boulevard = false;
        landmark = 0;
        leaf = d ? c("#1D3B2A") : c("#3F8A3A");
        leafHi = d ? c("#2B5240") : c("#69B04F");
        leafLo = d ? c("#13281D") : c("#2D6A2C");
        switch (world) {
            case HIGHWAY:   // the M-2 motorway: Punjab fields, eucalyptus rows, the Salt Range ahead, green signs
                skyTop = d ? c("#060B1F") : c("#6AA6E0"); skyBot = d ? c("#1C2A4A") : c("#DCE9F2");
                groundFar = d ? c("#17241A") : c("#A9B865"); groundNear = d ? c("#0E1A12") : c("#7E9F47");
                farLayer = FL_HILLS; traffic = 1; particles = d ? P_FIREFLY : P_NONE;
                signA = "LAHORE"; signB = "180 km";
                layers = new Layer[]{
                        new Layer(T_EUCALYPTUS, -12f, -16f, 11f, 0.85f, 11f, 16f),
                        new Layer(T_POLE, -9.5f, -9.5f, 40f, 1f, 6.5f, 6.5f),
                        new Layer(T_KIKAR, -20f, -34f, 13f, 0.6f, 4f, 6f),
                        new Layer(T_EUCALYPTUS, -24f, -40f, 10f, 0.7f, 12f, 17f),
                        new Layer(T_BUSH, -6.8f, -9f, 7f, 0.5f, 0.6f, 1.1f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_EUCALYPTUS, 7f, 12f, 14f, 0.7f, 11f, 16f),
                        new Layer(T_HOUSE, -20f, -34f, 120f, 0.6f, 4f, 6f),
                        new Layer(T_LAMP, -6.2f, -6.2f, 60f, 1f, 8f, 8f),
                        new Layer(T_SIGN, -7.6f, -7.6f, 300f, 1f, 3.2f, 3.2f),
                        new Layer(T_EUCALYPTUS, -7.8f, -9.4f, 17f, 0.6f, 10f, 14f)};
                lampsDay = false;
                break;
            case METRO:     // Lahore: low buildings with shop signboards, neem trees, domes and minarets on the skyline
                skyTop = d ? c("#05060F") : c("#86B4DE"); skyBot = d ? c("#2A1B3D") : c("#EDE6DA");
                groundFar = d ? c("#17161C") : c("#B4AA98"); groundNear = d ? c("#100F14") : c("#9A907E");
                farLayer = FL_CITY; traffic = 3; clN = 3;
                road = d ? c("#1C1D24") : c("#45464C");
                layers = new Layer[]{
                        new Layer(T_BUILDING, -15f, -15f, 17f, 0.9f, 8f, 17f),
                        new Layer(T_LAMP, -6.4f, -6.4f, 26f, 1f, 8.5f, 8.5f),
                        new Layer(T_ROUND, -8.6f, -8.6f, 13f, 0.8f, 4f, 6f),
                        new Layer(T_LAMP, 3.2f, 3.2f, 26f, 1f, 8.5f, 8.5f),
                        new Layer(T_BUILDING, 9f, 9f, 19f, 0.8f, 8f, 15f)};
                break;
            case COAST:     // the Makran coastal highway: the Arabian Sea on one side, sandstone cliffs on the other
                skyTop = d ? c("#070C24") : c("#4A9FDC"); skyBot = d ? c("#28305A") : c("#E4EEF0");
                groundFar = d ? c("#2A2826") : c("#D9C7A2"); groundNear = d ? c("#201E1C") : c("#C9B286");
                farLayer = FL_SEA; clN = 3; traffic = 1;
                sideA = -12f; sideB = -9000f; sideColor = d ? c("#0B1C33") : c("#2E7FB8"); side2Color = d ? c("#16314F") : c("#79BFD8");
                rock = d ? c("#3A3028") : c("#C9A77A");
                signA = "GWADAR"; signB = "95 km";
                layers = new Layer[]{
                        new Layer(T_GLINT, -14f, -60f, 2.2f, 0.9f, 0f, 0f),
                        new Layer(T_KMSTONE, 2.9f, 2.9f, 60f, 1f, 0.8f, 0.8f),
                        new Layer(T_MESA, 14f, 34f, 34f, 0.85f, 14f, 34f),
                        new Layer(T_MESA, 40f, 70f, 45f, 0.9f, 25f, 50f),
                        new Layer(T_BUSH, 4f, 9f, 8f, 0.55f, 0.5f, 1f),
                        new Layer(T_KIKAR, 6f, 12f, 23f, 0.5f, 3f, 4.5f),
                        new Layer(T_CAMEL, 5.5f, 10f, 110f, 0.7f, 2.1f, 2.3f),
                        new Layer(T_SIGN, -7.4f, -7.4f, 320f, 1f, 3f, 3f)};
                lampsDay = false;
                break;
            case DUNES:     // Cholistan: sand, kikar trees, camels, round mud huts, Derawar Fort on the skyline
                skyTop = d ? c("#050717") : c("#4C94D2"); skyBot = d ? c("#3A2A44") : c("#F4E3C6");
                groundFar = d ? c("#2E2420") : c("#E6C48E"); groundNear = d ? c("#231B17") : c("#D9AD6E");
                farLayer = FL_DUNES; clN = 2; particles = d ? P_NONE : P_DUST; traffic = 1;
                road = d ? c("#262326") : c("#55504E");
                leaf = d ? c("#1F3326") : c("#4E8A45"); leafHi = d ? c("#2C4532") : c("#6EAA5C"); leafLo = d ? c("#16261C") : c("#3A6E33");
                rock = d ? c("#3B2B26") : c("#B5724A");
                signA = "DERAWAR"; signB = "FORT 30 km";
                layers = new Layer[]{
                        new Layer(T_KIKAR, -10f, -26f, 10f, 0.65f, 3f, 5.5f),
                        new Layer(T_BUSH, -8f, -30f, 9f, 0.6f, 0.5f, 1.1f),
                        new Layer(T_KMSTONE, 2.9f, 2.9f, 60f, 1f, 0.8f, 0.8f),
                        new Layer(T_KIKAR, 5f, 12f, 15f, 0.6f, 3f, 5.5f),
                        new Layer(T_HUT, -16f, -32f, 55f, 0.75f, 3.2f, 3.8f),
                        new Layer(T_CAMEL, -9f, -24f, 45f, 0.8f, 2.1f, 2.3f),
                        new Layer(T_SIGN, -8f, -8f, 230f, 1f, 2.6f, 2.6f)};
                break;
            case ALPINE:    // Naran in winter: snowy deodars, tin-roofed houses, the peaks of the Kaghan valley, falling snow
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
                        new Layer(T_LAMP, -6.2f, -6.2f, 55f, 1f, 8f, 8f),
                        new Layer(T_PINE, -7.8f, -9.4f, 13f, 0.6f, 6f, 9f),
                        new Layer(T_HOUSE, -15f, -24f, 70f, 0.6f, 3.5f, 4.5f)};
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
            case MONSOON:   // the monsoon on the GT Road: dark clouds, a wet road, rickshaws and buses, lightning
                skyTop = d ? c("#05070C") : c("#5E6A78"); skyBot = d ? c("#1A2029") : c("#AAB4BF");
                groundFar = d ? c("#0F1813") : c("#5F7F55"); groundNear = d ? c("#0A120D") : c("#4C6B43");
                farLayer = FL_HILLS; particles = P_RAIN; sun = false; stars = false; wet = true; clN = 6; traffic = 3;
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
            case SAKURA:    // Hunza in spring: apricot blossom, poplars, stone houses, the snow peaks of the Karakoram
                skyTop = d ? c("#0A0A22") : c("#6FAEE6"); skyBot = d ? c("#33284A") : c("#EEF2F6");
                groundFar = d ? c("#1A2620") : c("#A8C98A"); groundNear = d ? c("#121C17") : c("#8FB86E");
                farLayer = FL_ALPS; particles = P_PETALS; clN = 3;
                rock = d ? c("#3A3634") : c("#9C9186");
                layers = new Layer[]{
                        new Layer(T_CHERRY, -12f, -15f, 9f, 0.85f, 4.2f, 6f),
                        new Layer(T_POPLAR, -18f, -22f, 6f, 0.85f, 9f, 13f),
                        new Layer(T_CHERRY, -24f, -34f, 9f, 0.6f, 4.5f, 6.5f),
                        new Layer(T_HOUSE, -26f, -40f, 60f, 0.6f, 3f, 3.8f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_CHERRY, 7f, 11f, 12f, 0.7f, 4.2f, 6f),
                        new Layer(T_POPLAR, 12f, 15f, 7f, 0.8f, 9f, 13f),
                        new Layer(T_CHERRY, -7.8f, -9.2f, 13f, 0.65f, 4.5f, 6.2f)};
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
            case SUNSET:    // a mountain valley at sundown (the owner's picture): the sun sets between snow peaks lit orange,
                            // pines on the slopes, round boulders along a narrow road with the car in its middle
                skyTop = d ? c("#0A0A24") : c("#5B4A9C"); skyMid = d ? c("#2A1E4E") : c("#C76FA8");
                skyLow = d ? c("#7A3A62") : c("#F2876E"); skyBot = d ? c("#E07848") : c("#FFD27A");
                groundFar = d ? c("#1C1622") : c("#5A4644"); groundNear = d ? c("#101210") : c("#2C3024");
                farLayer = FL_VALLEY; clN = 5; traffic = 0; particles = d ? P_FIREFLY : P_NONE;
                roadFar = -3.1f; roadNear = 3.1f; lane = 0f; lane2 = Float.NaN; nearShift = 0f;
                road = d ? c("#1E1C22") : c("#3A3440");
                roadEdge = d ? c("#3A3438") : c("#6E5E5C");
                clouds = d ? c("#3A2648") : c("#F6A9BE");
                haze = d ? c("#40502A48") : c("#70FFC08A");
                trunk = d ? c("#1A1412") : c("#3A2A22");
                rock = d ? c("#2C2A33") : c("#6A5A62");
                snow = d ? c("#B8A8C8") : c("#FFE2C8");
                leaf = d ? c("#0F1A16") : c("#26382C"); leafHi = d ? c("#16241E") : c("#3E4E34"); leafLo = d ? c("#0A120F") : c("#1A281F");
                layers = new Layer[]{
                        new Layer(T_BOULDER, 3.5f, 4.3f, 8f, 0.75f, 0.55f, 1.2f),
                        new Layer(T_BOULDER, -3.5f, -4.3f, 9f, 0.75f, 0.55f, 1.2f),
                        new Layer(T_BOULDER, 6f, 11f, 17f, 0.55f, 1.0f, 2.2f),
                        new Layer(T_BOULDER, -6f, -11f, 19f, 0.55f, 1.0f, 2.2f),
                        new Layer(T_PINE, 17f, 26f, 8f, 0.85f, 11f, 18f),
                        new Layer(T_PINE, -17f, -26f, 8.5f, 0.85f, 11f, 18f),
                        new Layer(T_PINE, 32f, 48f, 12f, 0.8f, 14f, 22f),
                        new Layer(T_PINE, -32f, -48f, 12f, 0.8f, 14f, 22f)};
                lampsLit = false;
                break;
            // ---- 2.19: the owner's picture of premium screens: a landmark at the end of a wide road, the car in its middle lane.
            // The boulevards have three lanes of ours, a planted median with lamps and the oncoming road beyond it.
            case ISLAMABAD: // the Faisal Mosque below the Margalla Hills
            case MONUMENT:  // the Pakistan Monument on the Shakarparian hill, the national flag beside it
                skyTop = d ? c("#050A1E") : c("#3D8FD6"); skyBot = d ? c("#1E2A48") : c("#D9EAF4");
                groundFar = d ? c("#142018") : c("#86A862"); groundNear = d ? c("#0E170F") : c("#628E42");
                farLayer = FL_HILLS; traffic = 1; clN = 4;
                boulevard(); landmark = world;
                layers = new Layer[]{
                        new Layer(T_BUSH, -6.95f, -6.95f, 3.5f, 0.9f, 0.5f, 0.9f),
                        new Layer(T_LAMP, -6.95f, -6.95f, 32f, 1f, 9f, 9f),
                        new Layer(T_ROUND, -6.6f, -7.3f, 19f, 0.5f, 3.5f, 5f),
                        new Layer(T_LAMP, 6.4f, 6.4f, 32f, 1f, 9f, 9f),
                        new Layer(T_ROUND, 7.5f, 10f, 9f, 0.85f, 4.5f, 7f),
                        new Layer(T_PINE, 11f, 16f, 10f, 0.7f, 8f, 12f),
                        new Layer(T_ROUND, -21f, -30f, 9f, 0.8f, 5f, 8f)};
                break;
            case BADSHAHI:  // the Badshahi Mosque of Lahore at evening, the old city around it
                skyTop = d ? c("#0A0B22") : c("#5C6FA8"); skyBot = d ? c("#3A2A48") : c("#F4BE92");
                groundFar = d ? c("#1C1A16") : c("#9A8E70"); groundNear = d ? c("#14120E") : c("#7E7458");
                farLayer = FL_CITY; traffic = 3; clN = 3; clouds = d ? c("#2A2638") : c("#F6D2C0");
                boulevard(); landmark = world;
                layers = new Layer[]{
                        new Layer(T_BUSH, -6.95f, -6.95f, 3.5f, 0.9f, 0.5f, 0.9f),
                        new Layer(T_LAMP, -6.95f, -6.95f, 28f, 1f, 9f, 9f),
                        new Layer(T_ROUND, 7.5f, 10f, 8f, 0.85f, 4.5f, 7f),
                        new Layer(T_LAMP, 6.4f, 6.4f, 28f, 1f, 9f, 9f),
                        new Layer(T_ROUND, -21f, -28f, 8f, 0.85f, 5f, 8f),
                        new Layer(T_PALM, 11f, 14f, 21f, 0.6f, 7f, 10f)};
                break;
            case KARACHI:   // Mazar-e-Quaid: palms, the white mausoleum, towers of the city
            case MINAR:     // Minar-e-Pakistan in Lahore: jacaranda in flower, the city around Iqbal Park
            case BLUEMOSQUE: // the Blue Mosque of Istanbul at dusk
                boolean kar = world == KARACHI, blue = world == BLUEMOSQUE;
                skyTop = d ? c("#060A1C") : blue ? c("#33427E") : kar ? c("#5AA0D8") : c("#6FA6DA");
                skyBot = d ? (blue ? c("#4A2A44") : c("#26304A")) : blue ? c("#F2A06A") : kar ? c("#E8EEF0") : c("#F2E6DA");
                groundFar = d ? c("#1A1A1C") : kar ? c("#B8AE92") : c("#98A07A"); groundNear = d ? c("#121214") : kar ? c("#9E9478") : c("#7A8A5E");
                farLayer = FL_CITY; traffic = kar ? 3 : 1; clN = blue ? 2 : 3;
                if (blue) clouds = d ? c("#2A2240") : c("#F4B6A0");
                boulevard(); landmark = world;
                layers = new Layer[]{
                        new Layer(kar || blue ? T_PALM : T_BUSH, -6.95f, -6.95f, kar || blue ? 11f : 3.5f, 0.9f, kar || blue ? 6f : 0.5f, kar || blue ? 9f : 0.9f),
                        new Layer(T_LAMP, -6.95f, -6.95f, 30f, 1f, 9f, 9f),
                        new Layer(T_LAMP, 6.4f, 6.4f, 30f, 1f, 9f, 9f),
                        new Layer(kar ? T_PALM : blue ? T_ROUND : T_JACARANDA, 7.5f, 10f, 9f, 0.85f, kar ? 7f : 4.5f, kar ? 10f : 7f),
                        new Layer(T_BUILDING, 15f, 15f, 19f, 0.75f, 9f, 18f),
                        new Layer(kar ? T_PALM : T_JACARANDA, -21f, -26f, 10f, 0.8f, 5f, 8f),
                        new Layer(T_BUILDING, -30f, -30f, 21f, 0.8f, 10f, 22f)};
                break;
            case BOSPHORUS: // the Bosphorus at dusk: the bridge across the strait, a mosque on the far shore
                skyTop = d ? c("#060A22") : c("#3A4F8C"); skyBot = d ? c("#3A2848") : c("#F0A878");
                groundFar = d ? c("#161A1A") : c("#8E9A72"); groundNear = d ? c("#101412") : c("#6E7E54");
                farLayer = FL_HILLS; traffic = 1; clN = 3; clouds = d ? c("#2A2440") : c("#F2B8A8");
                boulevard(); landmark = world;
                sideA = -21.5f; sideB = -9000f; sideColor = d ? c("#0C1830") : c("#3E6E9E"); side2Color = d ? c("#1E3050") : c("#8FB4CC");
                layers = new Layer[]{
                        new Layer(T_BUSH, -6.95f, -6.95f, 3.5f, 0.9f, 0.5f, 0.9f),
                        new Layer(T_LAMP, -6.95f, -6.95f, 26f, 1f, 9f, 9f),
                        new Layer(T_LAMP, -20.8f, -20.8f, 26f, 1f, 6f, 6f),
                        new Layer(T_LAMP, 6.4f, 6.4f, 26f, 1f, 9f, 9f),
                        new Layer(T_ROUND, 7.5f, 10f, 9f, 0.85f, 4.5f, 7f),
                        new Layer(T_BUILDING, 14f, 14f, 20f, 0.7f, 8f, 14f)};
                break;
            case SWAT:      // the Swat valley: green mountains, snow far off, the river beside the road, villages on the slopes
                skyTop = d ? c("#050A1C") : c("#4F93D6"); skyBot = d ? c("#1E2A46") : c("#DDEBF3");
                groundFar = d ? c("#13201A") : c("#7FA65C"); groundNear = d ? c("#0D1712") : c("#5E8C40");
                farLayer = FL_HILLS; traffic = 1; clN = 4; landmark = world;
                sideA = -8.2f; sideB = -22f; sideColor = d ? c("#12263A") : c("#4F9FB8"); side2Color = d ? c("#1D3A50") : c("#A7D8E0");
                leaf = d ? c("#13261F") : c("#2F6A3E"); leafHi = d ? c("#1C3529") : c("#3E7F4E"); leafLo = d ? c("#0C1A15") : c("#22522F");
                layers = new Layer[]{
                        new Layer(T_ROCK, -6.4f, -7.8f, 9f, 0.6f, 0.6f, 1.4f),
                        new Layer(T_PINE, -23f, -30f, 6f, 0.85f, 9f, 14f),
                        new Layer(T_HOUSE, -32f, -44f, 40f, 0.7f, 3.5f, 4.5f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_POPLAR, 7f, 10f, 9f, 0.7f, 8f, 12f),
                        new Layer(T_PINE, 11f, 18f, 7f, 0.8f, 9f, 14f)};
                break;
            // ---- 2.25 (the owner on 2026-12-19: "a new theme that has sunflowers", "another theme of cherry blossoms")
            case SUNFLOWER: // a country road through sunflower fields in high summer, a golden haze over low hills
                skyTop = d ? c("#060A1E") : c("#4F9BE0"); skyBot = d ? c("#2A2A40") : c("#FCE6B4");
                groundFar = d ? c("#2A2614") : c("#D2B23A"); groundNear = d ? c("#161A0E") : c("#7C9A38");
                farLayer = FL_HILLS; traffic = 1; clN = 4; particles = d ? P_FIREFLY : P_NONE;
                clouds = d ? c("#262C40") : c("#FFF8EC");
                leaf = d ? c("#1C2E16") : c("#4E8A2E"); leafHi = d ? c("#28401E") : c("#74AE45"); leafLo = d ? c("#121F0E") : c("#356A22");
                layers = new Layer[]{
                        new Layer(T_SUNFLOWER, -6.9f, -7.6f, 2.4f, 1f, 1.7f, 2.2f),
                        new Layer(T_SUNFLOWER, -8.8f, -14f, 3.4f, 1f, 1.8f, 2.4f),
                        new Layer(T_POLE, -15f, -15f, 42f, 1f, 7f, 7f),
                        new Layer(T_SUNFLOWER, 3.1f, 3.8f, 2.5f, 1f, 1.7f, 2.2f),
                        new Layer(T_SUNFLOWER, 5f, 10f, 3.4f, 1f, 1.8f, 2.4f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_ROUND, -26f, -40f, 24f, 0.6f, 5f, 8f),
                        new Layer(T_HOUSE, -24f, -36f, 160f, 0.6f, 3.5f, 4.5f),
                        new Layer(T_POPLAR, 14f, 22f, 30f, 0.5f, 8f, 12f)};
                lampsDay = false;
                break;
            case CHERRY:    // an avenue of cherry trees in full blossom beside a lake, a snow-capped volcano beyond
                skyTop = d ? c("#080A24") : c("#6FA8E8"); skyBot = d ? c("#30284A") : c("#F2EEF6");
                groundFar = d ? c("#18221C") : c("#9CC27E"); groundNear = d ? c("#101812") : c("#7AA85E");
                farLayer = FL_FUJI; particles = P_PETALS; clN = 3; traffic = 1;
                sideA = -17f; sideB = -9000f; sideColor = d ? c("#0E1E36") : c("#4E8CC4"); side2Color = d ? c("#1C3250") : c("#A9CCE6");
                trunk = d ? c("#2A1E1E") : c("#4E3434");
                layers = new Layer[]{
                        new Layer(T_CHERRY, -7.6f, -8.4f, 9f, 0.9f, 5f, 6.5f),
                        new Layer(T_BUSH, -6.6f, -6.6f, 3.6f, 0.8f, 0.5f, 0.8f),
                        new Layer(T_LAMP, -6.5f, -6.5f, 36f, 1f, 6.5f, 6.5f),
                        new Layer(T_CHERRY, -12f, -15f, 10f, 0.8f, 5f, 7f),
                        new Layer(T_CHERRY, 3.4f, 4.2f, 9f, 0.9f, 5f, 6.5f),
                        new Layer(T_POST, 2.7f, 2.7f, 25f, 1f, 1f, 1f),
                        new Layer(T_CHERRY, 7f, 11f, 8f, 0.8f, 5f, 7f),
                        new Layer(T_PINE, 14f, 22f, 9f, 0.6f, 9f, 14f)};
                lampsDay = false;
                break;
        }
        if (photoKey != null) {
            // a real photo stands for the sky, the far landscape and the landmark: no drawn clouds, sun, moon or stars,
            // and only the near roadside things (lamps, posts, signs), so the photo is not hidden
            clN = 0; landmark = 0; stars = false; sun = false; sideA = 0f;
            signA = "SLOW"; signB = null;     // a photo of Paris or Bahawalpur should not have "LAHORE 180 km" beside it
            if (particles != P_RAIN) particles = P_NONE;           // no snow or petals falling over a summer photo
            // (small things stay: lamps, posts, signs; no trees, bushes, stones, buildings or anything far away)
            java.util.List<Layer> keep = new java.util.ArrayList<>();
            for (Layer L : layers) {
                if (L.type == T_BUILDING || L.type == T_HOUSE || L.type == T_MESA || L.type == T_HUT
                        || Math.min(Math.abs(L.x0), Math.abs(L.x1)) >= 13f) continue;
                // (2.21: no drawn bushes either; their round shapes looked cartoonish beside a real photo)
                boolean small = L.type == T_LAMP || L.type == T_POST || L.type == T_POLE || L.type == T_SIGN
                        || L.type == T_GLINT || L.type == T_KMSTONE;
                if (small) keep.add(L);
            }
            layers = keep.toArray(new Layer[0]);
        }
        // what the wheels throw up behind the car
        sprayColor = world == DUNES ? (d ? 0xFF6E5A4C : 0xFFEBD3AA) : world == KARAKORAM ? (d ? 0xFF5E544A : 0xFFD6C3A2)
                : world == ALPINE ? (d ? 0xFFB8C4DA : 0xFFFFFFFF) : world == MONSOON ? (d ? 0xFF7E8A9C : 0xFFE6EDF5) : 0;
        if (photoKey != null && world == ALPINE) sprayColor = 0;      // the photo's road is dry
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
            // only rebuild if the car really moved: onSizeChanged has just built the background (2.27 built it twice,
            // decoding the photo and drawing the whole background again on the main thread at every start)
            post(() -> {
                float l0 = carBox.left, t0 = carBox.top, r0 = carBox.right, b0 = carBox.bottom;
                findCar();
                if (bg == null || carBox.left != l0 || carBox.top != t0 || carBox.right != r0 || carBox.bottom != b0) layoutCamera();
            });
        }
    }

    private SceneView frontView;
    private boolean drawn;

    /** Has it drawn a whole frame yet (the home screen's cross-fade waits for that). */
    boolean hasDrawn() { return drawn; }

    boolean isFront() { return front; }

    private void findCar() {
        View v = getRootView().findViewById(R.id.car_view);
        View mid = getRootView().findViewById(R.id.atlas_mid);
        if (mid != null && v instanceof CarView && w > 0 && v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            // Atlas over the moving road: the car stands in the middle of the middle column, however wide the screen
            // (2.33, the owner on a phone: "car doesn't seem centered"); the photo is fitted to the column
            float s = getResources().getDisplayMetrics().density;
            ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            float midL = ATLAS_MID_L * s, midR = w - ATLAS_MID_INSET * s;
            int left = Math.round((midL + midR) / 2f - m.width / 2f);
            carBox.set(left, m.topMargin, left + m.width, m.topMargin + m.height);
            photoL = midL - ATLAS_PHOTO_PAD * s;
            photoR = midR + ATLAS_PHOTO_PAD * s;
            if (m.leftMargin != left || m.getMarginStart() != left) { m.leftMargin = left; m.setMarginStart(left); v.post(v::requestLayout); }
            carView = (CarView) v;
            carView.setPaced(true);
            carView.setReverse(isReversingShown());
            return;
        }
        if (glassFront && mid == null && v instanceof CarView && v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            // Glass · Front: the car a little further back than the layout's place (shared with Glass · Behind), set
            // before the first background build so the road is drawn once, under it
            float s = getResources().getDisplayMetrics().density;
            ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            int l = Math.round(GF_L * s), t = Math.round(GF_T * s), cw = Math.round(GF_W * s), ch = Math.round(GF_H * s);
            carBox.set(l, t, l + cw, t + ch);
            if (m.leftMargin != l || m.getMarginStart() != l || m.topMargin != t || m.width != cw || m.height != ch) {
                // the layout gives the car layout_marginStart: a start margin wins over leftMargin whenever Android
                // resolves the margins again, so both are set
                m.leftMargin = l; m.setMarginStart(l); m.topMargin = t; m.width = cw; m.height = ch;
                v.post(v::requestLayout);
            }
            carView = (CarView) v;
            carView.setPaced(true);
            carView.setReverse(isReversingShown());
            return;
        }
        if (!(v instanceof CarView) || v.getWidth() == 0) {
            // not laid out yet: where its layout puts it (the car stands at a fixed place over the scene), else the
            // Glass layout's place for it
            float s = getResources().getDisplayMetrics().density;
            ViewGroup.LayoutParams p = v == null ? null : v.getLayoutParams();
            if (p instanceof ViewGroup.MarginLayoutParams && p.width > 0 && p.height > 0) {
                ViewGroup.MarginLayoutParams m = (ViewGroup.MarginLayoutParams) p;
                carBox.set(m.leftMargin, m.topMargin, m.leftMargin + p.width, m.topMargin + p.height);
            } else carBox.set(CAR_L * s, CAR_T * s, (CAR_L + CAR_W) * s, (CAR_T + CAR_H) * s);
            return;
        }
        carView = (CarView) v;
        carView.setPaced(true);
        int[] a = new int[2], b = new int[2];
        v.getLocationInWindow(a);
        getLocationInWindow(b);
        float l = a[0] - b[0] - v.getTranslationX(), t = a[1] - b[1] - v.getTranslationY();
        carBox.set(l, t, l + v.getWidth(), t + v.getHeight());
        carView.setReverse(isReversingShown());   // its lamps follow the car's parking lights (MainActivity)
    }

    private void layoutCamera() {
        if (w == 0 || carBox.width() <= 0) return;
        float s = carBox.width() / PIC_W;
        F = FOCAL * s;
        X0 = carBox.left + PX0 * s;
        Y0 = carBox.top + PY0 * s;
        horizon = Y0 + F * FY / (float) Math.sqrt(1f - FY * FY);      // where the level ground meets the sky
        toCam(0f, 0.7f, 0f);
        carDepth = cam[2];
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
        q.setColorFilter(null);
        q.setColor(0xFFFFFFFF);          // the frames before leave their alpha on the paint, and a shader is drawn with it
        java.util.Random r = new java.util.Random(world * 31L + 5);
        if (!drawPhoto(c)) {
        // sky
        q.setColor(0xFFFFFFFF);
        q.setShader(world == SUNSET ? new LinearGradient(0, 0, 0, horizon, new int[]{skyTop, skyMid, skyLow, skyBot}, new float[]{0f, 0.42f, 0.74f, 1f}, Shader.TileMode.CLAMP)
                : new LinearGradient(0, 0, 0, horizon, skyTop, skyBot, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, w, horizon + 2, q);
        q.setShader(null);
        if (stars) {
            for (int i = 0; i < 140; i++) {
                float x = r.nextFloat() * w, y = r.nextFloat() * horizon * 0.85f, s = 0.6f + r.nextFloat() * 1.4f;
                q.setColor(Color.argb(90 + r.nextInt(150), 255, 255, 240));
                c.drawCircle(x, y, s, q);
            }
        }
        float sunX = w * (world == NEON ? 0.62f : 0.80f), sunY = horizon * (world == NEON ? 0.62f : 0.30f);
        if (world == SUNSET) {
            // the sun sits low at the end of the valley, half behind the notch between the peaks
            valleyX = pt(0f, 0f, zmax(900f, 900f)) ? psx : w * 0.5f;
            float sx = valleyX, sy = horizon - horizon * 0.13f;
            if (!dark) {
                q.setColor(0xFFFFFFFF); q.setShader(new RadialGradient(sx, sy, horizon * 1.1f, Color.argb(150, 255, 220, 150), 0, Shader.TileMode.CLAMP));
                c.drawCircle(sx, sy, horizon * 1.1f, q);
                q.setShader(new RadialGradient(sx, sy, horizon * 0.22f, Color.argb(255, 255, 246, 214), Color.argb(0, 255, 214, 140), Shader.TileMode.CLAMP));
                c.drawCircle(sx, sy, horizon * 0.22f, q);
                q.setShader(null);
                q.setColor(c("#FFF8E6"));
                c.drawCircle(sx, sy, horizon * 0.075f, q);
            } else {                                                  // the afterglow over the pass
                q.setColor(0xFFFFFFFF); q.setShader(new RadialGradient(sx, horizon, horizon * 0.9f, Color.argb(120, 240, 130, 80), 0, Shader.TileMode.CLAMP));
                c.drawCircle(sx, horizon, horizon * 0.9f, q);
                q.setShader(null);
            }
        }
        if (world == NEON) drawNeonSun(c, sunX, horizon);
        else if (sun && world != SUNSET) {
            q.setColor(0xFFFFFFFF); q.setShader(new RadialGradient(sunX, sunY, horizon * 0.5f, Color.argb(120, 255, 250, 220), 0, Shader.TileMode.CLAMP));
            c.drawCircle(sunX, sunY, horizon * 0.5f, q);
            q.setShader(null);
            q.setColor(world == DUNES ? c("#FFF6D8") : c("#FFFBEA"));
            c.drawCircle(sunX, sunY, horizon * 0.07f, q);
        } else if (dark && world != MONSOON) {                     // the moon
            q.setColor(0xFFFFFFFF); q.setShader(new RadialGradient(sunX, sunY, horizon * 0.3f, Color.argb(70, 200, 215, 255), 0, Shader.TileMode.CLAMP));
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
        if (landmark != 0) drawLandmark(c, r);
        // ground below the horizon
        q.setColor(0xFFFFFFFF); q.setShader(new LinearGradient(0, horizon, 0, h, groundFar, groundNear, Shader.TileMode.CLAMP));
        c.drawRect(0, horizon, w, h, q);
        q.setShader(null);
        if (world == NEON) drawNeonGrid(c);
        if (world == SAKURA || world == HIGHWAY || world == MONSOON || world == CHERRY) {     // fields in strips beyond the road
            for (int i = 0; i < 9; i++) {
                float x0 = -12f - i * 9f, x1 = x0 - 9f;
                int col = blend(groundFar, i % 2 == 0 ? (dark ? 0xFF000000 : 0xFFFFF4C0) : groundNear, 0.10f);
                fillGround(c, x1, x0, 40f, -3000f, col);
            }
        }
        if (world == SUNFLOWER && photoKey == null) drawSunflowerFields(c);
        // the band beyond the road (sea, river, beach)
        if (sideA != 0f) {
            if (world == COAST) {
                fillGround(c, -7.2f, sideA, 40f, -6000f, groundFar);
                q.setColor(0xFFFFFFFF); q.setShader(new LinearGradient(0, horizon, 0, h, side2Color, sideColor, Shader.TileMode.CLAMP));
                if (groundQuad(sideB, sideA, 40f, -6000f)) c.drawPath(path, q);
                q.setShader(null);
                fillGround(c, sideA - 0.6f, sideA, 40f, -6000f, dark ? c("#5A6B7A") : c("#FFFFFF"));   // the surf line
            } else {
                fillGround(c, sideB, sideA, 40f, -6000f, sideColor);
                fillGround(c, sideA - 1.2f, sideA, 40f, -6000f, side2Color);
                fillGround(c, sideB, sideB + 1.2f, 40f, -6000f, side2Color);
            }
        }
        }
        // shoulders and the road
        int shoulder = blend(road, groundNear, 0.55f);
        fillGround(c, roadFar - 0.9f, roadFar, 40f, -6000f, shoulder);
        fillGround(c, roadNear, roadNear + 0.9f, 40f, -6000f, shoulder);
        if (world == ALPINE && photoKey == null) {
            fillGround(c, roadFar - 1.6f, roadFar - 0.3f, 40f, -6000f, snow);
            fillGround(c, roadNear + 0.3f, roadNear + 1.7f, 40f, -6000f, snow);
        }
        if (boulevard) drawBoulevard(c);
        fillGround(c, roadFar, roadNear, 40f, -6000f, road);
        if (wet) {                                                    // a sheen on the wet road
            q.setColor(0xFFFFFFFF); q.setShader(new LinearGradient(0, horizon, 0, h, Color.argb(70, 200, 210, 230), 0, Shader.TileMode.CLAMP));
            if (groundQuad(roadFar, roadNear, 40f, -6000f)) c.drawPath(path, q);
            q.setShader(null);
        }
        if (world == SUNSET) {                                        // the low sun shines along the road
            q.setColor(0xFFFFFFFF);
            q.setShader(new LinearGradient(0, horizon, 0, h, dark ? Color.argb(70, 230, 120, 90) : Color.argb(150, 255, 190, 120), 0, Shader.TileMode.CLAMP));
            if (groundQuad(roadFar, roadNear, 40f, -6000f)) c.drawPath(path, q);
            q.setShader(null);
        }
        fillGround(c, roadFar + 0.25f, roadFar + 0.4f, 40f, -6000f, roadEdge);
        fillGround(c, roadNear - 0.4f, roadNear - 0.25f, 40f, -6000f, roadEdge);
        // a little haze over the far distance (not over a photo: it blurred the photo's foot into the road, 2.26)
        if (photoKey == null) {
            q.setColor(0xFFFFFFFF); q.setShader(new LinearGradient(0, horizon - 30, 0, horizon + 40, 0, haze, Shader.TileMode.MIRROR));
            c.drawRect(0, horizon - 30, w, horizon + 40, q);
            q.setShader(null);
        }
    }

    /**
     * A real background (2.20): the photo stands where the sky, the far landscape and the landmark are drawn otherwise.
     * The photo fills the width of the screen with its landmark's base on the horizon (2.21; 2.20 sized the landmark to
     * fill the sky and filled the sides with a blurred copy, which the owner did not want).
     */
    private boolean drawPhoto(Canvas c) {
        if (photoKey == null) return false;
        Bitmap ph = RealArt.load(getContext(), photoKey, dark);
        if (ph == null) return false;
        float[] g = ThemeStore.realGeo(photoKey, dark);
        if (g == null) g = new float[]{0.3f, 0.75f, 0.5f};
        float pw = ph.getWidth(), phh = ph.getHeight();
        // exactly as wide as the screen (2.21, the owner: "make sure the background is not blurred at all"): the photos are
        // made 1280 wide, so on the unit every pixel is the photo's own. The landmark's base stands on the horizon; one too
        // tall for the sky above the road sinks a little behind it (a quarter at most) before its top would be cut.
        if (photoR > photoL) return drawPhotoFitted(c, ph, g);
        float s = w / pw;
        float lmTop = g[0] * phh * s, lmBase = g[1] * phh * s, lmH = lmBase - lmTop;
        float top = horizon - lmBase, minTop = 0.02f * h;
        if (top + lmTop < minTop) {
            top = minTop - lmTop;
            if (top + lmBase - horizon > 0.25f * lmH) top = horizon + 0.25f * lmH - lmBase;
        }
        if (top > 0) top = 0;                                       // the photo always reaches the top of the screen
        if (top + phh * s < horizon + 2) s = (horizon + 2 - top) / phh;   // a photo too short for that: taller
        float bottom = top + phh * s, left = (w - pw * s) / 2f;
        c.drawBitmap(ph, null, new RectF(left, top, left + pw * s, bottom), new Paint(Paint.FILTER_BITMAP_FLAG));
        // the drawn ground takes over at the horizon, in the colour of the photo's own ground there
        int hy = Math.round(Math.min(phh - 2, Math.max(1, (horizon - top) / s)));
        int groundC = averageRow(ph, hy);
        skyBot = averageRow(ph, Math.max(1, Math.round(hy - 0.04f * phh)));
        ph.recycle();
        groundFar = groundC;
        groundNear = blend(groundC, 0xFF000000, dark ? 0.35f : 0.22f);
        // 2.26 (the owner: "the blurred gray partition between the background and the road"): the photo's own ground
        // runs down to the road, which is drawn over it. Before, a flat band in the photo's colour (softened at the
        // horizon, with haze over it) covered everything from the horizon down, so a gray strip stood between the
        // landmark and the far side of the road. Drawn ground fills in only where a photo does not reach.
        if (bottom < h) {
            Paint q = p;
            q.setStyle(Paint.Style.FILL);
            q.setColor(0xFFFFFFFF);
            q.setShader(new LinearGradient(0, bottom, 0, h, groundFar, groundNear, Shader.TileMode.CLAMP));
            c.drawRect(0, bottom - 1, w, h, q);
            q.setShader(null);
        }
        return true;
    }

    /**
     * Atlas (2.33, the owner: "the background is not coming complete ... we'll need to make the background smaller"; 2.34,
     * on the unit: "One side is blurred"). The photo is small enough for its landmark to stand whole in the open space
     * beside the car (the left third of the column, base on the horizon), and nothing is a smooth fill any more: beyond
     * the photo's sides the screen carries on with the photo's own outer strip, laid again and again, each copy mirrored
     * so it meets the last without a seam (sky, trees, ground; the landmark is in the middle of every photo, never in
     * its outer 18%), and above its top with its own top rows mirrored. Everything stays sharp.
     */
    private boolean drawPhotoFitted(Canvas c, Bitmap ph, float[] g) {
        float pw = ph.getWidth(), phh = ph.getHeight();
        float d = getResources().getDisplayMetrics().density;
        float minTop = 0.03f * h, lmFrac = Math.max(0.02f, g[1] - g[0]);
        float pad = ATLAS_PHOTO_PAD * d;
        float colL = photoL + pad, colR = photoR - pad;
        float freeR = colL + 0.36f * (colR - colL);     // in front, the open space beside the bonnet
        float maxH = Math.min(horizon - minTop, (freeR - photoL) / 1.25f);
        float s = Math.min(w / pw, maxH / (lmFrac * phh));
        float tw = pw * s, th = phh * s;
        float left = (photoL + freeR) / 2f - g[2] * tw, top = horizon - g[1] * th;
        if (pose != POSE_FRONT) {
            // Behind: the car stands low, under the horizon, so the landmark shows over it at the end of the road. The
            // photo simply covers the column (and a little beyond, under the rail and the map), the real photo everywhere.
            float needL = photoL - 24 * d, needR = photoR + 24 * d;
            s = Math.max((needR - needL) / pw, Math.min(w / pw, (horizon - minTop) / (lmFrac * 0.8f * phh)));
            tw = pw * s;
            th = phh * s;
            left = Math.max(needR - tw, Math.min(needL, (photoL + photoR) / 2f - g[2] * tw));
            top = horizon - g[1] * th;
            if (top + g[0] * th < minTop) top = minTop - g[0] * th;
        }
        if (top + th < horizon + 2) top = horizon + 2 - th;
        int hy = Math.round(Math.min(phh - 2, Math.max(1, (horizon - top) / s)));
        int groundC = averageRow(ph, hy);
        skyBot = averageRow(ph, Math.max(1, Math.round(hy - 0.04f * phh)));
        groundFar = groundC;
        groundNear = blend(groundC, 0xFF000000, dark ? 0.35f : 0.22f);

        // one row as wide as the screen: the photo, and its outer strips mirrored out to both edges
        int bh = Math.max(1, Math.round(th));
        Bitmap row;
        try { row = Bitmap.createBitmap(w, bh, Bitmap.Config.ARGB_8888); }
        catch (OutOfMemoryError e) { ph.recycle(); return true; }
        Canvas rc = new Canvas(row);
        Paint f = new Paint(Paint.FILTER_BITMAP_FLAG);
        rc.drawBitmap(ph, null, new RectF(left, 0, left + tw, bh), f);
        int calmTo = Math.round(phh * (g[0] + 0.97f * (g[1] - g[0])));
        int spR = calmStrip(ph, calmTo, true), spL = calmStrip(ph, calmTo, false);
        float sw = spR * s;
        android.graphics.Rect rightStrip = new android.graphics.Rect((int) pw - spR, 0, (int) pw, (int) phh), leftStrip = new android.graphics.Rect(0, 0, spL, (int) phh);
        boolean flip = true;
        for (float x = left + tw; x < w; x += sw, flip = !flip) {
            rc.save();
            if (flip) { rc.scale(-1, 1, x + sw / 2f, 0); }
            rc.drawBitmap(ph, rightStrip, new RectF(x, 0, x + sw, bh), f);
            rc.restore();
        }
        flip = true;
        sw = spL * s;
        for (float x = left - sw; x + sw > 0; x -= sw, flip = !flip) {
            rc.save();
            if (flip) { rc.scale(-1, 1, x + sw / 2f, 0); }
            rc.drawBitmap(ph, leftStrip, new RectF(x, 0, x + sw, bh), f);
            rc.restore();
        }
        ph.recycle();

        // the row, its top rows mirrored above it while the screen's top is not reached, its ground carried on below
        c.drawBitmap(row, 0, top, null);
        android.graphics.Rect band = new android.graphics.Rect(0, 0, w, Math.max(1, Math.min(bh, Math.round(bh * 0.25f))));
        float y = top;
        flip = true;
        while (y > 0) {
            float bt = y - band.height();
            c.save();
            if (flip) c.scale(1, -1, 0, bt + band.height() / 2f);
            c.drawBitmap(row, band, new RectF(0, bt, w, y), null);
            c.restore();
            y = bt;
            flip = !flip;
        }
        if (top + bh < h) {
            Paint q = p;
            q.setStyle(Paint.Style.FILL);
            q.setColor(0xFFFFFFFF);
            q.setShader(new LinearGradient(0, top + bh, 0, h, groundFar, groundNear, Shader.TileMode.CLAMP));
            c.drawRect(0, top + bh - 1, w, h, q);
            q.setShader(null);
        }
        row.recycle();
        return true;
    }

    /**
     * How wide a strip at one side of a photo can be laid again and again (mirrored) without repeating a tower or a
     * minaret: from the edge inwards, as long as the columns are calm (sky, cloud) above the horizon's band (rows to
     * calmTo); between 8% and 18% of the photo's width (narrower, the copies would show as a pattern).
     */
    private static int calmStrip(Bitmap b, int calmTo, boolean right) {
        int bw = b.getWidth(), bh = b.getHeight(), min = Math.max(2, Math.round(bw * 0.08f)), max = Math.round(bw * 0.18f);
        int rows = Math.max(4, Math.min(bh - 1, calmTo));
        int[] col = new int[rows], next = new int[rows];
        for (int k = 0; k < max; k++) {
            int x = right ? bw - 1 - k : k, x2 = right ? x - 1 : x + 1;
            b.getPixels(col, 0, 1, x, 0, 1, rows);
            b.getPixels(next, 0, 1, x2, 0, 1, rows);
            long e = 0;
            for (int y = 1; y < rows; y++) e += Math.abs(luma(col[y]) - luma(col[y - 1])) + Math.abs(luma(col[y]) - luma(next[y]));
            if (e / (float) rows > 9f) return Math.max(min, k - 2);
        }
        return max;
    }

    private static int luma(int c) { return (Color.red(c) * 3 + Color.green(c) * 6 + Color.blue(c)) / 10; }

    private static int averageRow(Bitmap b, int y) {
        long r = 0, g = 0, bl = 0;
        int n = 0;
        for (int x = 0; x < b.getWidth(); x += 4) {
            int px = b.getPixel(x, Math.max(0, Math.min(b.getHeight() - 1, y)));
            r += Color.red(px); g += Color.green(px); bl += Color.blue(px); n++;
        }
        return n == 0 ? 0xFF808080 : Color.rgb((int) (r / n), (int) (g / n), (int) (bl / n));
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
                if (world == ISLAMABAD || world == MONUMENT) {          // the Margalla Hills: high, green, wooded
                    ridge(c, H, H * 0.42f, 0.004f, blend(skyBot, dark ? c("#16241C") : c("#4E7A58"), dark ? 0.55f : 0.5f), 3);
                    ridge(c, H, H * 0.26f, 0.008f, blend(skyBot, dark ? c("#101C15") : c("#3A6644"), 0.72f), 9);
                    break;
                }
                if (world == HIGHWAY) {                                 // the Salt Range: bare brown ridges beyond the fields
                    ridge(c, H, H * 0.2f, 0.005f, blend(skyBot, dark ? c("#2A2420") : c("#A68A6C"), dark ? 0.5f : 0.55f), 3);
                    ridge(c, H, H * 0.12f, 0.009f, blend(skyBot, dark ? c("#221C18") : c("#8C7258"), 0.7f), 13);
                    ridge(c, H, H * 0.05f, 0.012f, blend(skyBot, groundFar, 0.8f), 7);
                    break;
                }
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
                        // Lahore is low: a few taller blocks among two- to five-storey buildings
                        float bw = 26 + r.nextFloat() * 46, bh = H * (row == 0 ? 0.1f + r.nextFloat() * (r.nextFloat() < 0.15f ? 0.4f : 0.18f) : 0.06f + r.nextFloat() * 0.14f);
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
                    if (row == 0) {                                     // a great mosque on the skyline: domes between minarets
                        int mc = blend(skyBot, dark ? c("#1E1A30") : c("#B8A58E"), 0.75f);
                        q.setColor(mc);
                        float mx = w * 0.3f, mw = H * 0.5f, mb = H * 0.14f;
                        c.drawRect(mx - mw, H - mb, mx + mw, H + 1, q);
                        for (int dmi = -1; dmi <= 1; dmi++) {
                            float dr = dmi == 0 ? mw * 0.26f : mw * 0.17f, dx = mx + dmi * mw * 0.48f;
                            rf.set(dx - dr, H - mb - dr * 1.35f, dx + dr, H - mb + dr * 0.6f);
                            c.drawOval(rf, q);
                            c.drawRect(dx - dr * 0.08f, H - mb - dr * 1.65f, dx + dr * 0.08f, H - mb - dr * 1.2f, q);
                        }
                        for (int mi = -1; mi <= 1; mi += 2) {               // the minarets, with their little domed tops
                            float tx = mx + mi * mw * 1.08f, th = H * 0.52f, tw = mw * 0.06f;
                            c.drawRect(tx - tw, H - th, tx + tw, H + 1, q);
                            c.drawRect(tx - tw * 1.8f, H - th * 0.72f, tx + tw * 1.8f, H - th * 0.69f, q);
                            c.drawRect(tx - tw * 1.8f, H - th * 0.42f, tx + tw * 1.8f, H - th * 0.39f, q);
                            rf.set(tx - tw * 1.6f, H - th - tw * 2.4f, tx + tw * 1.6f, H - th + tw * 0.8f);
                            c.drawOval(rf, q);
                        }
                    }
                }
                break;
            }
            case FL_SEA: {
                // the sea meets the sky; a far headland of Makran sandstone, flat-topped, in steps
                q.setColor(blend(skyBot, dark ? c("#2A2430") : c("#B8977A"), 0.55f));
                path.rewind();
                path.moveTo(w * 0.03f, H + 1);
                path.lineTo(w * 0.06f, H - H * 0.08f); path.lineTo(w * 0.075f, H - H * 0.085f); path.lineTo(w * 0.09f, H - H * 0.12f);
                path.lineTo(w * 0.17f, H - H * 0.125f); path.lineTo(w * 0.19f, H - H * 0.09f); path.lineTo(w * 0.24f, H - H * 0.085f);
                path.lineTo(w * 0.27f, H - H * 0.04f); path.lineTo(w * 0.33f, H + 1);
                path.close();
                c.drawPath(path, q);
                break;
            }
            case FL_DUNES: {
                // Derawar Fort far off in the sand: a long wall of round bastions, then soft dunes
                q.setColor(blend(skyBot, dark ? c("#2E2224") : c("#B9876A"), dark ? 0.5f : 0.6f));
                float fx0 = w * 0.58f, fw = H * 0.9f, fh = H * 0.12f;
                c.drawRect(fx0, H - fh, fx0 + fw, H + 1, q);
                for (int i = 0; i <= 6; i++) {
                    float bx0 = fx0 + fw * i / 6f, br = fh * 0.34f;
                    c.drawRect(bx0 - br, H - fh * 1.25f, bx0 + br, H + 1, q);
                    rf.set(bx0 - br, H - fh * 1.25f - br * 0.5f, bx0 + br, H - fh * 1.25f + br * 0.5f);
                    c.drawOval(rf, q);
                    for (int m = -1; m <= 1; m++) c.drawRect(bx0 + m * br * 0.6f - br * 0.12f, H - fh * 1.25f - br * 0.75f, bx0 + m * br * 0.6f + br * 0.12f, H - fh * 1.25f, q);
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
            case FL_VALLEY: drawValley(c, r); break;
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

    /** A city boulevard (2.19): three lanes of ours, the car in the middle one; a median, then the oncoming road. */
    private void boulevard() {
        boulevard = true;
        roadFar = -5.4f; roadNear = 5.4f; lane = -1.8f; lane2 = 1.8f; nearShift = 0f; oncomingX = -10.4f;
    }

    /** The boulevards' median and oncoming road, and a pavement on our side (drawn once, with the still road). */
    private void drawBoulevard(Canvas c) {
        int kerb = dark ? c("#5A5C62") : c("#D8D8D2"), grass = blend(groundNear, dark ? 0xFF000000 : 0xFF6FA040, 0.25f);
        int pave = dark ? c("#2A2A2E") : c("#B9B4A8");
        fillGround(c, roadFar - 0.3f, roadFar, 40f, -6000f, kerb);
        fillGround(c, roadFar - 2.9f, roadFar - 0.3f, 40f, -6000f, grass);
        fillGround(c, roadFar - 3.2f, roadFar - 2.9f, 40f, -6000f, kerb);
        float oNear = roadFar - 3.2f, oFar = oNear - 10.5f;
        fillGround(c, oFar, oNear, 40f, -6000f, road);
        fillGround(c, oFar + 0.25f, oFar + 0.4f, 40f, -6000f, roadEdge);
        fillGround(c, oNear - 0.4f, oNear - 0.25f, 40f, -6000f, roadEdge);
        int faint = blend(road, roadEdge, 0.45f);
        fillGround(c, oNear - 3.55f, oNear - 3.45f, 40f, -6000f, faint);
        fillGround(c, oNear - 7.05f, oNear - 6.95f, 40f, -6000f, faint);
        fillGround(c, roadNear, roadNear + 0.3f, 40f, -6000f, kerb);
        fillGround(c, roadNear + 0.3f, roadNear + 3.2f, 40f, -6000f, pave);
    }

    /** Where the road meets the sky on screen: the landmark stands there (across the road for the side view). */
    private float roadEndX() {
        if (pose != POSE_SIDE && pt(0f, 0f, pose == POSE_FRONT ? -900f : 900f) && psx > -w * 0.2f && psx < w * 1.2f) return psx;
        return w * 0.58f;
    }

    /** The landmark at the end of the road, standing on the horizon; sizes are shares of the sky's height. */
    private void drawLandmark(Canvas c, java.util.Random r) {
        Paint q = p;
        q.setShader(null); q.setStyle(Paint.Style.FILL);
        // big, as in the owner's picture: the landmark stands over the end of the road
        float S = Math.min(horizon * 1.75f, h * 0.62f), B = horizon + 1, ax = roadEndX();
        if (pose != POSE_SIDE) ax -= S * 0.3f;      // a little beside the road's end, where the car does not hide it
        switch (landmark) {
            case ISLAMABAD: faisalMosque(c, ax, B, S * 1.05f); break;
            case MONUMENT: monument(c, ax, B, S * 1.05f); break;
            case BADSHAHI: badshahi(c, ax, B, S); break;
            case KARACHI: mazar(c, ax, B, S); break;
            case MINAR: minar(c, ax, B, S); break;
            case BLUEMOSQUE: blueMosque(c, ax, B, S); break;
            case BOSPHORUS: bosphorus(c, ax, B, S); break;
            case SWAT: {                                                 // snow peaks far off, then forested ridges
                peaks(c, B, S * 0.5f, blend(skyBot, dark ? c("#3A4258") : c("#8E9AB0"), 0.55f), r, true, 7);
                ridge(c, B, S * 0.36f, 0.006f, blend(skyBot, dark ? c("#16281E") : c("#3E7A4A"), dark ? 0.7f : 0.62f), 5);
                ridge(c, B, S * 0.2f, 0.011f, dark ? c("#0F1D16") : c("#2E6338"), 11);
                for (int i = 0; i < 40; i++) {                                // villages on the slopes: white walls, lit at night
                    float x = r.nextFloat() * w, y = B - S * (0.04f + r.nextFloat() * 0.12f);
                    fill(dark ? Color.argb(200, 255, 214, 140) : c("#F2EEE6"));
                    c.drawRect(x, y, x + S * 0.012f, y + S * 0.008f, q);
                }
                break;
            }
        }
    }

    private int stone(String day, String night) { return dark ? c(night) : c(day); }

    /** Floodlights at night: a soft glow behind a building. */
    private void floodGlow(Canvas c, float x, float y, float rad, int col) {
        if (!dark) return;
        p.setShader(new RadialGradient(x, y, rad, (col & 0x00FFFFFF) | 0x66000000, 0, Shader.TileMode.CLAMP));
        c.drawCircle(x, y, rad, p);
        p.setShader(null);
    }

    private void minaret(Canvas c, float x, float B, float ht, float wd, int body, int tip) {
        fill(body);
        c.drawRect(x - wd / 2, B - ht, x + wd / 2, B, p);
        fill(blend(body, 0xFF000000, 0.12f));
        c.drawRect(x - wd * 0.8f, B - ht * 0.72f, x + wd * 0.8f, B - ht * 0.69f, p);   // a gallery
        path.rewind();
        path.moveTo(x - wd / 2, B - ht); path.lineTo(x, B - ht - wd * 3.2f); path.lineTo(x + wd / 2, B - ht); path.close();
        fill(tip);
        c.drawPath(path, p);
    }

    /** The Faisal Mosque: a tent of a prayer hall in eight folds, four pencil minarets at the corners. */
    private void faisalMosque(Canvas c, float ax, float B, float S) {
        int white = stone("#F4F4F0", "#D8DCE6"), shade = stone("#C9CDD2", "#8E94A6"), dk = stone("#9AA0A8", "#5C6278");
        floodGlow(c, ax, B - S * 0.15f, S * 0.6f, 0xFFFFF0D0);
        fill(shade); c.drawRect(ax - S * 0.42f, B - S * 0.035f, ax + S * 0.42f, B, p);        // the platform
        path.rewind(); path.moveTo(ax - S * 0.3f, B - S * 0.03f); path.lineTo(ax, B - S * 0.29f); path.lineTo(ax, B - S * 0.03f); path.close();
        fill(white); c.drawPath(path, p);
        path.rewind(); path.moveTo(ax + S * 0.3f, B - S * 0.03f); path.lineTo(ax, B - S * 0.29f); path.lineTo(ax, B - S * 0.03f); path.close();
        fill(shade); c.drawPath(path, p);
        path.rewind(); path.moveTo(ax - S * 0.1f, B - S * 0.03f); path.lineTo(ax, B - S * 0.25f); path.lineTo(ax + S * 0.1f, B - S * 0.03f); path.close();
        fill(blend(white, shade, 0.4f)); c.drawPath(path, p);                                    // the front fold
        fill(dk); c.drawRect(ax - S * 0.028f, B - S * 0.1f, ax + S * 0.028f, B - S * 0.03f, p);  // the entrance
        float[] mx = {-0.4f, -0.27f, 0.27f, 0.4f};
        for (float m : mx) minaret(c, ax + m * S, B - S * 0.03f, S * (Math.abs(m) > 0.3f ? 0.56f : 0.6f), S * 0.018f, white, white);
    }

    /** The Pakistan Monument: four granite petals opening like a flower; the national flag flies beside it. */
    private void monument(Canvas c, float ax, float B, float S) {
        int g1 = stone("#D6CFC2", "#9C96A6"), g2 = stone("#B9B1A2", "#6E687C");
        floodGlow(c, ax, B - S * 0.15f, S * 0.55f, 0xFFFFE6C0);
        fill(g2); c.drawRect(ax - S * 0.36f, B - S * 0.03f, ax + S * 0.36f, B, p);
        float[][] petals = {{-0.26f, 0.22f, -1f}, {-0.1f, 0.38f, -1f}, {0.1f, 0.38f, 1f}, {0.26f, 0.22f, 1f}};
        for (float[] pe : petals) {
            float bx = ax + pe[0] * S, ht = pe[1] * S, dir = pe[2];
            path.rewind();
            path.moveTo(bx - S * 0.07f, B - S * 0.03f);
            path.cubicTo(bx - S * 0.06f, B - ht * 0.6f, bx + dir * S * 0.02f, B - ht * 0.9f, bx + dir * S * 0.09f, B - ht);
            path.cubicTo(bx + dir * S * 0.04f, B - ht * 0.55f, bx + S * 0.07f, B - ht * 0.25f, bx + S * 0.07f, B - S * 0.03f);
            path.close();
            fill(dir < 0 ? g1 : g2);
            c.drawPath(path, p);
        }
        pakistanFlag(c, ax + S * 0.5f, B, S * 0.62f, S * 0.24f);
    }

    /** The flag of Pakistan on its pole: dark green, a white band at the hoist, a white crescent and star. */
    private void pakistanFlag(Canvas c, float x, float B, float pole, float fw) {
        fill(stone("#D8DADF", "#8A8E98"));
        c.drawRect(x - fw * 0.025f, B - pole, x + fw * 0.025f, B, p);
        float fh = fw * 2f / 3f, top = B - pole + fw * 0.04f, l = x + fw * 0.025f;
        float wave = (float) Math.sin(time * 2.2f) * fh * 0.05f;
        fill(0xFFFFFFFF);
        c.drawRect(l, top, l + fw * 0.25f, top + fh, p);
        path.rewind();
        path.moveTo(l + fw * 0.25f, top);
        path.quadTo(l + fw * 0.62f, top + wave, l + fw, top);
        path.lineTo(l + fw, top + fh);
        path.quadTo(l + fw * 0.62f, top + fh + wave, l + fw * 0.25f, top + fh);
        path.close();
        fill(dark ? 0xFF0B3A1E : 0xFF01411C);
        c.drawPath(path, p);
        float cx = l + fw * 0.625f, cy = top + fh * 0.5f, R = fh * 0.3f;
        fill(0xFFFFFFFF); c.drawCircle(cx, cy, R, p);
        fill(dark ? 0xFF0B3A1E : 0xFF01411C); c.drawCircle(cx + R * 0.28f, cy - R * 0.2f, R * 0.86f, p);
        fill(0xFFFFFFFF);
        float sx = cx + R * 0.42f, sy = cy - R * 0.34f, so = R * 0.36f, si = so * 0.4f;
        path.rewind();
        for (int i = 0; i < 10; i++) {
            double a = -Math.PI / 2 + i * Math.PI / 5 + 0.5;
            float rr = i % 2 == 0 ? so : si;
            float px2 = sx + (float) Math.cos(a) * rr, py2 = sy + (float) Math.sin(a) * rr;
            if (i == 0) path.moveTo(px2, py2); else path.lineTo(px2, py2);
        }
        path.close();
        c.drawPath(path, p);
    }

    private void dome(Canvas c, float x, float base, float rad, int col) {
        fill(col);
        rf.set(x - rad, base - rad * 1.25f, x + rad, base + rad * 0.2f);
        c.drawOval(rf, p);
        c.drawRect(x - rad * 0.08f, base - rad * 1.55f, x + rad * 0.08f, base - rad * 1.1f, p);   // the finial
    }

    /** The Badshahi Mosque: red sandstone, three white marble domes, a great arch, four minarets with white kiosks. */
    private void badshahi(Canvas c, float ax, float B, float S) {
        int red = stone("#B4543A", "#7A3A34"), redS = stone("#97452F", "#5A2A28"), white = stone("#F6F2EA", "#D6CCD6");
        floodGlow(c, ax, B - S * 0.18f, S * 0.7f, 0xFFFFD8A0);
        fill(redS); c.drawRect(ax - S * 0.5f, B - S * 0.05f, ax + S * 0.5f, B, p);              // the courtyard wall
        fill(red); c.drawRect(ax - S * 0.27f, B - S * 0.19f, ax + S * 0.27f, B - S * 0.04f, p);  // the prayer hall
        fill(redS);                                                                                // the great arch (iwan)
        path.rewind();
        path.moveTo(ax - S * 0.06f, B - S * 0.04f); path.lineTo(ax - S * 0.06f, B - S * 0.15f);
        path.quadTo(ax, B - S * 0.2f, ax + S * 0.06f, B - S * 0.15f); path.lineTo(ax + S * 0.06f, B - S * 0.04f); path.close();
        c.drawPath(path, p);
        fill(red); c.drawRect(ax - S * 0.08f, B - S * 0.23f, ax + S * 0.08f, B - S * 0.19f, p);
        dome(c, ax, B - S * 0.22f, S * 0.075f, white);
        dome(c, ax - S * 0.17f, B - S * 0.19f, S * 0.05f, white);
        dome(c, ax + S * 0.17f, B - S * 0.19f, S * 0.05f, white);
        for (float m : new float[]{-0.27f, 0.27f}) {                                               // the hall's corner turrets
            fill(red); c.drawRect(ax + m * S - S * 0.012f, B - S * 0.27f, ax + m * S + S * 0.012f, B - S * 0.04f, p);
            dome(c, ax + m * S, B - S * 0.27f, S * 0.016f, white);
        }
        for (float m : new float[]{-0.47f, 0.47f}) {                                               // the tall minarets
            float x = ax + m * S;
            fill(red); c.drawRect(x - S * 0.02f, B - S * 0.46f, x + S * 0.02f, B, p);
            fill(redS); c.drawRect(x - S * 0.028f, B - S * 0.33f, x + S * 0.028f, B - S * 0.315f, p);
            fill(white); c.drawRect(x - S * 0.022f, B - S * 0.52f, x + S * 0.022f, B - S * 0.46f, p);
            dome(c, x, B - S * 0.52f, S * 0.026f, white);
        }
    }

    /** Mazar-e-Quaid: a white cube on a terrace, tall pointed arches, a wide dome. */
    private void mazar(Canvas c, float ax, float B, float S) {
        int white = stone("#F5F5F2", "#DDE0EA"), shade = stone("#D6D8D8", "#9EA2B4"), arch = stone("#8A9AA8", "#44506A");
        floodGlow(c, ax, B - S * 0.2f, S * 0.6f, 0xFFE8F0FF);
        fill(shade); c.drawRect(ax - S * 0.36f, B - S * 0.05f, ax + S * 0.36f, B, p);            // the terrace
        fill(white); c.drawRect(ax - S * 0.15f, B - S * 0.26f, ax + S * 0.15f, B - S * 0.05f, p);
        fill(shade); c.drawRect(ax + S * 0.15f, B - S * 0.25f, ax + S * 0.21f, B - S * 0.05f, p); // the side face
        fill(arch);
        path.rewind();
        path.moveTo(ax - S * 0.075f, B - S * 0.05f); path.lineTo(ax - S * 0.075f, B - S * 0.17f);
        path.lineTo(ax, B - S * 0.235f); path.lineTo(ax + S * 0.075f, B - S * 0.17f); path.lineTo(ax + S * 0.075f, B - S * 0.05f); path.close();
        c.drawPath(path, p);
        fill(white);
        rf.set(ax - S * 0.15f, B - S * 0.41f, ax + S * 0.15f, B - S * 0.2f);
        c.drawArc(rf, 180f, 180f, true, p);                                                        // the dome
        c.drawRect(ax - S * 0.012f, B - S * 0.47f, ax + S * 0.012f, B - S * 0.4f, p);
    }

    /** Minar-e-Pakistan: a tapering tower on a platform of opening petals, a small dome and a spire. */
    private void minar(Canvas c, float ax, float B, float S) {
        int white = stone("#EEEBE4", "#CFCCD8"), shade = stone("#CFC9BE", "#8E8A9E");
        floodGlow(c, ax, B - S * 0.3f, S * 0.6f, 0xFFFFF0D8);
        fill(shade); c.drawRect(ax - S * 0.24f, B - S * 0.03f, ax + S * 0.24f, B, p);
        for (int i = -2; i <= 2; i++) {                                                            // the petals of the base
            float bx = ax + i * S * 0.07f;
            path.rewind(); path.moveTo(bx - S * 0.04f, B - S * 0.03f); path.quadTo(bx, B - S * 0.15f, bx + S * 0.04f, B - S * 0.03f); path.close();
            fill(i % 2 == 0 ? white : shade); c.drawPath(path, p);
        }
        path.rewind();
        path.moveTo(ax - S * 0.045f, B - S * 0.1f); path.lineTo(ax - S * 0.02f, B - S * 0.66f);
        path.lineTo(ax + S * 0.02f, B - S * 0.66f); path.lineTo(ax + S * 0.045f, B - S * 0.1f); path.close();
        fill(white); c.drawPath(path, p);
        fill(shade);
        for (int i = 1; i <= 3; i++) { float y = B - S * (0.1f + i * 0.14f), hw = S * (0.045f - i * 0.0062f) + S * 0.01f; c.drawRect(ax - hw, y - S * 0.012f, ax + hw, y, p); }
        dome(c, ax, B - S * 0.67f, S * 0.035f, white);
        fill(white); c.drawRect(ax - S * 0.004f, B - S * 0.8f, ax + S * 0.004f, B - S * 0.7f, p);
    }

    /** The Blue Mosque: domes cascading up to the great one, six minarets. */
    private void blueMosque(Canvas c, float ax, float B, float S) {
        int st = stone("#9AA2B6", "#6A6E88"), st2 = stone("#828AA0", "#54587A"), lit = stone("#B8BECE", "#8C90AA");
        floodGlow(c, ax, B - S * 0.2f, S * 0.7f, 0xFFFFD8A8);
        fill(st2); c.drawRect(ax - S * 0.38f, B - S * 0.06f, ax + S * 0.38f, B, p);
        fill(st); c.drawRect(ax - S * 0.24f, B - S * 0.14f, ax + S * 0.24f, B - S * 0.05f, p);
        for (float m : new float[]{-0.3f, -0.18f, 0.18f, 0.3f}) dome(c, ax + m * S, B - S * 0.06f, S * 0.035f, st2);
        for (float m : new float[]{-0.13f, 0.13f}) dome(c, ax + m * S, B - S * 0.14f, S * 0.06f, st);
        dome(c, ax, B - S * 0.17f, S * 0.11f, lit);
        for (float m : new float[]{-0.42f, -0.3f, -0.21f, 0.21f, 0.3f, 0.42f})
            minaret(c, ax + m * S, B - S * 0.05f, S * (Math.abs(m) > 0.35f ? 0.4f : 0.48f), S * 0.014f, lit, st2);
    }

    /** The Bosphorus Bridge from the shore: two towers, the deck, the great cables; a mosque on the far side. */
    private void bosphorus(Canvas c, float ax, float B, float S) {
        int steel = stone("#5A6478", "#2A3044");
        float deck = B - S * 0.08f, t1 = ax - S * 0.55f, t2 = ax + S * 0.3f, top = B - S * 0.5f;
        fill(blend(skyBot, dark ? 0xFF101420 : 0xFF6E7488, 0.55f));                                   // the far shore
        ridge(c, B, S * 0.08f, 0.01f, blend(skyBot, dark ? 0xFF141826 : 0xFF707A80, 0.6f), 4);
        if (dark) {
            java.util.Random r = new java.util.Random(77);
            for (int i = 0; i < 90; i++) { fill(Color.argb(150 + r.nextInt(100), 255, 210, 140)); c.drawCircle(r.nextFloat() * w, B - r.nextFloat() * S * 0.06f, 1.3f, p); }
        }
        fill(steel);
        c.drawRect(-10, deck, w + 10, deck + S * 0.018f, p);
        for (float tx : new float[]{t1, t2}) { c.drawRect(tx - S * 0.012f, top, tx + S * 0.012f, B, p); c.drawRect(tx - S * 0.03f, top + S * 0.04f, tx + S * 0.03f, top + S * 0.05f, p); }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.2f, S * 0.006f));
        path.rewind();
        path.moveTo(-10, deck - S * 0.02f); path.quadTo((t1 - 10) / 2f, deck - S * 0.02f, t1, top);
        path.quadTo((t1 + t2) / 2f, deck + S * 0.14f, t2, top);
        path.quadTo((t2 + w) / 2f, deck - S * 0.02f, w + 10, deck - S * 0.02f);
        c.drawPath(path, p);
        p.setStrokeWidth(1f);
        for (float x = t1 + S * 0.03f; x < t2 - S * 0.02f; x += S * 0.025f) {                       // the hangers
            float t = (x - t1) / (t2 - t1), y = (1 - t) * (1 - t) * top + 2 * (1 - t) * t * (deck + S * 0.14f) + t * t * top;
            c.drawLine(x, y, x, deck, p);
        }
        p.setStyle(Paint.Style.FILL);
        if (dark) {                                                                               // the bridge's lights
            fill(0xFFFFD890);
            for (float x = 0; x < w; x += S * 0.03f) c.drawCircle(x, deck - 1.5f, 2f, p);
        }
        // a mosque on the far shore, right of the road's end
        float mx = ax + S * 0.62f;
        int ms = stone("#A8AEBE", "#6A6E88");
        fill(ms); c.drawRect(mx - S * 0.1f, B - S * 0.06f, mx + S * 0.1f, B, p);
        dome(c, mx, B - S * 0.06f, S * 0.05f, ms);
        minaret(c, mx - S * 0.13f, B, S * 0.22f, S * 0.01f, ms, ms);
        minaret(c, mx + S * 0.13f, B, S * 0.22f, S * 0.01f, ms, ms);
    }

    private float valleyX;                  // where the road meets the sky (Sunset)

    /**
     * Sunset's far landscape: two snow massifs either side of the pass, their faces towards the sun lit orange, and the
     * dark pine slopes of the valley coming down to the road from both sides.
     */
    private void drawValley(Canvas c, java.util.Random r) {
        Paint q = p;
        float H = horizon, vx = valleyX, notch = H - H * 0.07f;
        int shade = dark ? c("#2A2240") : c("#7A5A86"), lit = dark ? c("#4A3450") : c("#F0A07C");
        int snowShade = dark ? c("#6A5E84") : c("#C7A8D2"), snowLit = dark ? c("#A08AA0") : c("#FFE0C4");
        for (int side = -1; side <= 1; side += 2) {
            // the massif: from the notch up to its summit and down off the screen edge
            float px = vx + side * w * (side < 0 ? 0.20f : 0.17f), py = H - H * (side < 0 ? 0.86f : 0.76f);
            float ex = side < 0 ? -20f : w + 20f, ey = H - H * 0.42f;
            path.rewind();
            path.moveTo(vx, notch);
            int n = 14;
            float[] xs = new float[n * 2 + 1], ys = new float[n * 2 + 1];
            for (int i = 0; i <= n; i++) {                              // up the ridge facing the pass
                float t = i / (float) n;
                xs[i] = vx + (px - vx) * t; ys[i] = notch + (py - notch) * (float) Math.pow(t, 0.8f) + (i > 0 && i < n ? (r.nextFloat() - 0.5f) * H * 0.04f : 0);
            }
            for (int i = 1; i <= n; i++) {                              // and down the far side
                float t = i / (float) n;
                xs[n + i] = px + (ex - px) * t; ys[n + i] = py + (ey - py) * (float) Math.pow(t, 0.7f) + (i < n ? (r.nextFloat() - 0.5f) * H * 0.05f : 0);
            }
            for (int i = 1; i <= 2 * n; i++) path.lineTo(xs[i], ys[i]);
            path.lineTo(ex, H + 2); path.lineTo(vx, H + 2); path.close();
            q.setShader(null); q.setStyle(Paint.Style.FILL);
            q.setColor(shade); c.drawPath(path, q);
            // the face towards the sun: from the summit straight down, everything on the pass side of it
            Path face = new Path();
            face.moveTo(vx, notch);
            for (int i = 1; i <= n; i++) face.lineTo(xs[i], ys[i]);
            face.lineTo(px + side * w * 0.03f, H + 2); face.lineTo(vx, H + 2); face.close();
            q.setColor(lit); c.drawPath(face, q);
            // snow on the upper part, ragged at its foot
            c.save();
            c.clipPath(path);
            float line = py + (H - py) * 0.42f;
            Path snowP = new Path();
            snowP.moveTo(ex, py - 10); snowP.lineTo(vx, py - 10);
            for (int i = 0; i <= 24; i++) {
                float x = vx + (ex - vx) * i / 24f;
                snowP.lineTo(x, line + (i % 2 == 0 ? -1 : 1) * H * (0.03f + r.nextFloat() * 0.05f) + Math.abs(x - px) * 0.18f);
            }
            snowP.close();
            q.setColor(snowShade); c.drawPath(snowP, q);
            c.clipPath(face);
            q.setColor(snowLit); c.drawPath(snowP, q);
            c.restore();
        }
        // the valley's slopes, a hazy far one and a dark near one, each with a fringe of pines on its crest
        for (int layer = 0; layer < 2; layer++) {
            int col = layer == 0 ? blend(skyLow, dark ? c("#141A1A") : c("#3E3A44"), dark ? 0.75f : 0.62f) : (dark ? c("#0E1412") : c("#232C26"));
            for (int side = -1; side <= 1; side += 2) {
                float top = H - H * (layer == 0 ? 0.30f : 0.40f), low = H - H * (layer == 0 ? 0.015f : 0.0f);
                float edge = side < 0 ? -10f : w + 10f, inner = vx + side * w * (layer == 0 ? 0.035f : 0.09f);
                path.rewind();
                path.moveTo(edge, H + 2);
                path.lineTo(edge, top);
                float step = 5f, len = Math.abs(inner - edge);
                for (float d = 0; d <= len; d += step) {
                    float t = d / len, x = edge + (inner - edge) * t;
                    float y = top + (low - top) * (float) Math.pow(t, layer == 0 ? 1.6f : 1.9f);
                    float tree = (layer == 0 ? 0.6f : 1f) * (H * 0.035f) * (1f - t * 0.8f) * (0.5f + r.nextFloat() * 0.8f);
                    path.lineTo(x - step * 0.45f * side, y);
                    path.lineTo(x, y - tree);                              // a pine top
                }
                path.lineTo(inner, H + 2);
                path.close();
                q.setColor(col); c.drawPath(path, q);
            }
        }
    }

    /** A big rounded boulder, lit warm on top by the low sun. */
    private void boulder(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k, W = H * (0.75f + ((s >>> 5) & 7) * 0.06f), lean = (((s >>> 9) & 7) - 3.5f) * 0.05f * H;
        path.rewind();
        path.moveTo(x - W, y);
        path.cubicTo(x - W * 1.08f, y - H * 0.55f, x - W * 0.55f + lean, y - H * 1.02f, x + lean, y - H);
        path.cubicTo(x + W * 0.6f + lean, y - H * 0.98f, x + W * 1.1f, y - H * 0.5f, x + W, y);
        path.close();
        fill(rock);
        c.drawPath(path, p);
        if (H < 6f) return;
        fill(blend(rock, dark ? 0xFF000000 : 0xFF1A1020, 0.35f));                    // the side away from the light
        rf.set(x - W * 0.05f, y - H * 0.62f, x + W * 0.92f, y - H * 0.02f);
        c.drawOval(rf, p);
        fill(blend(rock, dark ? 0xFF8A6A8A : 0xFFF2A878, dark ? 0.25f : 0.5f));     // the top catches the sunset
        rf.set(x - W * 0.62f + lean, y - H * 0.97f, x + W * 0.42f + lean, y - H * 0.66f);
        c.drawOval(rf, p);
    }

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
        p.setColor(0xFFFFFFFF);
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
            if (x > roadFar - 1 && x < roadNear + 1) continue;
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

    private final Runnable tick = () -> { invalidate(); if (carView != null) carView.invalidate(); };

    private void kick() {
        removeCallbacks(tick);
        invalidate();
    }

    /** The owner's switches: traffic (Themes page), dust and the car (Car LCD settings). Read when the window shows
     *  again and, since 2.37, by MainActivity.onResume: a switch changed in Car LCD settings did not reach
     *  the scene on Back (the owner: "Dust feature isn't working"; the window's visibility was not re-sent). */
    void readSwitches() {
        trafficOn = ThemeStore.flag(getContext(), "f_traffic", true);
        dustOn = ThemeStore.flag(getContext(), "f_dust", true);
        carOn = ThemeStore.flag(getContext(), "f_car", true);
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        lastNanos = 0;
        if (visibility == VISIBLE) readSwitches();
        if (visibility == VISIBLE && BuildConfig.DEBUG)                 // tests: "idx lane z same;..." parks vehicles
            vehTest = getContext().getSharedPreferences("carlcd", Context.MODE_PRIVATE).getString("veh_test", null);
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
        drawVerge(c);
        drawRoadDetail(c);
        drawMarkings(c);
        if (world == NEON) drawGridLines(c);
        collectObjects();
        drawShadows(c, true);
        drawObjects(c);
        drawCarLights(c);
        drawSpray(c);
        drawParticles(c, false);
        if (flash > 0f) {
            p.setColor(Color.argb(Math.round(170 * flash), 235, 240, 255));
            c.drawRect(0, 0, w, h, p);
        }
        drawScrims(c);
        drawBadge(c);
        drawn = true;
        if (frontView != null) frontView.invalidate();

        boolean moving = Math.abs(vel) > 0.05f || Math.abs(targetVel) > 0.05f;
        // a slow unit gets fewer frames rather than a sluggish screen: keep drawing to under half the time
        float took = (System.nanoTime() - now) / 1e6f;
        drawMs += (took - drawMs) * 0.1f;
        // the interval is from one frame's start to the next (2.20 waited the whole interval after drawing, so 30 a second
        // came out as about 20), and the next frame is lined up with the screen's refresh so the motion does not judder
        long interval = Math.max(moving || ptN > 0 || flash > 0 ? 33 : 66, Math.round(drawMs * 2f));
        long delay = Math.max(0, interval - Math.round(took) - 8);
        if (getWindowVisibility() == VISIBLE) postOnAnimationDelayed(tick, delay);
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
        if (carView != null) {                                        // the car glides level (no shake, no jolts: 2.25)
            float k = Math.min(1f, dt * 9f);
            shadeNow += (shadeGoal - shadeNow) * k;
            warmNow += (warmGoal - warmNow) * k;
            carView.setLight(shadeNow, warmNow);
        }
        stepSpray(dt);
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
        if (vehTest != null && !vehTest.isEmpty()) {
            String[] vs = vehTest.split(";");
            tN = Math.min(vs.length, tA.length);
            for (int i = 0; i < tN; i++) {
                String[] f = vs[i].trim().split(" ");
                tKind[i] = PHOTO_KIND + Integer.parseInt(f[0]); tLane[i] = Float.parseFloat(f[1]);
                tA[i] = (float) (dist + Float.parseFloat(f[2])); tSame[i] = f.length > 3 && f[3].equals("1"); tV[i] = vel;
            }
        } else if (traffic != 0 && trafficOn) stepTraffic(dt);
        else tN = 0;                                    // switched off on the Themes page: the road empties at once
        stepParticles(dt);
    }

    private void drawSky(Canvas c) {
        p.setStyle(Paint.Style.FILL);
        for (int i = 0; i < clN; i++) {
            float x = clX[i] * w, y = clY[i] * horizon * 0.8f, s = clS[i] * horizon * 0.09f;
            p.setColor(clouds);
            p.setAlpha(dark ? 150 : 225);
            if (world == SUNSET) {                                      // long thin streaks lit pink from below
                p.setAlpha(dark ? 110 : 170);
                rf.set(x - s * 3.2f, y, x + s * 3.2f, y + s * 0.32f); c.drawRoundRect(rf, s * 0.16f, s * 0.16f, p);
                rf.set(x - s * 1.6f, y - s * 0.5f, x + s * 2.2f, y - s * 0.28f); c.drawRoundRect(rf, s * 0.11f, s * 0.11f, p);
                continue;
            }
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

    /** A mark on the road, smeared along it by the distance it moves while a camera's shutter is open. */
    private void decal(Canvas c, float x0, float x1, float z0, float z1, int color) {
        float b = Math.abs(vel) * SHUTTER, len = Math.abs(z1 - z0);
        int a = Color.alpha(color);
        if (b > 0.01f) {
            a = Math.round(a * len / (len + b));
            if (z0 < z1) { z0 -= b * 0.5f; z1 += b * 0.5f; } else { z0 += b * 0.5f; z1 -= b * 0.5f; }
        }
        if (a < 3 || !groundQuad(x0, x1, z0, z1)) return;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(color);
        p.setAlpha(a);
        c.drawPath(path, p);
    }

    private static final float SEAM_GAP = 14f;
    private static boolean seamAt(int k) { return rnd(k, 71) < 0.55f; }
    private static double seamPos(long kk) { return kk * SEAM_GAP + rnd((int) kk, 72) * 4f; }

    /** The tarmac itself: joints, patches, the world's own marks, and road studs that glint at night. */
    private void drawRoadDetail(Canvas c) {
        if (world == NEON) return;
        // joints across the road
        int seam = dark ? 0x66000000 : 0x47000000;
        long k0 = (long) Math.floor((dist + zmin(120f, 30f)) / SEAM_GAP), k1 = (long) Math.ceil((dist + zmax(120f, 30f)) / SEAM_GAP);
        for (long kk = k0; kk <= k1; kk++) {
            if (!seamAt((int) kk)) continue;
            float z = (float) (seamPos(kk) - dist);
            decal(c, roadFar + 0.35f, roadNear - 0.35f, z, z + 0.16f, seam);
        }
        // patches of older and newer tarmac: the light ones sliding past read as dust on the road (2.38, the owner:
        // "The dust feature is still not working" over a mosque photo, where no sand or spray is drawn), so the dust
        // switch takes them off too
        float gap = 21f;
        k0 = (long) Math.floor((dist + zmin(110f, 30f)) / gap); k1 = (long) Math.ceil((dist + zmax(110f, 30f)) / gap);
        if (!dustOn) k1 = k0 - 1;
        for (long kk = k0; kk <= k1; kk++) {
            int k = (int) kk;
            if (rnd(k, 81) > 0.45f) continue;
            float z = (float) (kk * gap + rnd(k, 82) * 8 - dist), len = 1.8f + rnd(k, 83) * 4.5f;
            boolean near = rnd(k, 84) < 0.5f;
            float x0 = near ? lane + 0.5f + rnd(k, 85) * 1.2f : roadFar + 0.6f + rnd(k, 85) * 1.2f, wd = 1.2f + rnd(k, 86) * 1.4f;
            int col = rnd(k, 87) < 0.6f ? (dark ? 0x30000000 : 0x2B000000) : (dark ? 0x12FFFFFF : 0x1CFFFFFF);
            decal(c, x0, Math.min(x0 + wd, roadNear - 0.5f), z, z + len, col);
        }
        // the world's own marks on the road
        switch (world) {
            case METRO: {                                                   // zebra crossings
                gap = 120f;
                k0 = (long) Math.floor((dist + zmin(120f, 30f)) / gap); k1 = (long) Math.ceil((dist + zmax(120f, 30f)) / gap);
                int zc = dark ? 0xB0C8CCD4 : 0xE6FFFFFF;
                for (long kk = k0; kk <= k1; kk++) {
                    float z = (float) (kk * gap + 40 - dist);
                    for (float x = roadFar + 0.5f; x < roadNear - 0.6f; x += 1.0f) decal(c, x, x + 0.5f, z, z + 3.6f, zc);
                    decal(c, roadFar + 0.4f, roadNear - 0.4f, z - 1.6f, z - 1.25f, zc);       // the stop line
                }
                break;
            }
            case DUNES: case KARAKORAM: {                                   // sand or grit blown across the road
                if (!dustOn) break;
                gap = 7f;
                int sc = world == DUNES ? (dark ? 0x50786250 : 0x8CEBCB96) : (dark ? 0x40685C4E : 0x66CDB894);
                k0 = (long) Math.floor((dist + zmin(90f, 30f)) / gap); k1 = (long) Math.ceil((dist + zmax(90f, 30f)) / gap);
                for (long kk = k0; kk <= k1; kk++) {
                    int k = (int) kk;
                    if (rnd(k, 91) > 0.5f) continue;
                    float z = (float) (kk * gap + rnd(k, 92) * 4 - dist), wd = 1.5f + rnd(k, 93) * 3.5f;
                    boolean fromFar = rnd(k, 94) < 0.6f;
                    float x0 = fromFar ? roadFar + 0.2f : roadNear - 0.2f - wd;
                    decal(c, x0, x0 + wd, z, z + 0.4f + rnd(k, 95) * 1.4f, sc);
                }
                break;
            }
            case ALPINE: {                                                  // packed snow along the edges
                gap = 6f;
                int sc = dark ? 0x80B8C4DA : 0xB4FFFFFF;
                k0 = (long) Math.floor((dist + zmin(90f, 30f)) / gap); k1 = (long) Math.ceil((dist + zmax(90f, 30f)) / gap);
                for (long kk = k0; kk <= k1; kk++) {
                    int k = (int) kk;
                    if (rnd(k, 96) > 0.6f) continue;
                    float z = (float) (kk * gap + rnd(k, 97) * 3 - dist), wd = 0.5f + rnd(k, 98) * 1.3f;
                    boolean far = rnd(k, 99) < 0.5f;
                    float x0 = far ? roadFar + 0.15f : roadNear - 0.15f - wd;
                    decal(c, x0, x0 + wd, z, z + 1f + rnd(k, 100) * 3f, sc);
                }
                break;
            }
            case MONSOON: {                                                 // puddles that hold the sky
                gap = 9f;
                int pc = dark ? 0x40566070 : 0x5CC8D2DE;
                k0 = (long) Math.floor((dist + zmin(90f, 30f)) / gap); k1 = (long) Math.ceil((dist + zmax(90f, 30f)) / gap);
                for (long kk = k0; kk <= k1; kk++) {
                    int k = (int) kk;
                    if (rnd(k, 101) > 0.55f) continue;
                    float z = (float) (kk * gap + rnd(k, 102) * 5 - dist), wd = 0.8f + rnd(k, 103) * 1.8f;
                    float x0 = roadFar + 0.4f + rnd(k, 104) * (roadNear - roadFar - 1.2f - wd);
                    decal(c, x0, x0 + wd, z, z + 1.2f + rnd(k, 105) * 2.5f, pc);
                }
                break;
            }
            case SAKURA:
            case CHERRY: {                                                  // fallen petals along the edges
                gap = 1.3f;
                int pc = dark ? 0x90A06A8A : 0xD0FFC6DA;
                k0 = (long) Math.floor((dist + zmin(50f, 20f)) / gap); k1 = (long) Math.ceil((dist + zmax(50f, 20f)) / gap);
                for (long kk = k0; kk <= k1; kk++) {
                    int k = (int) kk;
                    float z = (float) (kk * gap + rnd(k, 106) * gap - dist);
                    boolean far = rnd(k, 107) < 0.5f;
                    float x0 = far ? roadFar + 0.1f + rnd(k, 108) * 1.4f : roadNear - 0.2f - rnd(k, 108) * 1.4f;
                    decal(c, x0, x0 + 0.16f, z, z + 0.12f, pc);
                }
                break;
            }
        }
        // road studs between the dashes and along both edges: they catch the headlights at night
        gap = 9f;
        k0 = (long) Math.floor((dist + zmin(70f, 30f)) / gap); k1 = (long) Math.ceil((dist + zmax(70f, 30f)) / gap);
        float den = getResources().getDisplayMetrics().density;
        for (long kk = k0; kk <= k1; kk++) {
            float z = (float) (kk * gap + 6.2f - dist);
            for (int j = world == SUNSET ? 1 : 0; j < 3; j++) {         // Sunset: no centre line, only the edges
                float x = j == 0 ? lane : j == 1 ? roadFar + 0.33f : roadNear - 0.33f;
                if (!pt(x, 0.01f, z)) continue;
                if (psx < -10 || psx > w + 10 || psy > h + 10) continue;
                float r = Math.min(3.2f * den, Math.max(0.8f * den, 0.075f * pk));    // a stud by the camera stays a stud
                if (dark) {
                    int col = j == 0 ? 0xFFF4F7FF : j == 1 ? 0xFFFF4A3A : 0xFFFFB02E;
                    glowP.setColorFilter(tint(col));
                    glowP.setAlpha(z > -3f ? 230 : 120);
                    float g = r * 3.2f;
                    rf.set(psx - g, psy - g * 0.5f, psx + g, psy + g * 0.5f);
                    c.drawBitmap(glow, null, rf, glowP);
                } else {
                    fill(j == 0 ? 0xFFE9EDF2 : j == 1 ? 0xFFD8473A : 0xFFE8A030);
                    rf.set(psx - r, psy - r * 0.45f, psx + r, psy + r * 0.45f);
                    c.drawOval(rf, p);
                }
            }
        }
    }

    /** The verges: tufts of grass, stones, flowers, petals or paving joints, close enough to rush past. */
    private void drawVerge(Canvas c) {
        if (world == NEON || photoKey != null) return;   // drawn tufts look cartoonish beside a real photo (2.21)
        float den = getResources().getDisplayMetrics().density;
        int blade, blade2, stone, bloom;
        float tufts, stones;                                               // shares of each kind; the rest are blooms
        switch (world) {
            case COAST:     blade = dark ? 0xFF4C4A30 : 0xFF8E8A48; blade2 = dark ? 0xFF3A3A26 : 0xFF6F6D36; stone = dark ? 0xFF55524A : 0xFFC9B48A; bloom = dark ? 0xFF8A8A88 : 0xFFFFFFFF; tufts = 0.55f; stones = 0.85f; break;
            case DUNES:     blade = dark ? 0xFF4A3C2E : 0xFFB08850; blade2 = dark ? 0xFF3C3026 : 0xFF8E6A3A; stone = rock; bloom = dark ? 0xFF5A4A40 : 0xFFC98A5A; tufts = 0.35f; stones = 0.9f; break;
            case ALPINE:    blade = dark ? 0xFF2A2622 : 0xFF5A4A3C; blade2 = dark ? 0xFF1E1C1A : 0xFF3C322A; stone = dark ? 0xFF4A505C : 0xFF7C838E; bloom = dark ? 0xFFA9B4C8 : 0xFFDCE4EE; tufts = 0.3f; stones = 0.7f; break;
            case KARAKORAM: blade = dark ? 0xFF3E3A28 : 0xFF9C8A5A; blade2 = dark ? 0xFF302C20 : 0xFF7A6A44; stone = dark ? 0xFF4A423A : 0xFF8E7C66; bloom = dark ? 0xFF5A5048 : 0xFFB7A48A; tufts = 0.35f; stones = 0.9f; break;
            case METRO:     blade = dark ? 0xFF2A2A33 : 0xFF7E838C; blade2 = blade; stone = blade; bloom = blade; tufts = 0f; stones = 0f; break;
            default:        blade = leafLo; blade2 = leaf; stone = dark ? 0xFF3A3E44 : 0xFFB4B2AA;
                            bloom = world == SAKURA || world == CHERRY ? (dark ? 0xFF9A6A88 : 0xFFFFC2D8)
                                    : world == SUNFLOWER ? (dark ? 0xFF9A8530 : 0xFFFFD02A) : dark ? 0xFF8A8A70 : 0xFFFFF6C8;
                            tufts = world == SUNFLOWER ? 0.6f : 0.72f; stones = world == SUNFLOWER ? 0.68f : 0.84f; break;
        }
        if (world == METRO) {                                              // paving joints on both pavements
            int n = 0;
            float gap = 1.6f;
            long k0 = (long) Math.floor((dist + zmin(60f, 16f)) / gap), k1 = (long) Math.ceil((dist + zmax(60f, 16f)) / gap);
            for (long kk = k0; kk <= k1 && n + 8 <= lineBuf.length; kk++) {
                float z = (float) (kk * gap - dist);
                for (int sd = 0; sd < 2; sd++) {
                    float xa = sd == 0 ? roadFar - 0.95f : roadNear + 0.95f, xb = sd == 0 ? roadFar - 5.5f : roadNear + 4.5f;
                    if (!pt(xa, 0, z)) continue;
                    float ax = psx, ay = psy;
                    if (!pt(xb, 0, z)) continue;
                    lineBuf[n++] = ax; lineBuf[n++] = ay; lineBuf[n++] = psx; lineBuf[n++] = psy;
                }
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.2f * den);
            p.setColor(dark ? 0x40000000 : 0x38000000);
            c.drawLines(lineBuf, 0, n, p);
            p.setStyle(Paint.Style.FILL);
            return;
        }
        int nNear = 0, nFar = lineBuf.length;                              // near blades fill from the front, far ones from the back
        float gap = 0.75f;
        long k0 = (long) Math.floor((dist + zmin(70f, 16f)) / gap), k1 = (long) Math.ceil((dist + zmax(70f, 16f)) / gap);
        p.setStyle(Paint.Style.FILL);
        for (int sd = 0; sd < 2; sd++) {
            float xa = sd == 0 ? roadFar - 1.1f : roadNear + 0.95f, xb = sd == 0 ? roadFar - 8.5f : roadNear + 3.4f;
            int salt = 300 + sd * 17 + world * 5;
            for (long kk = k0; kk <= k1; kk++) {
                int k = (int) kk;
                float z = (float) (kk * gap + rnd(k, salt) * gap - dist);
                float x = xa + (xb - xa) * rnd(k, salt + 1);
                if (sd == 0 && sideA != 0f && x < sideA + 0.6f) continue;     // not on the water
                if (world == ALPINE && (sd == 0 ? x > roadFar - 1.7f : x < roadNear + 1.8f)) continue;
                if (!pt(x, 0, z)) continue;
                if (psx < -30 || psx > w + 30 || psy > h + 30 || psy < horizon) continue;
                float hgt = 0.24f * pk * (0.7f + 0.6f * rnd(k, salt + 3));
                if (hgt < 1.6f) continue;
                float r = rnd(k, salt + 2);
                if (r < tufts) {
                    float spd = 0.09f * pk;
                    boolean big = pk > 60f;
                    if (big ? nNear + 12 > nFar - 12 : nFar - 12 < nNear + 12) continue;
                    float[] b = lineBuf;
                    if (big) {
                        b[nNear++] = psx; b[nNear++] = psy; b[nNear++] = psx - spd; b[nNear++] = psy - hgt * 0.8f;
                        b[nNear++] = psx; b[nNear++] = psy; b[nNear++] = psx + spd * 0.2f; b[nNear++] = psy - hgt;
                        b[nNear++] = psx; b[nNear++] = psy; b[nNear++] = psx + spd; b[nNear++] = psy - hgt * 0.75f;
                    } else {
                        b[--nFar] = psy - hgt * 0.8f; b[--nFar] = psx - spd; b[--nFar] = psy; b[--nFar] = psx;
                        b[--nFar] = psy - hgt; b[--nFar] = psx + spd * 0.2f; b[--nFar] = psy; b[--nFar] = psx;
                        b[--nFar] = psy - hgt * 0.75f; b[--nFar] = psx + spd; b[--nFar] = psy; b[--nFar] = psx;
                    }
                } else if (r < stones) {
                    float sr = 0.07f * pk * (0.6f + rnd(k, salt + 4));
                    fill(stone);
                    rf.set(psx - sr, psy - sr * 0.55f, psx + sr, psy + sr * 0.2f);
                    c.drawOval(rf, p);
                } else {
                    float br = Math.max(1f, 0.045f * pk);
                    fill(bloom);
                    c.drawCircle(psx, psy - hgt * 0.5f, br, p);
                }
            }
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setColor(blade2);
        p.setStrokeWidth(1.1f * den);
        if (nFar < lineBuf.length) c.drawLines(lineBuf, nFar, lineBuf.length - nFar, p);
        p.setColor(blade);
        p.setStrokeWidth(2f * den);
        if (nNear > 0) c.drawLines(lineBuf, 0, nNear, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
    }

    private static boolean castsShadow(int t) {
        return t == T_ROUND || t == T_JACARANDA || t == T_PINE || t == T_POPLAR || t == T_PALM || t == T_CHERRY || t == T_BUILDING || t == T_CACTUS
                || t == T_EUCALYPTUS || t == T_KIKAR;
    }

    /**
     * Shadows of the trees and buildings beside the road, which lie across it in a low sun (only on the ground: they
     * run past with it). The ones that reach the car darken it as it drives through; at night a street lamp
     * overhead lights it up instead.
     */
    private void drawShadows(Canvas c, boolean light) {
        float goal = 1f, warm = 0f;
        boolean sunny = sun && !dark && world != NEON && world != SUNSET;    // Sunset: the sun is ahead, shadows run along the verges
        boolean lit = lampsLit && (dark || lampsDay || world == MONSOON);
        final float DX = 0.86f, DZ = 0.5f;                               // the direction shadows fall: across the road, towards the camera
        int col = world == METRO ? 0x4A101828 : 0x48142218;
        for (int n = 0; n < oN; n++) {
            int i = oOrder[n], t = oType[i];
            if (lit && t == T_LAMP) {
                float dz = oWZ[i];
                warm = Math.max(warm, (float) Math.exp(-dz * dz / 22f));
                continue;
            }
            if (!sunny || !castsShadow(t) || oWX[i] > roadFar || Math.abs(oWZ[i]) > 90f) continue;
            float ht = oH[i], x = oWX[i], z = oWZ[i];
            float cov = 0f;
            if (t == T_BUILDING) {
                float L = Math.min(ht * 1.4f, 40f), gap = layers[oL[i]].gap;
                float depthAlong = gap * (0.72f + ((oSeed[i] >>> 2) & 7) * 0.03f), z0 = z - depthAlong;
                inX[0] = x; inZ[0] = z0; inX[1] = x; inZ[1] = z;
                inX[2] = x + DX * L; inZ[2] = z + DZ * L; inX[3] = x + DX * L; inZ[3] = z0 + DZ * L;
                inY[0] = inY[1] = inY[2] = inY[3] = 0.005f;
                if (light && poly(4)) { fill(col); c.drawPath(path, p); }
                if (0f > x && 0f < x + DX * L) {
                    float shift = (0f - x) / DX * DZ;
                    for (float zc = -1.2f; zc <= 1.21f; zc += 1.2f) {
                        float lo = z0 + shift, hi = z + shift;
                        cov += Math.max(0f, Math.min(1f, Math.min(zc - lo, hi - zc) / 0.8f + 0.5f)) / 3f;
                    }
                }
            } else {
                float L = ht * 2f, ex = x + DX * L * 0.62f, ez = z + DZ * L * 0.62f;   // a low sun: long shadows
                float a = L * 0.36f, b = ht * (t == T_POPLAR ? 0.13f : t == T_PINE ? 0.2f : t == T_PALM ? 0.22f : t == T_CACTUS ? 0.12f : 0.3f);
                if (light) {
                    for (int j = 0; j < 8; j++) {
                        double an = j * Math.PI / 4;
                        float u = (float) Math.cos(an) * a, v = (float) Math.sin(an) * b;
                        inX[j] = ex + u * DX - v * DZ; inZ[j] = ez + u * DZ + v * DX; inY[j] = 0.005f;
                    }
                    if (poly(8)) { fill(col); c.drawPath(path, p); }
                    // the trunk's shadow, from its foot to the crown's
                    float tw = Math.max(0.12f, ht * 0.02f), tx = ex - DX * a, tz = ez - DZ * a;
                    inX[0] = x - DZ * tw; inZ[0] = z + DX * tw; inX[1] = x + DZ * tw; inZ[1] = z - DX * tw;
                    inX[2] = tx + DZ * tw; inZ[2] = tz - DX * tw; inX[3] = tx - DZ * tw; inZ[3] = tz + DX * tw;
                    inY[0] = inY[1] = inY[2] = inY[3] = 0.005f;
                    if (poly(4)) c.drawPath(path, p);
                }
                for (float zc = -1.2f; zc <= 1.21f; zc += 1.2f) {
                    float dx = -ex, dz = zc - ez, u = dx * DX + dz * DZ, v = -dx * DZ + dz * DX;
                    float q = (u * u) / (a * a) + (v * v) / (b * b);
                    cov += Math.max(0f, Math.min(1f, (1f - q) * 2.5f)) / 3f;
                }
            }
            goal = Math.min(goal, 1f - 0.4f * Math.min(1f, cov));
        }
        if (world == SUNSET && !dark) { goal = Math.min(goal, 0.9f); warm = Math.max(warm, 0.55f); }   // golden-hour light on the car
        shadeGoal = goal;
        warmGoal = warm;
    }

    private void stepSpray(float dt) {
        if (sprayColor == 0 || !dustOn || !carOn) { sN = 0; return; }
        int j = 0;
        float drag = Math.min(1f, dt * (world == MONSOON ? 3f : 1.8f)), grav = world == MONSOON ? -6f : world == ALPINE ? -2.5f : -0.9f;
        for (int i = 0; i < sN; i++) {
            float age = sAge[i] + dt;
            if (age >= sLife[i]) continue;
            float vz = sVZ[i] + (-vel - sVZ[i]) * drag, vx = sVX[i] * (1f - drag * 0.5f), vy = sVY[i] + grav * dt;
            sX[j] = sX[i] + vx * dt; sY[j] = Math.max(0.03f, sY[i] + vy * dt); sZ[j] = sZ[i] + vz * dt;
            sVX[j] = vx; sVY[j] = vy; sVZ[j] = vz; sAge[j] = age; sLife[j] = sLife[i];
            j++;
        }
        sN = j;
        float spd = Math.abs(vel);
        if (spd < 1.5f || isReversingShown()) { sEmit = 0; return; }
        sEmit += dt * Math.min(world == MONSOON ? 80f : 60f, spd * 4f);
        while (sEmit >= 1f && sN < MAXS) {
            sEmit -= 1f;
            int i = sN++;
            boolean nearWheel = Math.random() < 0.72;
            sX[i] = nearWheel ? 0.8f : -0.8f; sY[i] = 0.06f; sZ[i] = -1.5f;
            sVX[i] = (nearWheel ? 0.5f : -0.5f) + ((float) Math.random() - 0.5f) * 0.9f;
            sVY[i] = 0.4f + (float) Math.random() * (world == MONSOON ? 1.8f : 1.1f);
            sVZ[i] = -vel * (0.3f + 0.35f * (float) Math.random());
            sAge[i] = 0f;
            sLife[i] = 0.5f + (float) Math.random() * (world == MONSOON ? 0.5f : 1.0f);
        }
        if (sEmit > 1f) sEmit = 1f;
    }

    private void drawSpray(Canvas c) {
        if (sN == 0) return;
        glowP.setColorFilter(tint(sprayColor));
        float strength = Math.min(1f, Math.abs(vel) / 10f), top = world == ALPINE ? 210 : world == MONSOON ? 170 : 150;
        for (int i = 0; i < sN; i++) {
            if (!pt(sX[i], sY[i], sZ[i])) continue;
            float t = sAge[i] / sLife[i];
            float rad = (0.16f + t * (world == MONSOON ? 0.8f : 1.3f)) * pk;
            int a = Math.round(top * (1f - t) * (1f - t * 0.3f) * strength);
            if (a < 4) continue;
            glowP.setAlpha(a);
            rf.set(psx - rad, psy - rad * 0.75f, psx + rad, psy + rad * 0.75f);
            c.drawBitmap(glow, null, rf, glowP);
        }
    }

    /**
     * A soft fade behind the clock, where it sits straight on the moving world (the other controls are on glass).
     * Kept to that corner: every full-screen layer costs the unit's small graphics chip a whole screen of pixels.
     */
    private void drawScrims(Canvas c) {
        float den = getResources().getDisplayMetrics().density;
        if (scrimTop == null || scrimTopH != 190 * den) {
            scrimTopH = 190 * den; scrimBottomH = 560 * den;           // height, width
            int a = dark ? Color.argb(185, 3, 5, 12) : Color.argb(200, 250, 252, 255);
            scrimTop = new RadialGradient(0, 0, scrimBottomH, new int[]{a, (a & 0x00FFFFFF) | ((Color.alpha(a) * 6 / 10) << 24), a & 0x00FFFFFF},
                    new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            android.graphics.Matrix m = new android.graphics.Matrix();
            m.setScale(1f, scrimTopH / scrimBottomH);                    // an ellipse: wide and shallow
            scrimTop.setLocalMatrix(m);
        }
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFFFFFFFF);
        p.setShader(scrimTop);
        c.drawRect(0, 0, scrimBottomH, scrimTopH, p);
        p.setShader(null);
    }

    /** The lane line dashes, smeared by their speed like everything else on the road. */
    private void drawMarkings(Canvas c) {
        if (world == SUNSET) return;                                    // a narrow mountain road: no lane line
        float gap = 9f, len = 3.5f;
        double start = Math.floor((dist + zmin(700f, 45f)) / gap) * gap;
        for (double a = start; a < dist + zmax(700f, 45f); a += gap) {
            float z0 = (float) (a - dist);
            decal(c, lane - 0.09f, lane + 0.09f, z0, z0 + len, dash);
            if (lane2 == lane2) decal(c, lane2 - 0.07f, lane2 + 0.07f, z0 + 4.5f, z0 + 4.5f + len, dash);   // between our two lanes (not NaN)
        }
        if (wet) {                                                      // splashes on the wet road
            for (int i = 0; i < 18; i++) {
                float ph = (time * 1.7f + rnd(i, 9)) % 1f;
                int k = i + 18 * (int) (time * 1.7f + rnd(i, 9));
                float x = roadFar + 0.5f + rnd(k, 1) * (roadNear - roadFar - 1f), z = zmin(52f, 8f) + rnd(k, 2) * (zmax(52f, 8f) - zmin(52f, 8f));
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
        double start = Math.floor((dist + zmin(400f, 40f)) / gap) * gap;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.6f);
        p.setColor(accent2);
        for (double a = start; a < dist + zmax(400f, 40f); a += gap) {
            float z = (float) (a - dist);
            for (int s = 0; s < 2; s++) {
                float xa = s == 0 ? -60f : roadNear + 1f, xb = s == 0 ? roadFar - 1f : 30f;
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
            // 2.19: things further off than this are a few pixels tall and cost as much to draw as near ones; the valley's
            // painted slopes (Sunset) and the landmark and skyline (boulevards) carry the distance
            reach = Math.min(reach, photoKey != null ? 170f : world == SUNSET ? 240f : boulevard ? 260f : 380f);
            if (L.type == T_SUNFLOWER) reach = Math.min(reach, li == 0 || li == 3 ? 80f : 60f);     // beyond, the still fields carry on (drawSunflowerFields)
            long k0 = (long) Math.ceil((dist + zmin(reach, 60f)) / L.gap), k1 = (long) Math.floor((dist + zmax(reach, 60f)) / L.gap);
            for (long kk = k0; kk <= k1 && oN < MAXO; kk++) {
                int k = (int) kk, salt = li * 101 + world * 7;
                if (L.chance < 1f && rnd(k, salt) > L.chance) continue;
                float a = (float) (kk * L.gap + (L.type == T_POLE || L.type == T_LAMP || L.type == T_POST ? 0 : (rnd(k, salt + 1) - 0.5f) * L.gap * 0.8f));
                float z = (float) (a - dist);
                float x = L.x0 + (L.x1 - L.x0) * rnd(k, salt + 2);
                if (x > 0f) x += nearShift;
                // things on the near side of the road only once they are behind the car (they would stand in front of it)
                if (pose == POSE_FRONT && CX > 0f && x > roadNear && z > -6f) continue;
                if (L.type == T_GLINT) {
                    if (world == KARAKORAM) { z = (float) ((a + time * 2.2f) % (L.gap * 4000) - dist); }
                }
                if (!pt(x, 0, z)) continue;
                if (psx < -400 || psx > w + 400 || psy < horizon - 5) continue;
                float ht = L.h0 + (L.h1 - L.h0) * rnd(k, salt + 3);
                if (L.type != T_GLINT && pk * Math.max(ht, 1f) < 2.5f) continue;
                // so close it would only be a wall at the edge: not drawn, but its shadow still lies on the road
                boolean wall = pk * ht > h * (L.type == T_BUILDING ? 1.1f : 0.8f);
                if ((pose != POSE_FRONT || CX < 0f) && (x > roadNear - 0.3f || x < roadFar + 0.3f) && pdepth < carDepth
                        && psx + pk * ht * 0.5f > carBox.left
                        && psx - pk * ht * 0.5f < carBox.right && psy > carBox.top && psy - pk * ht < carBox.bottom) wall = true;
                if (wall && !castsShadow(L.type)) continue;
                int i = oN++;
                oHide[i] = wall;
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
            // 2.26: its middle, or else either end of it (a passing vehicle half beside the camera still shows its far
            // end), and left out only when the whole of it is off one side of the screen
            boolean in = false;
            float bx0 = Float.NaN, bx1 = Float.NaN, dd = 0, sx = 0, sy = 0, sk = 0;
            for (int e = 0; e < 3; e++) {
                float ze = e == 0 ? z : z + (e == 1 ? -5.5f : 5.5f);
                if (!pt(tLane[t], 0, ze)) continue;
                if (e == 0 || !in) { dd = pdepth; sx = psx; sy = psy; sk = pk; in = true; }
                bx0 = Float.isNaN(bx0) ? psx : Math.min(bx0, psx);
                bx1 = Float.isNaN(bx1) ? psx : Math.max(bx1, psx);
            }
            if (!in || bx1 < -400 || bx0 > w + 400) continue;
            pdepth = dd; psx = sx; psy = sy; pk = sk;
            int i = oN++;
            oDepth[i] = pdepth; oX[i] = psx; oY[i] = psy; oK[i] = pk; oType[i] = T_VEHICLE; oKey[i] = t; oOrder[i] = i; oHide[i] = false;
        }
        // far to near
        for (int i = 1; i < oN; i++) {
            int v = oOrder[i]; float d = oDepth[v]; int j = i - 1;
            while (j >= 0 && oDepth[oOrder[j]] < d) { oOrder[j + 1] = oOrder[j]; j--; }
            oOrder[j + 1] = v;
        }
    }
    private final float[] oH = new float[MAXO];
    private final boolean[] oHide = new boolean[MAXO];
    private final int[] oL = new int[MAXO], oKey = new int[MAXO];

    private void drawObjects(Canvas c) {
        boolean hazed = false;
        for (int n = 0; n < oN; n++) {
            int i = oOrder[n];
            if (!hazed && oDepth[i] < 45f) { if (photoKey == null) drawHaze(c); hazed = true; }
            if (oHide[i]) continue;
            float x = oX[i], y = oY[i], k = oK[i], ht = oH[i];
            int s = oSeed[i];
            switch (oType[i]) {
                case T_ROUND: tree(c, x, y, k, ht, s, leaf, leafHi, leafLo); break;
                case T_CHERRY:
                    if (world == CHERRY) blossom(c, x, y, k, ht, s);                       // cherry (2.25)
                    else tree(c, x, y, k, ht, s, dark ? 0xFF6B4A5C : 0xFFF6D9E1, dark ? 0xFF8A6478 : 0xFFFFF4F6, dark ? 0xFF51384A : 0xFFE6B5C4);   // apricot blossom
                    break;
                case T_SUNFLOWER: sunflowers(c, x, y, k, ht, s); break;
                case T_PINE: pine(c, x, y, k, ht, s); break;
                case T_POPLAR: poplar(c, x, y, k, ht, s); break;
                case T_PALM: palm(c, x, y, k, ht, s, false); break;
                case T_NEONPALM: palm(c, x, y, k, ht, s, true); break;
                case T_CACTUS: cactus(c, x, y, k, ht, s); break;
                case T_BUSH: bush(c, x, y, k, ht, s); break;
                case T_ROCK: rock(c, x, y, k, ht, s); break;
                case T_BOULDER: boulder(c, x, y, k, ht, s); break;
                case T_JACARANDA: tree(c, x, y, k, ht, s, dark ? 0xFF4E3A6E : 0xFFA77BD6, dark ? 0xFF6A5290 : 0xFFC9A6EE, dark ? 0xFF3A2A54 : 0xFF8A5FBF); break;
                case T_POST: post(c, x, y, k); break;
                case T_POLE: pole(c, i, x, y, k, ht); break;
                case T_LAMP: lamp(c, i, x, y, k, ht); break;
                case T_BUILDING: building(c, i, ht, s); break;
                case T_HOUSE: house(c, i, ht, s); break;
                case T_GLINT: glint(c, x, y, k, s); break;
                case T_SIGN: sign(c, x, y, k, ht); break;
                case T_EUCALYPTUS: eucalyptus(c, x, y, k, ht, s); break;
                case T_KIKAR: kikar(c, x, y, k, ht, s); break;
                case T_CAMEL: camel(c, x, y, k, ht, s); break;
                case T_HUT: hut(c, x, y, k, ht, s); break;
                case T_MESA: mesa(c, x, y, k, ht, s); break;
                case T_KMSTONE: kmstone(c, x, y, k); break;
                case T_VEHICLE: {
                    int t = oKey[i]; float vz = (float) (tA[t] - dist), fa = trafficFade(t, vz);
                    vSame = tSame[t];
                    if (fa <= 0f) break;
                    if (tKind[t] >= PHOTO_KIND) { photoVehicle(c, t, tLane[t], vz, tKind[t] - PHOTO_KIND, fa); break; }
                    int sv = fa < 1f ? c.saveLayerAlpha(null, Math.round(255 * fa)) : -1;
                    vehicle(c, tLane[t], vz, tKind[t], tSeed[t]);
                    if (sv >= 0) c.restoreToCount(sv);
                    break;
                }
            }
        }
        if (!hazed && photoKey == null) drawHaze(c);
    }

    /** The air between here and the distance: a band of the sky's own colour over the far things, thickest at the horizon. */
    private void drawHaze(Canvas c) {
        if (hazePaint == null || hazeFor != horizon) {
            hazeFor = horizon;
            int hz = (skyBot & 0x00FFFFFF) | ((dark ? 0x38 : 0x60) << 24);
            hazePaint = new Paint();
            hazePaint.setShader(new LinearGradient(0, horizon * 0.45f, 0, horizon + horizon * 0.22f,
                    new int[]{hz & 0x00FFFFFF, hz, hz & 0x00FFFFFF}, new float[]{0f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        }
        c.drawRect(0, horizon * 0.45f, w, horizon + horizon * 0.22f, hazePaint);
    }
    private Paint hazePaint;
    private float hazeFor = -1;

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

    /** A cherry tree in full blossom (2.25): a dark trunk forking into branches under a wide crown of soft lobes. */
    private void blossom(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k, R = H * 0.33f;
        int col = dark ? 0xFF74506A : 0xFFF6C9D9, hi = dark ? 0xFF8E6A84 : 0xFFFFE8F0, lo = dark ? 0xFF4E3448 : 0xFFE8A6C0;
        if (H < 16f) {
            fill(lo); c.drawCircle(x, y - H * 0.6f, R, p);
            fill(col); c.drawCircle(x - R * 0.2f, y - H * 0.68f, R * 0.74f, p);
            return;
        }
        float cy = y - H * 0.66f, wide = 1.15f + ((s >>> 5) & 7) * 0.03f;
        fill(trunk);                                                    // the trunk, forking into the crown
        c.drawRect(x - H * 0.035f, y - H * 0.4f, x + H * 0.035f, y, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, H * 0.032f)); p.setStrokeCap(Paint.Cap.ROUND); p.setColor(trunk);
        c.drawLine(x, y - H * 0.38f, x - R * 0.8f, cy + R * 0.2f, p);
        c.drawLine(x, y - H * 0.4f, x + R * 0.7f, cy + R * 0.1f, p);
        p.setStrokeCap(Paint.Cap.BUTT); p.setStyle(Paint.Style.FILL);
        // the crown: an underside in shadow, a body of lobes round an ellipse, a few lit lobes on top
        fill(lo);
        rf.set(x - R * wide, cy - R * 0.35f, x + R * wide, cy + R * 0.55f);
        c.drawOval(rf, p);
        fill(col);
        for (int i = 0; i < (H > 40f ? 7 : 0); i++) {
            float a = (float) (Math.PI * (1.05 + i * 0.15)), jr = 0.38f + (hash(s, i) & 7) * 0.012f;
            c.drawCircle(x + (float) Math.cos(a) * R * wide * 0.72f, cy + (float) Math.sin(a) * R * 0.55f, R * jr, p);
        }
        rf.set(x - R * wide * 0.85f, cy - R * 0.55f, x + R * wide * 0.85f, cy + R * 0.3f);
        c.drawOval(rf, p);
        fill(hi);
        for (int i = 0; i < 3; i++) {
            float a = (float) (Math.PI * (1.25 + i * 0.25));
            c.drawCircle(x + (float) Math.cos(a) * R * wide * 0.55f, cy - R * 0.2f + (float) Math.sin(a) * R * 0.45f, R * 0.2f, p);
        }
    }

    private Bitmap headBmp;                 // a sunflower head, drawn once (a path drawn at every size is slow to draw)
    private boolean headDark;
    private final Paint sfPaint = new Paint(Paint.FILTER_BITMAP_FLAG);

    private Bitmap sunflowerHead() {
        if (headBmp != null && headDark == dark) return headBmp;
        int n = 96;
        Bitmap b = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint q = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path star = new Path();
        for (int i = 0; i < 28; i++) {
            double a = i * Math.PI / 14; float r = i % 2 == 0 ? 1f : 0.6f;
            if (i == 0) star.moveTo(r, 0); else star.lineTo((float) Math.cos(a) * r, (float) Math.sin(a) * r);
        }
        star.close();
        c.translate(n / 2f, n / 2f);
        c.save();
        c.scale(n * 0.5f, n * 0.47f);
        q.setColor(dark ? 0xFF6E5A1A : 0xFFE09A12); c.drawPath(star, q);
        c.rotate(6.4f); c.scale(0.93f, 0.93f);
        q.setColor(dark ? 0xFF9C8228 : 0xFFF8C81C); c.drawPath(star, q);
        c.restore();
        q.setColor(dark ? 0xFF241A10 : 0xFF5A3816); c.drawCircle(n * 0.02f, n * 0.015f, n * 0.22f, q);
        q.setColor(dark ? 0xFF3A2A18 : 0xFF7A5222); c.drawCircle(-n * 0.04f, -n * 0.04f, n * 0.1f, q);
        if (headBmp != null) headBmp.recycle();
        headBmp = b; headDark = dark;
        return b;
    }

    /** A clump of two or three sunflowers (2.25): stems, two leaves each, a ring of yellow petals round a dark seed disc. */
    private void sunflowers(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k;
        int head = dark ? 0xFF9C8228 : 0xFFF8C81C, headLo = dark ? 0xFF6E5A1A : 0xFFE09A12, disc = dark ? 0xFF241A10 : 0xFF5A3816;
        if (H < 14f) {                                                  // far: a green tuft and a yellow dot or two
            fill(leafLo); rf.set(x - H * 0.42f, y - H * 0.62f, x + H * 0.42f, y + H * 0.02f); c.drawOval(rf, p);
            fill(head);
            float r0 = Math.max(0.8f, H * 0.13f);
            c.drawCircle(x - H * 0.14f, y - H * 0.78f, r0, p);
            if (H > 6f) c.drawCircle(x + H * 0.16f, y - H * 0.84f, r0, p);
            return;
        }
        fill(leafLo);                                                   // the leaves of the clump, a mass to the ground
        rf.set(x - H * 0.46f, y - H * 0.64f, x + H * 0.46f, y + H * 0.03f); c.drawOval(rf, p);
        fill(leaf);
        rf.set(x - H * 0.38f, y - H * 0.7f, x + H * 0.32f, y - H * 0.24f); c.drawOval(rf, p);
        int n = H < 30f ? 2 : 3;
        for (int j = 0; j < n; j++) {
            int sj = hash(s, j + 11);
            float dx = (j - (n - 1) / 2f) * H * 0.24f + ((sj & 15) / 15f - 0.5f) * H * 0.1f;
            float hh = H * (0.76f + ((sj >>> 4) & 7) * 0.035f), sx = x + dx, top = y - hh;
            float sw = Math.max(0.8f, H * 0.022f);
            fill(leafLo);
            c.drawRect(sx - sw, top, sx + sw, y, p);                      // the stem
            if (H > 50f) {                                              // near: a leaf either side of the stem
                fill(leaf);
                rf.set(sx - H * 0.17f, y - hh * 0.58f - H * 0.045f, sx, y - hh * 0.58f + H * 0.045f); c.drawOval(rf, p);
                rf.set(sx, y - hh * 0.36f - H * 0.045f, sx + H * 0.16f, y - hh * 0.36f + H * 0.045f); c.drawOval(rf, p);
            }
            float r = H * (0.11f + ((sj >>> 8) & 3) * 0.008f);
            if (r > 4f) {                                               // near: the ring of petals round the seed disc
                rf.set(sx - r * 1.04f, top - r * 0.96f, sx + r * 1.04f, top + r * 0.96f);
                c.drawBitmap(sunflowerHead(), null, rf, sfPaint);
            } else {
                fill(headLo); c.drawCircle(sx, top + r * 0.1f, r, p);
                fill(head); c.drawCircle(sx, top, r * 0.9f, p);
                fill(disc); c.drawCircle(sx, top, r * 0.42f, p);
            }
        }
    }

    /**
     * The sunflower fields beyond the road (2.25), drawn into the still background: thousands of heads, thinning into a
     * yellow haze towards the horizon. Only from 55 m out, where they move little: nearer ones are the moving rows.
     */
    private void drawSunflowerFields(Canvas c) {
        java.util.Random r = new java.util.Random(4242L + (dark ? 1 : 0));
        int head = dark ? 0xFF7A6A26 : 0xFFF4C21E, shade = dark ? 0xFF3E3A1A : 0xFFB89A1E, disc = dark ? 0xFF221A10 : 0xFF6A4A1C;
        // the field's colour first: yellow bands with green between the rows
        for (int i = 0; i < 12; i++) {
            float x0 = -8f - i * 7f, x1 = x0 - 7f;
            fillGround(c, x1, x0, 40f, -3000f, blend(groundFar, i % 3 == 2 ? groundNear : head, i % 3 == 2 ? 0.35f : 0.22f));
            fillGround(c, -x1, -x0, 40f, -3000f, blend(groundFar, i % 3 == 1 ? groundNear : head, i % 3 == 1 ? 0.35f : 0.22f));
        }
        Paint q = p;
        q.setStyle(Paint.Style.FILL);
        for (int i = 0; i < 5200; i++) {
            float x = (r.nextBoolean() ? -1f : 1f) * (9f + r.nextFloat() * 90f);
            float z = (r.nextFloat() * 2f - 1f) * 700f;
            if (!pt(x, 1.8f, z) || pdepth < 55f) continue;
            if (psx < -4 || psx > w + 4 || psy < horizon) continue;
            float rad = Math.max(0.7f, 0.15f * pk);
            if (rad > 0.9f * w) continue;
            q.setColor(shade); c.drawCircle(psx, psy + rad * 0.5f, rad * 1.05f, q);
            q.setColor(head); c.drawCircle(psx, psy, rad, q);
            if (rad > 2.2f) { q.setColor(disc); c.drawCircle(psx, psy, rad * 0.45f, q); }
        }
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
        boolean pink = world == SAKURA || world == CHERRY;                // azaleas under the blossom
        int col = pink ? (dark ? 0xFF6B4260 : 0xFFF5B7CE) : leaf;
        fill(pink ? col : leafLo);
        c.drawCircle(x + R * 0.5f, y - R * 0.6f, R * 0.75f, p);
        fill(col);
        c.drawCircle(x - R * 0.4f, y - R * 0.7f, R * 0.8f, p);
        fill(pink ? (dark ? 0xFF8A5A7A : 0xFFFFDCE8) : leafHi);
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
        if (world == ALPINE || (world == KARAKORAM && H > 30)) {        // snow lying on the top, with a ragged lower edge
            path.rewind();
            path.moveTo(x - W * 0.1f, y - H);
            path.lineTo(x + W * 0.215f, y - H * 0.888f); path.lineTo(x + W * 0.06f, y - H * 0.84f);
            path.lineTo(x - W * 0.08f, y - H * 0.875f); path.lineTo(x - W * 0.2f, y - H * 0.83f); path.lineTo(x - W * 0.37f, y - H * 0.865f);
            path.close();
            fill(snow);
            c.drawPath(path, p);
        }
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
        if (world == METRO) {                       // Lahore: a row of shop signboards over the ground floor, lit at night
            int[] boards = {0xFFD32F2F, 0xFF2E7D32, 0xFF1565C0, 0xFFF9A825, 0xFF6A1B9A, 0xFFEF6C00};
            int nb = 2 + ((s >>> 14) & 1);
            for (int b = 0; b < nb; b++) {
                float u0 = 0.04f + b / (float) nb, u1 = u0 + 0.9f / nb;
                int col = boards[(((s >>> 3) + b * 5) & 0x7fffffff) % boards.length];
                if (dark) col = blend(col, 0xFFFFFFFF, 0.15f);
                onSide(u0, 0.1f); float ax = fx, ay = fy; onSide(u1, 0.1f); float bx2 = fx, by2 = fy;
                onSide(u1, 0.2f); float cx2 = fx, cy2 = fy; onSide(u0, 0.2f);
                path.rewind(); path.moveTo(ax, ay); path.lineTo(bx2, by2); path.lineTo(cx2, cy2); path.lineTo(fx, fy); path.close();
                fill(col); c.drawPath(path, p);
                onSide(u0 + 0.12f / nb, 0.135f); ax = fx; ay = fy; onSide(u1 - 0.12f / nb, 0.135f);   // the writing, as a light stripe
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, Math.abs(cy2 - by2) * 0.22f)); p.setColor(0xDDFFFFFF);
                c.drawLine(ax, ay, fx, fy, p);
                p.setStyle(Paint.Style.FILL);
            }
        }
    }

    private void house(Canvas c, int i, float ht, int s) {
        float x1 = oWX[i], x0 = x1 - 7f, z1 = oWZ[i], z0 = z1 - 9f;
        if (!box(x0, x1, 0, ht, z0, z1)) return;
        boolean flat = world == KARAKORAM || world == SAKURA;                // the stone houses of the north have flat roofs
        int wall = flat ? (dark ? 0xFF3A3026 : 0xFFC9A87E) : world == HIGHWAY ? (dark ? 0xFF3A2E28 : 0xFFD9B99A) : (dark ? 0xFF2E2A30 : 0xFFF2EDE4);
        boxFaces(c, x1, z0, z1, wall, blend(wall, 0xFF000000, 0.2f), blend(wall, 0xFFFFFFFF, 0.1f));
        if (!flat) {                                                      // a pitched roof
            float rx = x1 + 0.4f, mid = (x0 + x1) / 2;
            if (pt(rx, ht, z0 - 0.4f)) { float ax = psx, ay = psy;
                if (pt(rx, ht, z1 + 0.4f)) { float bx2 = psx, by2 = psy;
                    if (pt(mid, ht + 3f, z1 + 0.4f)) { float cx2 = psx, cy2 = psy;
                        if (pt(mid, ht + 3f, z0 - 0.4f)) {
                            path.rewind(); path.moveTo(ax, ay); path.lineTo(bx2, by2); path.lineTo(cx2, cy2); path.lineTo(psx, psy); path.close();
                            // tin roofs in the hills: green in Naran; the plains' farmhouses red
                            fill(world == ALPINE ? (dark ? 0xFF1E3A2E : 0xFF2F7A55) : (dark ? 0xFF3A1E1E : 0xFFB5463A));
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

    // ---------- Pakistan (2.17) ----------

    /** Eucalyptus, the tree of Punjab's roadsides: a tall pale trunk, forked high up, with sparse drooping grey-green clumps. */
    private void eucalyptus(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k;
        int bark = dark ? 0xFF4A463E : 0xFFD9D1BF, lo = dark ? 0xFF15241B : 0xFF587650, mid = dark ? 0xFF1E3226 : 0xFF789662,
                hi = dark ? 0xFF2A4030 : 0xFF9FB585;
        float lean = (((s >>> 5) & 15) / 15f - 0.5f) * H * 0.08f;
        if (H < 22f) {
            fill(bark); c.drawRect(x - 0.6f, y - H * 0.5f, x + 0.6f, y, p);
            fill(mid); rf.set(x + lean - H * 0.15f, y - H, x + lean + H * 0.15f, y - H * 0.42f); c.drawOval(rf, p);
            return;
        }
        float tw = Math.max(1.2f, H * 0.022f);
        path.rewind();
        path.moveTo(x - tw, y); path.lineTo(x + lean - tw * 0.6f, y - H * 0.62f); path.lineTo(x + lean + tw * 0.6f, y - H * 0.62f); path.lineTo(x + tw, y);
        path.close();
        fill(bark); c.drawPath(path, p);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(tw * 0.9f); p.setColor(bark);
        c.drawLine(x + lean, y - H * 0.6f, x + lean - H * 0.09f, y - H * 0.82f, p);
        c.drawLine(x + lean, y - H * 0.6f, x + lean + H * 0.07f, y - H * 0.86f, p);
        p.setStyle(Paint.Style.FILL);
        for (int j = 0; j < 5; j++) {                         // five leaf clumps: enough to read as a eucalyptus, cheap to draw
            float u = rnd(s + j, 41) - 0.5f, v = rnd(s + j, 42);
            float cx = x + lean + u * H * 0.34f, cy = y - H * (0.6f + v * 0.36f), rw = H * (0.07f + rnd(s + j, 43) * 0.05f), rh = rw * 1.55f;
            fill(j % 3 == 0 ? lo : j % 3 == 1 ? mid : hi);
            rf.set(cx - rw, cy - rh, cx + rw, cy + rh);
            c.drawOval(rf, p);
        }
    }

    /** Kikar (acacia): a short dark trunk that forks low, under a flat umbrella of small leaves. */
    private void kikar(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k, W = H * (1.1f + ((s >>> 4) & 7) * 0.06f);
        boolean dry = world == DUNES || world == COAST;
        int bark = dark ? 0xFF2A2018 : 0xFF4E3A2C;
        int lo = dry ? (dark ? 0xFF262A1A : 0xFF666C34) : (dark ? 0xFF1B2A1A : 0xFF4F6A2E);
        int mid = dry ? (dark ? 0xFF2E3420 : 0xFF7F8742) : (dark ? 0xFF223420 : 0xFF66823A);
        int hi = dry ? (dark ? 0xFF384028 : 0xFF9EA458) : (dark ? 0xFF2C4228 : 0xFF86A04C);
        float tw = Math.max(1f, H * 0.035f);
        fill(bark);
        c.drawRect(x - tw, y - H * 0.5f, x + tw, y, p);
        if (H > 10f) {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, tw * 1.1f)); p.setColor(bark);
            c.drawLine(x, y - H * 0.48f, x - W * 0.3f, y - H * 0.8f, p);
            c.drawLine(x, y - H * 0.48f, x + W * 0.28f, y - H * 0.82f, p);
            c.drawLine(x, y - H * 0.55f, x + W * 0.02f, y - H * 0.86f, p);
            p.setStyle(Paint.Style.FILL);
        }
        fill(lo); rf.set(x - W * 0.55f, y - H * 0.9f, x + W * 0.55f, y - H * 0.72f); c.drawOval(rf, p);
        fill(mid); rf.set(x - W * 0.5f, y - H * 0.99f, x + W * 0.45f, y - H * 0.8f); c.drawOval(rf, p);
        fill(hi); rf.set(x - W * 0.32f, y - H, x + W * 0.18f, y - H * 0.9f); c.drawOval(rf, p);
    }

    /** A camel standing by the road, side on. */
    private void camel(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k;
        if (H < 4f) return;
        float d = ((s >>> 3) & 1) == 0 ? 1f : -1f, L = H * 1.05f;
        int col = dark ? 0xFF4A3A2C : 0xFFB98B57, sh = blend(col, 0xFF000000, 0.28f);
        p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(Math.max(1f, H * 0.05f)); p.setColor(sh);
        float graze = ((s >>> 7) & 3) == 0 ? 1f : 0f;                     // now and then one has its head down
        for (float u : new float[]{-0.32f, -0.22f, 0.2f, 0.3f}) c.drawLine(x + d * u * L, y - H * 0.55f, x + d * u * L * 1.04f, y, p);
        p.setStrokeCap(Paint.Cap.BUTT); p.setStyle(Paint.Style.FILL);
        path.rewind();
        path.moveTo(x - d * 0.4f * L, y - H * 0.55f);
        path.cubicTo(x - d * 0.42f * L, y - H * 0.75f, x - d * 0.15f * L, y - H * 0.98f, x + d * 0.02f * L, y - H * 0.82f);
        path.cubicTo(x + d * 0.2f * L, y - H * 0.78f, x + d * 0.36f * L, y - H * 0.72f, x + d * 0.38f * L, y - H * 0.6f);
        path.lineTo(x + d * 0.36f * L, y - H * 0.5f); path.lineTo(x - d * 0.36f * L, y - H * 0.5f);
        path.close();
        fill(col); c.drawPath(path, p);
        float hy = graze > 0 ? 0.45f : 0f;                                 // the head: up, or down to the ground
        path.rewind();
        path.moveTo(x + d * 0.33f * L, y - H * 0.68f);
        path.cubicTo(x + d * 0.5f * L, y - H * (0.62f - hy * 0.2f), x + d * 0.52f * L, y - H * (0.85f - hy), x + d * 0.56f * L, y - H * (0.95f - hy));
        path.lineTo(x + d * 0.72f * L, y - H * (0.93f - hy)); path.lineTo(x + d * 0.72f * L, y - H * (0.87f - hy));
        path.lineTo(x + d * 0.6f * L, y - H * (0.86f - hy));
        path.cubicTo(x + d * 0.56f * L, y - H * (0.72f - hy * 0.6f), x + d * 0.5f * L, y - H * 0.56f, x + d * 0.36f * L, y - H * 0.56f);
        path.close();
        c.drawPath(path, p);
    }

    /** A round mud hut of the Thar and Cholistan (chaunra): a whitewashed-band wall under a conical thatch. */
    private void hut(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k, R = H * 0.42f;
        int wall = dark ? 0xFF4A3A30 : 0xFFD8B286, wallSh = blend(wall, 0xFF000000, 0.22f);
        int thatch = dark ? 0xFF3E3424 : 0xFFB89B5C, thatchSh = blend(thatch, 0xFF000000, 0.25f);
        float wt = y - H * 0.55f;
        fill(wall); c.drawRect(x - R, wt, x + R, y, p);
        fill(wallSh); c.drawRect(x + R * 0.3f, wt, x + R, y, p);
        if (H > 14f) {
            fill(dark ? 0xFF6A5A4C : 0xFFF2E6D2); c.drawRect(x - R, y - H * 0.2f, x + R * 0.3f, y - H * 0.16f, p);   // the painted band
            fill(dark ? 0xFF1A1410 : 0xFF5A3E2A); c.drawRect(x - R * 0.25f, y - H * 0.38f, x + R * 0.05f, y, p);      // the door
        }
        path.rewind(); path.moveTo(x - R * 1.22f, wt + H * 0.06f); path.lineTo(x, y - H); path.lineTo(x + R * 1.22f, wt + H * 0.06f); path.close();
        fill(thatch); c.drawPath(path, p);
        path.rewind(); path.moveTo(x, y - H); path.lineTo(x + R * 1.22f, wt + H * 0.06f); path.lineTo(x + R * 0.35f, wt + H * 0.06f); path.close();
        fill(thatchSh); c.drawPath(path, p);
    }

    /** Makran sandstone: a weathered pillar with ledges and the lines of its layers. */
    private void mesa(Canvas c, float x, float y, float k, float ht, int s) {
        float H = ht * k, W = H * (0.5f + ((s >>> 5) & 7) * 0.08f);
        int base = rock, shade = blend(base, 0xFF000000, 0.28f), band = blend(base, 0xFFFFFFFF, 0.2f);
        float tw = (((s >>> 9) & 7) / 7f) * 0.2f;
        path.rewind();
        path.moveTo(x - W, y);
        path.lineTo(x - W * 0.82f, y - H * 0.35f); path.lineTo(x - W * 0.7f, y - H * 0.4f); path.lineTo(x - W * 0.6f, y - H * (0.78f - tw));
        path.lineTo(x - W * 0.42f, y - H * 0.95f); path.lineTo(x - W * 0.1f, y - H); path.lineTo(x + W * 0.35f, y - H * 0.96f);
        path.lineTo(x + W * 0.55f, y - H * (0.7f + tw)); path.lineTo(x + W * 0.68f, y - H * 0.62f); path.lineTo(x + W * 0.8f, y - H * 0.3f); path.lineTo(x + W, y);
        path.close();
        fill(base); c.drawPath(path, p);
        path.rewind();
        path.moveTo(x + W * 0.1f, y - H * 0.985f); path.lineTo(x + W * 0.35f, y - H * 0.96f); path.lineTo(x + W * 0.55f, y - H * (0.7f + tw));
        path.lineTo(x + W * 0.68f, y - H * 0.62f); path.lineTo(x + W * 0.8f, y - H * 0.3f); path.lineTo(x + W, y); path.lineTo(x + W * 0.22f, y);
        path.close();
        fill(shade); c.drawPath(path, p);
        if (H > 20f) {
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, H * 0.012f)); p.setColor(band);
            for (int b = 1; b < 6; b++) {
                float yy = y - H * b * 0.15f, half = W * (1f - b * 0.1f);
                c.drawLine(x - half * 0.8f, yy, x + half * 0.7f, yy + H * 0.012f, p);
            }
            p.setStyle(Paint.Style.FILL);
        }
    }

    /** A kilometre stone: white, its rounded top painted yellow. */
    private void kmstone(Canvas c, float x, float y, float k) {
        float H = 0.8f * k, W = 0.5f * k;
        if (H < 3f) return;
        fill(dark ? 0xFF8A8A84 : 0xFFF4F1EA);
        c.drawRect(x - W / 2, y - H * 0.62f, x + W / 2, y, p);
        fill(dark ? 0xFF7A5E10 : 0xFFF2B705);
        rf.set(x - W / 2, y - H, x + W / 2, y - H + W);
        c.drawOval(rf, p);
        c.drawRect(x - W / 2, y - H + W / 2, x + W / 2, y - H * 0.6f, p);
    }

    private void sign(Canvas c, float x, float y, float k, float ht) {
        float H = ht * k, W = H * (signB == null ? 0.9f : 1.5f);
        fill(dark ? 0xFF505862 : 0xFF8A949E);
        c.drawRect(x - k * 0.06f, y - H, x + k * 0.06f, y, p);
        fill(dark ? 0xFF0F4A2A : 0xFF13703F);
        rf.set(x - W / 2, y - H * 1.25f, x + W / 2, y - H * 0.7f);
        c.drawRoundRect(rf, k * 0.1f, k * 0.1f, p);
        if (rf.height() > 9) {
            textP.setColor(0xFFFFFFFF);
            if (signB == null) {
                textP.setTextSize(rf.height() * 0.42f);
                c.drawText(signA, rf.centerX(), rf.centerY() + rf.height() * 0.15f, textP);
            } else {                                               // a motorway sign: the place, then the distance
                textP.setTextSize(rf.height() * 0.3f);
                c.drawText(signA, rf.centerX(), rf.centerY() - rf.height() * 0.04f, textP);
                textP.setTextSize(rf.height() * 0.24f);
                c.drawText(signB, rf.centerX(), rf.centerY() + rf.height() * 0.3f, textP);
            }
        }
    }

    // ---------- traffic ----------

    /**
     * A camera that stands over the oncoming lane or beyond it (the photos taken from the road side) would have the oncoming
     * traffic drive through it: vehicles fade out as they come within a few metres of it along the road.
     */
    private float trafficFade(int t, float z) {
        // the oncoming lane: a camera over it or beyond it; our second lane: a camera standing in it
        boolean inWay = tSame[t] ? Math.abs(CX - tLane[t]) < 2.2f : CX < lane + 0.5f;
        if (!inWay) return 1f;
        float d = Math.abs(z - CZ);
        return Math.max(0f, Math.min(1f, (d - 5f) / 12f));
    }

    private void stepTraffic(float dt) {
        nextCar -= dt;
        if (nextCar < 0 && tN < tA.length && !isReversingShown()) {
            // oncoming ones on the far lane come from ahead and pass behind the car; about half go our way in a lane
            // beside ours (not one the camera stands in): slower while we drive, so we overtake them; past us while we stand
            int i = tN++;
            boolean canRight = lane2 == lane2 && CX < lane2 - 0.3f, canLeft = boulevard && CX > lane + 0.3f;
            boolean same = (canRight || canLeft) && Math.random() < 0.5;
            tSame[i] = same;
            if (same) {
                boolean right = canRight && (!canLeft || Math.random() < 0.5);
                tLane[i] = right ? (lane2 + roadNear) / 2f : (roadFar + lane) / 2f;
                boolean moving = vel > 2f;
                // 2.22: they are faster than us, so they come up and drive on ahead: a car we overtake drifts backwards on
                // the screen, "like dead on the road", and in the front view it even seems to reverse away from us (we see
                // its face). Behind, now and then one is slower, far ahead, and we catch it up.
                boolean faster = moving && (pose == POSE_FRONT || Math.random() < 0.85);
                if (faster) {
                    // 2.25: in the front view from 130 m back (440 before) and 6 to 12 m/s quicker than us, so they arrive in
                    // seconds, not after a minute or two as specks, holding the few places for traffic all that time
                    tV[i] = pose == POSE_FRONT ? vel + 6f + (float) Math.random() * 6f : vel * (1.2f + (float) Math.random() * 0.3f);
                    tA[i] = (float) dist + (pose == POSE_FRONT ? -130f : pose == POSE_REAR ? Math.max(-26f, CZ - 10f) : -110f);
                } else {
                    tV[i] = moving ? vel * (0.55f + (float) Math.random() * 0.2f) : 9f + (float) Math.random() * 4f;
                    tA[i] = (float) dist + (moving ? (pose == POSE_FRONT ? 30f : pose == POSE_REAR ? 380f : 110f)
                            : (pose == POSE_FRONT ? -110f : pose == POSE_REAR ? -24f : -110f));
                }
            } else {
                tLane[i] = oncomingX;
                tV[i] = -(9f + (float) Math.random() * 5f);
                tA[i] = (float) dist + (pose == POSE_FRONT ? 60f : pose == POSE_REAR ? 420f : 110f);
            }
            double roll = Math.random();
            tKind[i] = traffic == 2 ? (roll < 0.6 ? 1 : 0)                                    // the Karakoram: mostly painted trucks
                    : traffic == 3 ? (roll < 0.4 ? 2 : roll < 0.55 ? 3 : 0)                       // the city: rickshaws, buses, cars
                    : (roll < 0.25 ? 1 : roll < 0.33 ? 3 : 0);                                     // the highways: cars, trucks, coaches
            if (same && tKind[i] != 3) tKind[i] = 0;                 // trucks and rickshaws only come towards us
            if (Vehicles.ID.length > 0) {
                // 2.21: real photos of Pakistani trucks and luxury cars (the owner: "the actual cars should be moving")
                // 2.26: trucks only come towards us (as the drawn ones always did): going our way one comes up close in
                // front of the camera behind our car, and no free photo shows a painted truck's back straight on (the one
                // there is another truck's, washed out and soft that close)
                boolean truck = !same && Math.random() < (traffic == 2 ? 0.55 : 0.3);
                int n = Vehicles.ID.length, pick = (int) (Math.random() * n);
                for (int k = 0; k < n && Vehicles.TRUCK[(pick + k) % n] != truck; k++) if (k == n - 1) truck = !truck;
                // 2.24: whatever will pass close by our car (all traffic going our way, and oncoming traffic behind) is a
                // vehicle with a photo of its side, so it drives on past instead of fading out; the rest only drive away
                // from the front view's camera on the far carriageway, where they never come near
                // 2.26: every vehicle passes close by our car or the camera in one view or the other, and one with only
                // photos of its ends had to fade out there (a ghost on the road) or showed half a car: so all traffic is
                // a vehicle with a photo of its side
                boolean passes = true;
                boolean tailSeen = same != (pose == POSE_FRONT);
                boolean wantSide = pose == POSE_FRONT;
                int best = -1;
                // 2.25: what passes close prefers a straight-on photo of the end we see: a three-quarter one joins its
                // side photo badly (its own side stands up behind the end face)
                // and one not on the road already (two identical cars side by side look fake). Passes, each less strict:
                // 0 the kind wanted, straight-on, not on the road; 1 either kind, the same; 2 either kind, not on the road;
                // 3 the kind wanted, straight-on; 4 any vehicle (always one with a side photo, 2.26)
                for (int pass = 0; pass < 5 && best < 0; pass++) {
                    boolean needSide = passes, straight = passes && (pass < 2 || pass == 3), unique = pass < 3;
                    for (int k = 0; k < n; k++) {
                        int q = (pick + k) % n;
                        if ((pass == 0 || pass == 3) && Vehicles.TRUCK[q] != truck) continue;
                        if (same && Vehicles.TRUCK[q]) continue;
                        if (needSide && Vehicles.SIDE[q] == null) continue;
                        float[] m = tailSeen ? Vehicles.REAR[q] : Vehicles.FRONT[q];
                        if (straight && (m == null || m[5] != 0)) continue;
                        if (unique && onRoad(PHOTO_KIND + q, i)) continue;
                        if (best < 0) best = q;
                        if (!wantSide || Vehicles.SIDE[q] != null || (m != null && m[5] != 0)) { best = q; break; }
                    }
                }
                if (best >= 0) pick = best;
                tKind[i] = PHOTO_KIND + pick;
            }
            tSeed[i] = (int) (Math.random() * 100000);
            nextCar = (Math.abs(vel) > 1 ? 2f : 6f) + (float) Math.random() * 4f;
            // 2.25: never into a vehicle already there: if one in the same lane is near, try again a moment later
            for (int j = 0; j < tN - 1; j++)
                if (Math.abs(tLane[j] - tLane[i]) < 1f && Math.abs(tA[j] - tA[i]) < gapOf(i) + gapOf(j) + 6f) {
                    tN--; nextCar = 0.6f; break;
                }
        }
        // 2.25: vehicles in one lane going one way keep their distance: a faster one closes up behind the one ahead and
        // then drives at its speed (before, two cars could drive into each other and on through)
        for (int i = 0; i < tN; i++)
            for (int j = 0; j < tN; j++) {
                if (i == j || Math.abs(tLane[j] - tLane[i]) > 1f || (tV[i] > 0) != (tV[j] > 0)) continue;
                float ahead = (float) ((tA[j] - tA[i]) * Math.signum(tV[i]));     // j ahead of i in i's direction
                float gap = gapOf(i) + gapOf(j) + 5f;
                if (ahead > 0 && ahead < gap + 12f && Math.abs(tV[i]) > Math.abs(tV[j])) {
                    float k = Math.max(0f, (ahead - gap) / 12f);                  // ease down to its speed
                    tV[i] = tV[j] + (tV[i] - tV[j]) * k;
                }
            }
        for (int i = 0; i < tN; i++) {
            tA[i] += tV[i] * dt;
            float z = (float) (tA[i] - dist);
            if (z < (pose == POSE_FRONT ? -220f : pose == POSE_REAR ? -30f : -120f) || z > (pose == POSE_REAR ? 450f : 140f)) {
                tN--;
                tA[i] = tA[tN]; tLane[i] = tLane[tN]; tV[i] = tV[tN]; tKind[i] = tKind[tN]; tSeed[i] = tSeed[tN]; tSame[i] = tSame[tN];
                i--;
            }
        }
    }

    /** Half a vehicle's length, roughly (metres): what two of them must keep apart in a lane. */
    private float gapOf(int i) {
        int k = tKind[i];
        boolean big = k >= PHOTO_KIND ? Vehicles.TRUCK[k - PHOTO_KIND] : k == 1 || k == 3;
        return big ? 5f : 2.6f;
    }

    /** Is this kind of vehicle on the road already (other than number skip)? */
    private boolean onRoad(int kind, int skip) {
        for (int j = 0; j < tN; j++) if (j != skip && tKind[j] == kind) return true;
        return false;
    }

    // ---------- the traffic as real photos (2.21, Vehicles: generated by tools/gen/vehicles.py) ----------

    private static final int PHOTO_KIND = 100;          // tKind from here up: the photo Vehicles.ID[tKind - PHOTO_KIND]
    private Bitmap[][] vehBm;
    private Paint vehP, vehShadow;

    private Bitmap vehicleBitmap(int i, int end) {
        if (vehBm == null) vehBm = new Bitmap[Vehicles.ID.length][2];
        if (vehBm[i][end] == null) {
            int id = getResources().getIdentifier("veh_" + Vehicles.ID[i] + (end == 0 ? "_front" : "_rear"), "drawable", getContext().getPackageName());
            if (id == 0) return null;
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inScaled = false;
            try { vehBm[i][end] = android.graphics.BitmapFactory.decodeResource(getResources(), id, o); }
            catch (OutOfMemoryError e) { return null; }
        }
        return vehBm[i][end];
    }

    /**
     * A vehicle from a photo of its front or its back, whichever end faces the camera, laid onto the vehicle's own box on
     * the road (2.22, the owner: the real cars "do not look like moving on the road ... like dead on the road"): the end
     * of the photo goes onto the end face of the box and the side it shows onto the side of the box the camera sees, each
     * with a perspective map, so the vehicle lies along its lane and its side runs away towards the vanishing point as
     * the road does. The photos are taken a little from one side; one that shows the side the camera cannot see here is
     * mirrored. It glides level (2.25; it heaved on its springs before), stands on a soft shadow,
     * fades into the haze with distance by day and is darker at night with its own lamps lit.
     */
    private void photoVehicle(Canvas c, int t, float lane, float z, int idx, float alpha) {
        boolean truck = Vehicles.TRUCK[idx];
        float wm = Vehicles.W[idx], hm = Vehicles.H[idx], len = truck ? 8f : 4.8f;
        // 2.24: a photo of the vehicle's side, where there is one: its flank then shows whole, so it can drive on past our
        // car and the camera (the owner: the traffic "should go throughout the road, not vanish behind my car")
        float[] sideM = Vehicles.SIDE[idx];
        Bitmap sideBm = sideM != null ? vehicleSideBitmap(idx) : null;
        if (sideBm == null) sideM = null;
        else len = Math.max(truck ? 6f : 3.6f, Math.min(truck ? 11f : 5.8f, hm * sideBm.getWidth() / (sideM[1] * sideBm.getHeight())));
        float z0 = z - len / 2, z1 = z + len / 2;
        // without one: the front view's camera stands just ahead of our car, and a vehicle coming up beside our car would
        // pass right by it, far too close for a photo of its end, so it fades out while our car hides it
        if (sideM == null && pose == POSE_FRONT && lane * CX < 0) alpha *= Math.max(0f, Math.min(1f, (-2f - z) / 8f));
        if (alpha <= 0.01f) return;
        boolean endZ1 = CZ > z1;
        float ez = endZ1 ? z1 : z0, fz = endZ1 ? z0 : z1;
        float xl = lane - wm / 2, xr = lane + wm / 2;
        // 2.26 (the owner: "I have seen a half cut black car on the road ... the cars, the trucks should not be clipped in
        // any case"): a vehicle beside the camera, or with the end towards it still behind the camera, used to be left out
        // whole until that end came into view, by when its front was already in the middle of the screen: half a car
        // appeared out of nothing. Now its flank is drawn as far as the camera sees it.
        if (CZ >= z0 && CZ <= z1 || depthAt(xl, 0, ez) < VEH_NEAR || depthAt(xr, 0, ez) < VEH_NEAR
                || depthAt(xl, hm, ez) < VEH_NEAR || depthAt(xr, hm, ez) < VEH_NEAR) {
            if (sideM != null) flankOnly(c, idx, lane, z0, z1, wm, hm, sideBm, sideM, alpha);
            return;
        }
        boolean tail = vSame != endZ1;
        int end = tail ? 1 : 0;
        float[] meta = tail ? Vehicles.REAR[idx] : Vehicles.FRONT[idx];
        if (meta == null) { end = 1 - end; meta = end == 1 ? Vehicles.REAR[idx] : Vehicles.FRONT[idx]; }
        if (meta == null) return;
        Bitmap bm = vehicleBitmap(idx, end);
        if (bm == null) return;
        float[] geo = vehicleGeo(idx, end, bm, meta);
        float W = bm.getWidth(), g = meta[4] * bm.getHeight();
        // 2.25: no heave on springs any more. 2.22 to 2.24 lifted the body by a sine of the distance driven, at motorway
        // speed about five times a second (and a second one near twelve), which the owner saw as traffic "moving on a
        // bumpy road" (2026-12-19). On a smooth road a car's body does not visibly bob.
        float top = hm;
        // 2.25: a truck's end (a photo of another truck) is as tall as its side photo is at that end, so it no longer
        // towers over its side with a step between them. 2.25 cut a car's end photo that way too, at the height of the
        // boot: that left half a car on the road (the owner, 2026-12-19: "a half cut black car"), so since 2.26 a car's
        // end photo is whole again.
        float endTop = top, vTop = 0f;
        float[] prof = sideM != null ? sideProfile(idx, sideBm, sideM) : null;
        // 2.26: the side photo shows the car's own rounded corner at each end, and the end photo shows it again, so at
        // the box's sharp corner the two read as two cards, a gap between them. The end face stands a little inside the
        // box instead, over the side photo's corner, where the side is already as tall as the boot lid or bonnet.
        float ins = prof != null ? len * prof[tail ? 3 : 2] : 0f;
        float ezd = ez + (fz > ez ? ins : -ins);
        if (!pt(xl, 0, ezd)) return;
        float ax0 = psx, ay0 = psy;
        pt(xl, top, ezd);
        float ax1 = psx, ay1 = psy;
        if (!pt(xr, 0, ezd)) return;
        float bx0 = psx, by0 = psy;
        pt(xr, top, ezd);
        float bx1 = psx, by1 = psy;
        if (Math.max(ay0 - ay1, by0 - by1) < 2f) return;
        // the end face, its corners named by where they fall on the screen
        boolean aLeft = ax0 <= bx0;
        float lx0 = aLeft ? ax0 : bx0, ly0 = aLeft ? ay0 : by0, lx1 = aLeft ? ax1 : bx1, ly1 = aLeft ? ay1 : by1;
        float rx0 = aLeft ? bx0 : ax0, ry0 = aLeft ? by0 : ay0, rx1 = aLeft ? bx1 : ax1, ry1 = aLeft ? by1 : ay1;
        // the side the camera sees, if any
        float fx = CX < xl ? xl : CX > xr ? xr : Float.NaN;
        boolean side = !Float.isNaN(fx) && (meta[5] != 0 || sideM != null), sideRight = false;
        float sx0 = 0, sy0 = 0, sx1 = 0, sy1 = 0;
        if (side && pt(fx, 0, fz)) {
            sx0 = psx; sy0 = psy;
            pt(fx, top, fz);
            sx1 = psx; sy1 = psy;
            // the side runs on from the end face's corner on its own edge of the vehicle
            sideRight = (fx == xl) != aLeft;
        } else side = false;
        float minX = Math.min(lx0, side ? Math.min(sx0, sx1) : lx0), maxX = Math.max(rx0, side ? Math.max(sx0, sx1) : rx0);
        if (maxX < 0 || minX > w) return;
        boolean photoRight = geo[2] > 0.5f;
        if (side && sideM == null) {
            // a photo shows only a little of the side: seen broadside (passing close by the camera) it would have to be
            // stretched far beyond what it holds, so the vehicle fades out there instead of smearing
            float endPx = Math.abs(rx0 - lx0) / Math.max(1f, meta[0] == meta[2] ? W : Math.abs(geo[0] - (photoRight ? 0 : W)));
            float sidePx = Math.abs(sx0 - (sideRight ? rx0 : lx0)) / Math.max(1f, photoRight ? W - geo[0] : geo[0]);
            float stretch = sidePx / Math.max(1e-3f, endPx);
            alpha *= Math.max(0f, Math.min(1f, (3f - stretch) / 0.5f));
            if (alpha <= 0.01f) return;
        }
        boolean mirror = side && sideM == null && meta[5] != 0 && photoRight != sideRight;
        boolean effRight = meta[5] != 0 && (photoRight != mirror);          // the photo's side, as drawn
        float split = meta[5] != 0 ? geo[0] : -1f;
        if (mirror) split = W - split;
        float e0 = meta[5] == 0 ? 0 : effRight ? 0 : split, e1 = meta[5] == 0 ? W : effRight ? split : W;
        if (prof != null && truck) endTop = hm * prof[tail ? 1 : 0];   // another truck's photo: fitted to that height
        float lt0 = lx1, lt1 = ly1, rt0 = rx1, rt1 = ry1;   // the end face's top corners
        if (endTop != top) {
            pt(aLeft ? xl : xr, endTop, ezd); lt0 = psx; lt1 = psy;
            pt(aLeft ? xr : xl, endTop, ezd); rt0 = psx; rt1 = psy;
        }
        if (vehShadow == null) {
            vehShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
            vehP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        }
        vehShadow.setColor(Color.argb(Math.round((dark ? 60 : 50) * alpha), 0, 0, 0));
        if (groundQuad(lane - wm * 0.6f, lane + wm * 0.6f, z0 - 0.35f, z1 + 0.35f)) c.drawPath(path, vehShadow);
        vehShadow.setColor(Color.argb(Math.round((dark ? 90 : 80) * alpha), 0, 0, 0));
        if (groundQuad(lane - wm * 0.47f, lane + wm * 0.47f, z0 + 0.25f, z1 - 0.25f)) c.drawPath(path, vehShadow);
        vehP.setAlpha(Math.round(255 * alpha));
        vehP.setColorFilter(dark ? nightVehicle() : hazeVehicle(Math.abs(ez - CZ)));
        BitmapShader sh = vehicleShader(idx, end, bm);
        vehP.setShader(sh);
        // the side first, so the end face covers the seam
        if (side && sideM != null) {
            // the side photo along the whole flank, its front at the vehicle's front (mirrored by the map itself)
            float SW = sideBm.getWidth(), SG = sideM[1] * sideBm.getHeight();
            float uNear = (!tail) == (sideM[0] > 0.5f) ? 0f : SW, uFar = SW - uNear;
            float px = sidePlane(lane, fx, (z0 + z1) / 2f);
            pt(px, 0, ez);
            float nx0 = psx, ny0 = psy;
            pt(px, top, ez);
            float nx1 = psx, ny1 = psy;
            pt(px, 0, fz); sx0 = psx; sy0 = psy;
            pt(px, top, fz); sx1 = psx; sy1 = psy;
            vehMap(false, SW, uNear, 0, uFar, 0, uFar, SG, uNear, SG, nx1, ny1, sx1, sy1, sx0, sy0, nx0, ny0);
            BitmapShader ss = vehicleSideShader(idx, sideBm);
            ss.setLocalMatrix(vehM);
            vehP.setShader(ss);
            path.rewind(); path.moveTo(nx1, ny1); path.lineTo(sx1, sy1); path.lineTo(sx0, sy0); path.lineTo(nx0, ny0); path.close();
            c.drawPath(path, vehP);
            vehP.setShader(sh);
        } else if (side) {
            float near = split, far = effRight ? W : 0;
            float gF = geo[1], hz = g * (1f - (truck ? 1.7f : 1.25f) / hm);     // the photo's own horizon (its camera height)
            float ratio = Math.max(0.5f, Math.min(1f, (gF - hz) / Math.max(1f, g - hz)));
            float nx0 = sideRight ? rx0 : lx0, ny0 = sideRight ? ry0 : ly0, nx1 = sideRight ? rx1 : lx1, ny1 = sideRight ? ry1 : ly1;
            vehMap(mirror, W, near, 0, far, gF - ratio * g, far, gF, near, g, nx1, ny1, sx1, sy1, sx0, sy0, nx0, ny0);
            sh.setLocalMatrix(vehM);
            path.rewind(); path.moveTo(nx1, ny1); path.lineTo(sx1, sy1); path.lineTo(sx0, sy0); path.lineTo(nx0, ny0); path.close();
            c.drawPath(path, vehP);
        }
        float gl = side && !sideRight ? 1.2f : 0f, gr = side && sideRight ? 1.2f : 0f;    // overlap the seam
        vehMap(mirror, W, e0, vTop, e1, vTop, e1, g, e0, g, lt0, lt1, rt0, rt1, rx0, ry0, lx0, ly0);
        sh.setLocalMatrix(vehM);
        path.rewind(); path.moveTo(lt0 - gl, lt1); path.lineTo(rt0 + gr, rt1); path.lineTo(rx0 + gr, ry0); path.lineTo(lx0 - gl, ly0); path.close();
        c.drawPath(path, vehP);
        vehP.setShader(null);
        if (!dark && !tail) return;                     // by day only the tail lamps glow a little
        float r = Math.max(2.5f, (rx0 - lx0) * (dark ? 0.16f : 0.06f));
        glowP.setColorFilter(tint(tail ? 0xFFFF3020 : 0xFFFFF2CC));
        glowP.setAlpha(Math.round((dark ? 235 : 110) * alpha));
        for (int k = 0; k < 2; k++) {
            vehPt[0] = meta[k * 2] * W; vehPt[1] = meta[k * 2 + 1] * bm.getHeight();
            vehM.mapPoints(vehPt);
            rf2.set(vehPt[0] - r, vehPt[1] - r, vehPt[0] + r, vehPt[1] + r);
            c.drawBitmap(glow, null, rf2, glowP);
        }
    }

    /**
     * Where a vehicle's side photo stands (2.26): on its flank when the camera sees it broadside, moving in to its middle
     * as the camera comes to see it end on. The photo's roof is in the middle of the car, so on the flank, seen from
     * nearly behind or in front, it stood out beside the end like a fin; in the middle it stays behind the end, as on a
     * real car, and the end hides the seam.
     */
    private float sidePlane(float lane, float flank, float zc) {
        float dx = lane - CX, dz = zc - CZ;
        float s = Math.abs(dx) / Math.max(1e-3f, (float) Math.sqrt(dx * dx + dz * dz));
        float k = Math.max(0f, Math.min(1f, (s - 0.45f) / 0.4f));
        k = k * k * (3f - 2f * k);
        return lane + (flank - lane) * k;
    }

    /** How close to the camera a vehicle's corner may come and still be drawn (metres in front of it). */
    private static final float VEH_NEAR = 1f;

    private float depthAt(float x, float y, float z) { toCam(x, y, z); return cam[2]; }

    /**
     * A vehicle passing the camera (2.26): only its flank is in the picture, cut where it comes within VEH_NEAR of the
     * camera; the side photo is laid along the part that shows, so the car runs on out of the edge of the screen whole.
     */
    private void flankOnly(Canvas c, int idx, float lane, float z0, float z1, float wm, float hm, Bitmap sideBm, float[] sideM, float alpha) {
        float xl = lane - wm / 2, xr = lane + wm / 2;
        float fx = CX < xl ? xl : CX > xr ? xr : Float.NaN;
        if (Float.isNaN(fx) || Math.abs(FZ) < 1e-4f) return;
        fx = sidePlane(lane, fx, (z0 + z1) / 2f);
        // the depth along the flank is linear in z: where it reaches VEH_NEAR at the bottom and at the top
        float zc0 = CZ + (VEH_NEAR - (fx - CX) * FX - (0 - CY) * FY) / FZ, zc1 = CZ + (VEH_NEAR - (fx - CX) * FX - (hm - CY) * FY) / FZ;
        float za = z0, zb = z1;
        if (FZ > 0) za = Math.max(z0, Math.max(zc0, zc1)); else zb = Math.min(z1, Math.min(zc0, zc1));
        if (zb - za < 0.05f) return;
        float SW = sideBm.getWidth(), SG = sideM[1] * sideBm.getHeight();
        float zFront = vSame ? z1 : z0, zBack = vSame ? z0 : z1;
        float uFront = sideM[0] > 0.5f ? 0f : SW, uBack = SW - uFront;
        float ua = uBack + (uFront - uBack) * (za - zBack) / (zFront - zBack), ub = uBack + (uFront - uBack) * (zb - zBack) / (zFront - zBack);
        if (!pt(fx, 0, za)) return;
        float a0x = psx, a0y = psy;
        if (!pt(fx, hm, za)) return;
        float a1x = psx, a1y = psy;
        if (!pt(fx, 0, zb)) return;
        float b0x = psx, b0y = psy;
        if (!pt(fx, hm, zb)) return;
        float b1x = psx, b1y = psy;
        if (Math.max(Math.max(a0x, a1x), Math.max(b0x, b1x)) < 0 || Math.min(Math.min(a0x, a1x), Math.min(b0x, b1x)) > w) return;
        if (vehShadow == null) {
            vehShadow = new Paint(Paint.ANTI_ALIAS_FLAG);
            vehP = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        }
        vehShadow.setColor(Color.argb(Math.round((dark ? 60 : 50) * alpha), 0, 0, 0));
        if (groundQuad(lane - wm * 0.6f, lane + wm * 0.6f, z0 - 0.35f, z1 + 0.35f)) c.drawPath(path, vehShadow);
        vehShadow.setColor(Color.argb(Math.round((dark ? 90 : 80) * alpha), 0, 0, 0));
        if (groundQuad(lane - wm * 0.47f, lane + wm * 0.47f, z0 + 0.25f, z1 - 0.25f)) c.drawPath(path, vehShadow);
        vehP.setAlpha(Math.round(255 * alpha));
        vehP.setColorFilter(dark ? nightVehicle() : null);
        vehMap(false, SW, ua, 0, ub, 0, ub, SG, ua, SG, a1x, a1y, b1x, b1y, b0x, b0y, a0x, a0y);
        BitmapShader ss = vehicleSideShader(idx, sideBm);
        ss.setLocalMatrix(vehM);
        vehP.setShader(ss);
        path.rewind(); path.moveTo(a1x, a1y); path.lineTo(b1x, b1y); path.lineTo(b0x, b0y); path.lineTo(a0x, a0y); path.close();
        c.drawPath(path, vehP);
        vehP.setShader(null);
    }

    private final android.graphics.Matrix vehM = new android.graphics.Matrix();
    private final float[] vehSrc = new float[8], vehDst = new float[8], vehPt = new float[2];
    private BitmapShader[][] vehSh;
    private float[][][] vehGeo;
    private android.graphics.ColorFilter[] hazeFilters;

    /** The perspective map from four points of the photo (x as drawn, mirrored or not) to four points on the screen. */
    private void vehMap(boolean mirror, float W, float u0, float v0, float u1, float v1, float u2, float v2, float u3, float v3,
                        float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3) {
        vehSrc[0] = mirror ? W - u0 : u0; vehSrc[1] = v0; vehSrc[2] = mirror ? W - u1 : u1; vehSrc[3] = v1;
        vehSrc[4] = mirror ? W - u2 : u2; vehSrc[5] = v2; vehSrc[6] = mirror ? W - u3 : u3; vehSrc[7] = v3;
        vehDst[0] = x0; vehDst[1] = y0; vehDst[2] = x1; vehDst[3] = y1; vehDst[4] = x2; vehDst[5] = y2; vehDst[6] = x3; vehDst[7] = y3;
        if (!vehM.setPolyToPoly(vehSrc, 0, vehDst, 0, 4)) vehM.reset();
    }

    private Bitmap[] vehSideBm;
    private BitmapShader[] vehSideSh;
    private float[][] vehProf;

    /**
     * How tall a side photo's vehicle is near its front and near its back, as a share of its whole height: the top of its
     * outline over the outer 15% at each end (the fourth highest column, so one stray pixel does not count; the very end
     * is often only a bumper, the roof ending a little further in); then (2.26) how far in from its front and from its
     * back the rounded corner reaches, a share of the length.
     */
    private float[] sideProfile(int i, Bitmap bm, float[] sideM) {
        if (vehProf == null) vehProf = new float[Vehicles.ID.length][];
        if (vehProf[i] != null) return vehProf[i];
        int W = bm.getWidth(), H = bm.getHeight();
        float g = sideM[1] * H;
        float[] out = new float[4];
        int[] col = new int[H];
        float[] h = new float[W];
        for (int x = 0; x < W; x++) {
            bm.getPixels(col, 0, 1, x, 0, 1, H);
            int t = H;
            for (int y = 0; y < H; y++) if ((col[y] >>> 24) > 128) { t = y; break; }
            h[x] = (g - t) / g;
        }
        for (int e = 0; e < 2; e++) {                   // 2.26: how far in from each end the rounded corner reaches
            boolean left = (e == 0) == (sideM[0] > 0.5f);
            int a = Math.round(W * 0.03f), n = Math.max(1, Math.round(W * 0.06f));
            float[] d = new float[n];
            for (int k = 0; k < n; k++) d[k] = h[left ? a + k : W - 1 - a - k];
            java.util.Arrays.sort(d);
            float deck = d[Math.round((n - 1) * 0.75f)], f = 0.12f;
            for (int k = 0; k < Math.round(W * 0.12f); k++)
                if (h[left ? k : W - 1 - k] >= 0.92f * deck) { f = (float) k / W; break; }
            out[2 + e] = Math.max(0.05f, Math.min(0.1f, f + 0.02f));     // a share of the length
        }
        for (int e = 0; e < 2; e++) {                   // 0 its front, 1 its back
            boolean left = (e == 0) == (sideM[0] > 0.5f);
            int x0 = left ? 0 : Math.round(W * 0.85f), x1 = left ? Math.round(W * 0.15f) : W;
            java.util.ArrayList<Integer> tops = new java.util.ArrayList<>();
            for (int x = x0; x < x1; x++) {
                bm.getPixels(col, 0, 1, x, 0, 1, H);
                for (int y = 0; y < H; y++) if ((col[y] >>> 24) > 128) { tops.add(y); break; }
            }
            if (tops.isEmpty()) { out[e] = 1f; continue; }
            java.util.Collections.sort(tops);
            float t = tops.get(Math.min(3, tops.size() - 1));
            out[e] = Math.max(0.35f, Math.min(1f, (g - t) / g));
        }
        return vehProf[i] = out;
    }

    private Bitmap vehicleSideBitmap(int i) {
        if (vehSideBm == null) vehSideBm = new Bitmap[Vehicles.ID.length];
        if (vehSideBm[i] == null) {
            int id = getResources().getIdentifier("veh_" + Vehicles.ID[i] + "_side", "drawable", getContext().getPackageName());
            if (id == 0) return null;
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
            o.inScaled = false;
            try { vehSideBm[i] = android.graphics.BitmapFactory.decodeResource(getResources(), id, o); }
            catch (OutOfMemoryError e) { return null; }
        }
        return vehSideBm[i];
    }

    private BitmapShader vehicleSideShader(int i, Bitmap bm) {
        if (vehSideSh == null) vehSideSh = new BitmapShader[Vehicles.ID.length];
        if (vehSideSh[i] == null) vehSideSh[i] = new BitmapShader(bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        return vehSideSh[i];
    }

    private BitmapShader vehicleShader(int i, int end, Bitmap bm) {
        if (vehSh == null) vehSh = new BitmapShader[Vehicles.ID.length][2];
        if (vehSh[i][end] == null) vehSh[i][end] = new BitmapShader(bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        return vehSh[i][end];
    }

    /**
     * Where a photo's end meets its side (a little beyond the lamp on that side), the lowest point of its far end (its
     * other wheel or bumper, in the outer 15% of the picture), and which edge of the picture the side is on (1 right).
     */
    private float[] vehicleGeo(int i, int end, Bitmap bm, float[] meta) {
        if (vehGeo == null) vehGeo = new float[Vehicles.ID.length][2][];
        if (vehGeo[i][end] != null) return vehGeo[i][end];
        int W = bm.getWidth(), H = bm.getHeight();
        float g = meta[4] * H, split = W, gF = g;
        // the side is where the picture reaches beyond its lamps: lamps left of the middle, the side runs off to the right
        // (read from the picture itself: the "side seen" notes of a few photos named the wrong side)
        boolean right = meta[5] != 0 && (meta[0] + meta[2]) / 2f < 0.5f;
        if (meta[5] != 0) {
            float l = Math.min(meta[0], meta[2]), r = Math.max(meta[0], meta[2]);
            split = right ? Math.min(W - 2f, (r + 0.05f) * W) : Math.max(2f, (l - 0.05f) * W);
            int x0 = right ? Math.round(W * 0.85f) : 0, x1 = right ? W : Math.round(W * 0.15f), low = -1;
            int[] col = new int[H];
            for (int x = x0; x < x1; x += 2) {
                bm.getPixels(col, 0, 1, x, 0, 1, H);
                for (int y = H - 1; y > low; y--) if ((col[y] >>> 24) > 128) { low = y; break; }
            }
            if (low > H / 2) gF = Math.min(g, low);
        }
        return vehGeo[i][end] = new float[]{split, gF, right ? 1f : 0f};
    }

    /** By day a vehicle far down the road takes on a little of the sky's colour, as everything far away does. */
    private android.graphics.ColorFilter hazeVehicle(float d) {
        int k = Math.max(0, Math.min(7, Math.round((d - 25f) / 45f)));
        if (k == 0) return null;
        if (hazeFilters == null || hazeFor2 != skyBot) { hazeFilters = new android.graphics.ColorFilter[8]; hazeFor2 = skyBot; }
        if (hazeFilters[k] == null) {
            float f = k * 0.06f, q = 1f - f;
            hazeFilters[k] = new android.graphics.ColorMatrixColorFilter(new android.graphics.ColorMatrix(new float[]{
                    q, 0, 0, 0, f * Color.red(skyBot), 0, q, 0, 0, f * Color.green(skyBot), 0, 0, q, 0, f * Color.blue(skyBot), 0, 0, 0, 1, 0}));
        }
        return hazeFilters[k];
    }
    private int hazeFor2;

    private android.graphics.ColorFilter nightFilter;
    private final RectF rf2 = new RectF();

    /** A vehicle at night: darker and bluer, as the road around it. */
    private android.graphics.ColorFilter nightVehicle() {
        if (nightFilter == null) nightFilter = new android.graphics.ColorMatrixColorFilter(new android.graphics.ColorMatrix(new float[]{
                0.42f, 0, 0, 0, 0, 0, 0.45f, 0, 0, 0, 0, 0, 0.56f, 0, 0, 0, 0, 0, 1, 0}));
        return nightFilter;
    }

    private static final int[] CAR_COLOURS = {0xFFC62828, 0xFF1565C0, 0xFFF5F5F5, 0xFF263238, 0xFF9E9E9E, 0xFF2E7D32, 0xFFF9A825};

    private void vehicle(Canvas c, float lane, float z, int kind, int seed) {
        if (kind == 2) { rickshaw(c, lane, z, seed); return; }
        boolean truck = kind == 1, bus = kind == 3;
        if (bus) { coach(c, lane, z, seed); return; }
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
            // the painted wooden crown over the cab of a Pakistani truck
            if (box(x0 - 0.05f, x1 + 0.05f, ht * 0.75f, ht * 1.08f, z0 + 0.2f, z0 + 0.8f)) {
                int crown = dark ? 0xFF7A5A10 : 0xFFF2B705;
                boxFaces(c, x1 + 0.05f, z0 + 0.2f, z0 + 0.8f, crown, blend(crown, 0xFF000000, 0.25f), blend(crown, 0xFFC62828, 0.4f));
            }
        } else {
            if (!box(x0, x1, 0.25f, 0.95f, z0, z1)) return;
            boxFaces(c, x1, z0, z1, body, blend(body, 0xFF000000, 0.3f), blend(body, 0xFFFFFFFF, 0.15f));
            if (box(x0 + 0.1f, x1 - 0.1f, 0.95f, ht, z0 + 1.1f, z1 - 0.9f))
                boxFaces(c, x1 - 0.1f, z0 + 1.1f, z1 - 0.9f, dark ? 0xFF1A2230 : 0xFF6E8AA6, dark ? 0xFF121822 : 0xFF54708C, body);
        }
        // its lamps on the end that faces the camera: red tail lamps behind it, headlamps in front
        lamps(c, x0 + 0.2f, x1 - 0.2f, z0, z1, 0.75f);
        // wheels
        fill(0xFF101010);
        for (int wz = 0; wz < 2; wz++) {
            float zz = wz == 0 ? z0 + len * 0.18f : z1 - len * 0.18f;
            if (pt(x1, 0.35f, zz)) { float r = 0.35f * pk; rf.set(psx - r * 0.55f, psy - r, psx + r * 0.55f, psy + r); c.drawOval(rf, p); }
        }
    }

    /** An auto-rickshaw: a small three-wheeler, green below, a black canvas top. */
    private void rickshaw(Canvas c, float lane, float z, int seed) {
        float x0 = lane - 0.65f, x1 = lane + 0.65f, z0 = z - 1.3f, z1 = z + 1.3f;
        int body = ((seed >>> 4) & 1) == 0 ? 0xFF2E8B3E : 0xFF1F6FB2;
        if (dark) body = blend(body, 0xFF000000, 0.55f);
        if (!box(x0, x1, 0.25f, 0.95f, z0, z1)) return;
        boxFaces(c, x1, z0, z1, body, blend(body, 0xFF000000, 0.3f), blend(body, 0xFFFFFFFF, 0.2f));
        int top = dark ? 0xFF0C0C0E : 0xFF1C1C20;
        if (box(x0 + 0.05f, x1 - 0.05f, 0.95f, 1.75f, z0 + 0.3f, z1 - 0.1f)) boxFaces(c, x1 - 0.05f, z0 + 0.3f, z1 - 0.1f, top, blend(top, 0xFF000000, 0.3f), blend(top, 0xFFFFFFFF, 0.12f));
        lamps(c, x0 + 0.15f, x1 - 0.15f, z0, z1, 0.6f);
        fill(0xFF101010);
        if (pt(x1, 0.25f, z1 - 0.5f)) { float r = 0.25f * pk; rf.set(psx - r * 0.55f, psy - r, psx + r * 0.55f, psy + r); c.drawOval(rf, p); }
    }

    /** A coach, painted like the trucks: bands of colour along its side. */
    private void coach(Canvas c, float lane, float z, int seed) {
        float x0 = lane - 1.25f, x1 = lane + 1.25f, z0 = z - 5.5f, z1 = z + 5.5f, ht = 3.3f;
        int body = dark ? 0xFF3A3A44 : 0xFFF2F0EA;
        if (!box(x0, x1, 0.4f, ht, z0, z1)) return;
        boxFaces(c, x1, z0, z1, body, blend(body, 0xFF000000, 0.25f), blend(body, 0xFFFFFFFF, 0.1f));
        if (CX > x1) {
            int[] bands = dark ? new int[]{0xFF6E1C4A, 0xFF0D4A6E, 0xFF7A5A10} : new int[]{0xFFD81B60, 0xFF1E88E5, 0xFFFFB300};
            for (int b = 0; b < 3; b++) {
                onSide(0.02f, 0.12f + b * 0.07f); float ax = fx, ay = fy; onSide(0.98f, 0.12f + b * 0.07f); float bx2 = fx, by2 = fy;
                onSide(0.98f, 0.17f + b * 0.07f); float cx2 = fx, cy2 = fy; onSide(0.02f, 0.17f + b * 0.07f);
                path.rewind(); path.moveTo(ax, ay); path.lineTo(bx2, by2); path.lineTo(cx2, cy2); path.lineTo(fx, fy); path.close();
                fill(bands[(b + seed) % 3 & 3]); c.drawPath(path, p);
            }
            onSide(0.04f, 0.58f); float ax = fx, ay = fy; onSide(0.96f, 0.58f); float bx2 = fx, by2 = fy;     // the windows
            onSide(0.96f, 0.85f); float cx2 = fx, cy2 = fy; onSide(0.04f, 0.85f);
            path.rewind(); path.moveTo(ax, ay); path.lineTo(bx2, by2); path.lineTo(cx2, cy2); path.lineTo(fx, fy); path.close();
            fill(dark ? 0xFF1A2230 : 0xFF41566E); c.drawPath(path, p);
        }
        lamps(c, x0 + 0.25f, x1 - 0.25f, z0, z1, 0.9f);
        fill(0xFF101010);
        for (int wz = 0; wz < 2; wz++) {
            float zz = wz == 0 ? z0 + 2.2f : z1 - 2.6f;
            if (pt(x1, 0.5f, zz)) { float r = 0.5f * pk; rf.set(psx - r * 0.55f, psy - r, psx + r * 0.55f, psy + r); c.drawOval(rf, p); }
        }
    }

    /** A vehicle's lamps on its end that faces the camera: tail lamps (+Z end) or headlamps (-Z end). */
    private boolean vSame;                  // the vehicle being drawn goes our way: its back is at -Z

    private void lamps(Canvas c, float xa, float xb, float z0, float z1, float y) {
        boolean endZ1 = CZ > z1;
        if (!endZ1 && CZ >= z0) return;
        float ez = endZ1 ? z1 : z0;
        boolean tail = vSame != endZ1;      // oncoming: its back is at +Z; ours: at -Z
        if (!pt(xa, y, ez)) return;
        float lx = psx, ly = psy, r = Math.max(2f, pk * (dark ? 0.6f : 0.18f));
        if (!pt(xb, y, ez)) return;
        if (dark || !tail) {
            glowP.setColorFilter(tint(tail ? 0xFFFF3020 : 0xFFFFF2CC));
            glowP.setAlpha(dark ? 230 : 150);
            rf.set(lx - r, ly - r, lx + r, ly + r); c.drawBitmap(glow, null, rf, glowP);
            rf.set(psx - r, psy - r, psx + r, psy + r); c.drawBitmap(glow, null, rf, glowP);
        } else {
            fill(0xFFD32F2F);
            c.drawCircle(lx, ly, r, p); c.drawCircle(psx, psy, r, p);
        }
    }

    // ---------- the car's own lights, reversing aids ----------

    private void drawCarLights(Canvas c) {
        if (!carOn) return;
        boolean rev = isReversingShown();
        // the beam on the road only while the car's headlamps are on (2.21: it used to follow the dark theme, so it stayed
        // on the road when the lamps were tapped off), and as bright as they are while they fade
        float lit = carView != null ? carView.lights() : dark ? 1f : 0f;
        if (lit > 0.02f && !rev && headPath != null) {
            headPaint.setAlpha(Math.round(255 * lit));
            c.drawPath(headPath, headPaint);
        }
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
        if (carOn && isReversingShown() && pt(0.8f, 1.9f, -2.5f)) {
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
            float x = w / 2f, y = 22 * d;                                  // top middle, between the clock and the controls
            if (carBox.top < 150 * d) { x = carBox.centerX(); y = 6 * d; }    // Atlas: over its middle column, above the chip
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
        if (ptN == 0 || particles == P_DUST && !dustOn) return;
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

    /**
     * A still picture of a world: the Themes page previews (with the car from the given side and a sketch of the
     * layout's glass), and since 2.19 the scenery behind a static theme (no car, no sketch, seen from behind the car).
     * arrangement: "glass" (the sketch of the Glass layout's panels) or null.
     */
    static Bitmap preview(Context c, String worldKey, String pose, String arrangement, boolean dark, int pw, int ph, boolean withCar) {
        SceneView v = new SceneView(c, null, worldKey, pose, dark);
        float s = pw / 1280f;
        v.w = pw; v.h = ph;
        v.carBoxGiven = true;
        if ("atlas".equals(arrangement)) {
            v.carBox.set(ATLAS_L * s, ATLAS_T * s, (ATLAS_L + ATLAS_W) * s, (ATLAS_T + ATLAS_H) * s);
            v.photoL = (ATLAS_MID_L - ATLAS_PHOTO_PAD) * s;
            v.photoR = (1280f - ATLAS_MID_INSET + ATLAS_PHOTO_PAD) * s;
        } else if ("front".equals(pose)) v.carBox.set(GF_L * s, GF_T * s, (GF_L + GF_W) * s, (GF_T + GF_H) * s);
        else v.carBox.set(CAR_L * s, CAR_T * s, (CAR_L + CAR_W) * s, (CAR_T + CAR_H) * s);
        v.layoutCamera();
        v.dist = 37.0;
        v.time = 4.2f;
        Bitmap out = Bitmap.createBitmap(pw, ph, withCar ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565);
        Canvas cv = new Canvas(out);
        cv.drawBitmap(v.bg, 0, 0, null);
        v.drawSky(cv);
        v.drawVerge(cv);
        v.drawRoadDetail(cv);
        v.drawMarkings(cv);
        if (v.world == NEON) v.drawGridLines(cv);
        v.collectObjects();
        v.drawShadows(cv, true);
        v.drawObjects(cv);
        if (withCar) {
            v.drawCarLights(cv);
            int id = c.getResources().getIdentifier("front".equals(pose) ? "car_nordic" : "pose_" + pose, "drawable", c.getPackageName());
            if (id != 0) {
                android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options();
                o.inScaled = false;
                Bitmap car = android.graphics.BitmapFactory.decodeResource(c.getResources(), id, o);
                if (car != null) cv.drawBitmap(car, null, v.carBox, new Paint(Paint.FILTER_BITMAP_FLAG));
                if (dark && "front".equals(pose)) {
                    int lid = c.getResources().getIdentifier("lights_nordic", "drawable", c.getPackageName());
                    Bitmap lights = lid == 0 ? null : android.graphics.BitmapFactory.decodeResource(c.getResources(), lid, o);
                    if (lights != null) cv.drawBitmap(lights, null, v.carBox, new Paint(Paint.FILTER_BITMAP_FLAG));
                }
            }
        }
        v.drawParticles(cv, false);
        if (withCar) v.drawParticles(cv, true);
        if (arrangement != null) sketch(cv, arrangement, dark, s);
        if (v.bg != null) v.bg.recycle();
        return out;
    }

    /** The glass panels of a layout, roughly where the real ones are, so the previews tell the layouts apart. */
    private static void sketch(Canvas cv, String arrangement, boolean dark, float s) {
        Paint g = new Paint(Paint.ANTI_ALIAS_FLAG);
        g.setColor(dark ? 0xA00E1420 : 0xB8FFFFFF);
        RectF r = new RectF();
        if ("atlas".equals(arrangement)) {      // the rail, the strip under the car, the map and the player
            float[][] boxes = {{14, 14, 142, 634}, {154, 538, 854, 634}, {866, 14, 1266, 426}, {866, 438, 1266, 634}};
            for (float[] b : boxes) { r.set(b[0] * s, b[1] * s, b[2] * s, b[3] * s); cv.drawRoundRect(r, 24 * s, 24 * s, g); }
            return;
        }
        float pad = 18 * s, top = 0;
        r.set(1280 * s - pad - 356 * s, top + pad, 1280 * s - pad, top + pad + 64 * s); cv.drawRoundRect(r, 32 * s, 32 * s, g);
        r.set(1280 * s - pad - 230 * s, top + 94 * s, 1280 * s - pad, top + 158 * s); cv.drawRoundRect(r, 32 * s, 32 * s, g);
        r.set(pad, top + 648 * s - pad - 96 * s, 1280 * s - pad, top + 648 * s - pad); cv.drawRoundRect(r, 24 * s, 24 * s, g);
    }
}
