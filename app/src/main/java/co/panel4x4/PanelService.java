package co.panel4x4;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.PixelFormat;
import android.hardware.GeomagneticField;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.location.OnNmeaMessageListener;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDate;

/** Mantiene el panel sobre las demás apps, lee sensores y GPS y graba la ruta. No usa internet. */
public class PanelService extends Service implements SensorEventListener, LocationListener, PanelView.Listener {
    static final String STOP = "co.panel4x4.STOP", RESET_DAY = "co.panel4x4.RESET_DAY", CLEAR_TRACK = "co.panel4x4.CLEAR_TRACK";
    static boolean running;

    private static final String TAG = "Panel4x4";
    private static final float[] SCALES = {0.8f, 1f, 1.3f};
    private static final long FIX_MAX_AGE = 6000;      // ms sin GPS antes de borrar los datos
    private static final float GPS_HEADING_KMH = 6;    // por encima, el rumbo GPS es mejor que la brújula
    private static final float MOVED_DEG = 65;         // más que esto = cambiaron el teléfono de posición
    private static final double TRACK_STEP = 15;       // m entre puntos de la ruta
    private static final long SAVE_EVERY = 10000;

    private final PanelState s = new PanelState();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private WindowManager wm;
    private WindowManager.LayoutParams lp;
    private PanelView view;
    private SensorManager sensors;
    private LocationManager gps;
    private ToneGenerator tone;

    private final float[] g = new float[3];
    private boolean haveG;
    private long lastG, lastDraw, overSince, lastBeep, lastSave;
    private Tilt tilt;
    private final float[] rot = new float[9];
    private boolean haveRot;
    private float declination;
    private Location fix;
    private long fixAt;
    private double msl = Double.NaN;
    private long mslAt;
    private double[] home, dest;

    private File trackFile;
    private final Track track = new Track();
    private boolean newSegment = true;
    private final Odometer odometer = new Odometer();
    private final Peak rollR = new Peak(), rollL = new Peak(), pitchU = new Peak(), pitchD = new Peak();
    private double dayDist, speedMax, altMax = Double.NaN, altMin = Double.NaN;
    private String day;

