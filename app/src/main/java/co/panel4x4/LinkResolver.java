package co.panel4x4;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;

/** Único punto de la app que usa internet, y solo cuando el usuario pide abrir un enlace sin coordenadas. */
final class LinkResolver {
    private LinkResolver() {}

    /** Bloquea; llamar fuera del hilo principal. El resultado puede venir sin coordenadas. */
    static Destination resolve(Context c, Destination d) throws IOException {
        String name = d.name, query = d.query, url = d.url;
        // Sigue las redirecciones del enlace corto hasta que aparezcan coordenadas. No se lee la página:
        // su centro de mapa sale de la ubicación de la conexión, no del lugar.
        for (int i = 0; i < 6 && !d.found() && url != null && Destination.isGoogle(url); i++) {
            HttpURLConnection h = (HttpURLConnection) new URL(url).openConnection();
            String next;
            try {
                h.setInstanceFollowRedirects(false);
                h.setConnectTimeout(12000);
                h.setReadTimeout(12000);
                h.setRequestProperty("User-Agent", "Mozilla/5.0");
                int code = h.getResponseCode();
                next = code >= 300 && code < 400 ? h.getHeaderField("Location") : null;
            } finally { h.disconnect(); }
            if (next == null) break;
            url = new URL(new URL(url), next).toString();
            d = Destination.parse(url);
            if (!d.query.isEmpty()) query = d.query;
            if (name.isEmpty()) name = d.name;
        }
        if (!d.found() && !query.isEmpty() && Geocoder.isPresent()) {
            List<Address> r = new Geocoder(c, new Locale("es", "CO")).getFromLocationName(query, 1);
            if (r != null && !r.isEmpty()) {
                d.lat = r.get(0).getLatitude();
                d.lon = r.get(0).getLongitude();
                d.approx = true;
            }
        }
        d.name = name;
        d.query = query;
        return d;
    }
}
