package co.panel4x4;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/** Ruta grabada: guardado en texto, regreso por el mismo camino y exportación GPX. */
final class Track {
    static final class P {
        final double lat, lon, alt;
        final long time;
        final boolean newSegment;   // la grabación estuvo en pausa antes de este punto

        P(double lat, double lon, double alt, long time, boolean newSegment) {
            this.lat = lat; this.lon = lon; this.alt = alt; this.time = time; this.newSegment = newSegment;
        }
    }

    static final class Wpt {
        String name;
        final double lat, lon;
        final long time;

        Wpt(String name, double lat, double lon, long time) { this.name = name; this.lat = lat; this.lon = lon; this.time = time; }
    }

    static final double ON_ROUTE = 80;     // m; más lejos = fuera de la ruta
    static final double LOOK_AHEAD = 60;   // m; la flecha apunta un poco más adelante en la ruta

    private final ArrayList<P> pts = new ArrayList<>();
    private double[] cum = new double[256];   // distancia desde el primer punto

    int size() { return pts.size(); }
    P last() { return pts.isEmpty() ? null : pts.get(pts.size() - 1); }
    double length() { return pts.isEmpty() ? 0 : cum[pts.size() - 1]; }
    void clear() { pts.clear(); }

    void add(P p) {
        int n = pts.size();
        if (n == cum.length) cum = java.util.Arrays.copyOf(cum, n * 2);
        cum[n] = n == 0 ? 0 : cum[n - 1] + Geo.distance(pts.get(n - 1).lat, pts.get(n - 1).lon, p.lat, p.lon);
        pts.add(p);
    }

    static String line(P p) {
        return String.format(Locale.ROOT, "%.6f,%.6f,%.1f,%d,%d", p.lat, p.lon, p.alt, p.time, p.newSegment ? 1 : 0);
    }

    /** null si la línea está incompleta o dañada. */
    static P parse(String s) {
        String[] f = s.trim().split(",");
        if (f.length != 5) return null;
        try {
            return new P(Double.parseDouble(f[0]), Double.parseDouble(f[1]), Double.parseDouble(f[2]),
                    Long.parseLong(f[3]), f[4].equals("1"));
        } catch (NumberFormatException e) { return null; }
    }

    /**
     * Regreso hacia el inicio de la ruta. {metros que faltan por la ruta, rumbo hacia donde ir,
     * metros fuera de la ruta o NaN}. null sin ruta.
     */
    double[] back(double lat, double lon) {
        int n = pts.size();
        if (n < 2) return null;
        double k = Math.cos(Math.toRadians(lat));
        double[] d = new double[n];
        double min = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            double dx = (pts.get(i).lon - lon) * k * 111320, dy = (pts.get(i).lat - lat) * 110540;
            d[i] = Math.sqrt(dx * dx + dy * dy);
            min = Math.min(min, d[i]);
        }
        // Si se pasó dos veces por el mismo sitio, se toma la primera pasada: es el camino más corto al inicio
        int i = 0;
        double limit = min > ON_ROUTE ? min : Math.max(30, min + 15);   // fuera de ruta: el punto más cercano
        while (d[i] > limit) i++;
        double gap = Geo.distance(lat, lon, pts.get(i).lat, pts.get(i).lon);
        int j = i;
        if (gap <= LOOK_AHEAD) while (j > 0 && cum[i] - cum[j] < LOOK_AHEAD) j--;
        return new double[]{cum[i] + gap, Geo.bearing(lat, lon, pts.get(j).lat, pts.get(j).lon), gap > ON_ROUTE ? gap : Double.NaN};
    }

    String gpx(List<Wpt> wpts) {
        SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT);
        iso.setTimeZone(TimeZone.getTimeZone("UTC"));
        StringBuilder b = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<gpx version=\"1.1\" creator=\"Panel 4x4\" xmlns=\"http://www.topografix.com/GPX/1/1\">\n");
        for (Wpt w : wpts)
            b.append(String.format(Locale.ROOT, "  <wpt lat=\"%.6f\" lon=\"%.6f\"><time>%s</time><name>%s</name></wpt>\n",
                    w.lat, w.lon, iso.format(new Date(w.time)), xml(w.name)));
        if (!pts.isEmpty()) {
            b.append("  <trk><name>Ruta Panel 4x4</name>\n    <trkseg>\n");
            for (int i = 0; i < pts.size(); i++) {
                P p = pts.get(i);
                if (p.newSegment && i > 0) b.append("    </trkseg>\n    <trkseg>\n");
                b.append(String.format(Locale.ROOT, "      <trkpt lat=\"%.6f\" lon=\"%.6f\">", p.lat, p.lon));
                if (!Double.isNaN(p.alt)) b.append(String.format(Locale.ROOT, "<ele>%.1f</ele>", p.alt));
                b.append("<time>").append(iso.format(new Date(p.time))).append("</time></trkpt>\n");
            }
            b.append("    </trkseg>\n  </trk>\n");
        }
        return b.append("</gpx>\n").toString();
    }

    private static String xml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
