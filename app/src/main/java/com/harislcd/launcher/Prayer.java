package com.harislcd.launcher;

import android.content.Context;
import android.content.SharedPreferences;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Prayer times worked out on the unit (no internet), from the position the home screen knows (2.29, the owner asked
 * for prayer times on 2026-12-25). The usual astronomical method: the sun's declination and the equation of time for
 * the day, Fajr and Isha when the sun is a set angle below the horizon, Asr when a stick's shadow is its length (Shafi)
 * or twice its length (Hanafi) plus its noon shadow. Good to about a minute. Defaults are Pakistan's: the University of
 * Islamic Sciences, Karachi (18 degrees for both) and Hanafi Asr. Prefs: pr_method, pr_asr, pr_hijri (days added to
 * the Hijri date, since the moon sighting can differ from the calculation by a day).
 */
final class Prayer {
    private Prayer() {}

    static final int FAJR = 0, SUNRISE = 1, DHUHR = 2, ASR = 3, MAGHRIB = 4, ISHA = 5;
    static final String[] NAMES = {"Fajr", "Sunrise", "Dhuhr", "Asr", "Maghrib", "Isha"};

    // key, name, Fajr angle, Isha angle, Isha minutes after Maghrib (instead of an angle when > 0)
    static final Object[][] METHODS = {
            {"karachi", "Karachi", 18.0, 18.0, 0},
            {"mwl", "Muslim World League", 18.0, 17.0, 0},
            {"isna", "North America", 15.0, 15.0, 0},
            {"makkah", "Umm al-Qura", 18.5, 0.0, 90},
            {"egypt", "Egypt", 19.5, 17.5, 0},
    };

    static final String[] HIJRI_MONTHS = {"Muharram", "Safar", "Rabi al-Awwal", "Rabi al-Thani", "Jumada al-Ula",
            "Jumada al-Akhirah", "Rajab", "Shaban", "Ramadan", "Shawwal", "Dhu al-Qadah", "Dhu al-Hijjah"};

    private static SharedPreferences prefs(Context c) { return c.getSharedPreferences("carlcd", Context.MODE_PRIVATE); }

    static String method(Context c) { return prefs(c).getString("pr_method", "karachi"); }
    static boolean hanafi(Context c) { return !"shafi".equals(prefs(c).getString("pr_asr", "hanafi")); }
    static int hijriAdjust(Context c) { return prefs(c).getInt("pr_hijri", 0); }

    static Object[] methodRow(Context c) {
        String k = method(c);
        for (Object[] m : METHODS) if (m[0].equals(k)) return m;
        return METHODS[0];
    }

    /** The place for prayer times: the home screen's last position (about 10 km, kept for sunrise / sunset), else the default city. */
    static double[] place(Context c) {
        SharedPreferences p = prefs(c);
        float la = p.getFloat("sun_lat", 999f), lo = p.getFloat("sun_lon", 999f);
        if (la > 90f || lo > 180f) return new double[]{31.52, 74.36};
        return new double[]{la, lo};
    }

    /** The six times (NAMES order) of the day that holds `day`, in wall-clock millis; 0 where the sun never reaches the angle. */
    static long[] times(Context c, double lat, double lon, long day) {
        Object[] m = methodRow(c);
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(day);
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
        long midnight = cal.getTimeInMillis();
        double tz = TimeZone.getDefault().getOffset(midnight + 12 * 3600_000L) / 3600_000.0;
        double jd = julian(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH)) - lon / (15 * 24.0);
        double fajrA = (Double) m[2], ishaA = (Double) m[3];
        int ishaMin = (Integer) m[4];
        double factor = hanafi(c) ? 2 : 1;

