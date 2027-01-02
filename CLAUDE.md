# CLAUDE.md — Car LCD

Context for working on this project. Read this first; `README.md` is the user-facing summary.

## What this is
A custom **Home app (launcher)** for an aftermarket Android car head unit fitted to a Toyota Vitz
hybrid. It replaces the look of the home screen only. The unit's own software, stock launcher and
hardware buttons are **never** modified, disabled or remapped. The app is an optional HOME app the
user can pick, and the stock launcher must keep working.

Why a launcher and not a firmware change: the unit's firmware cannot be updated or replaced (no
public firmware, password-locked updater, no root), and its physical Home button is wired in
firmware to the stock launcher. Don't propose firmware flashing, rooting or button remapping.

## The head unit (target hardware)
- Model `auto_rk_t11`, Rockchip RK3326, **Android 11 (API 30)**, 2 GB RAM.
- Screen 1280x720 @ 160 dpi; the system bar takes 72 px at the **top**, so the app area is 1280x648 dp.
- Vendor apps the tiles open (package names may differ on other units):
  | Tile | Target |
  |---|---|
  | Radio | `com.imotor.fmam` |
  | Bluetooth music | `com.imotor.btmusic` |
  | Music | `com.imotor.music` |
  | Android Auto | `com.imotor.phoneconnect/.AndroidAuto` (explicit component; also `.Carplay`, `.Airplay`, `.AndroidLink`) |
  | Equalizer | `com.imotor.soundequalizer/.MainActivity` (no launcher entry, so explicit component) |
  | YouTube | `com.google.android.youtube` (must open at any time, never "parked only") |
- Android Auto runs inside a background host app `com.carletter.car/.ui.CarletterActivity` with no
  launcher entry. Its media session can be the "now playing" one, so never assume a session's
  package has a launch intent (see `MainActivity.openPlayer()`).
- **Parking lights signal:** system setting `carletter_night_mode`, **1 = lights on, 0 = off**.
  Auto mode: lights off = light theme, lights on = dark theme.
- No compass sensor: heading comes from GPS bearing while moving. No `curl`/`wget` on the unit.

## Build
Plain **Java + Android Views** (no Kotlin, no Compose) to stay small and fast on 2 GB RAM.
```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export ANDROID_SDK_ROOT=/opt/homebrew/share/android-commandlinetools
gradle :app:assembleDebug --no-daemon --console=plain -q     # Gradle 8.2, AGP 8.1.4
```
- APK: `app/build/outputs/apk/debug/app-debug.apk` (~10 MB, debug-signed).
- Package `com.harislcd.launcher`, minSdk 24, targetSdk 33, compileSdk 34.
- `app/build.gradle` forces kotlin-stdlib 1.8.22 to avoid duplicate-class errors from AndroidX.
- `local.properties` (sdk.dir) is machine-specific and git-ignored.

## Install on the unit (wireless adb)
The wireless adb link is flaky and the port changes every time wireless debugging is toggled.
Find it with `adb mdns services` or ask the user for the port on the unit's Wireless debugging
screen. Wrap every adb call in a time limit. Pairing failed with adb 37; adb 34.0.5 works.
```sh
adb pair <ip>:<pair-port> <code>        # only if connect is refused
adb connect <ip>:<port>
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell cmd notification allow_listener com.harislcd.launcher/com.harislcd.launcher.MediaListener
adb shell pm grant com.harislcd.launcher android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.harislcd.launcher android.permission.ACCESS_COARSE_LOCATION
```
Re-grant the notification listener after reinstalling; Now Playing is blank without it.
`adb install` often times out on the unit's weak Wi-Fi. What works: `adb push <apk> /data/local/tmp/`,
compare `md5sum`, then `adb shell pm install -r /data/local/tmp/<apk>` and delete the file.
Wireless debugging switches itself off whenever the unit changes Wi-Fi network.
Developer options on the unit: long-press **Settings** in this launcher.

