package co.panel4x4;

public class DestinationTest {
    static int n;
    static void ok(String in, double la, double lo, boolean approx) {
        n++;
        Destination d = Destination.parse(in);
        if (!d.found() || Math.abs(d.lat - la) > 1e-4 || Math.abs(d.lon - lo) > 1e-4 || d.approx != approx)
            throw new AssertionError(in + " -> " + d.lat + "," + d.lon + " approx=" + d.approx);
    }
    static void no(String in, String query) {
        n++;
        Destination d = Destination.parse(in);
        if (d.found() || !d.query.equals(query)) throw new AssertionError(in + " -> " + d.lat + "," + d.lon + " query=" + d.query);
    }
    static void is(boolean b, String m) { n++; if (!b) throw new AssertionError(m); }
    public static void main(String[] a) {
        for (String s : new String[]{"4.711, -74.0721", "4.711,-74.0721", "4.711 -74.0721", "(4.711, -74.0721)", "4,7110 -74,0721",
                "4,7110, -74,0721", "4.711 N, 74.0721 W", "4.711° N 74.0721° O", "4.711, −74.0721",
                "4°42'39.6\"N 74°04'19.56\"W", "4°42'39.6\"N, 74°04'19.56\"O", "4°42.66'N 74°4.326'W",
                "geo:4.711,-74.0721", "geo:0,0?q=4.711,-74.0721(Finca)", "geo:4.711,-74.0721?q=Finca",
                "https://maps.google.com/?q=4.711,-74.0721", "http://maps.google.com/maps?q=loc:4.711,-74.0721",
                "https://www.google.com/maps/search/?api=1&query=4.711%2C-74.0721",
                "https://www.google.com/maps/search/4.711,+-74.0721?entry=tts",
                "https://www.google.com/maps/dir/?api=1&origin=1,1&destination=4.711,-74.0721",
                "https://www.google.com/maps/dir/6.2,-75.5/4.711,-74.0721/@5.4,-74.8,8z",
                "https://www.google.com/maps/dir/Medell%C3%ADn/Finca/@5.4,-74.8,8z/data=!4m14!1m5!2m2!1d-75.5!2d6.2!1m5!2m2!1d-74.0721!2d4.711!3e0",
                "https://www.google.com/maps/place/Finca/@4.8,-74.2,15z/data=!3m1!4b1!4m6!3m5!1s0x8e:0x1!8m2!3d4.711!4d-74.0721!16s",
                "https://www.google.com/maps/place/4%C2%B042'39.6%22N+74%C2%B004'19.6%22W/@4.8,-74.2,17z",
                "Mirador\nhttps://maps.google.com/?q=4.711,-74.0721"}) ok(s, 4.711, -74.0721, false);
        ok("https://www.google.com/maps/@4.711,-74.0721,15z", 4.711, -74.0721, true);
        ok("https://www.google.com/maps/place/Finca/@4.711,-74.0721,15z", 4.711, -74.0721, true);
        ok("33°26'S 70°39'O", -33.43333, -70.65, false);
        no("https://maps.app.goo.gl/AbC123", "");
        no("Finca El Roble\nVía Guasca\nhttps://maps.app.goo.gl/AbC123", "Finca El Roble Vía Guasca");
        no("https://www.google.com/maps?q=Cerro+de+Monserrate,+Bogot%C3%A1&ftid=0x1:0x2", "Cerro de Monserrate, Bogotá");
        no("https://www.google.com/maps/dir/Bogota/Villa+de+Leyva/@5.1,-73.8,9z", "Villa de Leyva");
        no("91.0, -74.0", ""); no("4.711, -274.0", ""); no("hola", ""); no("", ""); no("4.711", "");
        is(Destination.parse("Mirador\nhttps://maps.google.com/?q=4.711,-74.0721").name.equals("Mirador"), "nombre");
        is(Destination.parse("geo:0,0?q=4.711,-74.0721(Finca)").name.equals("Finca"), "nombre geo");
        for (String s : new String[]{"https://maps.app.goo.gl/x", "https://goo.gl/maps/x", "https://www.google.com.co/maps", "https://maps.google.com/?q=1", "https://google.es/maps"})
            is(Destination.isGoogle(s), s);
        for (String s : new String[]{"http://maps.google.com", "https://google.com.evil.co/maps", "https://evilgoogle.com", "https://google.com@evil.co/", "https://maps.app.goo.gl.evil.co/x", "intent://maps"})
            is(!Destination.isGoogle(s), s);
        System.out.println(n + " comprobaciones de destino OK");
    }
}
