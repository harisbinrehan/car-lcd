# Car LCD — custom home screen for the car head unit

A home-screen app for the `auto_rk_t11` head unit (Rockchip RK3326, Android 11, 1280x720).
It is an **optional** Home app: the stock launcher stays installed and enabled, and no hardware
button is remapped, so nothing in the unit's own software is changed.

- Package: `com.harislcd.launcher`, version 2.0 (versionCode 2), debug-signed
- APK after a build: `app/build/outputs/apk/debug/app-debug.apk`

## What it does

**Home screen, in every theme**
- Apps: Radio, Bluetooth, Android Auto, Equalizer, YouTube, Music, Apps, Themes, Settings.
  YouTube opens at any time.
- 12-hour clock with AM/PM and date, weather (Open-Meteo, no key), GPS speed (smoothed so it does
  not flicker between 0 and 1) and the heading. The compass is an icon like the apps' (since 2.17):
  tap it (or the heading) for the full-screen compass with the heading in large letters, a Kaaba on its rim
  marking the direction of Mecca (Qibla) and how far to turn to face it.
- **Now Playing**: shows the track or station and the app it comes from (radio, Android Auto,
  music, YouTube, ...) with previous / play-pause / next. With nothing playing, play opens Music.
- **The car** is a still image with moving parts:
  - tap the car: lights on / off; the automatic light cycle resumes after 10 seconds
  - tap the mirror: it folds back against the window / opens again
  - while driving, the wheels turn in proportion to the speed (twice as fast since 2.19)
  - tap a tyre: the wheels spin (stop on a second tap, or after 10 seconds)
  - tap a fog lamp: the indicators flash, in the headlamps and on the mirror (stop on a second tap,
    or after 30 seconds)
- Everything is reachable with a remote (arrow keys + OK).
- Hold **Settings** to open Developer options.

**Dynamic themes (2.15, as layouts since 2.19): animated**
- Since 2.19 the Themes page has two sections, **Static themes** and **Dynamic themes**. A dynamic theme is a
  layout (**Glass**, or **Vista**: clock and player on the left, the apps in a list on the right, speed in a bar at the
  bottom) with the car seen from one of five sides, ten in all, and you pick its background with the picture button
  on its card. The backgrounds are the worlds below, plus eight since 2.19: **Faisal Mosque**, **Badshahi Mosque**,
  **Pakistan Monument** (with the Pakistani flag), **Mazar-e-Quaid**, **Minar-e-Pakistan**, **Swat**, **Bosphorus**
  and **Blue Mosque**, each with the landmark at the end of a wide boulevard and floodlit at night. A static theme can
  have one of them behind it too, as a still picture. The car drives in the middle lane of three, with traffic
  passing both ways.
- Since 2.20 the Background page has two sections: **Animated** (the scenes drawn in the app, above) and **Real**
  (photographs of the real places): Faisal Mosque, Badshahi Mosque, Pakistan Monument, Mazar-e-Quaid,
  Minar-e-Pakistan, Swat, Bosphorus, Blue Mosque, Derawar Fort, Hunza, Lake Saiful Muluk, Attabad Lake, the Princess
  of Hope (Makran) and the Salt Range. In a dynamic layout the photo stands at the end of the road while the road,
  lamps and traffic move under the car; behind a static theme it fills the screen. By night a real night photo of the
  place where there is one, otherwise the day photo darkened with stars and the landmark floodlit. The photos are
  freely licensed ones from Wikimedia Commons, only colour-graded (nothing added or painted in); their authors are
  listed under **Photo credits** below and in Car LCD settings.
- Ten themes where the car drives along a road through a moving world, set in Pakistan since 2.17: **Motorway** (the
  M-2: eucalyptus rows, kikar trees, the Salt Range, green motorway signs), **Lahore** (shop signboards, a mosque and
  minarets on the skyline, rickshaws and buses), **Makran** (the coastal highway: the Arabian Sea, sandstone pillars,
  camels, kilometre stones), **Cholistan** (desert, kikar, camels, round mud huts, Derawar Fort), **Naran** (snowy
  deodars, tin-roofed houses, falling snow), **Karakoram** (brown mountains, snow peaks, the river, poplars, painted
  trucks), **Monsoon** (rain on the GT Road, wet road with reflections, lightning, rickshaws), **Hunza**
  (apricot blossom, poplars, stone houses, snow peaks, falling petals), **Neon** (synthwave grid, striped sun,
  glowing palms) and, since 2.19, **Sunset Pass** (a narrow road into a mountain valley at sundown: the sun setting
  between snow peaks lit orange, pine slopes, round boulders along the road; dusk, stars and fireflies at night).