        // local solar hours, refined twice from rough guesses (the sun's position is taken at each time)
        double[] t = {5, 6, 12, 13, 18, 18};
        for (int it = 0; it < 2; it++) {
            double[] n = new double[6];
            n[FAJR] = angleTime(jd, lat, fajrA, t[FAJR], true);
            n[SUNRISE] = angleTime(jd, lat, 0.833, t[SUNRISE], true);
            n[DHUHR] = midDay(jd, t[DHUHR]);
            n[ASR] = asrTime(jd, lat, factor, t[ASR]);
            n[MAGHRIB] = angleTime(jd, lat, 0.833, t[MAGHRIB], false);
            n[ISHA] = ishaMin > 0 ? n[MAGHRIB] + ishaMin / 60.0 : angleTime(jd, lat, ishaA, t[ISHA], false);
            t = n;
        }
        long[] out = new long[6];
        for (int i = 0; i < 6; i++) {
            if (Double.isNaN(t[i])) continue;
            double h = t[i] + tz - lon / 15.0;
            out[i] = midnight + Math.round(h * 3600_000.0);
        }
        return out;
    }

    /** The prayer that comes next (never Sunrise): {index, millis}, looking into tomorrow after Isha. */
    static long[] next(Context c, double lat, double lon, long now) {
        long[] today = times(c, lat, lon, now);
        for (int i = 0; i < 6; i++) if (i != SUNRISE && today[i] > now) return new long[]{i, today[i]};
        long[] tomorrow = times(c, lat, lon, now + 24 * 3600_000L);
        return new long[]{FAJR, tomorrow[FAJR]};
    }

    /** The prayer whose time began in the last `withinMs` (for "Asr now"), or -1. */
    static int current(Context c, double lat, double lon, long now, long withinMs) {
        long[] today = times(c, lat, lon, now);
        for (int i = 5; i >= 0; i--) if (i != SUNRISE && today[i] > 0 && today[i] <= now && now - today[i] < withinMs) return i;
        return -1;
    }

    /** The name to show: in Ramadan, Fajr is when Sehri ends and Maghrib is Iftar. */
    static String label(Context c, int i) {
        if (isRamadan(c)) {
            if (i == FAJR) return "Sehri ends";
            if (i == MAGHRIB) return "Iftar";
        }
        return NAMES[i];
    }

    static String clock(long millis) { return new SimpleDateFormat("h:mm a", Locale.US).format(new Date(millis)); }

    static String in(long ms) {
        long min = Math.max(0, (ms + 59_999) / 60_000);
        if (min < 60) return min + " min";
        return (min / 60) + " h " + String.format(Locale.US, "%02d", min % 60) + " min";
    }

    // ---------- the Hijri date (Umm al-Qura tables in Android's ICU, plus the owner's day adjustment) ----------

    /** {day, month 0-11, year}, or null where the unit's Android lacks the Islamic calendar. */
    static int[] hijri(Context c, long now) {
        try {
            android.icu.util.IslamicCalendar ic = new android.icu.util.IslamicCalendar();
            ic.setCalculationType(android.icu.util.IslamicCalendar.CalculationType.ISLAMIC_UMALQURA);
            ic.setTimeInMillis(now + hijriAdjust(c) * 86400_000L);
            return new int[]{ic.get(android.icu.util.Calendar.DAY_OF_MONTH), ic.get(android.icu.util.Calendar.MONTH),
                    ic.get(android.icu.util.Calendar.YEAR)};
        } catch (Throwable t) {
            return null;
        }
    }

    static String hijriText(Context c, long now) {
        int[] h = hijri(c, now);
        if (h == null || h[1] < 0 || h[1] > 11) return "";
        return h[0] + " " + HIJRI_MONTHS[h[1]] + " " + h[2] + " AH";
    }

    static boolean isRamadan(Context c) {
        int[] h = hijri(c, System.currentTimeMillis());
        return h != null && h[1] == 8;
    }

    // ---------- the astronomy ----------

    private static double julian(int y, int m, int d) {
        if (m <= 2) { y -= 1; m += 12; }
        double a = Math.floor(y / 100.0), b = 2 - a + Math.floor(a / 4.0);
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + b - 1524.5;
    }

    /** {declination in degrees, equation of time in hours} at this Julian date. */
    private static double[] sun(double jd) {
        double d = jd - 2451545.0;
        double g = fix(357.529 + 0.98560028 * d, 360), q = fix(280.459 + 0.98564736 * d, 360);
        double l = fix(q + 1.915 * sin(g) + 0.020 * sin(2 * g), 360);
        double e = 23.439 - 0.00000036 * d;
        double ra = fix(Math.toDegrees(Math.atan2(cos(e) * sin(l), cos(l))) / 15.0, 24);
        double decl = Math.toDegrees(Math.asin(sin(e) * sin(l)));
        double eqt = q / 15.0 - ra;
        if (eqt > 12) eqt -= 24;
        if (eqt < -12) eqt += 24;
        return new double[]{decl, eqt};
    }

    private static double midDay(double jd, double t) { return fix(12 - sun(jd + t / 24.0)[1], 24); }

    /** When the sun is `angle` degrees below the horizon, before noon (morning) or after. NaN if it never is. */
    private static double angleTime(double jd, double lat, double angle, double t, boolean morning) {
        double decl = sun(jd + t / 24.0)[0], noon = midDay(jd, t);
        double x = (-sin(angle) - sin(decl) * sin(lat)) / (cos(decl) * cos(lat));
        if (x < -1 || x > 1) return Double.NaN;
        double h = Math.toDegrees(Math.acos(x)) / 15.0;
        return noon + (morning ? -h : h);
    }

    private static double asrTime(double jd, double lat, double factor, double t) {
        double decl = sun(jd + t / 24.0)[0];
        double angle = -Math.toDegrees(Math.atan(1.0 / (factor + Math.tan(Math.toRadians(Math.abs(lat - decl))))));
        return angleTime(jd, lat, angle, t, false);
    }

    private static double sin(double deg) { return Math.sin(Math.toRadians(deg)); }
    private static double cos(double deg) { return Math.cos(Math.toRadians(deg)); }
    private static double fix(double a, double b) { a = a - b * Math.floor(a / b); return a < 0 ? a + b : a; }
}
