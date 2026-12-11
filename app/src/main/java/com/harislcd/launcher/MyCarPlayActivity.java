package com.harislcd.launcher;

import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.provider.Settings;
import android.widget.LinearLayout;
import android.widget.Toast;

/**
 * Trial 1, "My CarPlay": the unit's own CarPlay (same connection, same pairing, the iPhone's CarPlay settings
 * still work) with quiet mode, which holds the unit's alert volumes at 0 so the iPhone's notification sounds
 * are not heard in the car while music and Maps' voice are. Whether that catches WhatsApp depends on how the
 * unit's CarPlay app plays the iPhone's alerts: the sound check on this page shows it.
 * Quiet mode stays on across restarts until it is turned off here (the home screen re-arms it).
 */
public class MyCarPlayActivity extends TrialActivity {

    private String problem;

    @Override protected String title() { return "MY CARPLAY  ·  TRIAL 1"; }

    @Override protected String intro() {
        return "Your car's own CarPlay, same connection as now, with quiet mode: the car stops playing the "
                + "iPhone's notification and alert sounds, while YouTube Music and Maps' voice keep playing. "
                + "Silenced alerts don't move to the iPhone; they're just not heard. Search in YouTube Music "
                + "still comes from the iPhone: use Siri (\"Hey Siri, play … on YouTube Music\").";
    }

    @Override protected String steps() {
        return "1. Tap Start: quiet mode comes on and CarPlay opens.\n"
                + "2. Play YouTube Music and start a route in Maps.\n"
                + "3. Have someone send you a WhatsApp message and a voice note.\n"
                + "4. Come back here: the sound check shows what played. Tap Send report.";
    }

    @Override protected void addButtons(LinearLayout row) {
        button(row, "Start", true, v -> {
            problem = PhoneSound.quietOn(this);
            PhoneLinkService.sync(this);
            if (problem != null) Toast.makeText(this, problem, Toast.LENGTH_LONG).show();
            openComponent(PKG_LINK, PKG_LINK + ".Carplay");
            refresh();
        });
        button(row, "Quiet mode off", false, v -> {
            PhoneSound.quietOff(this);
            problem = null;
            refresh();
        });
        button(row, "Allow access", false, v -> {
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
            } catch (Exception e) {
                Toast.makeText(this, "This unit has no Do Not Disturb access page", Toast.LENGTH_LONG).show();
            }
        });
    }

    @Override protected String statusText() {
        String s = PhoneSound.quietWanted(this) ? "Quiet mode: ON — phone alerts are silenced in the car."
                : "Quiet mode: off.";
        if (problem != null) s += "\n" + problem;
        if (Build.VERSION.SDK_INT >= 23) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && !nm.isNotificationPolicyAccessGranted()) s += "\n(Do Not Disturb access: not given — only needed if Start says so.)";
        }
        s += "\n" + PhoneSound.volumes(this);
        return s;
    }
}
