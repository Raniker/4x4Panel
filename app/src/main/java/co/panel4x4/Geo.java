package co.panel4x4;

/** Cálculos geográficos y solares, todos sin conexión. */
final class Geo {
    private Geo() {}

    static double distance(double la1, double lo1, double la2, double lo2) {
        double p1 = Math.toRadians(la1), p2 = Math.toRadians(la2);
        double a = Math.pow(Math.sin((p2 - p1) / 2), 2)
                + Math.cos(p1) * Math.cos(p2) * Math.pow(Math.sin(Math.toRadians(lo2 - lo1) / 2), 2);
        return 2 * 6371008.8 * Math.asin(Math.min(1, Math.sqrt(a)));
    }

    static double bearing(double la1, double lo1, double la2, double lo2) {
        double p1 = Math.toRadians(la1), p2 = Math.toRadians(la2), d = Math.toRadians(lo2 - lo1);
        return norm(Math.toDegrees(Math.atan2(Math.sin(d) * Math.cos(p2),
                Math.cos(p1) * Math.sin(p2) - Math.sin(p1) * Math.cos(p2) * Math.cos(d))));
    }

    static double norm(double deg) { return ((deg % 360) + 360) % 360; }

    static String cardinal(double deg) {
        String[] n = {"N", "NE", "E", "SE", "S", "SO", "O", "NO"};
        return n[(int) Math.round(norm(deg) / 45) % 8];
    }

    /** {esDeDía (1/0), instante del próximo atardecer o amanecer en ms}; null en día o noche polar. */
    static long[] nextSun(long now, double lat, double lon) {
        long base = (long) Math.floor(now / 86400000.0 + 2440587.5 - 2451545.0);
        for (long n = base - 1; n <= base + 3; n++) {
            long[] rs = sun(n, lat, lon);
            if (rs == null) return null;
            if (now < rs[0]) return new long[]{0, rs[0]};
            if (now < rs[1]) return new long[]{1, rs[1]};
        }
        return null;
    }

    private static long[] sun(long n, double lat, double lon) {
        double j = n - lon / 360;
        double m = Math.toRadians(norm(357.5291 + 0.98560028 * j));
        double c = 1.9148 * Math.sin(m) + 0.02 * Math.sin(2 * m) + 0.0003 * Math.sin(3 * m);
        double l = Math.toRadians(norm(Math.toDegrees(m) + c + 282.9372));
        double transit = 2451545.0 + j + 0.0053 * Math.sin(m) - 0.0069 * Math.sin(2 * l);
        double sd = Math.sin(l) * Math.sin(Math.toRadians(23.4397));
        double f = Math.toRadians(lat);
        double cw = (Math.sin(Math.toRadians(-0.833)) - Math.sin(f) * sd)
                / (Math.cos(f) * Math.cos(Math.asin(sd)));
        if (Math.abs(cw) > 1) return null;
        double w = Math.toDegrees(Math.acos(cw)) / 360;
        return new long[]{ms(transit - w), ms(transit + w)};
    }

    private static long ms(double jd) { return Math.round((jd - 2440587.5) * 86400000.0); }

    /** Altura sobre el nivel del mar de una frase NMEA GGA, o NaN. */
    static double ggaAltitude(String s) {
        if (s == null || s.length() < 6 || !s.startsWith("GGA", 3)) return Double.NaN;
        String[] f = s.split(",");
        if (f.length < 10 || f[6].isEmpty() || f[6].equals("0") || f[9].isEmpty()) return Double.NaN;
        try { return Double.parseDouble(f[9]); } catch (NumberFormatException e) { return Double.NaN; }
    }
}