## Code map (`app/src/main/java/com/harislcd/launcher/`)
- `MainActivity` — home screen. Picks the theme layout, wires tiles, 1 s tick for clock (12 h AM/PM),
  Now Playing and the lights check (night mode switches only after 2 consecutive mismatches, so a
  blip doesn't flip the theme). GPS speed is smoothed (`steadySpeed`) to stop 0/1 flicker.
  Weather from Open-Meteo (`WeatherClient`, no API key). Now Playing via
  `MediaSessionManager.getActiveSessions` + `MediaListener` (a NotificationListenerService).
  **2.28, the owner on 2026-12-24:**
  - **Blackout:** a tap on the clock (`txt_time`, `txt_ampm`, `txt_date`, or the watch dial of Chrono / Bauhaus) lays a
    black view over the decor, sets the window brightness to `BRIGHTNESS_OVERRIDE_OFF`, hides the system bars and makes
    the content INVISIBLE (the scene stops drawing). A tap anywhere, any key, leaving the home screen (`onPause`) or
    reversing wakes it (`MainActivity.blackOut` / `wake`). The clock is not a remote stop: any remote key wakes.
  - **Swipe to change the background:** a sideways slide on the home screen (`dispatchTouchEvent`; not on the pen, not
    over something that scrolls sideways, not while drawing) steps through `ThemeStore.backgroundOrder` (the Backgrounds
    page's order: "Its own" for a static theme, Real, Animated, favourites first in each), saves it and `recreate()`s
    with the cross-fade; a toast names it. The control under the finger gets a cancel, so a slide over a button never
    opens it.
  - **Android Auto in Now Playing:** the host `com.carletter.car` plays in a session with no title (reports showed
    "playing: CarLetter") and ignored session commands. It is now shown as "Android Auto"; the title is looked for in the
    session's description, then in the notifications of the host and of `com.imotor.phoneconnect` (`MediaListener.active`),
    then the queue title (`findTitle`, skipping status words like "connected"); previous / next / play-pause go to it as
    media buttons (`MediaController.dispatchMediaButtonEvent`, else `AudioManager.dispatchMediaKeyEvent`). The diary
    logs everything its session and those notifications carry (`np-auto`), so a report after playing a song on Android
    Auto shows where the title really is. Unproven until such a report.
  - **Fixes from a review of the whole app:** weather is one request at a time, retried after 20 s from the clock's tick,
    fetched for the real position once there is one and refreshed every 45 min (`maybeWeather`; before, offline, every
    GPS fix started a request and every failure an endless retry chain, and the default city's weather stayed all
    day); the speed goes to 0 after 5 s without a GPS fix (`noFixNoSpeed`); GPS starts when its provider comes on
    later (`onProviderEnabled`); night dimming walks from the content view, so a static theme with a scenery dims its
    controls (it dimmed only the picture); `Annotate.release()` takes its layout listener off before a rebuild (one
    more piled up at every light/dark switch); SceneView no longer builds its background twice at start; a light/dark
    change made while away shows at the first check on return; Updater keeps Android's install confirmation when it
    could not open (another app in front) and shows it when the home screen returns, waits 15 min after a failed
    check, and deletes the downloaded APK after the update.
  **2.29, the owner on 2026-12-25** ("prayer times nd other improvements. I don't need volume buttons. Also if you can add
  some premium features look for ideas nd implement"):
  - **Prayer times** (`Prayer`): worked out on the unit from `sun_lat`/`sun_lon` (the last position, ~10 km), the usual
    declination / equation-of-time method; methods Karachi (default), MWL, ISNA, Umm al-Qura, Egypt (`pr_method`), Asr
    Hanafi (default) or Shafi (`pr_asr`). Astronomical times: a mosque's timetable may add a few minutes. Hijri date from
    Android's ICU Umm al-Qura calendar, moved a day either way by `pr_hijri`; in Ramadan Fajr shows as "Sehri ends" and
    Maghrib as "Iftar". Checked for Lahore on 2026-12-25 against the formulas: Fajr 5:32, Sunrise 6:59, Dhuhr 12:02,
    Asr 3:28, Maghrib 5:05, Isha 6:32, Qibla 260°.
  - **`Glance`** (built in code over every layout): the next prayer as a chip under the date where that is free, else the
    nearest free spot ("Asr now" for 20 min after it begins); a tap opens `PrayerActivity` (times, Hijri date with the
    day adjustment, Qibla with a button to the compass, the choices). A banner slides in at the top when a prayer begins
    (`f_prayer_alert`, on; `f_prayer_sound` a soft tone, off) and when rain is likely within 3 h (`WeatherClient` asks for
    the hourly chance of rain; 60% or more, not raining now; once in 3 h). `f_prayer` hides the chip.
  - **`ForecastActivity`**: a tap on the weather (icon, temperature, words, high / low) opens now (feels like, humidity,
    wind, sunrise / sunset), 24 hours (rain %, a moon for clear night hours) and 7 days with range bars. One request.
  - **Parked clock** (`Ambient`): after `ambient_min` minutes (5 by default; Off, 2, 5, 10, 15 in Car LCD settings)
    standing still on the home screen untouched, a full-screen clock on deep night-blue with the date, Hijri date, next
    prayer, weather and the song playing, drifting a little each minute; the screen under it stops drawing; the
    backlight goes to 15% while the parking lights are on. A tap (which does nothing else), a key, 5 km/h, reversing or
    leaving the home screen ends it.
  - **Drive page**: fuel (km per litre, 22 by default; price per litre, a first + sets Rs 250; this trip's litres and
    cost), Places (Home / Work kept on the unit with "Set to here" from `Trip.here`; Go starts Google Maps navigation,
    else a map app), "Walk to it" for the parked spot, and Recent trips (`trip_hist`, the last 12 that ended, over 0.5 km).
    None of these places is ever logged.
  **2.31, the owner on 2026-12-30** (an advert reel of a paid head-unit launcher: "all these new features in our
  application"; the owner picked all eight; then "make sure everything works and is fully responsive ... production
  ready"). Our own versions in Car LCD's look; nothing of that product's design, pictures or sounds is copied:
  - **Welcome / goodbye** (`Welcome`, `WelcomeView`): at boot, screen-on or the unit's ACC signal, a badge glows in, the
    car rises out of the dark with its lamps lit and a greeting plays: the owner's name spoken by the unit's
    text-to-speech (pref `user_name`, typed on the unit, never committed or logged), a chime, the owner's own sound
    file, or none (`welcome_sound`), over the music without pausing it. `welcome_gap`: every start, after 30 min or 2 h
    off. Goodbye (`goodbye`): the lamps blink as when locking, this trip's time and distance, a fade to black; only if
    the unit stays on a few seconds after the key is off. Shown over other apps (Android Auto, radio) with "Display over
    other apps" (SYSTEM_ALERT_WINDOW), else when the home screen shows; a tap or any key ends it. Android's own Settings
    app hides overlays, so test it over another app. Debug: `am broadcast -a com.harislcd.launcher.TEST_WELCOME --es
    what welcome|goodbye`.
  - **Full-screen music** (`MusicActivity`, `Player`, `WaveView`): a tap on Now Playing (any theme) opens the song
    full screen: artwork, title, artist, the app, a progress bar (tap or drag to seek where the player allows), 96/120 dp
    previous / play / next, over a field of glowing dots that rise and fall in waves in the artwork's colours. "Waves:
    follow the music" (pref `waves_sound`) asks for the microphone permission (needed by Android's `Visualizer`, which
    only reads the unit's own output); without it the waves move by themselves. `Player` is the Now Playing logic shared
    with the home screen (Android Auto's host included). No volume buttons (the owner in 2.29).
  - **Sport timer** (`SportActivity`, from the Drive page): a big speed, 0–60 / 0–80 / 0–100 km/h timed from moving
    off, best times kept (`sport_best_*`); the OBD speed and RPM when an adapter is connected, else GPS.
  - **Engine page** (`EngineActivity`, `Obd`, `Elm`, `ObdCodes`, from the Drive page): an ELM327 adapter over Bluetooth
    (paired, SPP) or Wi-Fi (`obd_kind`, `obd_bt`, `obd_host`, default 192.168.0.10:35000). Gauges (RPM dial, speed,
    coolant, intake, load, throttle, battery volts, fuel, outside air and more, only the PIDs the car answers), check
    engine codes in plain words (clear only when stopped), warnings (coolant, battery). `Obd` keeps reading after the
    page closes (for Sport and the home chip), retrying with a back-off up to 30 s. Test without a car:
    `python3 tools/test/fake_elm.py --port 35000`, from the emulator at 10.0.2.2:35000; `tools/test/ElmTest.java`.
  - **Map on the Android Auto tile** (`MapTile`, switch `f_map`, on): the tile keeps its icon, words and tap (Android
    Auto) and shows a live street map of where the car is behind them, with an arrow turned to the GPS bearing (a dot
    standing still) in the free corner, and "© OpenStreetMap". Squares from tile.openstreetmap.org (zoom 16; a proper
    User-Agent, only 200 image responses kept: CARTO's basemaps now answer a key-required placeholder with 200),
    cached in `cache/map` under 12 MB, coloured to the theme (greyed by day, inverted by night). The position is never
    logged. Credited in Car LCD settings › Photo credits and the README.
  - **Tiles you choose**: the home chip of 2.29 (`Glance`) shows what the owner picks by holding it (or holding OK on
    a remote): next prayer (default), this trip's distance, driving time or average, outside temperature, or the engine's
    coolant, battery or RPM (pref `glance_show`); a tap opens the matching page. The chip is never placed across a
    card's edge (before, it lay over the left card's edge in Kumiko).
  - **Accent colour** (Car LCD settings › Look, pref `accent`): Theme's own, red, ice blue, amber, violet, green, laid
    over any theme with `ThemeStore.applyAccent` right after `setTheme` on every page (and after a light/dark switch):
    styles in `values/accents.xml`, a dark shade in a theme's light form and a bright one in its dark form (`darkCards`
    follows night mode: the glass themes' see-through cards made a colour test pick the wrong shade).
  - **Atlas** (key `atlas`, the 38th static theme; the owner's picture of a custom head-unit screen: "Make sure this
    layout is included"): a rail on the left (clock, Radio, Bluetooth, Music, YouTube, Equalizer, Apps, Themes,
    Settings); the car in the middle under "Toyota / Vitz Hybrid", the speed under it and a strip of this trip's
    driving time (`txt_drive_time`, which also makes `txt_date` the short "Wed 30 Dec"), the date and the weather; on
    the right a big live map that is the Android Auto tile (MapTile; in a map with room the car goes near the middle,
    not into a corner) with the heading and Home / Work (`btn_place_home/work`: navigation to the places kept on the
    Drive page, `DriveActivity.navigateToPlace`; not set yet: a toast and the Drive page), and the player under it.
    No volume. Inside the map a remote's direction search always finds the map itself, so the way in and out is set
    with `nextFocus*` in `layouts.py`. Our own design and colours (graphite, signal red); nothing of that product's.
  - **Dust on / off** (Car LCD settings › Look, pref `f_dust`, on): in the moving backgrounds, the dust, snow or spray
    the wheels throw up (`stepSpray`), sand blowing across the road (Cholistan, Karakoram) and the dust in the desert
    air (`P_DUST`). `SceneView` reads it whenever its window shows again.
  **2.32, the owner on 2026-12-30** (a photo of Atlas over the Faisal Mosque photo: "when we have car like this the background
  should be blurred. And give an option to remove the car. When we don't have the car the background should not be
  blurred. And this layout should also be added in the dynamic themes. Also the default audio should be [a] man. And add
  2-3 more Audios for men and women and those can be changed from settings"):
  - **Blur behind the car:** a static theme's world or photo (`addScenery`) is blurred where a car shows
    (`Previews.stillBlurred`: a quarter-size copy, three box blurs, about a 20 px radius; cached as `blur-…`), sharp
    without one. **The car on the home screen** (Car LCD settings › Look, pref `f_car`, on): off makes the car of every
    static theme INVISIBLE (`MainActivity.showCar`, nothing else moves) with the plain decoration views beside it (halo,
    floor glow); the dynamic layouts always show it. A change is picked up on return (`appliedCar`).
  - **Atlas as a dynamic layout:** `dyn_atlas_front` (Atlas · Front) and `dyn_atlas_back` (Atlas · Behind),
    `activity_main_drive_atlas.xml` from `layouts.py` (`atlas(dyn)` builds both forms): glass panels over the moving world,
    the car outside the arrangement at `ATLAS_CAR` (193, 96, 622 x 350; `SceneView.ATLAS_L/T/W/H` for the previews), the
    speed in a glass pill, Radio first for the remote (`focusedByDefault`), the car's name tagged `onscene` /
    `onscene_muted` for `clockOnScene`. `ThemeStore.arrangement`; `SceneView.findCar` takes the car's place from its layout
    params before it is laid out (no second background build); the demo note goes above the chip in Atlas.
  - **Voices:** pref `welcome_voice`, Man 1–3 / Woman 1–3, Man 1 by default (`Welcome.useVoice`). Google's engine names
    carry no gender, so `Welcome.MEN` / `WOMEN` list its voices; only installed ones (no network voices); other engines: a
    name with male / female; with fewer voices than choices the rest are one of them a little deeper or lighter, and with
    none the engine's own voice deeper (men) or lighter (women). The emulator's engine has only en-us tpd (a man) and sfg
    (a woman) installed; English (India) adds cxx#male_1..3 and #female_1..3. Settings › Welcome: the Voice pills (a tap
    speaks the greeting) and "Get more voices" (`ACTION_INSTALL_TTS_DATA`, else Android's TTS settings). The diary lists
    the engine's English voices once (`welcome: English voices: …`), so a report shows what the unit has.
  **2.33, the owner on 2026-12-31** (from their phone: "Why voices buttons are overlapped?", "Why I can't set the car
  name?", the voice "says good afternoon then a gap and then says the name", "the welcome logo should be customizeable.
  Major companies ... like Toyota Suzuki Honda. By default it should be Toyota", in Atlas the "car doesn't seem centered"
  and "the background is not coming complete ... make the background smaller"):
  - **Pill rows wrap** (`Ui.Flow`, used by `SettingsActivity.scrollRow`): before, a sideways-scrolling row ran its last pills
    under the card's edge on the unit, and rows touched. The voices are two rows (men, women).
  - **No comma before the name** in the spoken greeting (`Welcome.speak`): the engine read it as a pause.
  - **Your car** (Car LCD settings, a card above Welcome): make (`car_make`, Toyota by default; `Welcome.MAKES` or Other…
    typed), model (`car_model`, Vitz Hybrid by default), the welcome badge (`welcome_logo`: `make` = the make's name in our
    own chrome letters in the ring, `initial`, `pic` = the owner's own picture, `files/welcome_logo.png`, at most 512 px,
    kept on the unit only). The makers' real emblems are not drawn or shipped (trademarks, public repo); the owner can
    pick a picture of one. `MainActivity.showCarName` puts the make / model into `txt_car_make` / `txt_car_model` (Atlas)
    and `txt_car_title` (Gazette, Kumiko, Trail, in capitals), at build and on every return.
  - **Atlas over the moving road on any width** (`SceneView.findCar`): the car is centred over the middle column
    (`ATLAS_MID_L` 154 dp, `ATLAS_MID_INSET` 426 dp from the right, matching `layouts.py`), its margin set before the first
    background build. On the owner's phone (wider than 1280 dp) it stood left of the column. A photo is drawn by
    `drawPhotoFitted`: smaller, its landmark whole (base on the horizon, top under the screen's top) in the open space in
    the left third of the column (beside the bonnet in front, beside the car behind), edges faded into the photo's own
    sky and ground colours, which fill the rest (mostly behind the rail and the map). Nothing is blurred.
  **2.34, the owner on 2026-12-31** (a photo of the unit, Atlas · Front over Bahria Town Mosque with Android Auto playing:
  "map is not showing song also not showing. Also the background is not coming good. One side is blurred"):
  - **No smooth fills beside an Atlas photo** (`drawPhotoFitted`). Front: the photo stays small with its landmark whole
    beside the bonnet; the rest of the screen carries on with the photo's own outer strip laid again and again, each copy
    mirrored so it meets the last without a seam, and above its top its top rows mirrored. The strip is as wide as its
    columns stay calm above the horizon (`calmStrip`, 8–18% of the photo), so a minaret or tower at a photo's edge is not
    repeated (Bahria Town Mosque's right minaret was). Behind: the car stands under the horizon, so the real photo simply
    covers the column with the landmark over the car (it may sink up to 20% behind the road).
  - **The map offline** (`MapTile`): the unit has no internet while wireless Android Auto uses its Wi-Fi (the unit runs a
    hotspot for the phone; the weather showed "--°" too). A square not kept is drawn from a wider one kept earlier
    (zooms 15 to 12, enlarged), and each square fetched online also fetches its zoom-14 parent once, so roads driven
    online show offline. Nothing kept: a quiet grid, the car's arrow and "Map needs internet" (only once a request
    failed). Cache 40 MB. Before, the tile stayed empty (and a small tile turned black in an early 2.34 try: the mask).
    Bluetooth tethering from the phone may give the unit internet while Android Auto runs (untested).
  - **The weather offline:** the last loaded weather (prefs `wx_t`, `wx_c`, `wx_h`, `wx_l`, `wx_code`, `wx_at`) shows if
    under 6 h old until a fresh one loads (`MainActivity.lastWeather`).
  - **Android Auto's song:** still only "Android Auto · Playing". The host's session and notifications carry no title we
    found; needs a report (`np-auto` in the diary) sent right after playing a song on Android Auto.
  **2.35, the owner on 2026-12-31** (in Hindi: the home Settings should open our settings; the car should be removable in
  the dynamic themes too; with the car removed the background "is slightly blurred, it should be actual"; recheck every
  theme light and dark, they look "forcibly fitted"; Android Auto's map and song; no UI or other bugs; release):
  - **Settings tile** (`item_settings`) opens `SettingsActivity`; its header has a "Unit settings" pill
    (`openUnitSettings`: the unit's Settings app, else `ACTION_SETTINGS`). Holding the tile still opens Developer options.
  - **The car off everywhere:** `f_car` hides the car in the dynamic layouts too (`showCar` no longer skips them);
    `SceneView.carOn` drops the beam, reversing lights, guide lines, sensor waves, the "R" and the wheel spray; the
    previews are drawn without it (`-nocar` in the cache key). In a static theme the card the car stood in loses its
    background when it held only the car or the car filled 30% or more of it (`clearCarCard`, once laid out).
  - **No veil over a static theme's picture** (`addScenery`): the flat 45% veil of `cScreenTop` (what the owner saw as
    blur) is replaced by `Scrim`: only where words, icons and buttons stand straight on the picture (not on a card of
    their own: `Scrim.loose`), a soft pad of the theme's colour (quarter-size mask, rounded, box-blurred) is laid over
    the picture; the rest stays the photo as it is (a light 0x20 / dark 0x38 tint).
  - **From a review of the whole app:** location asks for precise and approximate (Android 12+ refuses precise alone)
    and listens to GPS even before it is on (`Loc`: Android tells a listener a provider came on only if it was already
    registered); MapTile reads squares on a DISK thread, never while drawing, remembers squares not kept for a few
    seconds and stops redrawing a closed screen (`release`); one text-to-speech engine with waiting work (`withTts`: a
    second engine started over the first lost the first greeting); the welcome ends on time even when not drawn (else
    welcomes owed meanwhile were dropped); Glance / Annotate take back their posted Runnables; the update check
    disconnects; the forecast shows its error; the own sound is copied off the main thread and a file over 12 MB is
    refused, not cut; a trip no longer restarts when the clock is set mid-drive (monotonic clock once it has moved);
    previews of a closed page are skipped.
  - **Android Auto's song:** `Player.drawnTexts` builds a notification's own layout (RemoteViews) off screen and reads its
    words when the host's notification has no title field; the diary's `np-auto` line lists them (`drawn=`). Unproven:
    still needs a report sent while Android Auto plays. The map needs internet, which the unit lacks while wireless
    Android Auto uses its Wi-Fi (2.34 shows what it kept).
  - `tools/test/emu.sh set` takes `EXTRA` (raw pref lines), used for car-off sweeps.
  **2.36, the owner on 2027-01-01** (a photo of Glass · Front: "Give an option for bigger android auto in this theme. When
  off theme will remain as it is"): **Big Android Auto map** (Car LCD settings › Look, pref `f_aa_big`, off; needs
  `f_map`). In both Glass layouts a hidden panel `tile_auto_big` (`layouts.py` `dbig`: 340 dp wide under the speed pill,
  down to the dock, clear of the car) is shown by `MainActivity.bigAuto`, which hides the dock's Android Auto tile and
  gives the panel the id `tile_auto`, so its tap and `MapTile` are the tile's own. Picked up on return (`appliedBigAuto`).
  **2.37, the owner on 2027-01-02** ("Dust feature isn't working"; the welcome "shouldn't have the welcome note. Instead
  it should have the same sound as it has on the good bye"):
  - **Switches reach the moving scene on return:** `SceneView.readSwitches` (traffic, dust, car) is also called from
    `MainActivity.onResume` (`readSceneSwitches`). Before, a switch changed in Car LCD settings only showed after the
    home screen was rebuilt: on the emulator the window's visibility was not re-sent on Back, so dust stayed as it was.
  - **Welcome sound:** the goodbye's chime (two falling notes) is the default (`Welcome.sound`), and a spoken greeting
    saved before is turned into it once (`welcome_snd37`); "Your name spoken" can still be picked. The rising chime is no
    longer used.
  - **Glass · Front's car further back** (the owner: "move the car a bit behind"): 465 x 262 dp at (408, 234)
    (`SceneView.GF_L/T/W/H`), 0.88 of before, centred, the horizon kept at 293.5 dp so it stands further down the same
    road. The layout is shared with Glass · Behind (which keeps 528 x 297 at (376, 226)), so `findCar` sets the car view's
    size and margins for the front pose outside Atlas; the Themes-page preview uses the same box.
  **2.38, the owner on 2027-01-02** ("The dust feature is still not working"; the car "on the right side ... it should
  remain in the middle ... but ... a bit behind"):
  - **Glass · Front's car** is shrunk about its front, not the box's middle: 465 x 262 dp at (389, 234), the number plate
    at x 485 dp as in the layout's place (2.37's (408, 234) moved the front 18 dp right). `findCar` sets the start margin
    too (the layouts give the car `layout_marginStart`, which wins over `leftMargin` when Android resolves margins again).
  - **Dust** also takes off the tarmac patches (`drawRoadDetail`): the light ones sliding past read as dust over the
    photo and city backgrounds, which have no sand or spray.
- `ThemeStore` — 38 static themes + 4 dynamic layouts (2 since 2.21, Atlas's two since 2.32; 10 in 2.19 and 2.20), each x light/dark; modes `auto` (car lights) / `sun` (dark from sunset to sunrise,
  `Sun.java`, offline from the last GPS position rounded to ~10 km, prefs `sun_lat`/`sun_lon`) / `light` / `dark`;
  prefs file `carlcd` (keys `theme`, `mode`, `bg_<theme>` = the background chosen for a theme or layout, `favourites` = Apps page, `theme_favs`, `theme_deleted`, feature
  switches `f_dim` `f_focus` `f_fade` `f_glow` `f_chime`, `speed_limit`, `bg_time` (2.25), `bg_favs` = favourite backgrounds (2.26)); maps theme to style and layout.
  Favourite themes come first on the Themes page; a deleted theme is only hidden (the one in use cannot be
  deleted) and "Restore deleted themes" on the settings page brings them all back.
- `Scale` — overrides density so every screen behaves like 1280x648 dp; fontScale fixed at 1.
- `CarView` — the static car with tap zones: lights toggle (2.27: the lamps follow the car's real parking lights,
  `carletter_night_mode`, steadied over two checks by `MainActivity.followLights` → `CarView.followLights`, in every
  theme and layout, never by day or night; a tap switches them until the parking lights next switch or the screen is
  left; up to 2.26 they faded on and off by themselves every 9 s and the Drive layouts held them on at night),
  mirror fold (the head swings up about its hinge against the window), wheels spin, indicators flash
  with a relay rhythm (700 ms period, quick rise, slower fade; tap a fog lamp). D-pad OK toggles lights.
- **Wheels and speed:** `CarView.setSpeed(kmh)` (called from `MainActivity.onLocationChanged`) turns the
  wheels in direct proportion to the GPS speed, 20 degrees a second per km/h (10 up to 2.18, 7 up to 2.15; the owner on 2026-12-16: at 20 km/h they
  looked like 10, at 80 like 40), and stops them at 0. That
  is geared down on purpose: at real wheel speed the spokes appear to run backwards. From about 20 km/h a spin-blurred
  copy of the rim (`spinBlur`: the rim averaged over one spoke gap) fades in over it, as a camera sees a fast wheel.
  The car faces left, so forward is anticlockwise on screen (`postRotate(-wheelAngle)`; 2.11 and earlier turned
  them clockwise, i.e. backwards).
  **Rims that turn true (2.24; the owner on 2026-12-18: the tyres "look like unbalanced").** The rim cut from the photo and
  flattened to a disc had its spokes unevenly spaced (a dished alloy seen three-quarter on) and the photo's light on it,
  so turned, the bright side and the dark inner rim went round with the spokes: a lopsided, wobbling wheel. `parts.py`
  (`balanced_rim`) now centres the disc on its hub (where the nuts are most 4-fold and the spokes most 8-fold symmetric),
  aligns its 8 spoke sectors and takes their median, the hub likewise in 4, the lip as a plain ring, the badge as it is.
  The front rim (seen more squarely) is used on both wheels (the same alloy). Each wheel's own light is a still overlay
  (`wheelshade_f/r_<theme>`: black darkens, white brightens) that `CarView.drawWheel` lays over the turning rim. The
  balanced rims are drawn standing still too (before, the photo's rim showed until the wheels first turned).
  **2.25, the owner on 2026-12-19** ("the front tire and the back tire both look different ... like blurring only. They do
  not feel like moving"): the median of the 8 sectors was itself a blur, the photo's blue sky cast differed per wheel, and
  the old shade brightened the spoke gaps. `parts.py` now lays all round the *sharpest* sector that matches the others
  (seam cross-faded, brightness matched ring by ring), takes the rim to 30% colour, and the shade keeps only broad light and
  only darkens. `CarView`: the turn per frame is capped at 15° (a third of a spoke gap, so the spokes are never seen to
  stop or run back), above 18 km/h the rate grows more slowly to at most 450°/s (`rate`), and the spin blur is two
  pre-made copies (7° and 14° of arc) cross-faded by how far the rim turned in a frame, never covering the spokes.
- **No rotation for now.** 2.8 turned the car through six photos on a sideways drag; the owner had it
  removed in 2.9 and wants it back only as a proper 3D turntable once that is ready and approved. (The fixed side and
  rear views of the Drive themes in 2.17 are not rotation: each theme shows one view; the owner asked for them.) The
  work for it is outside this repo: a photogrammetry scan of the real car in `~/Desktop/Projects/vitz-scan`
  (Apple Object Capture, `capture.swift`) and a hand-built Blender model in `~/Desktop/Projects/vitz-3d-model`.
- **Number plate:** `cut_forest.png` carries the car's real plate, as in the owner's original picture. The
  owner explicitly allowed publishing it on 2026-11-26 ("you can push it"), overriding the earlier rule to
  blank plates; this applies to the forest picture and, since 2026-12-14 ("Yes, release it", asked about the plate),
  the owner's own photos of the Drive views (`photo_<pose>.webp`, `pose_<pose>.webp`). The typed-plate feature of 2.7 to 2.9 (Themes
  button, prefs key `plate`, `CarView.setPlate`, perspective warp onto `plate` corners in `geo_<picture>.json`)
  is still in the code but switched off: the button is gone and `geo_forest.json` has no `plate` entry.
- **Themes without the car (2.12):** on 2026-12-04 the owner said the car need not be in every theme. Velocity,
  Chrono, Dot and Pilot have no `car_view`; everything else (all apps, Now Playing, speed, compass, weather, clock)
  is still there. `CarParts`, `carlib.THEMES` and `taptest.py` simply leave them out; `dpadwalk.py` does not
  expect `car_view` there. Bauhaus (2.14) has no car either.
- **Six themes of 2.14**, after design famous well beyond cars: Aurora (northern lights), Kumiko (Lexus-style Japanese
  craft: kumiko lattice, serif, vermilion), Aero (the glossy 2000s "Frutiger Aero" look, `gloss_bg` tiles), Gazette
  (a newspaper front page: masthead, dateline, column rules, halftone), Starlight (the Rolls-Royce starlight
  headliner) and Bauhaus (Braun / Dieter Rams: `DialClockView` with a yellow seconds hand, round `round_bg` buttons,
  speaker grille; no car). Kumiko's first remote focus is put on Music (`focusedByDefault`), because its speed comes
  first in the layout and a clickable TextView only gets Android's grey default highlight, no ring.
- `GaugeView` — analog speedometer (0–180 km/h, 270°; tag `sport` lit arc, `classic` needle, `hex` segmented bars)
  with a red mark at the speed warning limit. The number is the layout's own `txt_speed` laid over it, so the
  warning colour, dimming and the tap to the Drive page work unchanged; `MainActivity` calls `setSpeed`.
- `DialClockView` — the watch dial of Chrono (batons and hands in cAccent, seconds hand in cAccent2), ticks itself.
- `DotText` — a TextView drawn as a 5x7 dot matrix (Dot's clock and speed); still `txt_time` / `txt_speed`.
- `BackdropView` — a theme's background pattern drawn in code in its colours (tag: `blobs`, `rays`, `stars`,
  `waves`, `ripples`, `topo`, `shapes`, `horizon`, `sunset`, `embers`, `grid`, `hex`, `dots`, `hud`, `sunburst`,
  `beams`, `arcs`, and since 2.14 `aurora`, `kumiko`, `bubbles`, `newsprint`, `starlight`, `grille`); `layouts.py` (`BD`)
  puts it under the layouts of 2.11 and later. Drawn once into a bitmap.
- `CarParts` — **generated** per-theme geometry (leaning wheel ellipses, mirror patch, hinge and fold
  angle, fog lamp tap points). The float layout is documented in the file; `taptest.py` reads it too.
- **Drive themes (2.15), animated** — on 2026-12-13 the owner asked for themes where the car moves: driving on a road
  with trees going past, reversing shown as the car going backwards, "the best ideas in the world". Nine: Highway, Metro,
  Coast, Dunes, Alpine, Karakoram, Monsoon, Sakura, Neon. `SceneView` draws the world in code (no new pictures): its camera
  was fitted to the car picture's four tyre contact corners (`tools/gen/scene_fit.py`), so the road lies exactly under
  the wheels. The car is still the one forest picture, not moved across the screen: the world streams past it (forward:
  towards the vanishing point at the right; reverse: back towards the car), the wheels turn (backwards in reverse,
  `CarView.setReverse`), it rocked a little on its springs until 2.24 (2.25: it glides level), and the headlamps follow the parking lights (`CarView.followLights`; `holdLights` at night until 2.26).
  Reversing adds the reversing lights on the road, guide lines and sensor waves, and an "R". Sky, far landscape and road
  are drawn once into a bitmap; per frame only markings, roadside objects (deterministic rows: `Layer`, nothing to
  spawn, so reverse just works), traffic, lights and particles; 30 fps moving, 15 parked, fewer if a frame is slow.
  A second, see-through `SceneView` (tag `front`) above the car draws the near rain/snow/petals. One layout for all nine:
  `activity_main_drive.xml` (from `layouts.py`), car 640 x 360 dp borrowing Nordic's pictures (`ThemeStore.carKey`).
  Their Themes-page previews are drawn by `SceneView.preview`, not emulator screenshots. Tap the scene: demo drive,
  demo reverse, off. Palettes in `palettes.py` (frosted, see-through cards).
  **2.16, after the owner said "it doesn't feel like car is moving" and the layout "doesn't look premium" (2026-12-14):**
  the large near surfaces now move too. On the road: joints, patches, studs (glowing at night), zebra crossings (Metro),
  blown sand (Dunes, Karakoram), snow (Alpine), puddles (Monsoon), petals (Sakura); on the verges, tufts, stones and
  flowers (`drawVerge`, batched into two `drawLines` calls). Road marks get motion blur (`decal`: stretched by the
  distance they move in `SHUTTER`, alpha scaled down to match). Trees and buildings on the far side cast long shadows
  across the road in the day (`drawShadows`; trees too close to draw are kept, hidden, for their shadows), and the car
  darkens as it drives through one; at night a street lamp overhead warms it (`CarView.setLight`, a colour matrix).
  The car heaved and pitched when a road joint passed under the front and then the back axle (`bumps`, a damped
  spring) until 2.24; 2.25 took that and the constant shake out (the owner: "bumpy road", "smooth glide"). Dunes, Karakoram, Alpine and Monsoon throw dust, snow or spray up behind the wheels (`stepSpray`).
  The world runs at 0.85 of the GPS speed (0.62 in 2.15). In a Drive theme the car redraws only with the scene's frames
  (`CarView.setPaced`): its wheels used to ask for 60 frames a second on top of the scene's 30, which on the emulator
  took the frame from about 44 ms back to 23 ms. Layout: the clock straight on the scene over a soft fade in that corner
  (`drawScrims`), one glass capsule (weather, Music, Themes, Settings), one glass instrument panel (speed, compass,
  heading) and one glass dock holding the player and the six apps (`glass_bg`, `glass_pill_bg`). The demo note sits at
  the top middle. Before 2.16 the Dunes sky turned dark on a redraw: the shared paint kept the dust's alpha, and a
  gradient is drawn with the paint's alpha; `buildBackground` now sets an opaque colour first.
  **2.17, the owner on 2026-12-14:** "Move the car a bit back", "create the other angles of the car", the themes "don't
  match with Pakistan india. Some realistic feel", and the compass as "a logo like other apps", never a large dial.
  - The car stands further back: 528 x 297 dp at (200, 226) (`SceneView.CAR_L/T/W/H`, the drive block of `layouts.py`).
  - Views of the car (`ThemeStore.carPose`). 2.17 used Blender renders of the scan for side and rear; the owner called
    them "pathetic" and on 2026-12-14 sent their own photos of every side, which 2.18 uses instead: **front** (the
    studio picture; Motorway, Hunza), **front2** (three-quarter front from the road side; Naran), **side** (Lahore,
    Makran, Cholistan), **rear** (three-quarter rear from the road side; Karakoram, Monsoon) and **back** (straight
    behind, a chase camera; Neon). The cut-out photos are `tools/gen/photo_<pose>.webp`; the originals, `cut.py`
    (checkerboard / black backgrounds) and `glass.py` (the side photo's front window showed the checkerboard) are in
    `~/Desktop/Projects/vitz-scan/photos`. Each photo's camera (`photo_<pose>.json`) was found by
    `~/Desktop/Projects/vitz-scan/turntable/photofit.py`: the scan's outline is projected with a trial camera and nudged
    until it covers the photo's (92 to 97% overlap). `poses.py` adds a soft shadow of the footprint (the photos have
    none), redraws tyre edges lost in the dark under the car, cuts the picture to `pose_<pose>.webp`, unrolls the near
    rims to discs (`_wf/_wr`, blurred `_bf/_br`; none for back) and writes `CarPoses.java`: the photo's camera for
    SceneView (so the road lies under the wheels) and a matrix per rim. `CarView` in a pose draws the render, turns the rims
    (`drawPoseWheel`) and lights the lamps it can see at night (`drawPose`); a tap on a wheel spins them, elsewhere the
    lights. SceneView's camera is per pose (`setPose`; front2 counts as front, back as rear): the road ranges go through
    `zmin/zmax` (the front cameras look back along the road, the rear ones forward, the side one across), oncoming traffic
    starts at the far end of the view, roadside things that would stand in front of the car are dropped by where they
    land on screen (either side of the road), and (until 2.24) the rear views showed a joint as a rise and fall, not a tilt. The
    front2 and rear cameras stand over the oncoming lane or beyond it, so oncoming vehicles fade out within a few metres
    of the camera (`trafficFade`) instead of driving through it.
  - Pakistan: the themes are renamed (keys unchanged, so prefs keep working): Highway → **Motorway** (the M-2: eucalyptus
    rows, kikar, the Salt Range, green "LAHORE 180 km" signs), Metro → **Lahore** (low buildings with shop signboards, a
    mosque with minarets on the skyline, rickshaws and buses), Coast → **Makran** (the Arabian Sea, sandstone pillars and a
    sandstone headland, kikar, camels, kilometre stones, "GWADAR"), Dunes → **Cholistan** (kikar, camels, round mud huts,
    Derawar Fort), Alpine → **Naran** (deodars, green tin roofs), Sakura → **Hunza** (apricot blossom, poplars,
    flat-roofed stone houses, snow peaks). Monsoon gets rickshaws and buses; trucks carry the painted crown over the cab.
  **2.19, the owner on 2026-12-14** ("my car should be centered", a new theme like their picture of a car seen from
  behind on a road into a sunset valley, and "I donot want [the speed] to be a big card"):
  - The car stands in the middle of the screen in every Drive theme: 528 x 297 dp at (376, 226).
  - The speed, compass icon and heading are one small glass pill (64 dp high) under the controls capsule, no longer a
    big instrument panel. The ids (`txt_speed`, `btn_compass`, `txt_heading_card/deg`) are unchanged.
  - A tenth Drive theme, **Sunset Pass** (key `sunset`, world `SUNSET`, the back pose): a four-colour sunset sky, the sun
    low at the end of the valley (`valleyX`, the road's vanishing point), two snow massifs lit orange on the faces
    towards it and dark pine slopes coming down to the road (`drawValley`, far layer `FL_VALLEY`), pines further out,
    round boulders along both edges (`T_BOULDER`), pink streak clouds, a warm sheen along the road and a golden tint on
    the car by day; dusk with stars, the afterglow and fireflies by night. One narrow road with the car in its middle:
    the road edges are per world now (`roadFar/roadNear/lane`, ±3.1 m here), with no centre line, no traffic and no
    shadows across the road (the sun is ahead). Its pines stop at 240 m (the painted slopes carry the forest beyond),
    which keeps it near the other worlds' frame time.
    Far things are hazed (`drawHaze`: one band of the sky's colour between the far and the near objects).
  **2.19, the owner on 2026-12-16** (8 premium mock-ups of a car from behind on a wide road to a landmark: "you have to
  follow our design patterns, our car"; "two sections in the themes, one static and one dynamic"; "change the background
  on whatever layout I want"; "all the directions of the car"; "the car stays right in the middle of the road and it keeps
  moving"; the mock-up's Bangladeshi flag "should be Pakistani flag"; the tyres turned at half speed):
  - **Themes and layouts.** The Drive themes are no longer themes of their own: a **dynamic layout** is an arrangement
    times a view of the car, key `dyn_<arrangement>_<pose>` (`ThemeStore.LAYOUTS`: arrangements `glass` = the 2.16
    layout, `vista` = the mock-ups' layout; poses front, front2, side, rear, back: ten layouts), and its **background**
    is one of 18 worlds (20 since 2.25; `ThemeStore.WORLDS`, the old world keys plus eight new) kept per layout in `bg_<layout>`
    (`defaultWorld` if none). An old Drive theme key in prefs turns into `dyn_glass_<its 2.18 pose>` with that world
    (`ThemeStore.theme`). The style (colours) of a dynamic layout is its world's palette (`ThemeStore.style(Context, theme)`,
    which every page now calls). The 38 other themes are the **static** ones; since 2.19 a static theme can also have a
    world behind it as a still picture (`MainActivity.addScenery`: the world drawn once by `Previews.still`, under a veil
    of the theme's `cScreenTop`; its own background and `BackdropView` pattern make way).
  - **Vista** (removed in 2.21; was `activity_main_vista.xml`, the `VISTA` block of `layouts.py`): clock and date top left, a glass player
    card under it, a glass list of the apps on the right (Android Auto, Bluetooth, Radio, YouTube, Equalizer, Apps), and
    one glass bar at the bottom middle (Music, Themes, speed, compass icon, heading, Settings).
  - **Themes page**: two sections, Static themes and Dynamic themes (pills). Each card has a picture button that opens
    `BackgroundsActivity` (the 18 worlds, plus "Its own" for a static theme; a tap keeps it and puts the layout to use).
    Dynamic previews are drawn by `SceneView.preview` with the car and a sketch of the layout's panels; `Previews`
    keeps them in memory and on disk (cache folder `previews/<versionCode>-…`, older versions' files are deleted) and
    draws them on one worker thread.
  - **Eight landmark worlds** after the mock-ups: Faisal Mosque (`islamabad`), Badshahi Mosque, Pakistan Monument
    (`monument`, with a Pakistani flag: dark green, a white band at the hoist, white crescent and star — never another
    country's), Mazar-e-Quaid (`karachi`), Minar-e-Pakistan (`minar`), Swat (river valley), Bosphorus (bridge) and Blue
    Mosque (`bluemosque`). The landmark is drawn into the background bitmap at the end of the road (`drawLandmark`,
    a little beside the vanishing point so the car does not hide it), floodlit at night. All but Swat are
    **boulevards** (`boulevard()`): a median with trees and the oncoming carriageway beyond it, lamps on the median.
  - **Three lanes.** The car drives in the middle lane of three (`lane`/`lane2` dashed lines either side, edges
    ±5.6 m, things on the near side pushed out by `nearShift`); traffic also overtakes in the same direction
    (`tSame`, tail lamps towards us). Sunset Pass keeps its narrow road.
  - Speed: roadside things further than 380 m (260 m on boulevards, 240 m in Sunset) are not drawn; road studs by the
    camera are capped in size. Measured while driving on the emulator: 21 to 28 ms a frame.
  **2.20, the owner on 2026-12-16:** "In the backgrounds ... add a new section ... current one as animated and new one as
  real ... the real images ... like real faisal mosque badshahi mosque and so on" (they allowed fetching the photos).
  - `BackgroundsActivity` has two sections, Animated (`ThemeStore.WORLDS`) and Real (`ThemeStore.realWorlds`: keys
    `real_<place>`, from the generated `RealPhotos.java`). A real key is a background like any other (`bg_<layout>`);
    `ThemeStore.realBase` gives the animated world that goes with it (its road, roadside things, traffic, colours:
    `SceneView.worldOf` and `ThemeStore.style` use that world).
  - In `SceneView` a photo replaces the sky, far landscape and landmark (`drawPhoto`): sized so the landmark runs from
    near the top of the screen to the horizon (`RealPhotos.GEO`: its top, base and centre, by day and by night), placed
    at the end of the road; (2.20 filled the sides with a blurred copy; since 2.21 the photo is
    always as wide as the screen, see below); below, the ground takes the photo's colour. Over a
    photo the scene drops clouds, sun, stars, falling snow or petals, trees, stones, buildings and anything beyond 170 m
    (`setupWorld`), so only the road, lamps, posts, bushes and traffic move. A static theme shows `RealArt.still`.
  - Photos: freely licensed only (CC BY, CC BY-SA, CC0, public domain; never NC/ND; `real.py` refuses others), each
    credited (day and night photo) in Car LCD settings › Photo credits and in the README. "Fitted to the themes" is
    colour grading only, nothing painted in; a night photo is used where Commons has a good one (Faisal Mosque,
    Monument, Mazar, Minar, Bosphorus, Derawar), else night is made from the day photo (`make_night`: dark, cool, a
    soft-blended deep sky with stars, a warm floodlight on the landmark). 1024 px wide, each under 95 KB (day) / 65 KB
    (night): 1.6 MB for all 28 (1280 px since 2.21). commons.wikimedia.org does not resolve on this Mac; `en.wikipedia.org`'s API (the
    photos used on each place's article) and `upload.wikimedia.org` do.
  - `Previews` keeps its pictures until the app is installed again (`lastUpdateTime`), not just until a new version.
  **2.21, the owner on 2026-12-16** (a photo of the unit: "the sides of the background ... blurred", the headlight beam
  "should be visible only ... when the lights are on", the other layouts "not that much good", the traffic "animated ...
  should be the Pakistani trucks and the luxury cars"; then "just keep the Glass Front and Glass behind layouts", a tap
  on a layout opens its backgrounds, "real should be by default", more cities in HD, smooth light / dark switching, an
  "annotate" pen like Google Meet's and a whiteboard):
  - **Two dynamic layouts:** `dyn_glass_front` (Glass · Front) and `dyn_glass_back` (Glass · Behind). Every other `dyn_`
    key (the Vista arrangement and the front2 / side / rear views) turns into the nearer of the two (`nearestLayout`) and
    keeps its background; the 2.18 Drive keys go to back for Karakoram, Monsoon, Neon and Sunset, else front. The Vista
    layout and its `layouts.py` block are gone. On the Themes page a dynamic card is big (two a row) and a tap on it opens
    its backgrounds; static cards keep the picture button. `BackgroundsActivity` shows Real first, and a layout with no
    choice yet has a real photo (`defaultWorld`: Faisal Mosque in front, Pakistan Monument behind).
  - **Photos never blurred:** `drawPhoto` scales the photo to the screen's width (no blurred copy at the sides any
    more), the landmark's base on the horizon, sunk up to a quarter of its height if it is too tall, top never below the
    screen's top; the ground from the horizon down takes the photo's colour there. So a photo must satisfy: crop at
    least 1280 px wide, aspect 1.5 to 1.975, landmark height at most 0.219 of the crop's width (best 0.13 to 0.20),
    landmark centre 0.45 to 0.62. 24 places: 15 in Pakistan (with Noor Mahal Bahawalpur, Bhong Mosque Rahim Yar Khan and
    Shah Rukn-e-Alam Multan), Bosphorus, Blue Mosque, Hagia Sophia, Cappadocia, Eiffel Tower, Arc de Triomphe, New York,
    Dallas, Miami. `real.py` writes 1280 px (day under 210 KB, night under 160 KB): about 7 MB, the APK about 15 MB.
    Over a photo: no drawn bushes or verge tufts, and the roadside sign just says SLOW (no "LAHORE 180 km" in Paris).
  - **Headlight beam** on the road only while the car's lamps are lit (`CarView.lights()`), faded with them.
  - **Traffic as photos:** `vehicles.py <res> <javaDir> <spriteDir>` makes `veh_<id>_front/_rear.webp` and `Vehicles.java`
    from cut-outs (macOS Vision subject masks, number plates blanked) of Commons photos: three decorated Pakistani trucks
    (Bedford "rocket", Hino) and Land Cruiser, Lexus LX, S-Class, Range Rover, BMW 7, Fortuner, Civic, Corolla. The
    cut-outs are kept outside the repo. `SceneView.photoVehicle` draws the end facing the camera at its real height,
    mirrored when the flank the photo shows is on the wrong side, with a shadow; at night darkened with its lamps lit.
    Credits in Car LCD settings › Photo credits and the README.
    **2.22, the owner on 2026-12-17** ("the real cars ... do not look like moving on the road, and they do not look real.
    They are like dead on the road"; "the direction of the cars"): a photo is no longer one flat picture standing on the
    road. Its end goes onto the end face of the vehicle's box and the side it shows onto the side the camera sees, each
    with a perspective map (`vehMap`, a `BitmapShader` drawn as a quad), so the vehicle lies along its lane. Where a
    photo's end meets its side is a little beyond the lamp on that side; which edge the side is on is read from the
    lamps (lamps left of the middle: the side is on the right), because several `view` notes in `vehicles.json` named the
    wrong side, which mirrored those cars. Seen broadside (a photo holds only a little of the side) a vehicle fades out
    instead of smearing; in the front view one that comes up beside our car fades while our car hides it. Vehicles heave
    on their springs, haze with distance by day, and stand on a soft shadow with a darker core. Traffic going our way is
    faster than us (always in the front view, 85% behind), so it visibly drives past and away: one we overtake drifts
    backwards on the screen, and in the front view seemed to reverse away showing its face. A car comes every 2 to 6 s. Every vehicle was
    checked in both views (ahead, behind, beside, oncoming); the Hino truck's rear photo was washed out and looked like a
    ghost on the road, so `vehicles.json` can give an end a `grade` (contrast and colour only) and that photo has one.
  - **Traffic drives past our car (2.24, the owner on 2026-12-18: "the traffic that is coming behind vanishes when they
    reach my car ... it should go throughout the road").** Before, a vehicle seen broadside faded out, because an end photo
    holds too little of its side. Now four vehicles also have a photo of their side (`side` in `vehicles.json`:
    `veh_<id>_side.webp`, `Vehicles.SIDE` = {front on the left (1) or right (0), ground row}): the S-Class, the BMW 7 and
    the Range Rover (the BMW's and the S-Class's ends were changed to photos of the same black cars) and the Hino truck.
    `photoVehicle` maps the side photo onto the flank the camera sees, so they pass close beside our car and carry on up the
    road. `stepTraffic` gives everything that passes close (all traffic going our way, and oncoming traffic in the Behind
    view) one of those four; the rest (Land Cruiser, Lexus LX, Fortuner, Civic, Corolla, the Bedford trucks) are only
    oncoming traffic in the Front view, on the far carriageway. Commons had no usable side photo of those (the Corolla's
    and Land Cruiser's were on a stand or showed the rear and its plate). Add a side photo to bring one back into passing
    traffic. The source table for the end photos is `process.py`, kept outside the repo with the cut-outs.
  - **Traffic on / off (2.24, the owner on 2026-12-18):** a "Traffic: On / Off" pill in the Dynamic section of the Themes
    page (pref `f_traffic`, default on). `SceneView` reads it whenever its window shows again; off empties the road at once.
  - **2.25, the owner on 2026-12-19** (the vehicles "seem like moving on a bumpy road ... their parts are clipped ... do not
    look like a real traffic"): photo vehicles no longer heave on springs (two flat photos bobbing apart looked bumpy). The
    end face stands only as tall as the side photo's outline at that end (`sideProfile`, cached), so a three-quarter end
    photo no longer shows a black "sail" above the roof and a truck's end no longer stands above its side. A vehicle is
    chosen so the same one is not on the road twice and its end photo is seen straight on where possible. A new vehicle
    keeps its distance from the one ahead in its lane, and a faster one behind slows to the leader's speed (no overlaps).
    In the Front view overtakers start 130 m behind at 6 to 12 m/s faster, and leave at 220 m (the road was empty before).
    The cut-outs and `vehicles.json`/`process.py` were not found on this Mac in 2.25: a new vehicle needs them redone.
  - **2.26, the owner on 2026-12-19** ("I have seen a half cut black car on the road ... the cars, the trucks should not be
    clipped in any case"): all traffic is one of the four vehicles with a side photo (an end-only vehicle had to fade or
    showed half a car), and trucks only come towards us (no free photo of a painted truck's back holds up close). A car's
    end photo is whole again (2.25 cut it at the side photo's outline: half a car); it stands a little inside the box, over
    the side photo's rounded corner (`sideProfile` [2]/[3]: the corner inset), so end and side meet like one body. The side
    photo stands on the flank when the camera sees it broadside and moves in to the car's middle as it sees it end on
    (`sidePlane`), so it never sticks out beside the end like a fin. A vehicle at or beside the camera draws only its flank
    (`flankOnly`); one is drawn while its centre or either end is on screen, so it enters from the edge whole. The S-Class
    rear is now a straight-on photo (series photo (22), plate blanked) made by hand, because the cut-outs `vehicles.py`
    needs are not on this Mac: `veh_sclass_rear.webp` and its `Vehicles.REAR` row and credit were edited directly
    (redo them in the generator's inputs when those are back). Debug builds read a pref `veh_test` ("idx lane z same;...")
    that parks those vehicles at those spots instead of the traffic, for screenshots.
  - **Background by day or night (2.25, the owner):** a "Background: Auto / Day / Night" pill on the Themes page and on
    each Backgrounds page (pref `bg_time`, `ThemeStore.bgTime`). Auto follows the light/dark mode as before; Day or Night
    keeps that scene and photo whatever the mode (`SceneView.isNight`). `MainActivity.clockOnScene` recolours the clock and
    date (with their halo) when the scene is darker or lighter than the theme, so they stay readable.
  - **New backgrounds (2.25, the owner: "Bahria town", "Bahria town mosque", "sunflowers", "cherry blossoms"):** Real:
    Bahria Town Mosque (Grand Jamia Mosque, Lahore; its own night photo: the landmark is slightly over the height rule and
    sinks), Bahria Town (the Karachi gate), Sunflowers (Mount Kaimon), Sunflowers by the Sea (Kainan) and Cherry Blossoms
    (Fuji over Lake Kawaguchi). For a photo whose subject is a field, `lm`'s base is set below the field's far edge so a
    band of the real flowers stays above the road's horizon. Animated: `sunflower` (rows of `T_SUNFLOWER` clumps beside
    the road out to 80 m, a still field of heads beyond, `drawSunflowerFields`; the head is one pre-drawn bitmap: drawn
    as a path at every size it took the frame from about 24 to 57 ms on the emulator) and `cherry` (an avenue of cherry
    trees, `blossom`, by a lake, the volcano `FL_FUJI` beyond, petals falling and lying on the road). 20 worlds now.
    `real.py` keeps the pictures of a photo whose original is not in the photo folder, so only new photos need fetching.
  - **2.26, the owner on 2026-12-19:** the gray band between a photo and the road is gone: the photo's own ground runs
    down to the road (`drawPhoto`) and there is no haze band over a photo. **Cherry Blossoms** (key `fuji`, kept for prefs)
    is now an avenue of cherry trees on both sides of a path ("there is only one tree"; Omoigawa, Hakuoh University;
    320 KB by day: blossom detail stays over the 210 KB budget even at the quality floor), and
    **Bahria Town Mosque** a sharp, distant view of the whole mosque on a sunny day (the old one was a grey, close car-park
    shot and its night photo ran the minarets off the screen); its night is made from it. Favourite backgrounds: a star on
    every card of the Backgrounds page puts it first in its section (`ThemeStore.bgFavourites`, pref `bg_favs`).
  - **Light / dark without a black frame:** `MainActivity` handles `uiMode` itself (manifest `configChanges`): AppCompat
    switches the resources and theme in place, `onConfigurationChanged` lays the screen out again (`buildScreen`), puts
    back the weather, speed, heading and Now Playing, applies the window's bar colours (`windowFromTheme`), and the
    picture of the old screen fades out over 0.9 s (eased in and out) once the new scene has drawn. Before, Android
    closed and reopened the screen, with a black frame between (measured on the emulator).
  - **Smoother:** `SceneView` times its frames from one frame's start to the next on the display's refresh
    (`postOnAnimationDelayed`): 30 a second instead of about 20. Now Playing listens to the players
    (`MediaController.Callback`, active-session changes) and only polls every 3 s as a fallback.
  - **Annotate** (`Annotate`, `AnnotateView`): a round pen button on the home screen in every theme, draggable into any
    corner (a press held before it moves lifts it, so a slow drag works; a hold does nothing else); where the owner left
    it is kept per theme (`ann_x_<theme>`/`ann_y_<theme>`), else `placePen` finds a free spot (`collect`: the layout's
    controls, words and pictures) and `recheckPen` moves it if the layout later shifts onto it. A tap opens drawing over
    the screen: Pen, Marker, Magic pencil (glowing ink that fades away), Neon, Rainbow, Eraser, 8 colours, 3 thicknesses,
    Whiteboard, Undo, Clear, Done (or Back). Whiteboard: a plain board in white, black, chalkboard, navy or cream
    (`ann_board`) on which nothing fades until Clear; ink that would not show on the board turns black or white. Car LCD
    settings › Annotate: the button on / off (`f_annotate`), the starting pen, colour, thickness and board colour.
  **2.22, the owner on 2026-12-17** ("when I click the pencil icon, it should not show the controls at all ... a settings
  icon or edit icon in place where we have the pencil icon ... clicking done will close the whiteboard"; "the pencil icon
  should be [movable] to any corner"): the drawing opens with no controls; the pen button stays where it is above the
  drawing as a controls button (`ic_tune`) and a tap shows or hides the bars (`showBars`); `placeBars` keeps the bars
  clear of it (the top or bottom bar moves past it, the board colours go to the far side). Done or Back closes.
  Same day: the Badshahi Mosque's night photo (a close wide-angle shot) made the minarets lean inward ("the pillars of the
  mosque look tilted"). Both its photos were replaced with ones where the minarets stand vertical (day: a distant view
  from above; night: dusk from the courtyard, slightly over the height rule, so it sinks a little and its tops still
  fit). Choose real photos with upright verticals: no close wide-angle shots of tall buildings.
- `Reverse` — is the car reversing: the unit's own reverse setting if it has one (every setting with a reverse-like name
  is listed in the diary at start; one is followed only after it has been seen to change), else GPS (the direction the car
  faces is learnt while driving forward; moving off the opposite way after a stop, at 2–15 km/h, is reversing). Only the
  real unit can prove this; ask the owner for a report after reversing.
- `TrialApps` — the 2.13 CarPlay trial apps (My CarPlay, My AirPlay, Hotspot Drive) were removed from the code in 2.14 but
  stay installed on the unit; on 2026-12-13 the owner asked to remove them. Found by label or `com.harislcd.*` package;
  the home screen offers it once (pref `trial_asked`), Car LCD settings has a button while any remain. Uses
  `ACTION_DELETE` (REQUEST_DELETE_PACKAGES); Android confirms each. The vendor's own CarPlay/AirPlay (`com.imotor.*`) are
  never touched. "airplay" is no longer a default favourite on the Apps page.
- **Compass icon (2.17):** no theme shows a compass dial on the home screen any more (the owner: "a logo like other apps
  is enough"). Every layout has `btn_compass` (`ic_compass`, an app-style icon) where the dial was; a tap on it or on the
  heading text opens `CompassActivity`. `layouts.py`'s `compass(s)` writes the icon (60 dp, or 76 dp where the dial was
  100 dp or more); `compass_view` is still declared in `ids.xml` so the code that drives a dial stays harmless.
- `CompassView` — the owner's reference design, identical in every theme **and in both light and dark**
  (white rim, silver band, white face, red N, long orange/red needle). Sizes under
  100 dp drop the degree numbers. `setPosition(lat, lon)` places the **Kaaba (Qibla) marker** on the rim.
  **Heading up since 2.30** (the owner on 2026-12-25: "Why qibla remains at same position ... make the dial turn with
  the car"): the needle always points up (the car's way, a red mark on the rim above it) and the ring, the letters
  (kept upright) and the Kaaba turn against the heading, gliding to it (`shown`) so a GPS jump does not snap it; the
  car faces the Qibla when the Kaaba is at the top. On the unit it turns only while driving (GPS bearing).
  Used by `CompassActivity` (and no home layout since 2.17).
- `CompassActivity` — the big compass: the same dial at 520 dp, the heading in large letters, the Qibla
  bearing and "Turn left/right N°". Starts from the heading and position the home screen passes in, then
  listens to GPS (and the rotation sensor where there is one) itself. A tap on the dial or Back closes it.
- `ThemesActivity` — Static / Dynamic sections of cards with previews, a background, a star and a delete button each,
  + mode pills and the Settings pill. `BackgroundsActivity` — the backgrounds of one theme or layout. `SettingsActivity` — Car LCD's own settings (since 2.35 the home Settings tile opens it, and its "Unit settings" pill opens the unit's):
  restore deleted themes, speed warning limit + chime, feature switches, phone hotspot, version/update check,
  Send report. `DriveActivity` — trip computer and last parked spot (a tap on the speed opens it; the speed's
  touch area is grown to 96x72 dp with a TouchDelegate). `Ui` — shared pills/headers for these code-built pages.
  `AppsActivity` — all apps, search, favourites (star tap, touch-hold, or hold OK on a remote).
- `HomeExtras` — the home screen's 2.11 extras, ticked once a second by `MainActivity`: speed turns red over
  `speed_limit` (optional chime), night dimming (car lights on + moving: everything but speed and clock to 30%,
  the views' own alpha kept in tag `dim_alpha`), driving focus (>=10 km/h for 3 s: Apps/Themes/Settings go
  INVISIBLE so nothing jumps, track title 12% larger; back after 5 s stopped), the cross-fade (a RGB_565
  snapshot of the content taken before `recreate()`/`applyNight`, faded out over the new screen) and the
  album-art glow (most colourful hue of the artwork along the bottom edge and on the play button; the art also
  fills `np_art` where a layout has one).
- `Trip` — trip computer from GPS fixes (distance, drive time, average, top; new trip after 4 h standing) and
  the parked spot (kept at every stop of 5 s, because the unit switches off with the ignition). Prefs `trip_*`,
  `park_*`; never logged.
- `Hotspot` — the owner's phone hotspot as a `WifiNetworkSuggestion` (Android asks once to allow it; an app
  cannot switch networks itself). Prefs `hs_ssid`/`hs_pass`, never logged. Untested on the unit with wireless
  Android Auto, which keeps the unit's Wi-Fi busy.
- **iPhone sounds over CarPlay — settled, don't retry.** 2.13 shipped three trial apps (My CarPlay, My AirPlay,
  Hotspot Drive); the owner tested them on 2026-12-11 (report #4) and 2.14 removed them all. Findings: the unit ties
  the notification/system volume to the music volume (so no "quiet mode" is possible), and the vendor CarPlay app
  plays every iPhone sound, WhatsApp included, as `music/media`, so the unit cannot tell alerts from music. Over
  AirPlay a WhatsApp still rang in the car (the phone was also on the car's Bluetooth). The answer is on the iPhone:
  Driving Focus with "Activate With CarPlay", WhatsApp "Show in CarPlay" and "Announce Notifications" off. A voice
  note the owner plays still comes out of the car; only no CarPlay at all (phone hotspot for internet) avoids that.

Resources: theme colours are attributes (`values/attrs.xml`: cFg, cAccent, cCard, ..., cAccent2) defined per
theme in `values/theme_colors.xml` and `values-night/theme_colors.xml` (the first 14, hand-written) and in the
generated `theme_colors_more.xml` / `themes_more.xml` (the 23 of 2.11, 2.12 and 2.14, from `tools/gen/palettes.py`). Car images,
overlays and theme previews live in `drawable-nodpi/` (dark previews in `drawable-night-nodpi/`). Since 2.12 they are
**WebP** (lossy, alpha kept exact): the APK went from about 20 MB to about 10 MB, which matters at the unit's ~9 KB/s.

## In-app updates (GitHub Releases)
- `Updater.java`: the home screen reads `github.com/harisbinrehan/car-lcd/releases/latest/download/latest.json`
  every 3 h (public repo, no token; a plain download, so GitHub's 60-calls-an-hour API limit does not
  apply). If that file is missing it falls back to `api.github.com/.../releases/latest` (releases up to
  2.3 have no `latest.json`). A release must carry `car-lcd-<versionCode>.apk` and `latest.json`
  (`{code, name, notes, url, size}`, written by `tools/release.sh`); if the code is higher than the
  installed one, a dialog offers it (Install now / Later = 12 h snooze).
  Themes page has "Version x · Check for updates". The download shows a progress dialog ("Hide" leaves
  it running; Install now shows it again), **resumes** with an HTTP Range request after a dropped
  connection and keeps the part in the cache folder (`update-<code>.apk`) between tries — the unit's
  internet is slow (about 9 KB/s was measured) and a restart-from-zero download never finished. If it
  gives up, a dialog offers "Try again". The APK is verified (package, versionCode, same signing
  certificate) and installed via `PackageInstaller`; Android shows its own confirm screen.
- First time only, Android asks to "Allow from this source"; the app is killed when that changes, so
  the pending release is kept in prefs (`upd_wait_*`) and the install continues on return.
- After an update Android 11 won't let the app reopen itself (background activity start blocked);
  the screen shows the fallback launcher until Home is pressed. Car LCD stays the default Home.
- Publish: `tools/release.sh <versionName> "<notes>"` (bumps versionCode, signed release build, commit,
  tag `v<name>`, push, `gh release create`). Ask the owner before every release.
- **Signing key**: `~/.carlcd/signing.jks` + `~/.carlcd/signing.properties` (outside the repo). It is
  the same key as the Mac's debug keystore, so debug and release builds upgrade each other. If it is
  lost, no future update can install over the app (uninstall/reinstall needed). Keep a backup.
- Testing without publishing: debug builds read a `upd_api` pref (URL of a local `latest.json`, in
  either the format above or GitHub's API format), and
  the debug manifest allows cleartext so the emulator can use `http://10.0.2.2:<port>/`.

## Bug reports ("Send report" on the Themes page)
- `Diag.java` keeps the app's own diary in the app's files folder: `diag.log` (rolls to `diag.1.log` at
  200 KB) and `crash.txt` (uncaught exceptions, written by the handler set in `App.java`). It records
  what was opened, theme/lights switches, Now Playing changes, update steps and errors. **Never log the
  GPS position.** Use `Diag.log`, `Diag.err`, and `Diag.logChange` for anything checked every second.
- Nothing is sent until the owner taps **Send report**; that files one issue (unit, clock and state
  summary + crashes + the last ~42 KB of log) in the **private** repo `harisbinrehan/car-lcd-reports`.
  Read reports with `gh issue list -R harisbinrehan/car-lcd-reports` / `gh issue view <n> -R ...`.
- **Report key**: `~/.carlcd/reports.properties` with `token=<fine-grained token: that repo only, Issues
  read/write>`. `app/build.gradle` puts it in `BuildConfig.REPORT_KEY` (lightly scrambled). It can be
  pulled out of the public APK, which is why it must stay limited to creating issues in that one repo.
  Without the file the app still builds and the button says reports are not set up.
- Testing: debug builds read a `rep_api` pref (URL of a local server that answers 201 `{"number":1}`).
  `adb shell am crash com.harislcd.launcher` exercises the crash capture.

## Generated files — do not hand-edit
`tools/gen/` regenerates them; change the generator and rerun (run from `tools/gen`, it reads
`sizes.json` etc. from the current folder):
- `palettes.py <res>` → colours and styles of the 10 themes of 2.11 (Glass, Halo, Nocturne, Wave, Lagoon,
  Trail, Tonal, Panorama, Dusk, Campfire; each inspired by a well-known interface, named neutrally) and the 7 premium
  themes of 2.12 (Velocity, Chrono, Apex, Outrun, Dot, Cockpit, Pilot: after paid car launchers' gauge dashboards, a
  luxury watch, Italian supercar cockpits, synthwave, Nothing OS, German virtual cockpits and a jet HUD) and the 6 of
  2.14 (Aurora, Kumiko, Aero, Gazette, Starlight, Bauhaus). It fails
  the run if fg < 7:1, fg2 < 4.5:1 or an accent < 3:1 on its card.
- Nine car pictures, `cut_<picture>.png` (cut out of the owner's mockups, plates blanked, lamps on). Each
  has its geometry in `geo_<picture>.json`, in that picture's pixels (lamps, indicator sections, fog
  lamps, wheels, mirror outline, hinge and fill directions; the format is described at the top of
  `carlib.py`, which also holds the shared image code). `THEMES` in `carlib.py` says which picture a
  theme shows and `BOX` the slot it gets. Since 2.9 **every theme shows the "forest" picture** (one line
  at the end of `THEMES`); the other eight pictures and their geometry stay as spares. `cut_premium.png`
  + `geo_premium.json` (the single studio picture 2.3 to 2.5 used) are kept as a spare. Needs Pillow,
  numpy, opencv. `edge` in `geo_forest.json` rebuilds the cutout's outline sharp (`carlib.sharp_edge`): the
  mockup cutouts fade out over ~14 px carrying their dark background, which showed as a blurred dark rim on
  the back of the car on light themes (fixed in 2.12). All drawables are written by `carlib.save` as WebP.
- `cars.py <res>` → `car_<theme>.webp` (lamps **off**, derived, on a ground shadow; with `ground` in the geo file
  the shadow follows the picture's perspective: before 2.11 it was a level ellipse and the higher rear tyre
  floated above it, so the back of the car looked lifted) and `lights_<theme>.webp` (the picture's real
  lit pixels; fully faded in it is the original). Fog lamps are not lit; they are only the indicator
  tap points.
- `parts.py <res> <javaDir>` → `wheel_f/r`, `mirror`, `mirrorlit`, `mirrorbg`, `blink` overlays + `CarParts.java`.
  Indicators are the lamp's own pixels turned amber, not painted blobs; the fog lamps do not flash.
- `poses.py <res> <javaDir>` → the Drive themes' other views of the car from the owner's photos (see 2.17 above) and `CarPoses.java`.
- `vehicles.py <res> <javaDir> <spriteDir>` → the traffic photos (2.21) and `Vehicles.java`, from `<spriteDir>/vehicles.json`.
- `real.py <res> <javaDir> <photoDir>` → the Real backgrounds (2.20) from `real.json`: `real_<place>.webp` / `_n.webp`,
  `RealPhotos.java` and the README's credits. `real_fetch.py <photoDir>` downloads the photos first (kept outside the repo).
- `layouts.py <res>` → `activity_main_<theme>.xml` for 36 themes and the stage block of the classic `activity_main.xml`.
  Icon-only buttons (`mini`) are 60 dp to touch; Now Playing uses 72 dp previous/next and an 84 dp play.
Theme previews (except the Drive themes', drawn in code) are screenshots of the real screens from the emulator (`sweep.sh light|dark <themes>`, then
`tools/test/previews.py <res> <themes>`: the 24 px status bar and 48 px navigation bar cropped off, scaled to 480x243,
WebP; light ones go in `drawable-nodpi/`, dark ones in `drawable-night-nodpi/`). Redo them whenever a layout or car changes.
Adding a theme: a palette in `palettes.py`, three entries in `ThemeStore`, a layout block in `layouts.py` (and a
pattern in `BD` if it has one); with the car also a slot in `BOX` and the key in `NEW3` (or a new tuple) in `carlib.py`; rerun
cars/parts/palettes/layouts, then previews.

## Testing
- Emulator AVD: 1280x720 @ 160 dpi, Android 30 google_apis arm64 (`emulator-5554`, headless works).
- `uiautomator dump` hangs on the home screen (it never goes idle because of the animations). Read
  view bounds from `adb shell dumpsys activity com.harislcd.launcher/.MainActivity` instead
  (`tools/test/pos.sh`).
- `tools/test/`: `emu.sh` (set theme/mode, screenshot), `sweep.sh` (all themes), `taptest.py`
  (car parts in every theme; an odd single-theme failure is usually timing, rerun that theme),
  `dpadwalk.py` (remote reachability), `unit.sh` (flaky-link adb).
  They use `$ADB` (default `adb`) and write screenshots to `$CARLCD_WORK` (default `/tmp/carlcd`).
- Check every change in **all 38 static themes and both dynamic layouts x light and dark** (with a few backgrounds) for clipping, and with a remote (D-pad):
  every control must be reachable and show a focus ring.
- Things only the real unit can prove: radio/Android Auto/Bluetooth playback and station
  switching, the parking-light signal, GPS speed/heading, the physical Home button, remote hold.

## Public repo — keep personal details out
The GitHub repo is public. Never commit: the owner's name in the UI, a precise home/default
location (the weather default is city-level on purpose), other number plates (the owner allowed
their own plate on the forest picture on 2026-11-26 and on their photos of the Drive views on 2026-12-14; the other
pictures stay blanked), IPs/ports/pairing codes, or
machine-specific paths.

## Product rules from the owner
- Keep the apps they use: Radio, Bluetooth, Android Auto, Equalizer, YouTube, Music, Apps, Themes, Settings.
- Every feature must work in **every** theme and in both light and dark.
- Car is static; only parts move (lights, mirrors, wheels, indicators) — except the Drive themes (2.15, owner 2026-12-13),
  where the world moves past the car (it rocked on its springs until 2.24; since 2.25 it glides level). The car is not required in every theme
  (owner, 2026-12-04: "having my car in all themes is not compulsory"); since 2.18 the Drive themes other than Motorway and Hunza
  show the owner's own photos of the other sides (the owner asked for other angles on 2026-12-14); otherwise one car everywhere: on 2026-11-26
  the owner chose the "forest" picture for all themes ("one car model"). Before that each theme had its own
  of the nine mockup pictures. The single "premium" studio picture was tried in 2.3 to 2.5
  and the owner asked for the previous pictures back (they liked the 2.3 lights, mirror and indicators,
  which are kept). Don't swap in other car art, don't mirror a picture.
- Large touch targets and fonts (used while driving); nothing clipped; 12-hour clock.
- Change only what was asked; suggest extras instead of slipping them in.
- Never commit or push without the owner approving that specific commit/push.
- No `Co-Authored-By: Claude` (or any Claude attribution) in commit messages or PRs.

## Open requests (as of 2026-12-11)
- Internet while wireless Android Auto is connected: 2.11 adds the hotspot suggestion (Settings > Internet from
  the phone). Check on the unit whether it can stay on the phone's hotspot while wireless Android Auto runs;
  if not, try the phone's Bluetooth internet sharing (the settings page links to Bluetooth settings).
- Album-art glow and the parked spot are only tested on the emulator; check them with real media and a drive.
- Clock on the unit is wrong — investigate (time zone / format on the unit vs. the app).
- Remote diagnostics: built as "Send report" (see Bug reports above). The owner still has to create the
  report key and the first release carrying it has to reach the unit.
