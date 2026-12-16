package co.panel4x4;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Puntos guardados por el usuario. */
final class Points {
    private Points() {}

    static List<Track.Wpt> load(Context c) {
        List<Track.Wpt> r = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(Prefs.get(c).getString(Prefs.POINTS, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                r.add(new Track.Wpt(o.getString("n"), o.getDouble("la"), o.getDouble("lo"), o.getLong("t")));
            }
        } catch (JSONException e) { android.util.Log.w("Panel4x4", "Puntos dañados", e); }
        return r;
    }

    static void save(Context c, List<Track.Wpt> l) {
        JSONArray a = new JSONArray();
        try {
            for (Track.Wpt w : l)
                a.put(new JSONObject().put("n", w.name).put("la", w.lat).put("lo", w.lon).put("t", w.time));
        } catch (JSONException e) { throw new IllegalStateException(e); }
        Prefs.get(c).edit().putString(Prefs.POINTS, a.toString()).apply();
    }

    /** Devuelve el nombre asignado. */
    static String add(Context c, double lat, double lon) {
        List<Track.Wpt> l = load(c);
        int n = l.size() + 1;
        for (Track.Wpt w : l) if (w.name.equals("Punto " + n)) n++;
        String name = "Punto " + n;
        l.add(new Track.Wpt(name, lat, lon, System.currentTimeMillis()));
        save(c, l);
        return name;
    }
}
