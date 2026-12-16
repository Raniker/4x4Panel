package co.panel4x4;

import java.net.URI;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Interpreta coordenadas escritas y enlaces de mapas. No se conecta a internet. */
final class Destination {
    double lat = Double.NaN, lon = Double.NaN;
    boolean approx;      // centro del mapa o búsqueda por nombre, no el punto exacto
    String name = "";    // para mostrar
    String query = "";   // el enlace solo trae un nombre o dirección
    String url;          // enlace encontrado en el texto

    private static final String NUM = "(-?\\d{1,3}(?:\\.\\d+)?)";
    private static final Pattern URL = Pattern.compile("(?:https?://|geo:)\\S+", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECIMAL = Pattern.compile(
            "\\(?\\s*" + NUM + "\\s*°?\\s*([NS])?\\s*[,;\\s]\\s*" + NUM + "\\s*°?\\s*([EWO])?\\s*\\)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern DECIMAL_COMMA = Pattern.compile("(-?\\d{1,3},\\d{3,})\\s*[;,\\s]\\s*(-?\\d{1,3},\\d{3,})");
    private static final String DMS1 = "(\\d{1,3})\\s*°\\s*(\\d{1,2}(?:[.,]\\d+)?)\\s*['′’]\\s*(?:(\\d{1,2}(?:[.,]\\d+)?)\\s*(?:\"|″|”|'')?)?\\s*";
    private static final Pattern DMS = Pattern.compile(DMS1 + "([NS])\\s*,?\\s*" + DMS1 + "([EWO])", Pattern.CASE_INSENSITIVE);
    private static final Pattern PIN = Pattern.compile("!3d(-?\\d+(?:\\.\\d+)?)!4d(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern ROUTE_PT = Pattern.compile("!1d(-?\\d+(?:\\.\\d+)?)!2d(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern CENTER = Pattern.compile("/@(-?\\d+(?:\\.\\d+)?),(-?\\d+(?:\\.\\d+)?)");
    private static final Pattern GOOGLE = Pattern.compile("(?:(?:www|maps)\\.)?google\\.(?:com|com\\.[a-z]{2}|co\\.[a-z]{2}|[a-z]{2})|maps\\.app\\.goo\\.gl|goo\\.gl");

    boolean found() { return !Double.isNaN(lat); }

    /** Solo se consultan por internet enlaces de Google Maps. */
    static boolean isGoogle(String url) {
        try {
            URI u = URI.create(url);
            return "https".equalsIgnoreCase(u.getScheme()) && u.getHost() != null && u.getUserInfo() == null
                    && GOOGLE.matcher(u.getHost().toLowerCase(java.util.Locale.ROOT)).matches();
        } catch (IllegalArgumentException e) { return false; }
    }

    /** Texto escrito, pegado o compartido desde otra app. */
    static Destination parse(String text) {
        Destination d = new Destination();
        if (text == null) return d;
        text = text.trim();
        Matcher m = URL.matcher(text);
        if (!m.find()) {
            if (!d.point(text)) for (String l : text.split("\\n")) if (d.point(l)) break;
            return d;
        }
        d.url = m.group();
        if (d.url.regionMatches(true, 0, "http://", 0, 7)) d.url = "https://" + d.url.substring(7);
        String before = text.substring(0, m.start()).trim();
        d.readUrl(d.url);
        if (!before.isEmpty()) {
            String first = before.split("\\n")[0].trim();
            if (coords(first) == null) d.name = first;
            if (!d.found()) d.point(first);
            if (!d.found() && d.query.isEmpty() && coords(first) == null) d.query = before.replace('\n', ' ');
        }
        return d;
    }

    private boolean point(String s) {
        double[] c = coords(s);
        return c != null && set(c[0], c[1], false);
    }

    private boolean set(double la, double lo, boolean ap) {
        if (!(Math.abs(la) <= 90 && Math.abs(lo) <= 180) || (la == 0 && lo == 0)) return false;
        lat = la; lon = lo; approx = ap;
        return true;
    }

    private void readUrl(String u) {
        if (u.regionMatches(true, 0, "geo:", 0, 4)) { readGeo(u.substring(4)); return; }
        int qm = u.indexOf('?');
        String path = decode(qm < 0 ? u : u.substring(0, qm)), qs = qm < 0 ? "" : u.substring(qm + 1);

        String place = "";
        int dir = path.indexOf("/dir/");
        if (dir >= 0) {                       // ruta: interesa el último punto
            for (String s : path.substring(dir + 5).split("/")) {
                if (s.startsWith("@") || s.startsWith("data=") || s.startsWith("am=")) break;
                if (!s.trim().isEmpty()) place = s.trim();
            }
            if (point(place)) return;
            double[] r = last(ROUTE_PT, path);
            if (r != null && set(r[1], r[0], false)) { name = place; return; }
        } else {
            Matcher p = Pattern.compile("/(?:place|search)/([^/]+)").matcher(path);
            if (p.find() && !p.group(1).startsWith("@") && !p.group(1).startsWith("data=")) place = p.group(1).trim();
            double[] r = last(PIN, path);
            if (r != null && set(r[0], r[1], false)) { if (coords(place) == null) name = place; return; }
            if (point(place)) return;
        }
        for (String k : new String[]{"destination", "daddr", "q", "query"}) {
            String v = param(qs, k);
            if (v.startsWith("loc:")) v = v.substring(4);
            if (point(v)) return;
            if (place.isEmpty()) place = v;
        }
        name = query = place;
        double[] c = last(CENTER, path);
        // En una ruta el centro del mapa no es el destino
        if (c != null && dir < 0) { set(c[0], c[1], true); return; }
        if (place.isEmpty()) {
            double[] ll = coords(param(qs, "ll"));
            if (ll == null) ll = coords(param(qs, "center"));
            if (ll != null) set(ll[0], ll[1], true);
        }
    }

    private void readGeo(String g) {
        int qm = g.indexOf('?');
        String q = qm < 0 ? "" : param(g.substring(qm + 1), "q");
        Matcher lab = Pattern.compile("(.*?)\\((.*)\\)\\s*").matcher(q);
        if (lab.matches()) { q = lab.group(1).trim(); name = lab.group(2).trim(); }
        if (point(q)) return;
        if (!q.isEmpty()) { query = q; if (name.isEmpty()) name = q; }
        point((qm < 0 ? g : g.substring(0, qm)).split(";")[0]);
    }

    private static double[] last(Pattern p, String s) {
        Matcher m = p.matcher(s);
        double[] r = null;
        while (m.find()) r = new double[]{Double.parseDouble(m.group(1)), Double.parseDouble(m.group(2))};
        return r;
    }

    private static String param(String qs, String key) {
        for (String kv : qs.split("[&#]"))
            if (kv.startsWith(key + "=")) return decode(kv.substring(key.length() + 1)).trim();
        return "";
    }

    private static String decode(String s) {
        try { return URLDecoder.decode(s, "UTF-8"); }
        catch (Exception e) { return s; }
    }

    /** Decimal (4.711, -74.072), con coma decimal, o grados/minutos/segundos. {lat, lon} o null. */
    static double[] coords(String s) {
        s = s.trim().replace('−', '-').replace('º', '°');
        Matcher m = DECIMAL_COMMA.matcher(s);
        if (m.matches()) return range(num(m.group(1)), num(m.group(2)));
        m = DECIMAL.matcher(s);
        if (m.matches()) return range(sign(num(m.group(1)), m.group(2)), sign(num(m.group(3)), m.group(4)));
        m = DMS.matcher(s);
        if (m.matches()) return range(sign(dms(m, 1), m.group(4)), sign(dms(m, 5), m.group(8)));
        return null;
    }

    private static double[] range(double la, double lo) {
        return Math.abs(la) <= 90 && Math.abs(lo) <= 180 ? new double[]{la, lo} : null;
    }

    private static double dms(Matcher m, int i) {
        return num(m.group(i)) + num(m.group(i + 1)) / 60 + (m.group(i + 2) == null ? 0 : num(m.group(i + 2)) / 3600);
    }

    private static double num(String s) { return Double.parseDouble(s.replace(',', '.')); }

    private static double sign(double v, String h) {
        return h != null && "SWO".contains(h.toUpperCase(java.util.Locale.ROOT)) ? -Math.abs(v) : v;
    }
}
