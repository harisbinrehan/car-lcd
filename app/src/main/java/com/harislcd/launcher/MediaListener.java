package com.harislcd.launcher;

import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/**
 * Android only lets an app see what other apps are playing if it owns an enabled notification listener, so this exists
 * to make the Now Playing section possible. Since 2.28 it also lends its notifications to Now Playing: the unit's
 * Android Auto host (com.carletter.car) plays music in a media session that carries no song title, so the title is
 * looked for in the notifications of that app and of the phone-link app.
 */
public class MediaListener extends NotificationListenerService {

    private static volatile MediaListener live;

    @Override public void onListenerConnected() { live = this; }
    @Override public void onListenerDisconnected() { if (live == this) live = null; }
    @Override public void onDestroy() { if (live == this) live = null; super.onDestroy(); }

    /** The notifications now showing, or none if the listener is not connected (notification access not allowed). */
    static StatusBarNotification[] active() {
        MediaListener l = live;
        if (l == null) return new StatusBarNotification[0];
        try {
            StatusBarNotification[] a = l.getActiveNotifications();
            return a == null ? new StatusBarNotification[0] : a;
        } catch (Exception e) {
            return new StatusBarNotification[0];
        }
    }
}
