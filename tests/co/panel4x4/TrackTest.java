package co.panel4x4;

import java.util.Collections;

public class TrackTest {
    static int n;
    static void near(String m, double a, double e, double tol) {
        n++;
        if (!(Math.abs(a - e) <= tol)) throw new AssertionError(m + ": " + a + ", esperaba " + e);
    }
    static final double DEG = 1 / 111195.08;   // 1 m de latitud en la esfera de Geo
    public static void main(String[] a) {
        // Ruta: 1 km al norte y luego 1 km al este
        Track t = new Track();
        for (int i = 0; i <= 100; i++) t.add(new Track.P(4 + i * 10 * DEG, -74, 2600, i, i == 0));
        double lat2 = 4 + 1000 * DEG, k = 111195.08 * Math.cos(Math.toRadians(lat2));
        for (int i = 1; i <= 100; i++) t.add(new Track.P(lat2, -74 + i * 10 / k, 2600, 100 + i, false));
        near("largo", t.length(), 2000, 3);
        double[] b = t.back(lat2, -74 + 500 / k);          // a mitad del tramo este
        near("faltan", b[0], 1500, 3);
        near("rumbo oeste", b[1], 270, 1);
        if (!Double.isNaN(b[2])) throw new AssertionError("en ruta");
        b = t.back(lat2 - 20 * DEG, -74 + 10 / k);         // pasando la esquina, debe ir al sur
        near("rumbo sur", b[1], 180, 25);
        b = t.back(4 + 500 * DEG, -74 + 300 / k);          // 300 m al lado
        near("fuera de ruta", b[2], 300, 3);
        near("fuera: apunta a la ruta", b[1], 270, 1);
        b = t.back(4 + 2 * DEG, -74);
        near("llegando", b[0], 2, 1);
        // Ida y vuelta: debe tomar la primera pasada
        Track r = new Track();
        for (int i = 0; i <= 50; i++) r.add(new Track.P(4 + i * 10 * DEG, -74, 0, i, false));
        for (int i = 49; i >= 0; i--) r.add(new Track.P(4 + i * 10 * DEG + 3 * DEG, -74, 0, 100 - i, false));
        near("ida y vuelta", r.back(4 + 200 * DEG, -74)[0], 200, 5);
        if (new Track().back(4, -74) != null) throw new AssertionError("sin ruta");
        // Archivo
        Track.P p = Track.parse(Track.line(new Track.P(4.123456, -74.5, Double.NaN, 1765800000000L, true)));
        near("lat", p.lat, 4.123456, 1e-6); near("t", p.time, 1765800000000L, 0);
        if (!p.newSegment || !Double.isNaN(p.alt) || Track.parse("4.1,-74") != null || Track.parse("x,1,2,3,0") != null) throw new AssertionError("parse");
        String g = t.gpx(Collections.singletonList(new Track.Wpt("Vado <río> & puente", 4.1, -74, 0)));
        if (!g.contains("<name>Vado &lt;río&gt; &amp; puente</name>") || g.split("<trkpt").length != 202 || !g.contains("<ele>2600.0</ele>")) throw new AssertionError("gpx");
        n++;
        // Odómetro: quieto con ruido no suma; andando suma
        Odometer o = new Odometer();
        double tot = 0;
        java.util.Random rnd = new java.util.Random(1);
        for (int i = 0; i < 600; i++) tot += o.feed(4 + rnd.nextGaussian() * 4 * DEG, -74 + rnd.nextGaussian() * 4 / k, 8, 0.2f);
        near("quieto", tot, 0, 25);
        for (int i = 1; i <= 100; i++) tot += o.feed(4 + i * 10 * DEG, -74, 6, 10);
        near("andando 1 km", tot, 1000, 40);
        near("precisión mala", o.feed(4.5, -74, 60, 10), 0, 0);
        // Máximo sostenido
        Peak pk = new Peak();
        for (int ms = 0; ms < 3000; ms += 50) pk.feed(ms, ms >= 1000 && ms < 1300 ? 40 : 10);  // golpe de 0,3 s
        near("golpe no cuenta", pk.max, 10, 0);
        for (int ms = 3000; ms < 5000; ms += 50) pk.feed(ms, 22);
        near("sostenido", pk.max, 22, 0);
        System.out.println(n + " comprobaciones de ruta, odómetro y máximos OK");
    }
}
