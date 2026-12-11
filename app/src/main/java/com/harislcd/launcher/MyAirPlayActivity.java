package com.harislcd.launcher;

import android.widget.LinearLayout;

/**
 * Trial 2, "My AirPlay": the unit's own AirPlay receiver instead of CarPlay. Over AirPlay the iPhone sends the
 * app's music (or its mirrored screen) and, by Apple's design, keeps notification and alert sounds on the phone,
 * which is the one built-in way for WhatsApp to ring on the iPhone and not in the car. The costs: the car
 * screen shows a mirror of the phone (Maps, YouTube Music), touches on it may not reach the phone, and search
 * happens on the phone. Quiet mode is turned off here so the sound check sees what AirPlay really sends.
 */
public class MyAirPlayActivity extends TrialActivity {

    @Override protected String title() { return "MY AIRPLAY  ·  TRIAL 2"; }

    @Override protected String intro() {
        return "Uses the car's built-in AirPlay instead of CarPlay. Over AirPlay the iPhone sends only the music "
                + "(or its screen) and keeps WhatsApp and notification sounds on the phone. Maps shows as a mirror "
                + "of your phone, and you search YouTube Music on the phone.";
    }

    @Override protected String steps() {
        return "1. If CarPlay is connected, disconnect it (iPhone: Settings > General > CarPlay > your car > "
                + "turn off CarPlay for now, or unplug the cable).\n"
                + "2. Tap Start: the car's AirPlay screen opens.\n"
                + "3. iPhone on the car's Wi-Fi (the network the AirPlay screen shows).\n"
                + "4. Music only: YouTube Music > AirPlay icon > the car. Maps too: Control Center > Screen "
                + "Mirroring > the car.\n"
                + "5. Have someone WhatsApp you: does it ring on the phone or in the car? Then Send report.";
    }

    @Override protected void addButtons(LinearLayout row) {
        button(row, "Start", true, v -> {
            if (PhoneSound.quietWanted(this)) PhoneSound.quietOff(this);   // a fair test: hear what AirPlay sends
            PhoneSound.clear();
            openComponent(PKG_LINK, PKG_LINK + ".Airplay");
            refresh();
        });
        button(row, "Back to CarPlay", false, v -> openComponent(PKG_LINK, PKG_LINK + ".Carplay"));
    }

    @Override protected String statusText() {
        return (PhoneSound.quietWanted(this) ? "Quiet mode is on (from My CarPlay); Start turns it off for this test."
                : "Quiet mode: off, so the sound check hears everything AirPlay sends.")
                + "\n" + PhoneSound.volumes(this);
    }
}
