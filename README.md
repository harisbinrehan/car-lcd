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

**New in 2.31**
- **Welcome and goodbye**: when the car starts, the car rises out of the dark with its lights on and a greeting (your
  name spoken, a chime or your own sound); when it is switched off, the lights blink and today's drive is shown.
- **Full-screen music**: tap Now Playing for the song full screen over glowing waves, with big buttons.
- **Sport timer** (Drive page): 0–60 / 0–100 km/h times and your best.
- **Engine page** (Drive page): with an ELM327 OBD adapter (Bluetooth or Wi-Fi), live RPM, temperatures, battery and
  more, and check-engine codes in plain words.
- **Map on the Android Auto tile**: a live map of where you are (OpenStreetMap); a tap still opens Android Auto.
- **The chip under the clock**: hold it to choose what it shows (next prayer, trip, temperature, engine readings).
- **Accent colour** for any theme (Car LCD settings › Look).
- **Atlas**, a new theme: apps on a rail at the left, the car with the speed and a strip of drive time, date and
  weather, and a big live map (tap: Android Auto) with Home / Work above the player.
- **Dust on the road** can be switched off (Car LCD settings › Look).

**New in 2.38**
- Dust off also clears the light patches that slide along the road on every background.
- Glass · Front: the car's front stays where it was before; the car is smaller behind it, further back on the road.

**New in 2.37**
- The dust switch works at once: before, a change in Car LCD settings showed only after the home screen was rebuilt.
- The welcome plays the same chime as the goodbye instead of speaking a greeting (the spoken greeting can still be
  chosen in Car LCD settings › Welcome).
- Glass · Front: the car stands a little further back on the road.

**New in 2.36**
- **Big Android Auto map** (Car LCD settings › Look, off by default): in the Glass layouts the map fills the space to the
  right of the car, and a tap on it opens Android Auto. Off, the layout stays as it was.

**New in 2.35**
- The Settings tile on the home screen opens Car LCD settings; its "Unit settings" button opens the unit's own.
- "The car on the home screen" off now hides the car in the moving layouts too (its lights, guide lines and dust go
  with it).
- With the car hidden, a theme's photo shows sharp and whole: only the words standing right on it get a soft shade to
  stay readable, and a card that held only the car no longer stands empty.
- Location works when Android allows only approximate location, and GPS starts even when it comes on after the home
  screen; the map reads its pictures without stuttering the screen; the first spoken greeting is no longer lost; a
  trip no longer restarts when the unit sets its clock mid-drive; and other fixes from a review of the whole app.
- Android Auto's song: also looked for in the words of the host app's own notification layout.

**New in 2.34**
- Atlas: the photo is never smoothed over at the sides any more; in front the landmark stands whole beside the car and the
  photo carries on sharp to the edges, and behind the real photo fills the view over the car.
- The map works offline with the roads it has seen; with nothing kept for a place it says "Map needs internet".
- The weather shows its last reading while the unit has no internet.

**New in 2.33**
- **Your car** (Car LCD settings): the make (Toyota by default, or Suzuki, Honda and others, or typed) and the model,
  shown on the home screen where a theme names the car, and the welcome's badge: the make's name, your initial or your
  own picture.
- The greeting says your name without a pause after "Good evening".
- Settings buttons wrap onto a new line instead of running off the card.
- Atlas on the moving road: the car stays in the middle on any screen width, and the photo is smaller so its landmark
  shows whole beside the car.

**New in 2.32**
- The background photo behind the car is softly blurred so the car stands out. The car can be taken off the static
  themes (Car LCD settings › Look); without it the photo is sharp.
