package co.panel4x4;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

/** Permisos, destino, puntos, ruta, máximos del día, límites de alarma y encendido del panel. */
public class MainActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout box;
    private Button location, overlay, toggle, go, openMap, clear;
    private EditText input;
    private TextView destStatus, trackStatus, todayStatus;
    private Button recBtn, backBtn, exportBtn, clearTrackBtn;
    private LinearLayout pointsBox;
    private static final int EXPORT = 7;
    private final SharedPreferences.OnSharedPreferenceChangeListener onPrefs = (p, k) -> showData();
    private int request;   // descarta respuestas de una búsqueda anterior

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        prefs = Prefs.get(this);
        int pad = dp(20);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        ScrollView sv = new ScrollView(this);
        sv.setFitsSystemWindows(true);
        sv.addView(box);
        setContentView(sv);

        label("Panel 4x4", 28, 0xFFFFFFFF, 0);
        label("Instrumentos flotantes sobre tu app de mapas. Funciona sin internet.", 15, 0xFFA7B1BA, 4);

        location = button(v -> askLocation());
        overlay = button(v -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        toggle = button(v -> {
            Intent i = new Intent(this, PanelService.class);
            if (PanelService.running) stopService(i); else startForegroundService(i);
            v.postDelayed(this::refresh, 400);
        });

        label("Destino", 18, 0xFFFFFFFF, 24);
        destStatus = label("", 15, 0xFFD5DBE0, 2);
        input = new EditText(this);
        input.setHint("Coordenadas o enlace de Google Maps");
        input.setTextSize(16);
        input.setMaxLines(3);
        input.setInputType(EditorInfo.TYPE_CLASS_TEXT | EditorInfo.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHorizontallyScrolling(false);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setOnEditorActionListener((v, a, e) -> { useInput(); return true; });
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));
        go = button(v -> useInput());
        go.setText("Usar como destino");
        openMap = button(v -> openInMaps());
        openMap.setText("Abrir en mi app de mapas");
        clear = button(v -> {
            prefs.edit().remove(Prefs.DEST).remove(Prefs.DEST_NAME).remove(Prefs.DEST_APPROX).apply();
            showDest();
        });
        clear.setText("Quitar destino");
        label("También puedes compartir un lugar desde Google Maps y elegir Panel 4x4. Los enlaces cortos necesitan internet para abrirse, así que guarda el destino antes de salir. "
                + "La distancia y la flecha van en línea recta, no por la vía.", 13, 0xFFA7B1BA, 4);

        label("Puntos guardados", 18, 0xFFFFFFFF, 24);
        label("Toca Marcar en el panel para guardar dónde estás: un vado, un desvío, el campamento.", 13, 0xFFA7B1BA, 2);
        pointsBox = new LinearLayout(this);
        pointsBox.setOrientation(LinearLayout.VERTICAL);
        box.addView(pointsBox);
        button(v -> saveHere()).setText("Guardar mi ubicación actual");

        label("Ruta grabada", 18, 0xFFFFFFFF, 24);
        trackStatus = label("", 15, 0xFFD5DBE0, 2);
        recBtn = button(v -> prefs.edit().putBoolean(Prefs.REC, !prefs.getBoolean(Prefs.REC, true)).apply());
        backBtn = button(v -> {
            if (!prefs.getBoolean(Prefs.BACK, false) && prefs.getInt(Prefs.ST_TRK_N, 0) < 2) toast("Aún no hay ruta grabada");
            else prefs.edit().putBoolean(Prefs.BACK, !prefs.getBoolean(Prefs.BACK, false)).apply();
        });
        exportBtn = button(v -> startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("application/gpx+xml")
                .putExtra(Intent.EXTRA_TITLE, "panel4x4-" + LocalDate.now() + ".gpx"), EXPORT));
        exportBtn.setText("Exportar ruta y puntos (GPX)");
        clearTrackBtn = button(v -> confirm("¿Borrar la ruta grabada?", "No se puede deshacer. Si la necesitas, expórtala antes.", "Borrar", this::clearTrack));
        clearTrackBtn.setText("Borrar ruta");
        label("La ruta se graba mientras el panel está abierto. Con Regresar, el panel te guía de vuelta por el mismo camino hasta donde empezó la grabación. "
                + "El archivo GPX se abre en OsmAnd, Organic Maps o Google Earth.", 13, 0xFFA7B1BA, 4);

        label("Hoy", 18, 0xFFFFFFFF, 24);
        todayStatus = label("", 15, 0xFFD5DBE0, 2);
        button(v -> confirm("¿Reiniciar los máximos de hoy?", "Se borran las inclinaciones, la velocidad, la altitud y la distancia de hoy. El parcial no cambia.",
                "Reiniciar", this::resetDay)).setText("Reiniciar máximos de hoy");
        label("Solo cuentan las inclinaciones que duran más de un segundo, para no sumar golpes ni baches.", 13, 0xFFA7B1BA, 4);

        label("Alarma de inclinación", 18, 0xFFFFFFFF, 24);
        limit("Lateral", Prefs.ROLL, Prefs.DEF_ROLL);
        limit("Frontal", Prefs.PITCH, Prefs.DEF_PITCH);
        label("Son valores de referencia. El vuelco real depende de la carga, la suspensión, la velocidad y el terreno.", 13, 0xFFA7B1BA, 4);

        label("Cómo usarlo", 18, 0xFFFFFFFF, 24);
        label("1. Fija el teléfono al soporte, con la pantalla hacia ti.\n"
                + "2. En terreno plano, toca el panel y mantén presionado Nivelar.\n"
                + "3. Antes de salir, mantén presionado Inicio para guardar el punto de partida.\n"
                + "4. Abre tu app de mapas. Arrastra el panel para moverlo y tócalo para ver los botones.\n"
                + "5. Para poner el parcial en cero, mantén presionado Parcial.\n\n"
                + "Si cambias el teléfono de posición, vuelve a nivelar.", 15, 0xFFD5DBE0, 6);

        showData();
        if (b == null) receive(getIntent());
    }

    @Override protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        receive(i);
    }

    // ---------- Destino ----------

    private void receive(Intent i) {
        if (i == null || (i.getFlags() & Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) return;
        String t = Intent.ACTION_SEND.equals(i.getAction()) ? i.getStringExtra(Intent.EXTRA_TEXT)
                : Intent.ACTION_VIEW.equals(i.getAction()) ? i.getDataString() : null;
        if (t == null || t.length() > 4000) return;
        input.setText(t);
        useInput();
    }

    private void useInput() {
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(input.getWindowToken(), 0);
        input.clearFocus();
        Destination d = Destination.parse(input.getText().toString());
        int id = ++request;
        if (d.found()) { accept(d); return; }
        if (d.url == null) {
            say("No reconozco esas coordenadas. Escríbelas así: 4.6058, -74.0555");
            return;
        }
        if (d.query.isEmpty() && !Destination.isGoogle(d.url)) {
            say("Ese enlace no es de Google Maps.");
            return;
        }
        say("Abriendo el enlace…");
        go.setEnabled(false);
        new Thread(() -> {
            Destination r = null;
            boolean offline = false;
            try { r = LinkResolver.resolve(getApplicationContext(), d); }
            catch (IOException e) { offline = true; }
            catch (RuntimeException e) { android.util.Log.w("Panel4x4", "Enlace no válido", e); }
            Destination res = r;
            boolean off = offline;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                go.setEnabled(true);
                if (id != request) return;
                if (off) say("No se pudo abrir el enlace. Revisa tu conexión y toca Usar como destino para reintentar, o escribe las coordenadas.");
                else if (res == null || !res.found()) say("El enlace no trae coordenadas. En Google Maps, mantén presionado el punto en el mapa y copia las coordenadas.");
                else accept(res);
            });
        }).start();
    }

    private void accept(Destination d) {
        if (!d.approx) { save(d); return; }
        // Puede no ser el punto exacto: lo decide el usuario
        showDest();
        String km = distanceText(d.lat, d.lon);
        new AlertDialog.Builder(this)
                .setTitle("Ubicación aproximada")
                .setMessage((d.name.isEmpty() ? "" : d.name + "\n") + coords(d.lat, d.lon) + (km == null ? "" : "\n" + km)
                        + "\n\nEl enlace no trae el punto exacto. Compruébalo en el mapa antes de salir.")
                .setPositiveButton("Usar", (x, w) -> save(d))
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void save(Destination d) {
        Prefs.setDest(this, d.lat, d.lon, d.name, d.approx);
        input.setText("");
        showDest();
    }

    private void say(String t) { destStatus.setText(t); }

    // ---------- Puntos, ruta y máximos ----------

    private void showData() {
        if (pointsBox == null) return;
        showDest();
        showPoints();
        showTrack();
        showToday();
    }

    private void showPoints() {
        pointsBox.removeAllViews();
        List<Track.Wpt> l = Points.load(this);
        if (l.isEmpty()) { pointsBox.addView(text("Aún no hay puntos.", 15, 0xFFA7B1BA)); return; }
        for (int i = 0; i < l.size(); i++) {
            Track.Wpt w = l.get(i);
            int idx = i;
            String km = distanceText(w.lat, w.lon);
            TextView t = text(w.name, 16, 0xFFFFFFFF);
            t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setPadding(0, dp(12), 0, 0);
            pointsBox.addView(t);
            pointsBox.addView(text(coords(w.lat, w.lon) + (km == null ? "" : "\n" + km), 14, 0xFFA7B1BA));
            LinearLayout row = new LinearLayout(this);
            row.addView(small("Ir", v -> {
                Prefs.setDest(this, w.lat, w.lon, w.name, false);
                toast("Destino: " + w.name);
            }));
            row.addView(small("Renombrar", v -> rename(idx)));
            row.addView(small("Borrar", v -> confirm("¿Borrar " + w.name + "?", "No se puede deshacer.", "Borrar", () -> {
                List<Track.Wpt> cur = Points.load(this);
                if (idx < cur.size()) { cur.remove(idx); Points.save(this, cur); }
            })));
            pointsBox.addView(row);
        }
    }

    private void rename(int idx) {
        List<Track.Wpt> l = Points.load(this);
        if (idx >= l.size()) return;
        EditText e = new EditText(this);
        e.setText(l.get(idx).name);
        e.setSelectAllOnFocus(true);
        e.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("Nombre del punto").setView(e)
                .setPositiveButton("Guardar", (x, y) -> {
                    String n = e.getText().toString().trim();
                    if (n.isEmpty()) return;
                    List<Track.Wpt> cur = Points.load(this);
                    if (idx < cur.size()) { cur.get(idx).name = n.length() > 60 ? n.substring(0, 60) : n; Points.save(this, cur); }
                })
                .setNegativeButton("Cancelar", null).show();
    }

    @SuppressLint("MissingPermission")
    private void saveHere() {
        Location l = hasLocation() ? getSystemService(LocationManager.class).getLastKnownLocation(LocationManager.GPS_PROVIDER) : null;
        long age = l == null ? Long.MAX_VALUE : (android.os.SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1_000_000_000L;
        if (age > 120) { toast("No hay una ubicación GPS reciente. Abre el panel y espera la señal."); return; }
        toast(Points.add(this, l.getLatitude(), l.getLongitude()) + " guardado");
    }

    private void showTrack() {
        boolean rec = prefs.getBoolean(Prefs.REC, true), back = prefs.getBoolean(Prefs.BACK, false);
        int n = prefs.getInt(Prefs.ST_TRK_N, 0);
        trackStatus.setText((rec && back ? "En pausa mientras regresas" : rec ? "● Grabando" : "En pausa") + (n == 0 ? " · Sin puntos todavía"
                : " · " + PanelView.dist(prefs.getFloat(Prefs.ST_TRK_LEN, 0)) + ", " + n + " puntos")
                + (back ? "\nRegreso activado" : ""));
        recBtn.setText(rec ? "Pausar grabación" : "Reanudar grabación");
        backBtn.setText(back ? "Desactivar regreso" : "Regresar por la ruta");
        exportBtn.setEnabled(n > 0 || !Points.load(this).isEmpty());
        clearTrackBtn.setEnabled(n > 0);
    }

    private void showToday() {
        if (!LocalDate.now().toString().equals(prefs.getString(Prefs.ST_DATE, ""))) {
            todayStatus.setText("Sin datos todavía. Se registran mientras el panel está abierto.");
            return;
        }
        float alto = prefs.getFloat(Prefs.ST_ALT_MAX, Float.NaN), bajo = prefs.getFloat(Prefs.ST_ALT_MIN, Float.NaN);
        todayStatus.setText("Lateral: " + deg(Prefs.ST_ROLL_R) + " a la derecha, " + deg(Prefs.ST_ROLL_L) + " a la izquierda\n"
                + "Frontal: " + deg(Prefs.ST_PITCH_U) + " subiendo, " + deg(Prefs.ST_PITCH_D) + " bajando\n"
                + "Velocidad máxima: " + Math.round(prefs.getFloat(Prefs.ST_SPEED, 0)) + " km/h\n"
                + "Altitud: " + (Float.isNaN(alto) ? "--" : Math.round(bajo) + " a " + Math.round(alto) + " m") + "\n"
                + "Recorrido: " + PanelView.dist(prefs.getFloat(Prefs.ST_DIST, 0)));
    }

    private String deg(String key) { return Math.round(prefs.getFloat(key, 0)) + "°"; }

    private void resetDay() {
        if (PanelService.running) startService(new Intent(this, PanelService.class).setAction(PanelService.RESET_DAY));
        else prefs.edit().remove(Prefs.ST_DATE).apply();
        showToday();
    }

    private void clearTrack() {
        if (PanelService.running) startService(new Intent(this, PanelService.class).setAction(PanelService.CLEAR_TRACK));
        else {
            File f = new File(getFilesDir(), Prefs.TRACK_FILE);
            if (f.exists() && !f.delete()) toast("No se pudo borrar la ruta");
            prefs.edit().putInt(Prefs.ST_TRK_N, 0).putFloat(Prefs.ST_TRK_LEN, 0).putBoolean(Prefs.BACK, false).apply();
        }
    }

    @Override protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != EXPORT || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        List<Track.Wpt> pts = Points.load(this);
        new Thread(() -> {
            Track t = new Track();
            boolean ok = true;
            File f = new File(getFilesDir(), Prefs.TRACK_FILE);
            try {
                if (f.exists()) try (BufferedReader r = new BufferedReader(new FileReader(f))) {
                    for (String l; (l = r.readLine()) != null; ) { Track.P p = Track.parse(l); if (p != null) t.add(p); }
                }
                try (OutputStream o = getContentResolver().openOutputStream(uri)) {
                    if (o == null) throw new IOException("sin destino");
                    o.write(t.gpx(pts).getBytes(StandardCharsets.UTF_8));
                }
            } catch (IOException | SecurityException e) { ok = false; android.util.Log.w("Panel4x4", "Exportación fallida", e); }
            boolean done = ok;
            runOnUiThread(() -> toast(done ? "Exportado: " + t.size() + " puntos de ruta y " + pts.size() + " puntos guardados" : "No se pudo guardar el archivo"));
        }).start();
    }

    private void confirm(String title, String msg, String yes, Runnable r) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(msg)
                .setPositiveButton(yes, (x, y) -> r.run()).setNegativeButton("Cancelar", null).show();
    }

    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }

    private TextView text(String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        return t;
    }

    private Button small(String s, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(s); b.setAllCaps(false); b.setTextSize(14); b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(48), 1);
        p.rightMargin = dp(6);
        b.setLayoutParams(p);
        return b;
    }

    private void showDest() {
        double[] v = Prefs.getVec(this, Prefs.DEST, 2);
        openMap.setVisibility(v == null ? View.GONE : View.VISIBLE);
        clear.setVisibility(v == null ? View.GONE : View.VISIBLE);
        if (v == null) { say("Sin destino."); return; }
        String n = prefs.getString(Prefs.DEST_NAME, ""), km = distanceText(v[0], v[1]);
        say("✓ " + (n.isEmpty() ? "" : n + "\n") + coords(v[0], v[1])
                + (prefs.getBoolean(Prefs.DEST_APPROX, false) ? " (aproximado)" : "") + (km == null ? "" : "\n" + km));
    }

    private static String coords(double la, double lo) { return String.format(Locale.ROOT, "%.5f, %.5f", la, lo); }

    /** Sirve para detectar un signo o un lugar equivocado antes de salir. */
    @SuppressLint("MissingPermission")
    private String distanceText(double la, double lo) {
        if (!hasLocation()) return null;
        LocationManager lm = getSystemService(LocationManager.class);
        Location best = null;
        for (String p : lm.getProviders(true)) {
            Location l = lm.getLastKnownLocation(p);
            if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
        }
        if (best == null) return null;
        double m = Geo.distance(best.getLatitude(), best.getLongitude(), la, lo);
        return "A " + (m < 1000 ? Math.round(m) + " m" : String.format(Locale.ROOT, "%.1f km", m / 1000)) + " en línea recta";
    }

    private void openInMaps() {
        double[] v = Prefs.getVec(this, Prefs.DEST, 2);
        if (v == null) return;
        String at = v[0] + "," + v[1];
        Intent ch = Intent.createChooser(new Intent(Intent.ACTION_VIEW, Uri.parse("geo:" + at + "?q=" + at)), "Abrir destino en");
        ch.putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, new ComponentName[]{new ComponentName(this, MainActivity.class)});
        startActivity(ch);
    }

    @Override protected void onResume() {
        super.onResume();
        prefs.registerOnSharedPreferenceChangeListener(onPrefs);
        refresh();
        showData();
    }

    @Override protected void onPause() {
        prefs.unregisterOnSharedPreferenceChangeListener(onPrefs);
        super.onPause();
    }

    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        refresh();
        // Si Android ya no muestra el diálogo, se abre la pantalla de ajustes
        if (!hasLocation() && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION))
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
    }

    private boolean hasLocation() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    private void askLocation() {
        String fine = Manifest.permission.ACCESS_FINE_LOCATION, coarse = Manifest.permission.ACCESS_COARSE_LOCATION;
        requestPermissions(Build.VERSION.SDK_INT >= 33
                ? new String[]{fine, coarse, Manifest.permission.POST_NOTIFICATIONS} : new String[]{fine, coarse}, 1);
    }

    private void refresh() {
        boolean loc = hasLocation(), ov = Settings.canDrawOverlays(this);
        location.setText(loc ? "✓ Ubicación precisa permitida" : "Permitir ubicación precisa");
        location.setEnabled(!loc);
        overlay.setText(ov ? "✓ Puede mostrarse sobre otras apps" : "Permitir mostrarse sobre otras apps");
        overlay.setEnabled(!ov);
        toggle.setText(PanelService.running ? "Cerrar panel" : "Mostrar panel");
        toggle.setEnabled(loc && ov);
    }

    private void limit(String name, String key, int def) {
        TextView t = label("", 15, 0xFFD5DBE0, 10);
        SeekBar sb = new SeekBar(this);
        sb.setMax(35);   // 10° a 45°
        int v = prefs.getInt(key, def);
        sb.setProgress(v - 10);
        t.setText(name + ": " + v + "°");
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar x, int p, boolean u) {
                t.setText(name + ": " + (p + 10) + "°");
                if (u) prefs.edit().putInt(key, p + 10).apply();
            }
            @Override public void onStartTrackingTouch(SeekBar x) {}
            @Override public void onStopTrackingTouch(SeekBar x) {}
        });
        box.addView(sb, new LinearLayout.LayoutParams(-1, dp(44)));
    }

    private TextView label(String s, int sp, int color, int top) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(sp); t.setTextColor(color);
        t.setPadding(0, dp(top), 0, dp(4));
        box.addView(t);
        return t;
    }

    private Button button(View.OnClickListener l) {
        Button b = new Button(this);
        b.setAllCaps(false); b.setTextSize(16); b.setOnClickListener(l);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(56));
        p.topMargin = dp(8);
        box.addView(b, p);
        return b;
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