    private final SharedPreferences.OnSharedPreferenceChangeListener onPrefs = (p, k) -> {
        if (k == null || !k.startsWith("st")) loadPrefs();
    };
    private final OnNmeaMessageListener nmea = (msg, t) -> {
        double a = Geo.ggaAltitude(msg);
        if (!Double.isNaN(a)) { msl = a; mslAt = SystemClock.elapsedRealtime(); }
    };
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            String today = LocalDate.now().toString();
            if (!today.equals(day)) resetDay(today);
            updateGps();
            long now = SystemClock.elapsedRealtime();
            if (now - lastSave >= SAVE_EVERY) saveStats();
            view.invalidate();
            ui.postDelayed(this, 1000);
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        String a = i == null ? null : i.getAction();
        if (STOP.equals(a)) { stopSelf(); return START_NOT_STICKY; }
        if (view != null) {
            if (RESET_DAY.equals(a)) { resetDay(LocalDate.now().toString()); saveStats(); }
            if (CLEAR_TRACK.equals(a)) clearTrack();
            return START_STICKY;
        }
        if (a != null) { stopSelf(); return START_NOT_STICKY; }   // órdenes para un panel que ya no existe
        try {
            prefs = Prefs.get(this);
            startForeground(1, notification(prefs.getBoolean(Prefs.REC, true)));
            if (!Settings.canDrawOverlays(this)) throw new SecurityException("sin permiso de superposición");
            begin();
        } catch (RuntimeException e) {   // permisos retirados, o Android impidió reiniciar en segundo plano
            Log.e(TAG, "No se pudo mostrar el panel", e);
            Toast.makeText(this, "No se pudo mostrar el panel. Abre Panel 4x4 y revisa los permisos.", Toast.LENGTH_LONG).show();
            stopSelf();
            return START_NOT_STICKY;
        }
        return START_STICKY;
    }

    private Notification notification(boolean rec) {
        NotificationChannel ch = new NotificationChannel("panel", "Panel activo", NotificationManager.IMPORTANCE_LOW);
        getSystemService(NotificationManager.class).createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, PanelService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "panel")
                .setSmallIcon(R.drawable.ic_stat)
                .setContentTitle("Panel 4x4 activo")
                .setContentText(rec ? "Grabando la ruta" : "Leyendo sensores y GPS")
                .setContentIntent(open)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(null, "Cerrar panel", stop).build())
                .build();
    }

    @SuppressLint("MissingPermission")   // onStartCommand captura la SecurityException
    private void begin() {
        wm = getSystemService(WindowManager.class);
        view = new PanelView(this, s, this);
        trackFile = new File(getFilesDir(), Prefs.TRACK_FILE);
        loadTrack();
        loadStats();
        loadPrefs();
        prefs.registerOnSharedPreferenceChangeListener(onPrefs);

        lp = new WindowManager.LayoutParams(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.setTitle("Panel 4x4");
        layout();
        wm.addView(view, lp);
        running = true;

        sensors = getSystemService(SensorManager.class);
        Sensor grav = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
        if (grav == null) grav = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (grav != null) sensors.registerListener(this, grav, SensorManager.SENSOR_DELAY_UI);
        Sensor rv = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR);
        if (rv != null) sensors.registerListener(this, rv, SensorManager.SENSOR_DELAY_UI);

        gps = getSystemService(LocationManager.class);
        if (gps.getAllProviders().contains(LocationManager.GPS_PROVIDER)) {
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000, 0, this);
            gps.addNmeaListener(nmea, ui);
            if (!gps.isProviderEnabled(LocationManager.GPS_PROVIDER)) toast("Activa la ubicación del teléfono");
        }
        ui.post(tick);
    }

    @Override public void onDestroy() {
        running = false;
        ui.removeCallbacksAndMessages(null);
        if (view != null) saveStats();
        if (prefs != null) prefs.unregisterOnSharedPreferenceChangeListener(onPrefs);
        if (sensors != null) sensors.unregisterListener(this);
        if (gps != null) { gps.removeUpdates(this); gps.removeNmeaListener(nmea); }
        if (view != null && view.isAttachedToWindow()) wm.removeView(view);
        if (tone != null) tone.release();
        super.onDestroy();
    }

    private void loadPrefs() {
        s.limRoll = prefs.getInt(Prefs.ROLL, Prefs.DEF_ROLL);
        s.limPitch = prefs.getInt(Prefs.PITCH, Prefs.DEF_PITCH);
        s.night = prefs.getBoolean(Prefs.NIGHT, false);
        s.sound = prefs.getBoolean(Prefs.SOUND, true);
        double[] c = Prefs.getVec(this, Prefs.CAL, 3);
        tilt = c == null ? null : new Tilt((float) c[0], (float) c[1], (float) c[2]);
        s.calibrated = tilt != null;
        home = Prefs.getVec(this, Prefs.HOME, 2);
        s.hasHome = home != null;
        dest = Prefs.getVec(this, Prefs.DEST, 2);
        boolean rowBefore = s.hasDest || s.back, recBefore = s.recording;
        s.hasDest = dest != null;
        s.destName = prefs.getString(Prefs.DEST_NAME, "");
        s.destApprox = prefs.getBoolean(Prefs.DEST_APPROX, false);
        s.recording = prefs.getBoolean(Prefs.REC, true);
        boolean backBefore = s.back;
        s.back = prefs.getBoolean(Prefs.BACK, false);
        if (backBefore && !s.back) newSegment = true;
        if (s.recording != recBefore) {
            if (s.recording) newSegment = true;   // la pausa no se une con una línea recta
            getSystemService(NotificationManager.class).notify(1, notification(s.recording));
        }
        updateGps();
        if (rowBefore != (s.hasDest || s.back) && view.isAttachedToWindow()) layout();
        view.invalidate();
    }

    // ---------- Ruta y estadísticas ----------

    private void loadTrack() {
        track.clear();
        if (trackFile.exists())
            try (BufferedReader r = new BufferedReader(new FileReader(trackFile))) {
                for (String l; (l = r.readLine()) != null; ) {
                    Track.P p = Track.parse(l);
                    if (p != null) track.add(p);
                }
            } catch (IOException e) { Log.w(TAG, "No se pudo leer la ruta", e); }
        s.trackPoints = track.size();
        newSegment = true;
    }

    private void record(Location l) {
        Track.P last = track.last();
        if (last != null && !newSegment && Geo.distance(last.lat, last.lon, l.getLatitude(), l.getLongitude()) < TRACK_STEP) return;
        Track.P p = new Track.P(l.getLatitude(), l.getLongitude(), s.altitude, System.currentTimeMillis(), newSegment);
        newSegment = false;
        track.add(p);
        s.trackPoints = track.size();
        try (FileWriter w = new FileWriter(trackFile, true)) { w.write(Track.line(p) + "\n"); }
        catch (IOException e) { Log.w(TAG, "No se pudo guardar el punto de la ruta", e); }
    }

    private void clearTrack() {
        track.clear();
        if (trackFile.exists() && !trackFile.delete()) Log.w(TAG, "No se pudo borrar la ruta");
        s.trackPoints = 0;
        newSegment = true;
        prefs.edit().putBoolean(Prefs.BACK, false).apply();
        saveStats();
    }

    private void loadStats() {
        day = prefs.getString(Prefs.ST_DATE, "");
        rollR.max = prefs.getFloat(Prefs.ST_ROLL_R, 0);
        rollL.max = prefs.getFloat(Prefs.ST_ROLL_L, 0);
        pitchU.max = prefs.getFloat(Prefs.ST_PITCH_U, 0);
        pitchD.max = prefs.getFloat(Prefs.ST_PITCH_D, 0);
        speedMax = prefs.getFloat(Prefs.ST_SPEED, 0);
        altMax = prefs.getFloat(Prefs.ST_ALT_MAX, Float.NaN);
        altMin = prefs.getFloat(Prefs.ST_ALT_MIN, Float.NaN);
        dayDist = prefs.getFloat(Prefs.ST_DIST, 0);
        s.trip = prefs.getFloat(Prefs.ST_TRIP, 0);
    }

    private void resetDay(String today) {
        day = today;
        rollR.reset(); rollL.reset(); pitchU.reset(); pitchD.reset();
        speedMax = 0;
        altMax = altMin = Double.NaN;
        dayDist = 0;
    }

    private void saveStats() {
        lastSave = SystemClock.elapsedRealtime();
        prefs.edit().putString(Prefs.ST_DATE, day)
                .putFloat(Prefs.ST_ROLL_R, rollR.max).putFloat(Prefs.ST_ROLL_L, rollL.max)
                .putFloat(Prefs.ST_PITCH_U, pitchU.max).putFloat(Prefs.ST_PITCH_D, pitchD.max)
                .putFloat(Prefs.ST_SPEED, (float) speedMax)
                .putFloat(Prefs.ST_ALT_MAX, (float) altMax).putFloat(Prefs.ST_ALT_MIN, (float) altMin)
                .putFloat(Prefs.ST_DIST, (float) dayDist).putFloat(Prefs.ST_TRIP, (float) s.trip)
                .putFloat(Prefs.ST_TRK_LEN, (float) track.length()).putInt(Prefs.ST_TRK_N, track.size())
                .apply();
    }

    // ---------- Ventana ----------

    /** Ajusta tamaño y posición; nunca deja el panel fuera de la pantalla. */
    private void layout() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        float k = m.density * SCALES[prefs.getInt(Prefs.SIZE, 1) % SCALES.length];
        k = Math.min(k, Math.min(m.widthPixels * 0.97f / PanelView.W, m.heightPixels * 0.94f / (PanelView.H_OPEN + PanelView.H_ROW)));
        lp.width = Math.round(view.unitsW() * k);
        lp.height = Math.round(view.unitsH() * k);
        int maxX = Math.max(0, m.widthPixels - lp.width), maxY = Math.max(0, m.heightPixels - lp.height);
        // Se guarda como fracción para que sirva en vertical y en horizontal
        lp.x = Math.round(prefs.getFloat(Prefs.X, 0.5f) * maxX);
        lp.y = Math.round(prefs.getFloat(Prefs.Y, 0.12f) * maxY);
        if (view.isAttachedToWindow()) wm.updateViewLayout(view, lp);
        view.invalidate();
    }

    @Override public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        if (view != null) layout();
    }

    @Override public void onMove(int dx, int dy) {
        DisplayMetrics m = getResources().getDisplayMetrics();
        lp.x = Math.max(0, Math.min(m.widthPixels - lp.width, lp.x + dx));
        lp.y = Math.max(0, Math.min(m.heightPixels - lp.height, lp.y + dy));
        wm.updateViewLayout(view, lp);
    }

    @Override public void onMoveEnd() {
        DisplayMetrics m = getResources().getDisplayMetrics();
        prefs.edit().putFloat(Prefs.X, lp.x / (float) Math.max(1, m.widthPixels - lp.width))
                .putFloat(Prefs.Y, lp.y / (float) Math.max(1, m.heightPixels - lp.height)).apply();
    }

    @Override public void onToggle() {
        if (view.mini) view.mini = false; else view.open = !view.open;
        layout();
    }

    @Override public void onButton(int b, boolean held) {
        switch (b) {
            case PanelView.B_LEVEL:
                if (!held) toast("En terreno plano, mantén presionado para nivelar");
                else if (haveG) { Prefs.putVec(this, Prefs.CAL, g[0], g[1], g[2]); toast("Nivelado"); }
                break;
            case PanelView.B_HOME:
                if (!held) toast("Mantén presionado para fijar aquí el punto de inicio");
                else if (Double.isNaN(s.lat)) toast("Aún no hay señal GPS");
                else { Prefs.putVec(this, Prefs.HOME, s.lat, s.lon); toast("Punto de inicio guardado"); }
                break;
            case PanelView.B_MARK:
                if (Double.isNaN(s.lat)) toast("Aún no hay señal GPS");
                else toast(Points.add(this, s.lat, s.lon) + " guardado. Puedes renombrarlo en la app.");
                break;
            case PanelView.B_TRIP:
                if (!held) toast("Mantén presionado para poner el parcial en cero");
                else { s.trip = 0; saveStats(); toast("Parcial en cero"); }
                break;
            case PanelView.B_REC:
                prefs.edit().putBoolean(Prefs.REC, !s.recording).apply();
                toast(s.recording ? "Grabando la ruta" : "Grabación en pausa");
                break;
            case PanelView.B_BACK:
                if (!s.back && track.size() < 2) { toast("Aún no hay ruta grabada"); break; }
                prefs.edit().putBoolean(Prefs.BACK, !s.back).apply();
                toast(s.back ? "Regreso por la ruta grabada" : "Regreso desactivado");
                break;
            case PanelView.B_NIGHT: prefs.edit().putBoolean(Prefs.NIGHT, !s.night).apply(); break;
            case PanelView.B_SIZE:
                prefs.edit().putInt(Prefs.SIZE, (prefs.getInt(Prefs.SIZE, 1) + 1) % SCALES.length).apply();
                layout();
                break;
            case PanelView.B_SOUND: prefs.edit().putBoolean(Prefs.SOUND, !s.sound).apply(); break;
            case PanelView.B_MIN: view.mini = true; view.open = false; layout(); break;
            default:
        }
    }

    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_SHORT).show(); }

    // ---------- Sensores ----------

    @Override public void onAccuracyChanged(Sensor x, int a) {}

    @Override public void onSensorChanged(SensorEvent e) {
        if (e.sensor.getType() == Sensor.TYPE_ROTATION_VECTOR) {
            SensorManager.getRotationMatrixFromVector(rot, e.values);
            haveRot = true;
            return;
        }
        // Filtro por tiempo: quita la vibración y los baches cortos
        float tau = e.sensor.getType() == Sensor.TYPE_GRAVITY ? 0.35f : 0.7f;
        float dt = haveG ? Math.min(1, (e.timestamp - lastG) / 1e9f) : 1e6f;
        lastG = e.timestamp;
        float a = dt / (tau + dt);
        for (int i = 0; i < 3; i++) g[i] += a * (e.values[i] - g[i]);
        haveG = true;

        long now = SystemClock.elapsedRealtime();
        if (tilt != null) {
            s.roll = tilt.roll(g);
            s.pitch = tilt.pitch(g);
            s.moved = tilt.total(g) > MOVED_DEG;
            checkAlarm(now);
        } else s.alarm = false;
        if (tilt != null && !s.moved) {
            rollR.feed(now, Math.max(0, s.roll)); rollL.feed(now, Math.max(0, -s.roll));
            pitchU.feed(now, Math.max(0, s.pitch)); pitchD.feed(now, Math.max(0, -s.pitch));
        } else { rollR.pause(); rollL.pause(); pitchU.pause(); pitchD.pause(); }
        if (now - lastDraw >= 80) {
            lastDraw = now;
            updateHeading();
            view.invalidate();
        }
    }

    private void checkAlarm(long now) {
        boolean over = !s.moved && (Math.abs(s.roll) >= s.limRoll || Math.abs(s.pitch) >= s.limPitch);
        if (!over) { overSince = 0; s.alarm = false; return; }
        if (overSince == 0) overSince = now;
        s.alarm = now - overSince >= 300;
        if (s.alarm && s.sound && now - lastBeep >= 900) {
            lastBeep = now;
            try {
                if (tone == null) tone = new ToneGenerator(AudioManager.STREAM_ALARM, 100);
                tone.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 400);
            } catch (RuntimeException ex) { Log.w(TAG, "Sin audio para la alarma", ex); }
        }
    }

    private void updateHeading() {
        boolean fresh = fix != null && SystemClock.elapsedRealtime() - fixAt < FIX_MAX_AGE;
        if (fresh && fix.hasBearing() && fix.getSpeed() * 3.6f >= GPS_HEADING_KMH) {
            s.heading = fix.getBearing();
            s.headingGps = true;
        } else if (haveRot && haveG) {
            float[] f = (tilt != null && !s.moved ? tilt : new Tilt(g[0], g[1], g[2])).forward();
            double east = rot[0] * f[0] + rot[1] * f[1] + rot[2] * f[2];
            double north = rot[3] * f[0] + rot[4] * f[1] + rot[5] * f[2];
            s.heading = (float) Geo.norm(Math.toDegrees(Math.atan2(east, north)) + declination);
            s.headingGps = false;
        } else s.heading = Float.NaN;
    }

    // ---------- GPS ----------

    @Override public void onLocationChanged(Location l) {
        fix = l;
        fixAt = SystemClock.elapsedRealtime();
        declination = new GeomagneticField((float) l.getLatitude(), (float) l.getLongitude(),
                (float) l.getAltitude(), System.currentTimeMillis()).getDeclination();
        updateGps();
        float acc = l.hasAccuracy() ? l.getAccuracy() : 0, speed = l.hasSpeed() ? l.getSpeed() : 0;
        double d = odometer.feed(l.getLatitude(), l.getLongitude(), acc, speed);
        s.trip += d;
        dayDist += d;
        // Mientras regresas no se graba: el regreso se mediría contra sí mismo
        if (s.recording && !s.back && acc <= Odometer.MAX_ACCURACY) record(l);
        if (acc <= 20 && l.hasSpeed() && (!l.hasSpeedAccuracy() || l.getSpeedAccuracyMetersPerSecond() <= 2))
            speedMax = Math.max(speedMax, speed * 3.6);
        if (acc <= 15 && !Double.isNaN(s.altitude)) {
            altMax = Double.isNaN(altMax) ? s.altitude : Math.max(altMax, s.altitude);
            altMin = Double.isNaN(altMin) ? s.altitude : Math.min(altMin, s.altitude);
        }
    }

    @Override public void onProviderEnabled(String p) {}
    @Override public void onProviderDisabled(String p) { fix = null; }
    @Override public void onStatusChanged(String p, int st, Bundle b) {}   // abstracto en Android 8 y 9

    private void updateGps() {
        long now = SystemClock.elapsedRealtime();
        if (fix == null || now - fixAt > FIX_MAX_AGE) {
            s.lat = s.lon = s.altitude = s.homeDist = s.destDist = s.backDist = s.backOff = Double.NaN;
            s.speedKmh = Float.NaN;
            return;   // la hora del atardecer sigue siendo válida sin señal
        }
        s.lat = fix.getLatitude();
        s.lon = fix.getLongitude();
        s.accuracy = fix.getAccuracy();
        float v = fix.hasSpeed() ? fix.getSpeed() * 3.6f : Float.NaN;
        s.speedKmh = v < 1.5f ? 0 : v;    // ruido del GPS con el carro quieto
        // NMEA trae altura sobre el mar; getAltitude() es sobre el elipsoide
        s.altitude = !Double.isNaN(msl) && now - mslAt < FIX_MAX_AGE ? msl : fix.hasAltitude() ? fix.getAltitude() : Double.NaN;
        if (home != null) {
            s.homeDist = Geo.distance(s.lat, s.lon, home[0], home[1]);
            s.homeBearing = Geo.bearing(s.lat, s.lon, home[0], home[1]);
        }
        if (dest != null) {
            s.destDist = Geo.distance(s.lat, s.lon, dest[0], dest[1]);
            s.destBearing = Geo.bearing(s.lat, s.lon, dest[0], dest[1]);
        }
        double[] b = s.back ? track.back(s.lat, s.lon) : null;
        s.backDist = b == null ? Double.NaN : b[0];
        s.backBearing = b == null ? Double.NaN : b[1];
        s.backOff = b == null ? Double.NaN : b[2];
        s.sun = Geo.nextSun(System.currentTimeMillis(), s.lat, s.lon);
    }
}
