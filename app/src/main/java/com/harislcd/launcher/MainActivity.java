package com.harislcd.launcher;

import android.Manifest;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.ContentObserver;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends AppCompatActivity implements SensorEventListener, LocationListener {

    // ---- the real apps on this unit (safe to change) ----
    private static final String PKG_RADIO    = "com.imotor.fmam";
    private static final String PKG_AUTO     = "com.imotor.phoneconnect";   // Android Auto / phone link
    private static final String PKG_YOUTUBE  = "com.google.android.youtube";
    private static final String PKG_EQ       = "com.imotor.soundequalizer";
    private static final String PKG_SETTINGS = "com.android.settings";
    private static final String PKG_MUSIC    = "com.imotor.music";
    private static final String PKG_BT       = "com.imotor.btmusic";

    private static final String[] DIRS = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};

    /** The home screen while it is in front (for the welcome and goodbye of 2.31), else null. */
    static MainActivity front;

    // default location (used until GPS gives a fix): Lahore
    private double lat = 31.52, lon = 74.36;   // city-level default until GPS has a fix

    private SensorManager sensorManager;
    private Sensor rotation;
    private LocationManager locationManager;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final float[] rotMatrix = new float[9];
    private final float[] orientation = new float[3];
    private float smoothHeading = 0f;
    private boolean weatherLoaded = false;
    private float smoothSpeed = 0f;
    private int shownSpeed = 0;
    private String appliedMode = "classic";   // the theme this screen was built with
    private String appliedAccent = "";        // and the accent colour (2.31)
    private String appliedBg;                 // and its background (null: a static theme's own)
    private String appliedBgTime;             // 2.25: day, night or auto for the background (Themes page)
    private boolean appliedBigAuto;           // 2.36: the big Android Auto map in Glass (Car LCD settings)
    private boolean appliedCar = true;        // 2.32: the car shown in a static theme (Car LCD settings)

    private TextView txtTime, txtAmpm, txtGreeting, txtDate, txtSpeed, txtHeadingCard, txtHeadingDeg;
    private TextView txtDriveTime;    // 2.31, Atlas: this trip's driving time in its strip
    private TextView txtTemp, txtCond, txtHigh, txtLow;
    private CompassView compass;
    private MapTile mapTile;                 // 2.31: the map in the Android Auto tile
    private HomeExtras extras;
    private Annotate annotate;
    private SceneView scene;                  // the moving world of the Drive themes, null in the others
    private final Reverse reverse = new Reverse();
    private boolean reverseShown = false;

    private int ticks;

    private final Runnable clockTick = new Runnable() {
        @Override public void run() {
            updateClock();
            // Now Playing follows the players' own change notices (watchSessions); this slow look is only a safety net
            // for a player that sends none. 2.20 and earlier asked every second, which fetched the whole song data,
            // album art included, across processes each time: steady work the unit's slow chip felt (2.21).
            if (ticks++ % 3 == 0) refreshNowPlaying();
            if (extras != null) extras.tick();
            maybeWeather();
            noFixNoSpeed();
            updateGear();
            if (glance != null) glance.tick(lat, lon);
            parkedClock();
            ui.postDelayed(this, 1000);
        }
    };

    private final ContentObserver lightsObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) { /* handled by followLights(), which waits for a steady signal */ }
    };

    @Override
    protected void attachBaseContext(android.content.Context base) { super.attachBaseContext(Scale.wrap(base)); }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        appliedMode = ThemeStore.theme(this);
        appliedAccent = ThemeStore.accent(this);
        setTheme(ThemeStore.style(this, appliedMode));
        ThemeStore.applyAccent(this);
        ThemeStore.applyNight(this);
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        buildScreen();
        builtNight = getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;

        sensorManager = (SensorManager) getSystemService(SENSOR_SERVICE);
        if (sensorManager != null) rotation = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        locationManager = (LocationManager) getSystemService(LOCATION_SERVICE);

        ensureLocationPermission();
        updateClock();
        lastWeather();
        maybeWeather();
    }

    /**
     * 2.34: the weather last loaded, if it is under 6 hours old, until a fresh one comes. With wireless Android Auto the
     * unit has no internet (its Wi-Fi is busy with the phone), and the owner's screen showed "--°" all drive.
     */
    private void lastWeather() {
        if (wTemp != null) return;
        android.content.SharedPreferences pr = getSharedPreferences("carlcd", MODE_PRIVATE);
        long at = pr.getLong("wx_at", 0);
        if (at == 0 || System.currentTimeMillis() - at > 6 * 3600_000L || System.currentTimeMillis() < at) return;
        wTemp = pr.getString("wx_t", null);
        if (wTemp == null) return;
        wCond = pr.getString("wx_c", ""); wHigh = pr.getString("wx_h", ""); wLow = pr.getString("wx_l", "");
        wCode = pr.getInt("wx_code", -1);
        set(txtTemp, wTemp); set(txtCond, wCond); set(txtHigh, wHigh); set(txtLow, wLow);
        if (glance != null) glance.setWeather(wTemp, wCond);
    }

    private boolean probed;

    /**
     * 2.25: in a dynamic layout the clock stands straight on the scene. With the background kept at day or night
     * (ThemeStore.bgTime) the scene can be dark while the panels are light, or the other way round, so the clock and
     * date take the scene's colours, not the panels'.
     */
    private void clockOnScene() {
        if (!ThemeStore.isDrive(appliedMode)) return;
        boolean sceneDark = SceneView.isNight(this);
        boolean uiDark = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;     // what the panels' colours were taken for
        if (sceneDark == uiDark) return;
        int fg = sceneDark ? 0xFFF4F6FA : 0xFF14171C, muted = sceneDark ? 0xFFBAC2CE : 0xFF4A5260;
        int halo = sceneDark ? 0xFF03050C : 0xFFFAFCFF;
        if ("atlas".equals(ThemeStore.arrangement(appliedMode))) {     // 2.32: the clock is in a panel; the words on the scene are tagged
            recolourOnScene(findViewById(android.R.id.content), fg, muted, halo);
            return;
        }
        for (int id : new int[]{R.id.txt_time, R.id.txt_ampm, R.id.txt_date}) {
            android.widget.TextView t = findViewById(id);
            if (t == null) continue;
            t.setTextColor(id == R.id.txt_time ? fg : muted);
            if (t.getShadowRadius() > 0) t.setShadowLayer(t.getShadowRadius(), 0, 0, halo);
        }
    }

    private static void recolourOnScene(View v, int fg, int muted, int halo) {
        if (v instanceof android.widget.TextView && v.getTag() instanceof String && ((String) v.getTag()).startsWith("onscene")) {
            android.widget.TextView t = (android.widget.TextView) v;
            t.setTextColor("onscene".equals(v.getTag()) ? fg : muted);
            if (t.getShadowRadius() > 0) t.setShadowLayer(t.getShadowRadius(), 0, 0, halo);
        } else if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) recolourOnScene(g.getChildAt(i), fg, muted, halo);
        }
    }

    /** Lays out the home screen and wires every control (from onCreate, and again in place on a light / dark change). */
    private void buildScreen() {
        hiddenCar = null;
        setContentView(ThemeStore.layout(appliedMode));
        appliedBg = ThemeStore.background(this, appliedMode);
        appliedBgTime = ThemeStore.bgTime(this);
        appliedCar = ThemeStore.flag(this, "f_car", true);
        boolean carShown = showCar();
        showCarName();
        if (!ThemeStore.isDrive(appliedMode) && appliedBg != null) addScenery(appliedBg, carShown);
        Diag.log("home", "open, theme " + appliedMode + ", mode " + ThemeStore.mode(this) + ", " + (ThemeStore.isDark(this) ? "dark" : "light"));

        txtTime = findViewById(R.id.txt_time);
        txtAmpm = findViewById(R.id.txt_ampm);
        txtGreeting = findViewById(R.id.txt_greeting);
        txtDate = findViewById(R.id.txt_date);
        txtDriveTime = findViewById(R.id.txt_drive_time);
        clockOnScene();
        txtSpeed = findViewById(R.id.txt_speed);
        txtHeadingCard = findViewById(R.id.txt_heading_card);
        txtHeadingDeg = findViewById(R.id.txt_heading_deg);
        txtTemp = findViewById(R.id.txt_temp);
        txtCond = findViewById(R.id.txt_cond);
        txtHigh = findViewById(R.id.txt_high);
        txtLow = findViewById(R.id.txt_low);
        compass = findViewById(R.id.compass_view);           // no theme shows the dial since 2.17; kept if one does again
        if (compass != null) compass.setPosition(lat, lon);   // Qibla marker; the city-level default is close enough until GPS has a fix
        // the compass is an icon like the apps (2.17): a tap on it (or on the heading next to it) opens the big one
        View.OnClickListener big = v -> startActivity(new Intent(this, CompassActivity.class)
                .putExtra(CompassActivity.HEADING, shownHeading).putExtra(CompassActivity.KNOWN, headingKnown)
                .putExtra(CompassActivity.LAT, lat).putExtra(CompassActivity.LON, lon));
        View compassIcon = findViewById(R.id.btn_compass);
        if (compassIcon != null) compassIcon.setOnClickListener(big);
        if (compass != null) {
            compass.setFocusable(true);
            compass.setContentDescription("Compass");
            compass.setOnClickListener(big);
        }
        // the heading text is a second place to touch, not a second stop for the remote
        for (TextView t : new TextView[]{txtHeadingCard, txtHeadingDeg}) {
            if (t == null) continue;
            t.setOnClickListener(big);
            t.setFocusable(false);
        }
        setupNowPlaying();
        extras = new HomeExtras(this);
        if (glance != null) glance.release();
        glance = new Glance(this, findViewById(android.R.id.content));       // the next prayer under the date, and banners (2.29)
        glance.setWeather(wTemp, wCond);
        if (annotate != null) annotate.release();
        annotate = new Annotate(this, findViewById(android.R.id.content));   // the pen button: draw on the screen
        wireWeather();
        wireClock();
        if (blackout != null) findViewById(android.R.id.content).setVisibility(View.INVISIBLE);   // rebuilt while black
        scene = findViewById(R.id.scene_view);
        if (scene != null && !probed) { probed = true; reverse.probe(this); }
        // a tap on the speed opens the trip computer
        if (txtSpeed != null) {
            txtSpeed.setOnClickListener(v -> startActivity(new Intent(this, DriveActivity.class)));
            // a single digit is too small a target for a finger in a moving car: its touch area is at least 96 x 72 dp
            final View sp = txtSpeed;
            sp.post(() -> {
                android.graphics.Rect r = new android.graphics.Rect(0, 0, sp.getWidth(), sp.getHeight());
                r.inset(-Math.max(0, (dp(96) - r.width()) / 2), -Math.max(0, (dp(72) - r.height()) / 2));
                // the delegate goes on the first parent the grown area fits in (a wrap_content parent clips touches)
                android.view.ViewGroup host = (android.view.ViewGroup) sp.getParent();
                android.graphics.Rect inHost = new android.graphics.Rect(r);
                host.offsetDescendantRectToMyCoords(sp, inHost);
                while ((inHost.left < 0 || inHost.top < 0 || inHost.right > host.getWidth() || inHost.bottom > host.getHeight())
                        && host.getParent() instanceof android.view.ViewGroup && host.getId() != android.R.id.content) {
                    host = (android.view.ViewGroup) host.getParent();
                    inHost.set(r);
                    host.offsetDescendantRectToMyCoords(sp, inHost);
                }
                host.setTouchDelegate(new android.view.TouchDelegate(inHost, sp));
            });
        }

        // rail
        launchOn(R.id.item_music, PKG_MUSIC);
        findViewById(R.id.item_apps).setOnClickListener(v -> startActivity(new Intent(this, AppsActivity.class)));
        set(findViewById(R.id.txt_theme), "Themes");
        findViewById(R.id.item_theme).setOnClickListener(v -> startActivity(new Intent(this, ThemesActivity.class)));
        // 2.35 (the owner: the home screen's Settings should open our settings): Car LCD settings, which has a button to
        // the unit's own settings at the top; holding it still opens Developer options
        findViewById(R.id.item_settings).setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        // 2.31, Atlas: Home / Work on the map start the navigation to the places kept on the Drive page
        placeButton(R.id.btn_place_home, "home", "Home");
        placeButton(R.id.btn_place_work, "work", "Work");
        // long-press Settings: jump to Developer options (where Wireless debugging lives)
        findViewById(R.id.item_settings).setOnLongClickListener(v -> {
            try {
                startActivity(new Intent(Intent.ACTION_MAIN)
                        .setClassName(PKG_SETTINGS, PKG_SETTINGS + ".Settings$DevelopmentSettingsDashboardActivity")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception e) {
                Diag.err("home", "developer options", e);
                Toast.makeText(this, "Developer options not available", Toast.LENGTH_SHORT).show();
            }
            return true;
        });

        // dock (YouTube opens at any time; there is no parking lock)
        launchOn(R.id.tile_radio, PKG_RADIO);
        launchOn(R.id.tile_bt, PKG_BT);
        // these two have no normal launcher entry of their own, so open the exact screen
        bigAuto();
        componentOn(R.id.tile_auto, PKG_AUTO, PKG_AUTO + ".AndroidAuto");
        if (mapTile != null) mapTile.release();                 // the screen before a light/dark rebuild
        mapTile = MapTile.attach(this, findViewById(R.id.tile_auto));
        if (mapTile != null) {
            if (havePosition) mapTile.setPosition(lat, lon, Float.NaN);
            else try {                       // until the first fix: the last place Android knows, for the map only
                LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
                Location last = lm == null ? null : lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                if (last == null && lm != null) last = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                if (last != null) mapTile.setPosition(last.getLatitude(), last.getLongitude(), Float.NaN);
            } catch (SecurityException | IllegalArgumentException ignored) { }
        }
        componentOn(R.id.tile_eq, PKG_EQ, PKG_EQ + ".MainActivity");
        launchOn(R.id.tile_youtube, PKG_YOUTUBE);
    }

    /**
     * Light / dark (2.21): the manifest lets this screen handle uiMode itself, so a change of the car lights no longer
     * makes Android close the screen and open it again, which left a black frame between the two. AppCompat has already
     * switched the resources and applied the theme again; the screen is laid out anew in the same window, what it was
     * showing is put back, and the picture of the old screen fades out over it.
     */
    @Override
    public void onConfigurationChanged(@NonNull android.content.res.Configuration conf) {
        super.onConfigurationChanged(conf);
        int night = conf.uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK;
        if (night == builtNight) return;
        builtNight = night;
        Diag.log("home", "rebuilt for " + (night == android.content.res.Configuration.UI_MODE_NIGHT_YES ? "dark" : "light"));
        getTheme().applyStyle(ThemeStore.style(this, appliedMode), true);
        ThemeStore.applyAccent(this);             // its shade follows the cards: bright on dark ones
        windowFromTheme();
        if (extras != null) extras.release();
        buildScreen();
        // what the screen was showing
        if (wTemp != null) {
            set(txtTemp, wTemp); set(txtCond, wCond); set(txtHigh, wHigh); set(txtLow, wLow);
        }
        set(txtSpeed, String.valueOf(shownSpeed));
        if (extras != null) extras.setSpeed(shownSpeed);
        GaugeView gauge = findViewById(R.id.gauge_view);
        if (gauge != null) gauge.setSpeed(shownSpeed);
        CarView car = findViewById(R.id.car_view);
        if (scene == null && car != null) car.setSpeed(shownSpeed);
        if (headingKnown) showHeading(shownHeading);
        npShown = null;
        refreshNowPlaying();
        updateClock();
        updateGear();
    }

    /** The window's own parts follow the theme too: the status and navigation bars and the window background. */
    private void windowFromTheme() {
        android.content.res.TypedArray t = getTheme().obtainStyledAttributes(new int[]{
                android.R.attr.statusBarColor, android.R.attr.navigationBarColor, android.R.attr.windowLightStatusBar,
                android.R.attr.windowBackground, android.R.attr.windowLightNavigationBar});
        try {
            android.view.Window w = getWindow();
            w.setStatusBarColor(t.getColor(0, w.getStatusBarColor()));
            w.setNavigationBarColor(t.getColor(1, w.getNavigationBarColor()));
            android.graphics.drawable.Drawable bg = t.getDrawable(3);
            if (bg != null) w.setBackgroundDrawable(bg);
            View d = w.getDecorView();
            int f = d.getSystemUiVisibility();
            f = t.getBoolean(2, false) ? f | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR : f & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (android.os.Build.VERSION.SDK_INT >= 26)
                f = t.getBoolean(4, false) ? f | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : f & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            d.setSystemUiVisibility(f);
        } catch (Exception e) {
            Diag.err("home", "window colours", e);
        } finally { t.recycle(); }
    }

    private int builtNight = -1;
    private String wTemp, wCond, wHigh, wLow;      // the weather last shown, for a rebuilt screen

    // ---------- themes ----------

    /**
     * A static theme with a scenery chosen for it (2.19): the world as a still picture behind the layout (drawn once and
     * kept, Previews), under a veil of the theme's own screen colour so its text stays readable; the theme's own
     * background and pattern make way for it.
     */
    /**
     * 2.32 (the owner: "give an option to remove the car"): the car can be taken off the home screen (`f_car`, Car LCD
     * settings › Look); since 2.35 in the dynamic layouts too (the owner: "it should be removed in both"), where the
     * moving scene drops its lamps' beam, reversing aids and spray with it. It is only made invisible, so nothing else
     * moves, and so are the plain decoration views beside it (the halo or floor glow under it). Returns whether a car shows.
     */
    private boolean showCar() {
        View car = findViewById(R.id.car_view);
        if (car == null) return false;
        if (ThemeStore.flag(this, "f_car", true)) return true;
        car.setVisibility(View.INVISIBLE);
        if (car.getParent() instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) car.getParent();
            for (int i = 0; i < g.getChildCount(); i++) {
                View v = g.getChildAt(i);
                if (v.getClass() == View.class && v.getBackground() != null) v.setVisibility(View.INVISIBLE);
            }
        }
        // 2.35: the card the car stood in (Nordic, Trail, ...) no longer stands empty: when it held only the car, or the
        // car filled a good part of it, it lets the background through (over a picture, Scrim then shades the words
        // left in it). Sizes are known only once laid out; this runs before the scenery's own listener.
        hiddenCar = car;
        final android.view.ViewTreeObserver.OnGlobalLayoutListener[] once = new android.view.ViewTreeObserver.OnGlobalLayoutListener[1];
        once[0] = () -> {
            if (car.getWidth() == 0) return;
            car.getViewTreeObserver().removeOnGlobalLayoutListener(once[0]);
            clearCarCard();
        };
        car.getViewTreeObserver().addOnGlobalLayoutListener(once[0]);
        return false;
    }

    private View hiddenCar;                   // 2.35: the car made invisible, until its card has been cleared

    /** Once laid out, a card the hidden car filled lets the background through (called by whichever listener runs first). */
    private void clearCarCard() {
        View carV = hiddenCar;
        if (carV == null || carV.getWidth() == 0) return;
        hiddenCar = null;
        {
            android.view.ViewParent up = carV.getParent();
            View root = findViewById(android.R.id.content);
            for (int k = 0; k < 3 && up instanceof android.view.ViewGroup && up != root; k++) {
                android.view.ViewGroup g = (android.view.ViewGroup) up;
                if (g.getBackground() != null && Scrim.solid(g.getBackground())) {
                    long cardA = (long) g.getWidth() * g.getHeight(), carA = (long) carV.getWidth() * carV.getHeight();
                    long screenA = (long) root.getWidth() * root.getHeight();
                    if (cardA < screenA * 0.8f && (onlyDecor(g, carV) || carA >= cardA * 0.3f)) g.setBackground(null);
                    break;
                }
                up = g.getParent();
            }
        }
    }

    /** Holds nothing but the car and plain decorations (no words, no controls)? */
    private static boolean onlyDecor(View v, View car) {
        if (v == car) return true;
        if (v instanceof TextView || v.isClickable() || v instanceof GaugeView || v instanceof DialClockView || v instanceof SceneView) return false;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (!onlyDecor(g.getChildAt(i), car)) return false;
        }
        return true;
    }

    /**
     * 2.33 (the owner: "Why I can't set the car name?"): the make and model from Car LCD settings › Your car, in the
     * layouts that name the car (Atlas: make over model; Gazette, Kumiko, Trail: the model in capitals).
     */
    private void showCarName() {
        String make = Welcome.make(this), model = Welcome.model(this);
        TextView t = findViewById(R.id.txt_car_make);
        if (t != null) t.setText(make);
        t = findViewById(R.id.txt_car_model);
        if (t != null) t.setText(model.isEmpty() ? make : model);
        t = findViewById(R.id.txt_car_title);
        if (t != null) t.setText((model.isEmpty() ? make : model).toUpperCase(java.util.Locale.getDefault()));
        View car = findViewById(R.id.car_view);
        if (car != null) car.setContentDescription((make + " " + model).trim());
    }

    /** The world or photo behind a static theme; blurred where the car stands in front of it (2.32), sharp without it. */
    private void addScenery(String world, boolean blur) {
        android.view.ViewGroup content = findViewById(android.R.id.content);
        if (content == null || content.getChildCount() == 0) return;
        View layoutRoot = content.getChildAt(0);
        layoutRoot.setBackground(null);
        hidePatterns(layoutRoot);
        android.widget.ImageView pic = new android.widget.ImageView(this);
        pic.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
        content.addView(pic, 0, new android.widget.FrameLayout.LayoutParams(-1, -1));
        boolean dark = SceneView.isNight(this);
        // 2.35: no flat veil over the whole picture (it washed every photo out, "slightly blurred" to the owner): the
        // theme's own screen colour comes back softly only under the words and icons that stand straight on it (Scrim)
        final android.view.ViewTreeObserver.OnGlobalLayoutListener[] once = new android.view.ViewTreeObserver.OnGlobalLayoutListener[1];
        once[0] = () -> {
            if (content.getWidth() == 0 || layoutRoot.getWidth() == 0) return;
            layoutRoot.getViewTreeObserver().removeOnGlobalLayoutListener(once[0]);
            clearCarCard();                                   // before the shading looks for words standing on the picture
            int w = content.getWidth(), h = content.getHeight();
            if (blur) Previews.stillBlurred(pic, this, world, dark, w, h); else Previews.still(pic, this, world, dark, w, h);
            try {
                int veil = ThemeStore.color(this, R.attr.cScreenTop);
                boolean darkTheme = ThemeStore.isDark(this);
                android.graphics.Bitmap sc = Scrim.make(w, h, Scrim.loose(layoutRoot, content), veil,
                        darkTheme ? 0x38 : 0x20, darkTheme ? 0xC0 : 0xB4, getResources().getDisplayMetrics().density);
                android.graphics.drawable.BitmapDrawable d = new android.graphics.drawable.BitmapDrawable(getResources(), sc);
                d.setFilterBitmap(true);
                pic.setForeground(d);
            } catch (Throwable e) {
                Diag.err("home", "scrim", e);
                int veil = ThemeStore.color(this, R.attr.cScreenTop);
                pic.setForeground(new android.graphics.drawable.ColorDrawable((veil & 0x00FFFFFF) | 0x73000000));
            }
        };
        layoutRoot.getViewTreeObserver().addOnGlobalLayoutListener(once[0]);
    }

    private static void hidePatterns(View v) {
        if (v instanceof BackdropView) { v.setVisibility(View.INVISIBLE); return; }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) hidePatterns(g.getChildAt(i));
        }
    }

    /** Not every theme's layout shows every field. */
    private static void set(TextView t, CharSequence s) {
        if (t != null && !s.toString().contentEquals(t.getText())) t.setText(s);   // no redraw when nothing changed
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    // ---------- now playing ----------

    private MediaSessionManager sessions;
    private ComponentName listenerName;
    private MediaController player;          // whichever app is playing (or was last), null if none
    private TextView npTitle, npSub;
    private ImageView npPlay;
    private String npShown = "";

    private void setupNowPlaying() {
        npTitle = findViewById(R.id.np_title);
        if (npTitle != null) npTitle.setSelected(true);   // lets a long title scroll
        npSub = findViewById(R.id.np_sub);
        npPlay = findViewById(R.id.np_play);
        sessions = (MediaSessionManager) getSystemService(MEDIA_SESSION_SERVICE);
        listenerName = new ComponentName(this, MediaListener.class);
        View prev = findViewById(R.id.np_prev), next = findViewById(R.id.np_next), root = findViewById(R.id.np_root);
        if (prev != null) prev.setOnClickListener(v -> control(android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS));
        if (next != null) next.setOnClickListener(v -> control(android.view.KeyEvent.KEYCODE_MEDIA_NEXT));
        if (npPlay != null) npPlay.setOnClickListener(v -> {
            if (player == null) { launch(PKG_MUSIC); return; }
            control(android.view.KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE);
        });
        // 2.31: a tap on the card opens the full-screen music page (its "Open" button goes to the player's own screen)
        if (root != null) root.setOnClickListener(v -> {
            Diag.log("open", "music page");
            startActivity(new Intent(this, MusicActivity.class));
        });
    }


    /** Previous, next, play / pause, to whichever player is playing (see Player.control). */
    private void control(int key) {
        Player.control(this, player, key);
        npSoon();
    }

    /** Called when a player reports a change, and every 3 s: shows the app that is playing, its track and play/pause. */
    private void refreshNowPlaying() {
        if (npTitle == null || sessions == null) return;
        MediaController best = Player.pick(this);
        player = best;
        Player.Track t = Player.read(this, best);
        if (extras != null) extras.setArt(Player.art(t.md), t.title);
        String key = t.key();
        if (key.equals(npShown)) return;
        npShown = key;
        Diag.log("np", best == null ? "nothing playing" : best.getPackageName() + (t.playing ? " playing: " : " paused: ") + t.title);
        npTitle.setText(t.title);
        set(npSub, t.sub);
        songLine = t.playing && best != null ? (a(t.sub) ? t.title + "  ·  " + t.sub : t.title) : "";
        if (npPlay != null) npPlay.setImageResource(t.playing ? R.drawable.ic_pause : R.drawable.ic_play);
    }

    // ---------- Now Playing change notices ----------

    private final java.util.List<MediaController> watched = new java.util.ArrayList<>();
    private final Runnable npNow = this::refreshNowPlaying;

    private void npSoon() {
        ui.removeCallbacks(npNow);
        ui.postDelayed(npNow, 150);                 // a burst of notices (a new song: state, then data) is one refresh
    }

    private final MediaController.Callback npCallback = new MediaController.Callback() {
        @Override public void onPlaybackStateChanged(@Nullable PlaybackState state) { npSoon(); }
        @Override public void onMetadataChanged(@Nullable MediaMetadata metadata) { npSoon(); }
        @Override public void onSessionDestroyed() { npSoon(); }
    };

    private final MediaSessionManager.OnActiveSessionsChangedListener sessionsChanged = list -> { watch(list); npSoon(); };

    private void watch(@Nullable java.util.List<MediaController> list) {
        for (MediaController c : watched) { try { c.unregisterCallback(npCallback); } catch (Exception ignored) {} }
        watched.clear();
        if (list == null) return;
        for (MediaController c : list) {
            try { c.registerCallback(npCallback, ui); watched.add(c); } catch (Exception ignored) {}
        }
    }

    private void watchSessions(boolean on) {
        if (sessions == null) return;
        try {
            if (on) {
                sessions.addOnActiveSessionsChangedListener(sessionsChanged, listenerName, ui);
                watch(sessions.getActiveSessions(listenerName));
            } else {
                sessions.removeOnActiveSessionsChangedListener(sessionsChanged);
                watch(null);
            }
        } catch (SecurityException e) { /* no notification access yet: the slow look reports it */ }
    }

    // ---------- app launching ----------

    private void launchOn(int viewId, final String pkg) {
        View v = findViewById(viewId);
        if (v != null) v.setOnClickListener(x -> launch(pkg));
    }

    private void componentOn(int viewId, final String pkg, final String cls) {
        View v = findViewById(viewId);
        if (v == null) return;
        v.setOnClickListener(x -> {
            Intent i = new Intent(Intent.ACTION_MAIN).setClassName(pkg, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(i);
                Diag.log("open", cls);
            } catch (Exception e) {
                Diag.err("open", cls, e);
                launch(pkg);
            }
        });
    }

    private void launch(String pkg) {
        Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) {
            Diag.log("open", pkg + " is not installed");
            Toast.makeText(this, "App not installed: " + pkg, Toast.LENGTH_SHORT).show();
            return;
        }
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
            Diag.log("open", pkg);
        } catch (Exception e) {
            Diag.err("open", pkg, e);
            Toast.makeText(this, "Can't open that app", Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Auto mode follows the car's lights, but the unit's lights signal can blip for a moment.
     * Only switch once the new state has held for two checks in a row (about two seconds).
     */
    private int lightsStreak = 0;
    // The car's lamps on the screen follow its real parking lights, steadied the same way (two checks in a row).
    private Boolean carLamps = null;
    private int lampsStreak = 0;

    private void followLights() {
        boolean signal = ThemeStore.lightsOn(this);
        if (carLamps == null) carLamps = signal;
        else if (signal != carLamps) {
            if (++lampsStreak >= 2) { lampsStreak = 0; carLamps = signal; Diag.log("lights", "car lamps " + (signal ? "on" : "off")); }
        } else lampsStreak = 0;
        CarView car = findViewById(R.id.car_view);
        if (car != null) car.followLights(carLamps);
        boolean want = ThemeStore.isDark(this);
        boolean now = androidx.appcompat.app.AppCompatDelegate.getDefaultNightMode()
                == androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES;
        if (want == now) { lightsStreak = 0; return; }
        if (++lightsStreak >= 2) {
            lightsStreak = 0;
            Diag.log("lights", "switching to " + (want ? "dark" : "light") + ", mode " + ThemeStore.mode(this)
                    + ", lights signal " + (ThemeStore.lightsOn(this) ? 1 : 0));
            HomeExtras.captureFade(this);
            ThemeStore.applyNight(this);
        }
    }

    /** A Home / Work button: navigates to that place, or opens the Drive page to set it if it is not set yet. */
    private void placeButton(int id, String key, String name) {
        View b = findViewById(id);
        if (b == null) return;
        b.setOnClickListener(v -> {
            if (!DriveActivity.navigateToPlace(this, key, name)) {
                Toast.makeText(this, name + " is not set yet: set it on the Drive page", Toast.LENGTH_LONG).show();
                startActivity(new Intent(this, DriveActivity.class));
            }
        });
    }

    // ---------- clock ----------

    private void updateClock() {
        followLights();
        Date now = new Date();
        set(txtTime, new SimpleDateFormat("h:mm", Locale.US).format(now));
        set(txtAmpm, new SimpleDateFormat("a", Locale.US).format(now).toUpperCase(Locale.US));
        // a layout's narrow date (Atlas's strip) says it in a shorter form: "Wed 30 Dec"
        boolean narrow = txtDriveTime != null;
        set(txtDate, new SimpleDateFormat(narrow ? "EEE d MMM" : "EEEE, MMMM d", Locale.US).format(now));
        if (txtDriveTime != null) {
            long min = Trip.driveMs / 60_000;
            set(txtDriveTime, min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min");
        }
        int hour = Integer.parseInt(new SimpleDateFormat("H", Locale.US).format(now));
        String part = hour < 12 ? "Good morning" : hour < 17 ? "Good afternoon" : hour < 21 ? "Good evening" : "Good night";
        set(txtGreeting, part);
    }

    // ---------- location / speed ----------

    private void ensureLocationPermission() {
        if (!Loc.granted(this)) {
            ActivityCompat.requestPermissions(this, Loc.PERMS, 1);     // both: Android 12+ refuses precise alone
        } else {
            startLocation();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == 1 && Loc.granted(this)) startLocation();     // precise or only approximate
    }

    private void startLocation() {
        if (locationManager == null || !Loc.granted(this)) return;
        if (Loc.listen(locationManager, this, 1000, 5000)) {
            boolean on = false;
            try { on = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER); } catch (Exception ignored) {}
            Diag.log("gps", "listening, gps " + (on ? "on" : "off"));
        }
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        lat = location.getLatitude();
        lon = location.getLongitude();
        if (compass != null) compass.setPosition(lat, lon);
        if (LocationManager.GPS_PROVIDER.equals(location.getProvider())) {
            Diag.logChange("gps-fix", "gps has a fix");   // the position itself is never written down
            lastFixAt = android.os.SystemClock.elapsedRealtime();
            float raw = location.hasSpeed() ? location.getSpeed() * 3.6f : 0f;
            float kmh = steadySpeed(raw);
            Trip.onFix(this, location, kmh, raw);
            reverse.onFix(raw, location.hasBearing(), location.getBearing());
            Trip.here = new double[]{lat, lon};
            ThemeStore.saveSunPlace(this, lat, lon);      // for the sunrise / sunset mode (rounded, never logged)
            if (extras != null) extras.setSpeed((int) kmh);
            if (shownSpeed != (int) kmh) {
                shownSpeed = (int) kmh;
                set(txtSpeed, String.valueOf(shownSpeed));
                CarView car = findViewById(R.id.car_view);
                if (scene == null && car != null) car.setSpeed(shownSpeed);   // the wheels turn as fast as the car goes
                GaugeView gauge = findViewById(R.id.gauge_view);
                if (gauge != null) gauge.setSpeed(shownSpeed);   // the dial of the gauge themes
            }
            lastRawKmh = raw;
            updateGear();
            // Head units often have no magnetometer: use the GPS direction of travel instead.
            if (rotation == null && location.hasBearing() && kmh > 3f) showHeading(location.getBearing());
            if (mapTile != null) {
                if (location.hasBearing() && kmh > 3f) mapTile.setPosition(lat, lon, location.getBearing());
                else { mapTile.setPosition(lat, lon, Float.NaN); if (kmh < 1f) mapTile.stopped(); }
            }
        } else if (mapTile != null) mapTile.setPosition(lat, lon, Float.NaN);
        havePosition = true;
        maybeWeather();
    }

    private float lastRawKmh = 0f;

    /**
     * The Drive themes' world moves with the car: forward at its speed, backwards while it reverses (the unit's own
     * reverse signal if it has one, otherwise worked out from GPS; see Reverse). Reversing is slow, often below the
     * 3 km/h the shown speed counts as standing, so the scene gets at least a crawl then.
     */
    private void updateGear() {
        if (scene == null) return;
        Boolean v = reverse.vendor(this);
        boolean r = v != null ? v : reverse.gpsReversing();
        if (r != reverseShown) {
            reverseShown = r;
            if (r) wake();                                        // reversing: the screen comes back on
            Diag.log("reverse", r ? "showing the car reversing" : "showing the car going forward");
        }
        int k = r ? Math.max(shownSpeed, Math.round(lastRawKmh)) : shownSpeed;
        scene.setDrive(k, r);
    }

    /**
     * GPS speed wanders by a km/h or two even when the car is standing still. This turns the raw
     * reading into a steady whole number: crawl speeds count as stopped, readings are averaged,
     * and the shown number only moves once the average is clearly past the next value.
     */
    private float steadySpeed(float rawKmh) {
        if (rawKmh < 3f) rawKmh = 0f;                       // GPS noise while stationary
        smoothSpeed += (rawKmh - smoothSpeed) * 0.4f;       // running average
        if (rawKmh == 0f && smoothSpeed < 1.5f) smoothSpeed = 0f;
        float shown = shownSpeed;
        if (Math.abs(smoothSpeed - shown) >= 0.8f) shown = Math.round(smoothSpeed);
        return shown;
    }

    // GPS switched on after the screen opened (it can still be settling at boot); since 2.35 the listener is registered
    // on it from the start, so this only notes it
    @Override public void onProviderEnabled(@NonNull String provider) { Diag.log("gps", provider + " came on"); }

    /**
     * No GPS fix for 5 s (a car park, a tunnel): the speed goes to 0 and the wheels and the scene stop, instead of
     * staying at the last speed until a fix comes back (2.28).
     */
    private long lastFixAt;

    private void noFixNoSpeed() {
        if (shownSpeed == 0 && lastRawKmh == 0f) return;
        if (android.os.SystemClock.elapsedRealtime() - lastFixAt < 5000) return;
        Diag.log("gps", "no fix for 5 s, speed shown as 0");
        smoothSpeed = 0f;
        lastRawKmh = 0f;
        shownSpeed = 0;
        set(txtSpeed, "0");
        if (extras != null) extras.setSpeed(0);
        CarView car = findViewById(R.id.car_view);
        if (scene == null && car != null) car.setSpeed(0);
        GaugeView gauge = findViewById(R.id.gauge_view);
        if (gauge != null) gauge.setSpeed(0);
    }
    @Override public void onProviderDisabled(@NonNull String provider) {}
    @Override public void onStatusChanged(String provider, int status, Bundle extras) {}

    // ---------- compass ----------

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_ROTATION_VECTOR) return;
        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values);
        SensorManager.getOrientation(rotMatrix, orientation);
        float az = ((float) Math.toDegrees(orientation[0]) + 360f) % 360f;
        // smooth, handling the 0/360 wrap
        float delta = ((az - smoothHeading + 540f) % 360f) - 180f;
        smoothHeading = (smoothHeading + delta * 0.15f + 360f) % 360f;
        showHeading(smoothHeading);
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    private float shownHeading = 0f;
    private boolean headingKnown = false;      // false until the sensor or a moving GPS fix has given one

    private void showHeading(float deg) {
        shownHeading = deg;
        headingKnown = true;
        if (compass != null) compass.setHeading(deg);
        int d = Math.round(deg) % 360;
        set(txtHeadingDeg, d + "°");
        set(txtHeadingCard, DIRS[Math.round(deg / 45f) % 8]);
    }

    // ---------- weather ----------

    // 2.28: one request at a time, a failed one tried again after 20 s, the place's weather once a position is known
    // (before, it kept the default city's), and fresh every 45 minutes. Before 2.28 every GPS fix without weather
    // started another request and every failure its own endless retry: offline, thousands piled up within an hour.
    private boolean weatherBusy, weatherHere;
    private long weatherAt, weatherRetryAt;
    private boolean havePosition;

    private void maybeWeather() {
        long now = android.os.SystemClock.elapsedRealtime();
        if (weatherBusy || now < weatherRetryAt) return;
        if (!weatherLoaded || (havePosition && !weatherHere) || now - weatherAt > 45 * 60_000L) fetchWeather();
    }

    private void fetchWeather() {
        weatherBusy = true;
        final boolean here = havePosition;
        new WeatherClient().fetch(lat, lon, new WeatherClient.Callback() {
            @Override
            public void onWeather(int tempC, int highC, int lowC, String condition, int weatherCode) {
                weatherBusy = false;
                weatherHere = here;
                weatherAt = android.os.SystemClock.elapsedRealtime();
                weatherLoaded = true;
                Diag.logChange("weather", "loaded");
                wTemp = tempC + "°"; wCond = condition; wHigh = highC + "°"; wLow = lowC + "°"; wCode = weatherCode;
                set(txtTemp, wTemp);
                set(txtCond, wCond);
                set(txtHigh, wHigh);
                set(txtLow, wLow);
                if (glance != null) glance.setWeather(wTemp, wCond);
                getSharedPreferences("carlcd", MODE_PRIVATE).edit().putString("wx_t", wTemp).putString("wx_c", wCond)
                        .putString("wx_h", wHigh).putString("wx_l", wLow).putInt("wx_code", wCode)
                        .putLong("wx_at", System.currentTimeMillis()).apply();
            }
            @Override public void onRainSoon(int hoursAhead, int probability) { rainSoon(hoursAhead, probability); }
            @Override public void onError() {
                Diag.logChange("weather", "not loaded, will keep trying");
                // no network yet (common just after the unit boots): the clock's tick tries again in 20 s
                weatherBusy = false;
                weatherRetryAt = android.os.SystemClock.elapsedRealtime() + 20000;
            }
        });
    }

    // ---------- 2.29: the next prayer, the forecast, the rain warning, the parked clock ----------

    private Glance glance;
    private Ambient ambient;
    private long lastTouchAt = android.os.SystemClock.elapsedRealtime();
    private boolean ambientEats;
    private int wCode = -1;
    private String songLine = "";
    private long rainWarnedAt;

    private static boolean a(String s) { return s != null && !s.isEmpty(); }

    /** A tap on the weather (its picture, temperature or words) opens the forecast page. */
    private void wireWeather() {
        View.OnClickListener open = v -> startActivity(new Intent(this, ForecastActivity.class)
                .putExtra(ForecastActivity.LAT, lat).putExtra(ForecastActivity.LON, lon));
        for (int id : new int[]{R.id.img_weather, R.id.txt_temp, R.id.txt_cond, R.id.txt_high, R.id.txt_low}) {
            View v = findViewById(id);
            if (v != null && !v.hasOnClickListeners()) { v.setOnClickListener(open); v.setContentDescription("Weather: tap for the forecast"); }
        }
    }

    /** Rain coming within three hours (and not raining now): a banner once, not again for three hours. */
    private void rainSoon(int hoursAhead, int probability) {
        long now = System.currentTimeMillis();
        if (now - rainWarnedAt < 3 * 3600_000L || glance == null || blackout != null) return;
        rainWarnedAt = now;
        Diag.log("weather", "rain likely in " + hoursAhead + " h (" + probability + "%)");
        String when = hoursAhead == 1 ? "within the hour" : "in about " + hoursAhead + " hours";
        glance.showBanner(R.drawable.ic_cloud_rain, "Rain likely " + when, probability + "% chance  ·  tap for the forecast",
                () -> startActivity(new Intent(this, ForecastActivity.class).putExtra(ForecastActivity.LAT, lat).putExtra(ForecastActivity.LON, lon)));
    }

    /** The parked clock: after some minutes still, untouched, on the home screen; ends when the car moves. */
    private void parkedClock() {
        if (ambient == null) ambient = new Ambient(this);
        if (ambient.isShown()) {
            if (shownSpeed >= 5 || reverseShown) { ambient.hide(); lastTouchAt = android.os.SystemClock.elapsedRealtime(); return; }
            ambient.update(wTemp, wCond, wCode, songLine, lat, lon);
            return;
        }
        int min = Ambient.minutes(this);
        if (min <= 0 || blackout != null || shownSpeed > 0 || reverseShown || !hasWindowFocus()
                || (annotate != null && annotate.isOpen())) return;
        if (android.os.SystemClock.elapsedRealtime() - lastTouchAt < min * 60_000L) return;
        ambient.show();
        ambient.update(wTemp, wCond, wCode, songLine, lat, lon);
    }

    // ---------- blackout (2.28) ----------

    /**
     * The owner, 2026-12-24: "blackout the screen when I don't want light. And tapping again on the screen wakes it up."
     * A tap on the clock (every theme has one) lays a black sheet over everything, turns the backlight as low as the
     * unit allows and hides the system bars; the screen underneath stops drawing. A tap anywhere, any remote key,
     * leaving the home screen or the car going into reverse wakes it.
     */
    private View blackout;

    private void wireClock() {
        View.OnClickListener off = v -> blackOut();
        for (int id : new int[]{R.id.txt_time, R.id.txt_ampm, R.id.txt_date}) {
            View t = findViewById(id);
            if (t != null) { t.setOnClickListener(off); t.setFocusable(false); }
        }
        wireDials(findViewById(android.R.id.content), off);   // the watch dials of Chrono and Bauhaus are the clock there
    }

    private static void wireDials(View v, View.OnClickListener off) {
        if (v instanceof DialClockView) { v.setOnClickListener(off); return; }
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) wireDials(g.getChildAt(i), off);
        }
    }

    private void blackOut() {
        if (blackout != null || (annotate != null && annotate.isOpen())) return;
        android.widget.FrameLayout decor = (android.widget.FrameLayout) getWindow().getDecorView();
        View b = new View(this);
        b.setBackgroundColor(0xFF000000);
        b.setClickable(true);
        b.setOnClickListener(v -> wake());
        b.setContentDescription("Screen off. Tap to wake");
        b.setAlpha(0f);
        decor.addView(b, new android.widget.FrameLayout.LayoutParams(-1, -1));
        blackout = b;
        b.animate().alpha(1f).setDuration(450).withEndAction(() -> {
            if (blackout == b) findViewById(android.R.id.content).setVisibility(View.INVISIBLE);   // nothing draws under it
        });
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_OFF;
        getWindow().setAttributes(lp);
        androidx.core.view.WindowInsetsControllerCompat bars = androidx.core.view.WindowCompat.getInsetsController(getWindow(), decor);
        bars.setSystemBarsBehavior(androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars());
        Diag.log("blackout", "on");
    }

    private void wake() {
        if (blackout == null) return;
        View b = blackout;
        blackout = null;
        findViewById(android.R.id.content).setVisibility(View.VISIBLE);
        WindowManager.LayoutParams lp = getWindow().getAttributes();
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;
        getWindow().setAttributes(lp);
        android.view.View decor = getWindow().getDecorView();
        androidx.core.view.WindowCompat.getInsetsController(getWindow(), decor).show(androidx.core.view.WindowInsetsCompat.Type.systemBars());
        b.setClickable(false);
        b.animate().cancel();
        b.animate().alpha(0f).setDuration(300).withEndAction(() -> ((android.view.ViewGroup) decor).removeView(b));
        Diag.log("blackout", "off");
    }

    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent e) {
        lastTouchAt = android.os.SystemClock.elapsedRealtime();
        if (Welcome.showing()) {                                   // 2.31: a key skips the welcome or goodbye
            if (e.getAction() == android.view.KeyEvent.ACTION_UP) Welcome.hide();
            return true;
        }
        if (ambient != null && ambient.isShown()) {                // the parked clock: any key brings the home screen back
            if (e.getAction() == android.view.KeyEvent.ACTION_UP) ambient.hide();
            return true;
        }
        if (blackout != null) {                                    // any remote key wakes the screen, and does only that
            if (e.getAction() == android.view.KeyEvent.ACTION_UP) wake();
            return true;
        }
        return super.dispatchKeyEvent(e);
    }

    // ---------- swipe to change the background (2.28) ----------

    // The owner, 2026-12-24: "sliding the finger on the screen" changes the background. A sideways slide anywhere on the
    // home screen (not on the pen, not in something that scrolls sideways, not while drawing) steps to the next
    // background of the Backgrounds page, or back to the one before; the controls under the finger get a cancel.
    private float swX, swY;
    private boolean swTrack, swTaken;
    private long swLast;

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent e) {
        lastTouchAt = android.os.SystemClock.elapsedRealtime();
        if (Welcome.showing()) return super.dispatchTouchEvent(e);   // 2.31: its own tap skips it
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_DOWN && ambient != null && ambient.isShown()) {
            ambient.hide();                                       // the touch that ends the parked clock does nothing else
            ambientEats = true;
            return true;
        }
        if (ambientEats) {
            if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP || e.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) ambientEats = false;
            return true;
        }
        if (blackout != null || (annotate != null && annotate.isOpen())) return super.dispatchTouchEvent(e);
        switch (e.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                swX = e.getRawX(); swY = e.getRawY(); swTaken = false;
                swTrack = (annotate == null || !annotate.onPen(swX, swY))
                        && !scrollsSideways(findViewById(android.R.id.content), swX, swY);
                break;
            case android.view.MotionEvent.ACTION_POINTER_DOWN:
                if (!swTaken) swTrack = false;
                break;
            case android.view.MotionEvent.ACTION_MOVE:
                if (swTrack && !swTaken) {
                    float dx = e.getRawX() - swX, dy = e.getRawY() - swY;
                    if (Math.abs(dx) > dp(48) && Math.abs(dx) > 2f * Math.abs(dy)) {
                        swTaken = true;                           // from here the slide is ours: the button under it lets go
                        android.view.MotionEvent c = android.view.MotionEvent.obtain(e);
                        c.setAction(android.view.MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(c);
                        c.recycle();
                    }
                }
                if (swTaken) return true;
                break;
            case android.view.MotionEvent.ACTION_UP:
                if (swTaken) {
                    swTaken = false;
                    float dx = e.getRawX() - swX;
                    if (Math.abs(dx) > dp(100)) stepBackground(dx < 0 ? 1 : -1);
                    return true;
                }
                break;
            case android.view.MotionEvent.ACTION_CANCEL:
                if (swTaken) { swTaken = false; return true; }
                break;
        }
        return super.dispatchTouchEvent(e);
    }

    /** Is there something under this point that scrolls sideways itself (a row of apps, a list)? */
    private static boolean scrollsSideways(View v, float x, float y) {
        if (v == null || v.getVisibility() != View.VISIBLE) return false;
        int[] l = new int[2];
        v.getLocationOnScreen(l);
        if (x < l[0] || y < l[1] || x >= l[0] + v.getWidth() || y >= l[1] + v.getHeight()) return false;
        if (v.canScrollHorizontally(1) || v.canScrollHorizontally(-1)) return true;
        if (v instanceof android.view.ViewGroup) {
            android.view.ViewGroup g = (android.view.ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) if (scrollsSideways(g.getChildAt(i), x, y)) return true;
        }
        return false;
    }

    /** Slide left: the next background of this theme or layout; slide right: the one before (in the Backgrounds page's order). */
    private void stepBackground(int dir) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - swLast < 800) return;                           // one change at a time while the screen is redrawn
        swLast = now;
        java.util.List<String[]> all = ThemeStore.backgroundOrder(this, ThemeStore.isDrive(appliedMode));
        if (all.size() < 2) return;
        int i = 0;
        for (int k = 0; k < all.size(); k++) if (java.util.Objects.equals(all.get(k)[0], appliedBg)) { i = k; break; }
        String[] next = all.get(((i + dir) % all.size() + all.size()) % all.size());
        ThemeStore.saveBackground(this, appliedMode, next[0]);
        Diag.log("background", "swiped to " + next[0]);
        android.widget.Toast.makeText(this, next[1], android.widget.Toast.LENGTH_SHORT).show();
        HomeExtras.captureFade(this);
        recreate();
    }

    private static void readSceneSwitches(View v) {
        if (v instanceof SceneView) ((SceneView) v).readSwitches();
        else if (v instanceof android.view.ViewGroup) for (int i = 0; i < ((android.view.ViewGroup) v).getChildCount(); i++) readSceneSwitches(((android.view.ViewGroup) v).getChildAt(i));
    }

    /** 2.36, the owner: "bigger android auto" in the Glass layouts (Car LCD settings › Look, f_aa_big, off; needs the
     *  map on the tile). The dock's Android Auto tile leaves (the other apps spread out) and the big panel in the space
     *  right of the car becomes the Android Auto tile: same id, tap and map. Off, the layout is as it always was. */
    private void bigAuto() {
        appliedBigAuto = ThemeStore.flag(this, "f_aa_big", false);
        View big = findViewById(R.id.tile_auto_big);
        if (big == null || !appliedBigAuto || !ThemeStore.flag(this, "f_map", true)) return;
        View small = findViewById(R.id.tile_auto);
        if (small != null) { small.setVisibility(View.GONE); small.setId(View.NO_ID); }
        big.setId(R.id.tile_auto);
        big.setVisibility(View.VISIBLE);
    }

    // ---------- lifecycle ----------

    @Override
    protected void onResume() {
        super.onResume();
        showCarName();                                                      // may have changed in Car LCD settings
        if (!ThemeStore.theme(this).equals(appliedMode)                     // changed on the Themes page
                || !java.util.Objects.equals(ThemeStore.background(this, appliedMode), appliedBg)
                || !ThemeStore.bgTime(this).equals(appliedBgTime)
                || ThemeStore.flag(this, "f_car", true) != appliedCar
                || ThemeStore.flag(this, "f_aa_big", false) != appliedBigAuto
                || !ThemeStore.accent(this).equals(appliedAccent)) {
            HomeExtras.captureFade(this);
            recreate();
            return;
        }
        readSceneSwitches(findViewById(android.R.id.content));            // dust, traffic: changed while away
        Diag.log("home", "shown");
        front = this;
        Welcome.maybeShow(this);                  // 2.31: the welcome, when the car has just started
        lightsStreak = 1; lampsStreak = 1;        // a change of the car's lights while away shows at the first check (2.28)
        lastTouchAt = android.os.SystemClock.elapsedRealtime();
        getContentResolver().registerContentObserver(
                Settings.System.getUriFor(ThemeStore.LIGHTS_SETTING), false, lightsObserver);
        ui.post(clockTick);
        watchSessions(true);
        Updater.maybeOffer(this);   // looks for a newer release every few hours
        ui.postDelayed(() -> { if (!isFinishing() && hasWindowFocus()) TrialApps.offerOnce(this); }, 5000);
        if (sensorManager != null && rotation != null) {
            sensorManager.registerListener(this, rotation, SensorManager.SENSOR_DELAY_UI);
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        Diag.log("home", "left");
        if (front == this) front = null;
        wake();                                                   // back on the home screen, it is never black
        if (ambient != null) ambient.hide();
        getContentResolver().unregisterContentObserver(lightsObserver);
        ui.removeCallbacks(clockTick);
        watchSessions(false);
        if (sensorManager != null) sensorManager.unregisterListener(this);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (extras != null) extras.release();
        if (glance != null) glance.release();
        if (mapTile != null) mapTile.release();
        Trip.save(this);
        ui.removeCallbacksAndMessages(null);
        if (locationManager != null) {
            try { locationManager.removeUpdates(this); } catch (SecurityException ignored) {}
        }
    }

    // A home screen ignores Back (it only closes the drawing of Annotate).
    @Override
    public void onBackPressed() { if (annotate != null) annotate.close(); }
}
