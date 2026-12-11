package com.harislcd.launcher;

import android.content.Intent;
import android.widget.LinearLayout;

/**
 * Trial 3, "Hotspot Drive": no CarPlay at all. Google Maps and YouTube Music run on the unit itself and the
 * iPhone only shares its internet (Personal Hotspot, joined automatically via Hotspot). The phone sends the car
 * no sound, so every notification and voice note stays on the iPhone, and search works with the car's keyboard
 * as it did with Android Auto. The costs: phone data, signing in once on the unit, and the iPhone must not
 * also be on CarPlay or Bluetooth audio with the car.
 */
public class HotspotDriveActivity extends TrialActivity {

    @Override protected String title() { return "HOTSPOT DRIVE  ·  TRIAL 3"; }

    @Override protected String intro() {
        return "No CarPlay: Maps and YouTube Music run on the car screen itself, and your iPhone only shares its "
                + "internet. The phone sends the car no sound, so all notifications and voice notes stay on the "
                + "phone, and you can search with the car's keyboard, like Android Auto. Uses mobile data.";
    }

    @Override protected String steps() {
        return "1. iPhone: Settings > Personal Hotspot > on, and turn on Maximise Compatibility.\n"
                + "2. Tap Hotspot setup and type the iPhone's hotspot name and password once; the car then joins "
                + "it by itself.\n"
                + "3. Keep the iPhone off CarPlay and off the car's Bluetooth audio for this test.\n"
                + "4. Tap Maps or YouTube Music (the first time, install them and sign in).\n"
                + "5. Have someone WhatsApp you; it should ring on the phone only. Then Send report.";
    }

    @Override protected void addButtons(LinearLayout row) {
        button(row, "Maps", true, v -> openApp(PKG_MAPS, true));
        button(row, "YouTube Music", true, v -> openApp(PKG_YT_MUSIC, true));
        button(row, "Hotspot setup", false, v -> startActivity(new Intent(this, SettingsActivity.class)));
    }

    @Override protected String statusText() {
        String hs = Hotspot.name(this);
        return Hotspot.status(this)
                + "\nPhone hotspot: " + (hs.isEmpty() ? "not set up yet" : hs)
                + "\nMaps on the car: " + (installed(PKG_MAPS) ? "installed" : "not installed")
                + "   ·   YouTube Music on the car: " + (installed(PKG_YT_MUSIC) ? "installed" : "not installed");
    }
}
