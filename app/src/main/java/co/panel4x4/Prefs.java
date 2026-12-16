package co.panel4x4;

import android.content.Context;
import android.content.SharedPreferences;

final class Prefs {
    static final String ROLL = "limRoll", PITCH = "limPitch", NIGHT = "night", SOUND = "sound", SIZE = "size",
            X = "x", Y = "y", CAL = "cal", HOME = "home", DEST = "dest", DEST_NAME = "destName", DEST_APPROX = "destApprox",
            REC = "rec", BACK = "back", POINTS = "points";
    /** Los escribe el servicio cada pocos segundos; empiezan por "st" para que su escucha los ignore. */
    static final String ST_DATE = "stDate", ST_ROLL_R = "stRollR", ST_ROLL_L = "stRollL", ST_PITCH_U = "stPitchU",
            ST_PITCH_D = "stPitchD", ST_SPEED = "stSpeed", ST_ALT_MAX = "stAltMax", ST_ALT_MIN = "stAltMin",
            ST_DIST = "stDist", ST_TRIP = "stTrip", ST_TRK_LEN = "stTrkLen", ST_TRK_N = "stTrkN";
    static final int DEF_ROLL = 30, DEF_PITCH = 35;
    static final String TRACK_FILE = "ruta.csv";

    private Prefs() {}

    static SharedPreferences get(Context c) { return c.getSharedPreferences("panel", Context.MODE_PRIVATE); }

    static void putVec(Context c, String key, double... v) {
        StringBuilder b = new StringBuilder();
        for (double d : v) b.append(b.length() == 0 ? "" : ";").append(d);
        get(c).edit().putString(key, b.toString()).apply();
    }

    static double[] getVec(Context c, String key, int len) {
        String s = get(c).getString(key, null);
        if (s == null) return null;
        String[] p = s.split(";");
        if (p.length != len) return null;
        double[] r = new double[len];
        try { for (int i = 0; i < len; i++) r[i] = Double.parseDouble(p[i]); }
        catch (NumberFormatException e) { return null; }
        return r;
    }

    static void setDest(Context c, double lat, double lon, String name, boolean approx) {
        get(c).edit().putString(DEST, lat + ";" + lon).putString(DEST_NAME, name.length() > 60 ? name.substring(0, 60) : name)
                .putBoolean(DEST_APPROX, approx).apply();
    }
}