- The car is seen from five sides, from the owner's own photos (2.18; 2.17 had renders of a 3D scan): three-quarter
  front (Motorway, Hunza), three-quarter front from the road side (Naran), from the side (Lahore, Makran, Cholistan),
  three-quarter rear (Karakoram, Monsoon) and straight behind, like a chase camera (Neon, Sunset Pass). The road under each is
  drawn with the camera that took the photo; the wheels turn and the lamps light up at night. The car stands a little
  further back on the road than in 2.16, and since 2.19 in the middle of the screen.
- Driving forward, the road markings, trees, lamps and oncoming traffic stream past the car at a pace that follows the
  GPS speed, the wheels turn (blurring at speed) and the car rocks gently on its springs. Since 2.16 the road itself
  moves too (joints, patches, studs, crossings, sand, snow, puddles, petals, with motion blur), the verges rush past,
  trees cast shadows across the road that pass over the car, the car bobs over the joints, and dust, snow or spray
  flies up behind the wheels. The screen is laid out on glass: the clock on the scene, one capsule of controls, a small
  pill with the speed, compass and heading (2.19; a big panel before) and one dock for the player and the apps. Reversing, everything runs the other way, the
  reversing lights shine on the road behind and a reversing camera's guide lines and sensor waves appear, with an
  **R**. Parked, the road stands still and the world stays alive (clouds, birds, rain, snow, petals, fireflies).
- Day and night versions (they follow the light / dark mode): at night the headlamps stay on and light the road,
  street lamps glow, windows light up.
- Reversing is the unit's own reverse signal if it has one (found by itself, see the report), otherwise worked out
  from GPS: moving off backwards after a stop, at walking pace.
- Tap the scene (not the car) for a demo: drive, tap again: reverse, tap again: stop.

**Themes page** (Themes button on Home and on the Apps page)
- 37 static themes, each with its own layout (and, since 2.19, ten dynamic layouts, above): Classic, Crimson, Ivory, Gold, Forest, Violet, Silver, Sky,
  Noir, Amber, Nordic, Midnight, Mocha, Carbon, and since 2.11 ten after the world's best-loved
  interfaces: Glass, Halo, Nocturne, Wave, Lagoon, Trail, Tonal, Panorama, Dusk, Campfire (each with its
  own background pattern since 2.12).
- Since 2.12, seven premium themes: **Velocity** (a big speedometer dashboard, no car), **Chrono** (a luxury
  watch dial, no car), **Apex** (supercar cockpit with hexagons), **Outrun** (synthwave sun and neon grid),
  **Dot** (dot-matrix clock and speed, no car), **Cockpit** (round speedometer and compass either side of the
  car) and **Pilot** (head-up display, no car).
- Since 2.14, six more after design famous well beyond cars: **Aurora** (northern lights behind the car),
  **Kumiko** (Japanese lattice, serif type, vermilion), **Aero** (glossy sky, green hill and bubbles),
  **Gazette** (a newspaper front page), **Starlight** (a starlit headliner over the car) and **Bauhaus**
  (a plain clock with a yellow seconds hand and round buttons, no car).
  Each card shows a preview of that theme.
- Star a theme to keep it at the front; delete the ones you don't want (Settings › Restore deleted
  themes brings them back). The theme in use can't be deleted.
- Every theme has a light and a dark version. Mode: **Auto (car lights)**, **Sunrise / sunset**,
  **Light**, **Dark**. Auto follows the parking lights: lights off = light, lights on = dark.
  Sunrise / sunset is dark from sunset to sunrise where the car is (worked out without internet).

