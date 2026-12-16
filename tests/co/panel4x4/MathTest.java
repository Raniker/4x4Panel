package co.panel4x4;

/** Pruebas sin Android: javac + java. */
public class MathTest {
    static int n;
    static void near(String m, double a, double e, double tol) {
        n++;
        if (!(Math.abs(a - e) <= tol)) throw new AssertionError(m + ": " + a + ", esperaba " + e);
    }
    static float[] lc(float[] a, double x, float[] b, double y) {
        return new float[]{(float) (a[0]*x+b[0]*y), (float) (a[1]*x+b[1]*y), (float) (a[2]*x+b[2]*y)};
    }
    static void mount(String m, float[] up, float[] fwd, float[] right) {
        float G = 9.81f;
        Tilt t = new Tilt(up[0]*G, up[1]*G, up[2]*G);
        double r = Math.toRadians(20), c = Math.cos(r), s = Math.sin(r);
        near(m + " plano lado", t.roll(up), 0, .01); near(m + " plano frente", t.pitch(up), 0, .01);
        near(m + " derecha", t.roll(lc(up, c, right, -s)), 20, .01);
        near(m + " izquierda", t.roll(lc(up, c, right, s)), -20, .01);
        near(m + " subida", t.pitch(lc(up, c, fwd, s)), 20, .01);
        near(m + " bajada", t.pitch(lc(up, c, fwd, -s)), -20, .01);
        near(m + " subida no altera lado", t.roll(lc(up, c, fwd, s)), 0, .01);
        near(m + " total", t.total(lc(up, c, right, s)), 20, .05);
    }
    public static void main(String[] a) {
        float q = (float) Math.sqrt(.5);
        mount("vertical", new float[]{0,1,0}, new float[]{0,0,-1}, new float[]{1,0,0});
        mount("horizontal", new float[]{1,0,0}, new float[]{0,0,-1}, new float[]{0,-1,0});
        mount("horizontal inversa", new float[]{-1,0,0}, new float[]{0,0,-1}, new float[]{0,1,0});
        mount("acostado", new float[]{0,0,1}, new float[]{0,1,0}, new float[]{1,0,0});
        mount("recostado 45", new float[]{0,q,q}, new float[]{0,q,-q}, new float[]{1,0,0});
        near("Bogota-Medellin", Geo.distance(4.711,-74.0721,6.2442,-75.5812), 238600, 2500);
        near("norte", Geo.bearing(4,-74,5,-74), 0, .01);
        near("oeste", Geo.bearing(0,-74,0,-75), 270, .01);
        if (!Geo.cardinal(350).equals("N") || !Geo.cardinal(225).equals("SO")) throw new AssertionError("cardinal");
        // Bogota, 14 dic 2026, mediodia local (17:00 UTC): atardece hacia 17:46
        long noon = java.time.Instant.parse("2026-12-14T17:00:00Z").toEpochMilli();
        long[] d = Geo.nextSun(noon, 4.711, -74.0721);
        near("es de dia", d[0], 1, 0);
        near("atardecer", d[1], java.time.Instant.parse("2026-12-14T22:46:00Z").toEpochMilli(), 4*60000);
        long[] k = Geo.nextSun(noon + 8*3600000L, 4.711, -74.0721);
        near("es de noche", k[0], 0, 0);
        near("amanecer", k[1], java.time.Instant.parse("2026-12-15T10:59:00Z").toEpochMilli(), 4*60000);
        near("GGA", Geo.ggaAltitude("$GPGGA,123519,4807.038,N,01131.000,E,1,08,0.9,545.4,M,46.9,M,,*47"), 545.4, .001);
        if (!Double.isNaN(Geo.ggaAltitude("$GPGGA,123519,,,,,0,00,,,M,,M,,*47"))) throw new AssertionError("GGA sin fix");
        System.out.println(n + " comprobaciones OK");
    }
}
