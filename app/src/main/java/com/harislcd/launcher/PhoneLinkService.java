package com.harislcd.launcher;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

/**
 * Keeps the phone trials working while another app (the unit's CarPlay or AirPlay screen) is in front: holds
 * the alert volumes at 0 in quiet mode and keeps the sound check listening. Runs while either is wanted
 * (prefs {@code quiet_on} / {@code probe_on}) and stops itself when neither is. A foreground service, so
 * Android does not stop it while CarPlay fills the screen; its notification is silent (lowest importance).
 */
public class PhoneLinkService extends Service {

    private static final String CHANNEL = "phone_link";
    private static final long TICK_MS = 2000;
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!PhoneSound.quietWanted(PhoneLinkService.this) && !PhoneSound.probeWanted(PhoneLinkService.this)) {
                stopSelf();
                return;
            }
            PhoneSound.enforce(PhoneLinkService.this);
            if (PhoneSound.probeWanted(PhoneLinkService.this)) PhoneSound.startProbe(PhoneLinkService.this);
            else PhoneSound.stopProbe(PhoneLinkService.this);
            ui.postDelayed(this, TICK_MS);
        }
    };

    /** Starts the service if quiet mode or the sound check is wanted; safe to call often (home screen onResume). */
    static void sync(Context c) {
        if (!PhoneSound.quietWanted(c) && !PhoneSound.probeWanted(c)) return;
        Intent i = new Intent(c, PhoneLinkService.class);
        try {
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i); else c.startService(i);
        } catch (Exception e) {
            Diag.err("phonelink", "start service", e);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        startForeground(1, notification());
        PhoneSound.enforce(this);
        ui.removeCallbacks(tick);
        ui.post(tick);
        return START_STICKY;
    }

    private Notification notification() {
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm != null && nm.getNotificationChannel(CHANNEL) == null) {
                NotificationChannel ch = new NotificationChannel(CHANNEL, "Phone link", NotificationManager.IMPORTANCE_MIN);
                ch.setSound(null, null);
                ch.enableVibration(false);
                nm.createNotificationChannel(ch);
            }
            b = new Notification.Builder(this, CHANNEL);
        } else {
            b = new Notification.Builder(this).setPriority(Notification.PRIORITY_MIN);
        }
        String what = PhoneSound.quietWanted(this) ? "Quiet mode on: phone alerts are silenced in the car"
                : "Sound check running";
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MyCarPlayActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return b.setSmallIcon(R.drawable.ic_trial_carplay)
                .setContentTitle("Car LCD")
                .setContentText(what)
                .setContentIntent(open)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onDestroy() {
        ui.removeCallbacks(tick);
        PhoneSound.stopProbe(this);
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }
}