**Car LCD settings** (Settings on the Themes page; the home Settings tile still opens the unit's own)
- Restore deleted themes.
- Remove the CarPlay trial apps of 2.13 (My CarPlay, My AirPlay, Hotspot Drive) if they are still on the unit; the
  home screen also offers this once. Android asks to confirm each one.
- Speed warning: the speed turns red above a limit you choose (60–140 km/h), with an optional chime.
- Night dimming: with the lights on and the car moving, everything but the speed and clock dims.
- Driving focus: above 10 km/h, Apps, Themes and Settings step aside and the track title grows.
- Smooth changes (themes and light / dark fade over) and the album-art glow (a soft light in the
  colour of the song's artwork).
- Internet from the phone: enter your phone hotspot once and the unit joins it by itself when it can.
- Version / Check for updates, Send report.

**Drive page** (tap the speed)
- Trip computer: distance, driving time, average and top speed; a new trip starts by itself after
  the car has stood for four hours. Last parked: when, and Show on the map.

**Apps page**
- Every installed app, a search box, and favourites: tap the star (or hold the tile / hold OK on
  the remote) to keep an app at the top.

**Updates**
- The app checks this repo's GitHub Releases and offers a newer version on the car screen
  (any internet connection). Install now downloads, checks and installs it; Android asks to confirm.
  Car LCD settings: "Check for updates". Publish a version with `tools/release.sh 2.1 "what's new"`.

**Bug reports**
- The app keeps a small log of its own (what was opened, theme and lights changes, errors, crashes;
  never the GPS position). Nothing is sent by itself: "Send report" on the Car LCD settings page files it as an
  issue in a private repo. To use this in your own build, point `Diag.REPO` at a private repo of yours
  and put a token limited to that repo's issues in `~/.carlcd/reports.properties` (`token=...`).

## Apps it links to (edit in `MainActivity.java` if a package differs)
| Tile | Target |
|------|--------|
| Radio | `com.imotor.fmam` |
| Bluetooth | `com.imotor.btmusic` |
| Music | `com.imotor.music` |
| Android Auto | `com.imotor.phoneconnect/.AndroidAuto` |
| Equalizer | `com.imotor.soundequalizer/.MainActivity` |
| YouTube | `com.google.android.youtube` |

The parking-light signal is the system setting `carletter_night_mode` (1 = lights on).

## Install (wireless adb)
```sh
adb connect <unit-ip>:<port>
adb install -r app/build/outputs/apk/debug/app-debug.apk
# Now Playing needs notification access; location is for speed/heading/weather
adb shell cmd notification allow_listener com.harislcd.launcher/com.harislcd.launcher.MediaListener
adb shell pm grant com.harislcd.launcher android.permission.ACCESS_FINE_LOCATION
adb shell pm grant com.harislcd.launcher android.permission.ACCESS_COARSE_LOCATION
```
Without adb, notification access can be given on the unit under Settings > Apps > Special app
access > Notification access.

## Build
```sh
export JAVA_HOME=/opt/homebrew/opt/openjdk@17
export ANDROID_SDK_ROOT=/opt/homebrew/share/android-commandlinetools
gradle :app:assembleDebug        # Gradle 8.2, AGP 8.1.4
```
Plain Java + Android Views (no Kotlin/Compose), about 10 MB (pictures are WebP), about 46 MB of memory in use.

## Regenerating themes
The theme colours of 2.11, 2.12, 2.14 and 2.15, the 37 non-classic home layouts, the car images, the wheel / mirror / indicator overlays and
`CarParts.java` are generated. Do not edit them by hand; change the generator and rerun:
```sh
cd tools/gen
python3 palettes.py ../../app/src/main/res      # colours of the 2.11, 2.12 and 2.14 themes
python3 cars.py ../../app/src/main/res          # car + lights images from the cut_*.png pictures
python3 parts.py ../../app/src/main/res ../../app/src/main/java/com/harislcd/launcher
python3 layouts.py ../../app/src/main/res       # all theme layouts
python3 scene_fit.py                            # the Drive themes' camera (only if the car picture changes)
python3 poses.py ../../app/src/main/res ../../app/src/main/java/com/harislcd/launcher   # the other views of the car (photos)
```
The Real backgrounds (2.20) come from photos listed in `tools/gen/real.json` (with their credits); the originals stay
outside the repo:
```sh
python3 real_fetch.py <photoFolder>              # download them (Wikimedia's 1920 px copies)
python3 real.py ../../app/src/main/res ../../app/src/main/java/com/harislcd/launcher <photoFolder>
```
`tools/test/` holds the emulator test scripts (theme sweep, car tap test, remote walk). Set `ADB`
to your adb binary (default `adb`); screenshots go to `CARLCD_WORK` (default `/tmp/carlcd`).

## Photo credits
The Real backgrounds are photographs from Wikimedia Commons, colour-graded for Car LCD (and, where no night photo was
used, darkened into a night version). Each keeps its licence: the graded copies of CC BY-SA photos are CC BY-SA too.
<!-- real-credits -->
- **Faisal Mosque**: [Ali Mujtaba WLM2015 FAISAL MOSQUE m 10.jpg](https://commons.wikimedia.org/wiki/File:Ali_Mujtaba_WLM2015_FAISAL_MOSQUE_m_10.jpg) by Ali Mujtaba, CC BY-SA 4.0; at night [Faisal Mosque islamabad 17.jpg](https://commons.wikimedia.org/wiki/File:Faisal_Mosque_islamabad_17.jpg) by Fawad4real, CC BY-SA 4.0
- **Badshahi Mosque**: [Badshahi Mosque front picture.jpg](https://commons.wikimedia.org/wiki/File:Badshahi_Mosque_front_picture.jpg) by Romero Maia, CC BY-SA 4.0
- **Pakistan Monument**: [Blue Hour at Pakistan Monument.jpg](https://commons.wikimedia.org/wiki/File:Blue_Hour_at_Pakistan_Monument.jpg) by Muhammad Ashar, CC BY-SA 4.0; at night [Pakistan Monument Islamabadd.jpg](https://commons.wikimedia.org/wiki/File:Pakistan_Monument_Islamabadd.jpg) by King Eliot, CC BY-SA 4.0
- **Mazar-e-Quaid**: [Mausoleum of the Quaid-e-Azam Muhammad Ali Jinnah medium View.JPG](https://commons.wikimedia.org/wiki/File:Mausoleum_of_the_Quaid-e-Azam_Muhammad_Ali_Jinnah_medium_View.JPG) by MunawarAhmed7, CC BY-SA 4.0; at night [Mazar View at night.JPG](https://commons.wikimedia.org/wiki/File:Mazar_View_at_night.JPG) by Besal1966, CC BY-SA 4.0
- **Minar-e-Pakistan**: [Minar-e-Pakistan Damn cruze DSC 0127a.jpg](https://commons.wikimedia.org/wiki/File:Minar-e-Pakistan_Damn_cruze_DSC_0127a.jpg) by Shahzaib Damn Cruze, CC BY-SA 4.0; at night [The Minar-e-Pakistan.jpg](https://commons.wikimedia.org/wiki/File:The_Minar-e-Pakistan.jpg) by Ammar Ejaz, CC BY-SA 3.0
- **Swat**: [Kalam, Swat (Pakistan).jpg](https://commons.wikimedia.org/wiki/File:Kalam,_Swat_(Pakistan).jpg) by Muhammad Akram Attari, CC BY-SA 4.0
- **Bosphorus**: [The First Bosphorus Bridge (1973) in Istanbul.jpg](https://commons.wikimedia.org/wiki/File:The_First_Bosphorus_Bridge_(1973)_in_Istanbul.jpg) by Huseyinakbas63, CC BY 4.0; at night [Bosphorus Bridge (1973) in Istanbul.jpg](https://commons.wikimedia.org/wiki/File:Bosphorus_Bridge_(1973)_in_Istanbul.jpg) by Huseyinakbas63, CC BY 4.0
- **Blue Mosque**: [Exterior of Sultan Ahmed I Mosque, (old name P1020390.jpg).jpg](https://commons.wikimedia.org/wiki/File:Exterior_of_Sultan_Ahmed_I_Mosque,_(old_name_P1020390.jpg).jpg) by Bigdaddy1204 at English Wikipedia, Public domain
- **Derawar Fort**: [Derawar Fort, Bahawalpur I.jpg](https://commons.wikimedia.org/wiki/File:Derawar_Fort,_Bahawalpur_I.jpg) by Fassifarooq, CC BY-SA 4.0; at night [Derawar Fort at Blue Hour by M Ali Mir 03.jpg](https://commons.wikimedia.org/wiki/File:Derawar_Fort_at_Blue_Hour_by_M_Ali_Mir_03.jpg) by Thealimir, CC BY-SA 3.0
- **Hunza**: [Hunza Valley HDR.jpg](https://commons.wikimedia.org/wiki/File:Hunza_Valley_HDR.jpg) by FaizanAhmad, CC BY-SA 3.0
- **Lake Saiful Muluk**: [Lake-Saiful-Malook.jpg](https://commons.wikimedia.org/wiki/File:Lake-Saiful-Malook.jpg) by Syednaveedanjum, CC BY-SA 4.0
- **Attabad Lake**: [Attabad Lake In autumn.png](https://commons.wikimedia.org/wiki/File:Attabad_Lake_In_autumn.png) by Mr.KhalidJawed, CC0
- **Princess of Hope**: [Princes of Hope, Hingol National Park, Pakistan.jpg](https://commons.wikimedia.org/wiki/File:Princes_of_Hope,_Hingol_National_Park,_Pakistan.jpg) by Furqanlw, CC BY-SA 4.0
- **Salt Range**: [M2-Motorway.jpg](https://commons.wikimedia.org/wiki/File:M2-Motorway.jpg) by Fazeela Jamil, CC BY-SA 4.0
<!-- /real-credits -->
