package com.harislcd.launcher;

/**
 * Where the sun is, worked out on the unit (no internet): the NOAA approximation, good to a minute or two.
 * Used by the "Sunrise / sunset" mode, which is dark from sunset until sunrise.
 */
final class Sun {
    private Sun() {}

    /** The sun's height above the horizon in degrees at this place and moment. */
    static double elevation(double lat, double lon, long millis) {
        double days = millis / 86400000.0 - 10957.5;                 // days since 2000-01-01 12:00 UTC
        double g = Math.toRadians((357.529 + 0.98560028 * days) % 360);            // mean anomaly
        double q = (280.459 + 0.98564736 * days) % 360;                             // mean longitude
        double l = Math.toRadians(q + 1.915 * Math.sin(g) + 0.020 * Math.sin(2 * g)); // ecliptic longitude
        double e = Math.toRadians(23.439 - 0.00000036 * days);                      // obliquity
        double dec = Math.asin(Math.sin(e) * Math.sin(l));
        double ra = Math.toDegrees(Math.atan2(Math.cos(e) * Math.sin(l), Math.cos(l)));
        double gmst = (18.697374558 + 24.06570982441908 * days) % 24;               // hours
        double hourAngle = Math.toRadians(((gmst * 15 + lon - ra) % 360 + 540) % 360 - 180);
        double la = Math.toRadians(lat);
        return Math.toDegrees(Math.asin(Math.sin(la) * Math.sin(dec) + Math.cos(la) * Math.cos(dec) * Math.cos(hourAngle)));
    }

    /** Night = the sun's upper edge is below the horizon (the usual sunrise / sunset definition). */
    static boolean isNight(double lat, double lon, long millis) {
        return elevation(lat, lon, millis) < -0.833;
    }
}
