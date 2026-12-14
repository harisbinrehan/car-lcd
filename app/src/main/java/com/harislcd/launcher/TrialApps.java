package com.harislcd.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The three iPhone / CarPlay trial apps that 2.13 put on the unit (My CarPlay, My AirPlay, Hotspot Drive). 2.14 took
 * them out of this project, but updating Car LCD does not remove apps installed beside it, so they can still be on
 * the unit. This finds them (by name, or as a CarPlay / AirPlay / hotspot app of this project's package family) and asks
 * Android to uninstall each one; Android shows its own confirm for every app. The unit's own CarPlay, AirPlay and
 * Android Auto apps (com.imotor.*) are never touched.
 */
final class TrialApps {
    private TrialApps() {}

    private static final String[] NAMES = {"my carplay", "my airplay", "hotspot drive"};

    /** Package names of the trial apps still installed. */
    static List<String> find(Context c) {
        List<String> out = new ArrayList<>();
        PackageManager pm = c.getPackageManager();
        try {
            for (ApplicationInfo a : pm.getInstalledApplications(0)) {
                if (a.packageName.equals(c.getPackageName())) continue;
                if ((a.flags & ApplicationInfo.FLAG_SYSTEM) != 0) continue;
                if (a.packageName.startsWith("com.imotor.") || a.packageName.startsWith("com.carletter.")) continue;   // the unit's own
                String label = String.valueOf(pm.getApplicationLabel(a)).trim().toLowerCase(Locale.US);
                boolean named = false;
                for (String n : NAMES) named |= label.equals(n);
                // another app of this project's family, if it is one of the trial's (by what it is called)
                boolean ours = a.packageName.startsWith("com.harislcd.")
                        && (label.contains("carplay") || label.contains("airplay") || label.contains("hotspot"));
                if (ours || named) out.add(a.packageName);
            }
        } catch (Exception e) {
            Diag.err("trial", "listing apps", e);
        }
        return out;
    }

    /** Opens Android's uninstall screen for each of them, one after another. */
    static void uninstall(Activity a, List<String> pkgs) {
        for (String p : pkgs) {
            try {
                a.startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + p)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                Diag.log("trial", "asked Android to uninstall " + p);
            } catch (Exception e) {
                Diag.err("trial", "uninstall " + p, e);
            }
        }
    }

    static String labels(Context c, List<String> pkgs) {
        StringBuilder b = new StringBuilder();
        PackageManager pm = c.getPackageManager();
        for (String p : pkgs) {
            String l = p;
            try { l = String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(p, 0))); } catch (Exception ignored) {}
            if (b.length() > 0) b.append(", ");
            b.append(l);
        }
        return b.toString();
    }

    /** Once, on the home screen: if any of them are still installed, offer to remove them. */
    static void offerOnce(Activity a) {
        android.content.SharedPreferences p = a.getSharedPreferences("carlcd", Context.MODE_PRIVATE);
        if (p.getBoolean("trial_asked", false)) return;
        List<String> found = find(a);
        p.edit().putBoolean("trial_asked", true).apply();
        if (found.isEmpty()) return;
        Diag.log("trial", "still installed: " + found);
        new AlertDialog.Builder(a)
                .setTitle("Remove the CarPlay trial apps?")
                .setMessage(labels(a, found) + " from the earlier CarPlay trial " + (found.size() == 1 ? "is" : "are")
                        + " still on the unit. Remove " + (found.size() == 1 ? "it" : "them") + "? Android asks to confirm each one. "
                        + "You can also do this later from Car LCD settings.")
                .setPositiveButton("Remove", (d, w) -> uninstall(a, found))
                .setNegativeButton("Keep", null)
                .show();
    }
}