- **Atlas** is also a dynamic layout (Atlas · Front and Atlas · Behind): the same arrangement over the moving road.
- The welcome greeting is spoken by a man's voice by default; Man 1–3 and Woman 1–3 in Car LCD settings › Welcome
  ("Get more voices" downloads more English voices into the unit's speech engine).

**Dynamic themes (2.15, as layouts since 2.19): animated**
- Since 2.19 the Themes page has two sections, **Static themes** and **Dynamic themes**. Since 2.21 there are two
  dynamic layouts, **Glass · Front** and **Glass · Behind** (the car seen from the front or from behind); a tap on one
  opens its backgrounds, Real first (2.19 and 2.20 had ten layouts, with Vista and three more sides of the car). The backgrounds are the worlds below, plus eight since 2.19: **Faisal Mosque**, **Badshahi Mosque**,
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
- Since 2.21 the Real photos are HD (the screen's full width, never blurred at the sides) and there are 24 places:
  besides the ones above, Noor Mahal (Bahawalpur), Bhong Mosque (Rahim Yar Khan), Shah Rukn-e-Alam (Multan), Hagia
  Sophia, Cappadocia, the Eiffel Tower, the Arc de Triomphe, New York, Dallas and Miami. Real is the default
  background. The traffic is photos of real vehicles: decorated Pakistani trucks and luxury cars. The headlight beam
  shows on the road only while the lamps are lit, and light / dark now changes with a smooth fade (no black frame).
- **2.25:** new backgrounds: Real **Bahria Town Mosque** (Grand Jamia Mosque, Lahore), **Bahria Town** (the Karachi
  gate), **Sunflowers**, **Sunflowers by the Sea** and **Cherry Blossoms** (Mount Fuji), and Animated **Sunflowers** (a
  country road through sunflower fields) and **Cherry Blossoms** (an avenue of cherry trees by a lake, petals falling).
  **Background: Auto / Day / Night** on the Themes and Backgrounds pages keeps the day or the night scene whatever the
  light / dark mode (Auto follows it, as before). The wheels turn with sharp, matching rims at every speed, and the
  traffic drives smoothly, whole, and keeps its distance.
- **Annotate (2.21):** a round pen button on the home screen; drag it anywhere, into any corner (or hold it, then
  move it). Tap it to draw on the screen with a finger, as in Google Meet. Since 2.22 the drawing starts with nothing in
  the way: the button turns into a controls button where it was, and a tap on it shows or hides the controls: Pen,
  Marker, Magic pencil (glowing ink that fades away by itself), Neon, Rainbow and Eraser, eight colours, three
  thicknesses, **Whiteboard** (a board in white, black, chalkboard green, navy or cream; nothing fades on it until
  Clear), Undo, Clear and Done, which closes the drawing. Car LCD settings › Annotate switches the button off or on and
  sets the starting pen, colour, thickness and board.
- **Prayer times (2.29):** the next prayer in a small chip under the date in every theme, worked out on the unit
  from where the car is (Karachi method and Hanafi Asr by default; others on the prayer page), a banner when a prayer's
  time begins, the Hijri date, Sehri and Iftar in Ramadan, and the Qibla. **Forecast:** tap the weather for the next 24
  hours and 7 days, and a banner when rain is coming. **Parked clock:** after a few minutes standing still, a calm
  full-screen clock with the date, prayer, weather and song. **Drive page:** fuel used and its cost, Home / Work with
  one-tap navigation, "Walk to it" for the parked car, and recent trips. Blackout (2.28): tap the clock.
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
  GPS speed, the wheels turn (blurring at speed) and, since 2.25, the car glides level (it rocked on its springs before). Since 2.16 the road itself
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
- 38 static themes, each with its own layout (and the dynamic layouts, above): Classic, Crimson, Ivory, Gold, Forest, Violet, Silver, Sky,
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
- Since 2.31, **Atlas**: apps on a rail, the car in the middle with the speed and a strip of drive time, date and
  weather, a big live map with Home / Work, and the player.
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
The theme colours of 2.11, 2.12, 2.14 and 2.15, the 38 non-classic home layouts, the car images, the wheel / mirror / indicator overlays and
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

## Map
The map on the Android Auto tile is © [OpenStreetMap](https://www.openstreetmap.org/copyright) contributors, shown
from tile.openstreetmap.org and kept on the unit (at most 12 MB).

## Photo credits
The Real backgrounds are photographs from Wikimedia Commons, colour-graded for Car LCD (and, where no night photo was
used, darkened into a night version). Each keeps its licence: the graded copies of CC BY-SA photos are CC BY-SA too.
<!-- real-credits -->
- **Faisal Mosque**: [Faisal Mosque 2008 MAN1210.jpg](https://commons.wikimedia.org/wiki/File:Faisal_Mosque_2008_MAN1210.jpg) by Usman.pg, CC BY-SA 3.0; at night [Faisal Mosque at Night 007.jpg](https://commons.wikimedia.org/wiki/File:Faisal_Mosque_at_Night_007.jpg) by Aliqureshi777, CC BY-SA 4.0
- **Pakistan Monument**: [Pakistan Islamabad monument 09.jpg](https://commons.wikimedia.org/wiki/File:Pakistan_Islamabad_monument_09.jpg) by Fawad4real, CC BY-SA 4.0; at night [Pakistan Monument night view.jpg](https://commons.wikimedia.org/wiki/File:Pakistan_Monument_night_view.jpg) by Mrfaisal007, CC BY-SA 3.0
- **Badshahi Mosque**: [Badshahi Mosque 4 (WCLA).jpg](https://commons.wikimedia.org/wiki/File:Badshahi_Mosque_4_(WCLA).jpg) by The Walled City of Lahore Authority, CC BY-SA 4.0; at night [A Dark evening at Badshahi Mosque, Lahore..jpg](https://commons.wikimedia.org/wiki/File:A_Dark_evening_at_Badshahi_Mosque,_Lahore..jpg) by Kamran Aslam, CC BY-SA 4.0
- **Minar-e-Pakistan**: [Minar-e-Pakistan from Naulakha Pavalion.jpg](https://commons.wikimedia.org/wiki/File:Minar-e-Pakistan_from_Naulakha_Pavalion.jpg) by Rmuhammad142, CC BY-SA 4.0
- **Mazar-e-Quaid**: [Mausoleum of Quaid-e-Azam Muhammad Ali Jinnah.JPG](https://commons.wikimedia.org/wiki/File:Mausoleum_of_Quaid-e-Azam_Muhammad_Ali_Jinnah.JPG) by Viseguy, CC BY-SA 3.0; at night [Mazar-e-Quaid at sunset.jpg](https://commons.wikimedia.org/wiki/File:Mazar-e-Quaid_at_sunset.jpg) by Sheema Hussain, CC BY-SA 4.0
- **Noor Mahal, Bahawalpur**: [Front view of Noor Mahal Bahawalpur.jpg](https://commons.wikimedia.org/wiki/File:Front_view_of_Noor_Mahal_Bahawalpur.jpg) by Usamashahid433, CC BY-SA 4.0
- **Bhong, Rahim Yar Khan**: [BHONG MOSQUE.jpg](https://commons.wikimedia.org/wiki/File:BHONG_MOSQUE.jpg) by Tanzeel Uz Zaman Babar, CC BY-SA 4.0
- **Rukn-e-Alam, Multan**: [Tomb of Shah Rukn-e-Alam, Qasim Gate (distant view) Multan.jpg](https://commons.wikimedia.org/wiki/File:Tomb_of_Shah_Rukn-e-Alam,_Qasim_Gate_(distant_view)_Multan.jpg) by Alhabib7, CC BY-SA 3.0
- **Bahria Town Mosque**: [Grand Jamia Masjid Bahria Town Lahore Pakistan.jpg](https://commons.wikimedia.org/wiki/File:Grand_Jamia_Masjid_Bahria_Town_Lahore_Pakistan.jpg) by Meemjee, CC BY-SA 4.0
- **Bahria Town**: [Bahria Town Karachi Gate.jpg](https://commons.wikimedia.org/wiki/File:Bahria_Town_Karachi_Gate.jpg) by King Eliot, CC BY-SA 4.0
- **Derawar Fort**: [Derawar Fort, Bahawalpur I.jpg](https://commons.wikimedia.org/wiki/File:Derawar_Fort,_Bahawalpur_I.jpg) by Fassifarooq, CC BY-SA 4.0; at night [Derawar Fort at Blue Hour by M Ali Mir 03.jpg](https://commons.wikimedia.org/wiki/File:Derawar_Fort_at_Blue_Hour_by_M_Ali_Mir_03.jpg) by Thealimir, CC BY-SA 3.0
- **Swat**: [Kalam, Swat (Pakistan).jpg](https://commons.wikimedia.org/wiki/File:Kalam,_Swat_(Pakistan).jpg) by Muhammad Akram Attari, CC BY-SA 4.0
- **Hunza**: [Hunza Valley HDR.jpg](https://commons.wikimedia.org/wiki/File:Hunza_Valley_HDR.jpg) by FaizanAhmad, CC BY-SA 3.0
- **Attabad Lake**: [Attabad Lake In autumn.png](https://commons.wikimedia.org/wiki/File:Attabad_Lake_In_autumn.png) by Mr.KhalidJawed, CC0
- **Lake Saiful Muluk**: [Lake-Saiful-Malook.jpg](https://commons.wikimedia.org/wiki/File:Lake-Saiful-Malook.jpg) by Syednaveedanjum, CC BY-SA 4.0
- **Salt Range**: [M2-Motorway.jpg](https://commons.wikimedia.org/wiki/File:M2-Motorway.jpg) by Fazeela Jamil, CC BY-SA 4.0
- **Princess of Hope**: [Buzi Pass.jpg](https://commons.wikimedia.org/wiki/File:Buzi_Pass.jpg) by Bilal Mirza, CC BY-SA 3.0; at night [Princess of hope.jpg](https://commons.wikimedia.org/wiki/File:Princess_of_hope.jpg) by Shayhaq Baloch, CC BY-SA 4.0
- **Bosphorus**: [Bosphorus Bridge(15 July Martyrs Bridge), Istanbul, Turkey (Ank Kumar) 10.jpg](https://commons.wikimedia.org/wiki/File:Bosphorus_Bridge(15_July_Martyrs_Bridge),_Istanbul,_Turkey_(Ank_Kumar)_10.jpg) by Ank Kumar, CC BY-SA 4.0; at night [Night elegance in Bosphorus.jpg](https://commons.wikimedia.org/wiki/File:Night_elegance_in_Bosphorus.jpg) by Sammallah49, CC BY-SA 4.0
- **Blue Mosque**: [Istanbul Hagia Sophia Sultanahmed.JPG](https://commons.wikimedia.org/wiki/File:Istanbul_Hagia_Sophia_Sultanahmed.JPG) by Julian Nyča, CC BY-SA 4.0; at night [Tarihi Yarımada İstanbul.jpg](https://commons.wikimedia.org/wiki/File:Tarihi_Yar%C4%B1mada_%C4%B0stanbul.jpg) by Umit Yurduseven, CC BY-SA 4.0
- **Hagia Sophia**: [HagiaSophiaBosphorus81msu.jpg](https://commons.wikimedia.org/wiki/File:HagiaSophiaBosphorus81msu.jpg) by Matthias Süßen, CC BY 3.0
- **Cappadocia**: [Sunrise at Goreme Valley.jpg](https://commons.wikimedia.org/wiki/File:Sunrise_at_Goreme_Valley.jpg) by Emrahuygun, CC BY-SA 4.0
- **Eiffel Tower**: [Skyline of Paris with the Eiffel Tower 2.jpg](https://commons.wikimedia.org/wiki/File:Skyline_of_Paris_with_the_Eiffel_Tower_2.jpg) by DiscoA340, CC BY-SA 4.0; at night [Torre Eiffel, París, Francia, 2026-04-06, DD 57-59 HDR.jpg](https://commons.wikimedia.org/wiki/File:Torre_Eiffel,_Par%C3%ADs,_Francia,_2026-04-06,_DD_57-59_HDR.jpg) by Diego Delso, CC BY-SA 4.0
- **Arc de Triomphe**: [Arc de Triomphe, Avenue des Champs-Élysées, Paris, France ( Ank Kumar , Infosys Limited ) 03.jpg](https://commons.wikimedia.org/wiki/File:Arc_de_Triomphe,_Avenue_des_Champs-%C3%89lys%C3%A9es,_Paris,_France_(_Ank_Kumar_,_Infosys_Limited_)_03.jpg) by Ank Kumar, CC BY-SA 4.0; at night [The Avenue des Champs-Élysées and the Arc de Triomphe, Paris 27 December 2021.jpg](https://commons.wikimedia.org/wiki/File:The_Avenue_des_Champs-%C3%89lys%C3%A9es_and_the_Arc_de_Triomphe,_Paris_27_December_2021.jpg) by Pierre Blaché from Paris, France, CC0
- **New York**: [Manhattan New York skyline by Don Ramey Logan.jpg](https://commons.wikimedia.org/wiki/File:Manhattan_New_York_skyline_by_Don_Ramey_Logan.jpg) by Don Ramey Logan, CC BY-SA 4.0; at night [Manhattan Skyline by Night at Hunter's Point, Long Island, New York, USA (51230815635).jpg](https://commons.wikimedia.org/wiki/File:Manhattan_Skyline_by_Night_at_Hunter%27s_Point,_Long_Island,_New_York,_USA_(51230815635).jpg) by Domenico Convertini from Zurich, Schweiz, CC BY-SA 2.0
- **Dallas**: [Xvixionx 29 April 2006 Dallas Skyline.jpg](https://commons.wikimedia.org/wiki/File:Xvixionx_29_April_2006_Dallas_Skyline.jpg) by Drumguy8800 at English Wikipedia, CC BY-SA 3.0; at night [Dallas Skyline (52291785505).jpg](https://commons.wikimedia.org/wiki/File:Dallas_Skyline_(52291785505).jpg) by Shiva Shenoy from Flower Mound, United States, CC BY 2.0
- **Miami, Florida**: [Miami skyline 20080517.jpg](https://commons.wikimedia.org/wiki/File:Miami_skyline_20080517.jpg) by Averette, CC BY 3.0; at night [Miami Sunset (45863661094).jpg](https://commons.wikimedia.org/wiki/File:Miami_Sunset_(45863661094).jpg) by Joe deSousa, CC0
- **Sunflowers**: [Kaimondake and sunflowers at sunset.jpg](https://commons.wikimedia.org/wiki/File:Kaimondake_and_sunflowers_at_sunset.jpg) by The Modern Polymath, CC BY-SA 4.0
- **Sunflowers by the Sea**: [Kainan-city-osaki-sunflowers.jpg](https://commons.wikimedia.org/wiki/File:Kainan-city-osaki-sunflowers.jpg) by KainanCity CP, CC BY 4.0
- **Cherry Blossoms**: [Omoigawa, Hakuoh University.jpg](https://commons.wikimedia.org/wiki/File:Omoigawa,_Hakuoh_University.jpg) by SLIMHANNYA, CC BY-SA 4.0
<!-- /real-credits -->

The traffic in the Real backgrounds (2.21) is photographs of real Pakistani trucks and cars from Wikimedia Commons, cut
out of their surroundings with their number plates blanked:
<!-- vehicle-credits -->
- **Bedford 'rocket' truck (green, truck art) (front)**: [Truck in fartherst sands of Tharparkar.jpg](https://commons.wikimedia.org/wiki/File:Truck_in_fartherst_sands_of_Tharparkar.jpg) by Baharwassan, CC BY-SA 4.0
- **Bedford 'rocket' truck (green, truck art) (rear)**: [Flickr - boellstiftung - Lastwagen.jpg](https://commons.wikimedia.org/wiki/File:Flickr_-_boellstiftung_-_Lastwagen.jpg) by Heinrich Böll Stiftung from Berlin, Deutschland, CC BY-SA 2.0
- **Hino truck (truck art, crown) (front)**: [Truck Parked near Tata Pani, 40 km from Jaglot.JPG](https://commons.wikimedia.org/wiki/File:Truck_Parked_near_Tata_Pani,_40_km_from_Jaglot.JPG) by Haidercoka, CC BY-SA 4.0
- **Hino truck (truck art, crown) (rear)**: [Flickr - boellstiftung - Lastwagen (1).jpg](https://commons.wikimedia.org/wiki/File:Flickr_-_boellstiftung_-_Lastwagen_(1).jpg) by Heinrich Böll Stiftung from Berlin, Deutschland, CC BY-SA 2.0
- **Hino truck (truck art, crown) (side)**: [A Decorated Truck.jpg](https://commons.wikimedia.org/wiki/File:A_Decorated_Truck.jpg) by Fawad Najam, CC BY-SA 3.0
- **Bedford 'rocket' truck (teal, truck art) (front)**: [Pakistani Rocket.jpg](https://commons.wikimedia.org/wiki/File:Pakistani_Rocket.jpg) by Ghezwanshamshad, CC BY-SA 4.0
- **Bedford 'rocket' truck (teal, truck art) (rear)**: [M1peshawarpaintedtruck.jpg](https://commons.wikimedia.org/wiki/File:M1peshawarpaintedtruck.jpg) by Omer Wazir, CC BY-SA 2.0
- **Toyota Land Cruiser 300 ZX (black) (front)**: [Toyota LAND CRUISER 3.5 TURBO ZX (3BA-VJA300W-GNUZZ) front.jpg](https://commons.wikimedia.org/wiki/File:Toyota_LAND_CRUISER_3.5_TURBO_ZX_(3BA-VJA300W-GNUZZ)_front.jpg) by Tokumeigakarinoaoshima, CC BY-SA 4.0
- **Toyota Land Cruiser 300 ZX (black) (rear)**: [Toyota LAND CRUISER 3.5 TURBO ZX (3BA-VJA300W-GNUZZ) rear.jpg](https://commons.wikimedia.org/wiki/File:Toyota_LAND_CRUISER_3.5_TURBO_ZX_(3BA-VJA300W-GNUZZ)_rear.jpg) by Tokumeigakarinoaoshima, CC BY-SA 4.0
- **Lexus LX 570 Super Sport (white) (front)**: [Lexus LX 570 Super Sport Front.jpg](https://commons.wikimedia.org/wiki/File:Lexus_LX_570_Super_Sport_Front.jpg) by Ominae, CC BY-SA 4.0
- **Lexus LX 570 Super Sport (white) (rear)**: [Lexus LX 570 Super Sport Rear.jpg](https://commons.wikimedia.org/wiki/File:Lexus_LX_570_Super_Sport_Rear.jpg) by Ominae, CC BY-SA 4.0
- **Mercedes-Benz S-Class W223 (black) (front)**: [Mercedes-Benz W223 S 400d 4MATIC AMG Line Obsidian Black (9).jpg](https://commons.wikimedia.org/wiki/File:Mercedes-Benz_W223_S_400d_4MATIC_AMG_Line_Obsidian_Black_(9).jpg) by Damian B Oh, CC BY-SA 4.0
- **Mercedes-Benz S-Class W223 (black) (rear)**: [Mercedes-Benz W223 S 400d 4MATIC AMG Line Obsidian Black (22).jpg](https://commons.wikimedia.org/wiki/File:Mercedes-Benz_W223_S_400d_4MATIC_AMG_Line_Obsidian_Black_(22).jpg) by Damian B Oh, CC BY-SA 4.0
- **Mercedes-Benz S-Class W223 (black) (side)**: [Mercedes-Benz W223 S 400d 4MATIC AMG Line Obsidian Black (11).jpg](https://commons.wikimedia.org/wiki/File:Mercedes-Benz_W223_S_400d_4MATIC_AMG_Line_Obsidian_Black_(11).jpg) by Damian B Oh, CC BY-SA 4.0
- **Range Rover L460 (white) (front)**: [Land Rover Range Rover L460 Fuji White (1).jpg](https://commons.wikimedia.org/wiki/File:Land_Rover_Range_Rover_L460_Fuji_White_(1).jpg) by Damian B Oh, CC BY-SA 4.0
- **Range Rover L460 (white) (rear)**: [Land Rover Range Rover L460 Fuji White (4).jpg](https://commons.wikimedia.org/wiki/File:Land_Rover_Range_Rover_L460_Fuji_White_(4).jpg) by Damian B Oh, CC BY-SA 4.0
- **Range Rover L460 (white) (side)**: [2023 Land Rover Range Rover SV Automatic 4.4 Side.jpg](https://commons.wikimedia.org/wiki/File:2023_Land_Rover_Range_Rover_SV_Automatic_4.4_Side.jpg) by Vauxford, CC BY-SA 4.0
- **BMW 7 Series G70 (black) (front)**: [BMW G70 740i sDrive M Sport Black Sapphire Metallic (45).jpg](https://commons.wikimedia.org/wiki/File:BMW_G70_740i_sDrive_M_Sport_Black_Sapphire_Metallic_(45).jpg) by Damian B Oh, CC BY-SA 4.0
- **BMW 7 Series G70 (black) (rear)**: [BMW G70 740i sDrive M Sport Black Sapphire Metallic (55).jpg](https://commons.wikimedia.org/wiki/File:BMW_G70_740i_sDrive_M_Sport_Black_Sapphire_Metallic_(55).jpg) by Damian B Oh, CC BY-SA 4.0
- **BMW 7 Series G70 (black) (side)**: [BMW G70 740i sDrive M Sport Black Sapphire Metallic (47).jpg](https://commons.wikimedia.org/wiki/File:BMW_G70_740i_sDrive_M_Sport_Black_Sapphire_Metallic_(47).jpg) by Damian B Oh, CC BY-SA 4.0
- **Toyota Fortuner (white) (front)**: [2017-2018 Toyota Fortuner (AN160) 2.4 V SUV (22-03-2018) 05.jpg](https://commons.wikimedia.org/wiki/File:2017-2018_Toyota_Fortuner_(AN160)_2.4_V_SUV_(22-03-2018)_05.jpg) by Jirapat Chroenkeskij, CC0
- **Toyota Fortuner (white) (rear)**: [2017-2018 Toyota Fortuner (AN160) 2.4 V SUV (22-03-2018) 06.jpg](https://commons.wikimedia.org/wiki/File:2017-2018_Toyota_Fortuner_(AN160)_2.4_V_SUV_(22-03-2018)_06.jpg) by Jirapat Chroenkeskij, CC0
- **Honda Civic 11th gen (front blue-grey, rear black) (front)**: [Honda CIVIC e-HEV (6AA-FL4) front.jpg](https://commons.wikimedia.org/wiki/File:Honda_CIVIC_e-HEV_(6AA-FL4)_front.jpg) by Tokumeigakarinoaoshima, CC BY-SA 4.0
- **Honda Civic 11th gen (front blue-grey, rear black) (rear)**: [Honda Civic sedan RS parked in Paxi Barbershop – Jambi City, JA.jpg](https://commons.wikimedia.org/wiki/File:Honda_Civic_sedan_RS_parked_in_Paxi_Barbershop_%E2%80%93_Jambi_City,_JA.jpg) by Firzafp, CC BY 4.0
- **Toyota Corolla E210 sedan (white) (front)**: [Toyota COROLLA 1.8 W×B (3BA-ZRE212) front.jpg](https://commons.wikimedia.org/wiki/File:Toyota_COROLLA_1.8_W%C3%97B_(3BA-ZRE212)_front.jpg) by Tokumeigakarinoaoshima, CC BY-SA 4.0
- **Toyota Corolla E210 sedan (white) (rear)**: [Toyota COROLLA 1.8 W×B (3BA-ZRE212) rear.jpg](https://commons.wikimedia.org/wiki/File:Toyota_COROLLA_1.8_W%C3%97B_(3BA-ZRE212)_rear.jpg) by Tokumeigakarinoaoshima, CC BY-SA 4.0
<!-- /vehicle-credits -->
