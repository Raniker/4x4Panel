package co.panel4x4;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.Locale;

/** Panel flotante. Se dibuja en unidades propias (300 de ancho) y se escala al tamaño elegido. */
final class PanelView extends View {
    interface Listener {
        void onMove(int dx, int dy);
        void onMoveEnd();
        void onToggle();
        void onButton(int index, boolean held);
    }

    static final int W = 300, H = 136, H_OPEN = 258, H_ROW = 28, MINI_W = 92, MINI_H = 46;
    static final int B_LEVEL = 0, B_HOME = 1, B_MARK = 2, B_TRIP = 3, B_REC = 4,
            B_BACK = 5, B_NIGHT = 6, B_SIZE = 7, B_SOUND = 8, B_MIN = 9;
    private static final String[] LABELS = {"Nivelar", "Inicio", "Marcar", "Parcial", "Grabar",
            "Regresar", "Noche", "Tamaño", "Sonido", "Ocultar"};
    private static final int BTN_Y = 160, BTN_H = 44, BTN_ROW = 48, COLS = 5;

    /** Botones que borran algo: solo con pulsación larga, para que un roce no los active. */
    static boolean needsHold(int b) { return b == B_LEVEL || b == B_HOME || b == B_TRIP; }

    boolean open, mini;
    private final PanelState s;
    private final Listener listener;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private final Typeface bold = Typeface.create("sans-serif-condensed", Typeface.BOLD);
    private final Typeface plain = Typeface.create("sans-serif-condensed", Typeface.NORMAL);
    private int bg, fg, dim, line, ok, warn, bad;

    private float downX, downY, lastX, lastY;
    private boolean dragging, held;
    private int pressed = -1;
    private final Runnable hold = () -> {
        held = true;
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        fire(pressed);
    };

    PanelView(Context c, PanelState s, Listener l) {
        super(c);
        this.s = s;
        listener = l;
        setContentDescription("Panel 4x4");
    }

    int unitsW() { return mini ? MINI_W : W; }
    int unitsH() { return mini ? MINI_H : (open ? H_OPEN : H) + shift(); }

    /** La fila de destino o de regreso solo ocupa espacio cuando hace falta. */
    private int shift() { return s.hasDest || s.back ? H_ROW : 0; }

    @Override protected void onDraw(Canvas c) {
        colors();
        c.save();
        float k = getWidth() / (float) unitsW();
        c.scale(k, k);
        r.set(1, 1, unitsW() - 1, unitsH() - 1);
        fill(s.alarm ? (s.night ? 0xF0300000 : 0xF05A0E0E) : bg);
        c.drawRoundRect(r, 12, 12, p);
        stroke(s.alarm ? bad : line, s.alarm ? 3 : 1);
        c.drawRoundRect(r, 12, 12, p);
        if (mini) drawMini(c); else drawFull(c);
        if (s.recording && !s.back) {   // en el mini va entre las dos etiquetas para no taparlas
            fill(bad);
            c.drawCircle(mini ? MINI_W / 2f : unitsW() - 9, mini ? 10 : 9, mini ? 3 : 3.5f, p);
        }
        c.restore();
    }

    private void colors() {
        if (s.night) {
            bg = 0xE6000000; fg = 0xFFE0442E; dim = 0xFF8F2A1C; line = 0xFF4A140D;
            ok = 0xFF9A2C1E; warn = 0xFFFF7A4D; bad = 0xFFFF5A40;
        } else {
            bg = 0xE612161A; fg = 0xFFFFFFFF; dim = 0xFFA7B1BA; line = 0xFF3A444D;
            ok = 0xFF4CC38A; warn = 0xFFFFB300; bad = 0xFFFF5252;
        }
    }

    private void drawMini(Canvas c) {
        boolean good = s.calibrated && !s.moved;
        text(c, "LADO", 25, 14, 9, dim, plain, Paint.Align.CENTER);
        text(c, "FRENTE", 67, 14, 9, dim, plain, Paint.Align.CENTER);
        text(c, good ? deg(s.roll) : "--", 25, 35, 20, good ? level(s.roll, s.limRoll) : dim, bold, Paint.Align.CENTER);
        text(c, good ? deg(s.pitch) : "--", 67, 35, 20, good ? level(s.pitch, s.limPitch) : dim, bold, Paint.Align.CENTER);
    }

    private void drawFull(Canvas c) {
        gauge(c, 50, true, s.roll, s.limRoll);
        gauge(c, 142, false, s.pitch, s.limPitch);

        // Velocidad y rumbo
        text(c, Float.isNaN(s.speedKmh) ? "--" : String.valueOf(Math.round(s.speedKmh)), 255, 40, 38, fg, bold, Paint.Align.RIGHT);
        text(c, "km/h", 259, 40, 12, dim, plain, Paint.Align.LEFT);
        boolean h = !Float.isNaN(s.heading);
        text(c, h ? Geo.cardinal(s.heading) : "--", 198, 74, 22, fg, bold, Paint.Align.LEFT);
        if (h) text(c, (Math.round(s.heading) % 360) + "°", 230, 74, 18, fg, plain, Paint.Align.LEFT);
        text(c, h ? (s.headingGps ? "Rumbo GPS" : "Rumbo brújula") : "Rumbo", 198, 87, 9.5f, dim, plain, Paint.Align.LEFT);

        stroke(line, 1);
        c.drawLine(10, 97, W - 10, 97, p);

        cell(c, 12, "Altitud", Double.isNaN(s.altitude) ? "--" : Math.round(s.altitude) + " m", fg);
        cell(c, 80, "Parcial", trip(s.trip), fg);
        // Punto de inicio: la flecha es relativa al frente del carro
        boolean hd = s.hasHome && !Double.isNaN(s.homeDist);
        float tx = 150;
        if (hd && h && s.homeDist > 15) { arrow(c, 157, 121, s.homeBearing); tx = 168; }
        text(c, "Al inicio", 150, 110, 9.5f, dim, plain, Paint.Align.LEFT);
        text(c, !s.hasHome ? "Sin fijar" : hd ? dist(s.homeDist) : "--", tx, 127, s.hasHome ? 15 : 13,
                s.hasHome ? fg : dim, bold, Paint.Align.LEFT);
        boolean day = s.sun != null && s.sun[0] == 1;
        String t = "--";
        if (s.sun != null) {
            long min = Math.max(0, (s.sun[1] - System.currentTimeMillis()) / 60000);
            t = min / 60 + " h " + String.format(Locale.ROOT, "%02d", min % 60);
        }
        cell(c, 232, s.sun == null ? "Luz de día" : day ? "Luz restante" : "Amanece en", t, fg);

        if (s.back) drawBack(c, h);
        else if (s.hasDest) drawDest(c, h);
        if (!open) return;

        c.save();
        c.translate(0, shift());
        boolean fix = !Double.isNaN(s.lat);
        String co = fix ? String.format(Locale.ROOT, "%.5f, %.5f", s.lat, s.lon) + "   ±" + Math.round(s.accuracy) + " m"
                : "Buscando satélites. Necesita cielo abierto.";
        text(c, co, 12, 150, 12, fix ? fg : dim, plain, Paint.Align.LEFT);
        float bw = (W - 12) / (float) COLS;
        for (int i = 0; i < LABELS.length; i++) {
            float y = BTN_Y + (i / COLS) * BTN_ROW, x = 6 + (i % COLS) * bw;
            r.set(x + 2, y, x + bw - 2, y + BTN_H);
            fill(i == pressed ? line : s.night ? 0xFF1C0805 : 0xFF232A31);
            c.drawRoundRect(r, 8, 8, p);
            boolean on = (i == B_NIGHT && s.night) || (i == B_SOUND && s.sound) || (i == B_REC && s.recording && !s.back) || (i == B_BACK && s.back);
            int col = i == B_REC && on ? bad : on ? warn : fg;
            icon(c, i, r.centerX(), y + 16, col);
            String l = i == B_SOUND && !s.sound ? "Mudo" : i == B_REC && s.recording && s.back ? "En pausa" : i == B_REC && on ? "Grabando" : LABELS[i];
            text(c, l, r.centerX(), y + 38, 10.5f, col, plain, Paint.Align.CENTER);
        }
        c.restore();
    }

    private void cell(Canvas c, float x, String label, String value, int col) {
        text(c, label, x, 110, 9.5f, dim, plain, Paint.Align.LEFT);
        text(c, value, x, 127, 15, col, bold, Paint.Align.LEFT);
    }

    private void drawRowLine(Canvas c) {
        stroke(line, 1);
        c.drawLine(10, 134, W - 10, 134, p);
    }

    private void drawDest(Canvas c, boolean h) {
        drawRowLine(c);
        p.setTypeface(plain); p.setTextSize(13);
        String n = s.destName.isEmpty() ? "Destino" : s.destName;
        text(c, TextUtils.ellipsize(n, new TextPaint(p), 138, TextUtils.TruncateAt.END).toString(), 12, 153, 13, dim, plain, Paint.Align.LEFT);
        boolean ok = !Double.isNaN(s.destDist);
        if (ok && s.destDist < 30) { text(c, "Llegaste", 162, 154, 17, fg, bold, Paint.Align.LEFT); return; }
        if (ok && h) arrow(c, 169, 148, s.destBearing);
        text(c, ok ? (s.destApprox ? "≈ " : "") + dist(s.destDist) : "--", 182, 154, 17, fg, bold, Paint.Align.LEFT);
        if (ok) text(c, Geo.cardinal(s.destBearing), W - 12, 154, 14, dim, bold, Paint.Align.RIGHT);
    }

    private void drawBack(Canvas c, boolean h) {
        drawRowLine(c);
        if (s.trackPoints < 2) { text(c, "Regreso: aún no hay ruta grabada", 12, 153, 13, dim, plain, Paint.Align.LEFT); return; }
        boolean ok = !Double.isNaN(s.backDist), off = !Double.isNaN(s.backOff);
        if (ok && s.backDist < 30) { text(c, "Llegaste al inicio de la ruta", 12, 154, 15, fg, bold, Paint.Align.LEFT); return; }
        text(c, off ? "Fuera de ruta, a " + dist(s.backOff) : "Regreso por la ruta", 12, 153, 13, off ? warn : dim, off ? bold : plain, Paint.Align.LEFT);
        if (ok && h) arrow(c, 169, 148, s.backBearing);
        text(c, ok ? dist(s.backDist) : "--", 182, 154, 17, fg, bold, Paint.Align.LEFT);
    }

    /** Flecha relativa al frente del carro. */
    private void arrow(Canvas c, float x, float y, double bearing) {
        c.save();
        c.rotate((float) (bearing - s.heading), x, y);
        path.rewind();
        path.moveTo(x, y - 8); path.lineTo(x + 6, y + 7); path.lineTo(x, y + 3.5f); path.lineTo(x - 6, y + 7); path.close();
        fill(warn);
        c.drawPath(path, p);
        c.restore();
    }

    private void gauge(Canvas c, float cx, boolean rear, float val, int lim) {
        float cy = 49, rad = 41;
        boolean good = s.calibrated && !s.moved;
        int col = good ? level(val, lim) : dim;
        stroke(line, 3);
        r.set(cx - rad, cy - rad, cx + rad, cy + rad);
        c.drawOval(r, p);
        // Las marcas señalan el límite de alarma
        for (int side = 0; side < 2; side++)
            for (int sg = -1; sg <= 1; sg += 2) {
                double a = Math.toRadians(side * 180 + sg * lim);
                stroke(dim, 2);
                c.drawLine((float) (cx + (rad - 6) * Math.cos(a)), (float) (cy + (rad - 6) * Math.sin(a)),
                        (float) (cx + rad * Math.cos(a)), (float) (cy + rad * Math.sin(a)), p);
            }
        // Lado: la derecha del carro es la derecha de la pantalla. Frente: la trompa apunta a la derecha.
        float rot = good ? (rear ? val : -val) : 0;
        if (good) {
            stroke(col, 4);
            c.drawArc(r, 0, rot, false, p);
            c.drawArc(r, 180, rot, false, p);
        }
        c.save();
        c.rotate(rot, cx, cy);
        c.translate(cx, cy - 4);
        fill(col);
        int hole = s.night ? 0xFF000000 : 0xFF12161A;
        path.rewind();
        if (rear) {
            path.moveTo(-12, -16); path.lineTo(12, -16); path.lineTo(16, -5); path.lineTo(18, -5);
            path.lineTo(18, 7); path.lineTo(-18, 7); path.lineTo(-18, -5); path.lineTo(-16, -5); path.close();
            c.drawPath(path, p);
            c.drawRect(-18, 7, -10, 13, p);
            c.drawRect(10, 7, 18, 13, p);
            fill(hole);
            path.rewind();
            path.moveTo(-10, -13); path.lineTo(10, -13); path.lineTo(12.5f, -5); path.lineTo(-12.5f, -5); path.close();
            c.drawPath(path, p);
        } else {
            path.moveTo(-24, -15); path.lineTo(3, -15); path.lineTo(10, -5); path.lineTo(24, -3);
            path.lineTo(24, 7); path.lineTo(-24, 7); path.close();
            c.drawPath(path, p);
            fill(hole);
            c.drawRect(-20, -12, -9, -5, p);
            path.rewind();
            path.moveTo(-6, -12); path.lineTo(2, -12); path.lineTo(6.5f, -5); path.lineTo(-6, -5); path.close();
            c.drawPath(path, p);
            c.drawCircle(-14, 8, 7.5f, p);
            c.drawCircle(14, 8, 7.5f, p);
            fill(col);
            c.drawCircle(-14, 8, 5.5f, p);
            c.drawCircle(14, 8, 5.5f, p);
        }
        c.restore();
        if (!good) { text(c, "Nivelar", cx, cy + 30, 13, warn, bold, Paint.Align.CENTER); return; }
        if (rear) { text(c, deg(val), cx, cy + 32, 18, fg, bold, Paint.Align.CENTER); return; }
        // Pendiente también en porcentaje, como en las señales de tránsito
        String d = deg(val), pct = Math.min(999, Math.round(Math.abs(Math.tan(Math.toRadians(val))) * 100)) + "%";
        float w1 = measure(d, 18, bold), w2 = measure(pct, 11, plain), x = cx - (w1 + 4 + w2) / 2;
        text(c, d, x, cy + 32, 18, fg, bold, Paint.Align.LEFT);
        text(c, pct, x + w1 + 4, cy + 32, 11, dim, plain, Paint.Align.LEFT);
    }

    private void icon(Canvas c, int i, float x, float y, int col) {
        stroke(col, 1.8f);
        path.rewind();
        switch (i) {
            case B_LEVEL:
                c.drawLine(x - 11, y, x - 5, y, p); c.drawLine(x + 5, y, x + 11, y, p); c.drawCircle(x, y, 4.5f, p); break;
            case B_HOME:
                path.moveTo(x - 5, y + 9); path.lineTo(x - 5, y - 9); path.lineTo(x + 8, y - 4.5f); path.lineTo(x - 5, y);
                c.drawPath(path, p); break;
            case B_MARK:
                path.moveTo(x, y + 9); path.lineTo(x - 5.5f, y); path.quadTo(x - 7, y - 9, x, y - 9);
                path.quadTo(x + 7, y - 9, x + 5.5f, y); path.close(); c.drawPath(path, p);
                c.drawCircle(x, y - 3, 2, p); break;
            case B_TRIP:
                r.set(x - 11, y - 7, x + 11, y + 7); c.drawRoundRect(r, 3, 3, p);
                text(c, "0", x, y + 4.5f, 12, col, bold, Paint.Align.CENTER); break;
            case B_REC:
                fill(col); c.drawCircle(x, y, 6, p); break;
            case B_BACK:
                path.moveTo(x + 6, y + 9); path.lineTo(x + 6, y - 2);
                r.set(x - 6, y - 8, x + 6, y + 4); path.arcTo(r, 0, -180);
                path.lineTo(x - 6, y + 8); path.moveTo(x - 10, y + 4); path.lineTo(x - 6, y + 9); path.lineTo(x - 2, y + 4);
                c.drawPath(path, p); break;
            case B_NIGHT:
                r.set(x - 8, y - 8, x + 8, y + 8); path.addArc(r, 40, 270);
                path.quadTo(x - 3, y + 1, x + 6.1f, y + 5.1f); c.drawPath(path, p); break;
            case B_SIZE:
                path.moveTo(x + 1, y - 8); path.lineTo(x + 8, y - 8); path.lineTo(x + 8, y - 1);
                path.moveTo(x - 1, y + 8); path.lineTo(x - 8, y + 8); path.lineTo(x - 8, y + 1);
                path.moveTo(x + 8, y - 8); path.lineTo(x - 8, y + 8); c.drawPath(path, p); break;
            case B_SOUND:
                path.moveTo(x - 9, y - 3); path.lineTo(x - 5, y - 3); path.lineTo(x, y - 8); path.lineTo(x, y + 8);
                path.lineTo(x - 5, y + 3); path.lineTo(x - 9, y + 3); path.close(); c.drawPath(path, p);
                if (s.sound) { r.set(x - 4, y - 6, x + 8, y + 6); c.drawArc(r, -50, 100, false, p); }
                else { c.drawLine(x + 4, y - 4, x + 10, y + 4, p); c.drawLine(x + 10, y - 4, x + 4, y + 4, p); }
                break;
            default:
                c.drawLine(x - 8, y + 6, x + 8, y + 6, p);
        }
    }

    private int level(float v, int lim) {
        float a = Math.abs(v);
        return a >= lim ? bad : a >= lim * 0.7f ? warn : ok;
    }

    private static String deg(float v) { return Math.round(Math.abs(v)) + "°"; }

    static String dist(double m) {
        return m < 1000 ? Math.round(m) + " m" : String.format(Locale.ROOT, m < 10000 ? "%.2f km" : "%.1f km", m / 1000);
    }

    /** Con centésimas, como el parcial de un roadbook. */
    static String trip(double m) {
        return String.format(Locale.ROOT, m < 100000 ? "%.2f km" : "%.1f km", m / 1000);
    }

    private float measure(String t, float size, Typeface f) {
        p.setTypeface(f); p.setTextSize(size);
        return p.measureText(t);
    }

    private void fill(int col) { p.setStyle(Paint.Style.FILL); p.setColor(col); }

    private void stroke(int col, float w) {
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(w); p.setColor(col);
        p.setStrokeJoin(Paint.Join.ROUND);
    }

    private void text(Canvas c, String t, float x, float y, float size, int col, Typeface f, Paint.Align a) {
        fill(col); p.setTypeface(f); p.setTextSize(size); p.setTextAlign(a);
        c.drawText(t, x, y, p);
    }

    private int buttonAt(float px, float py) {
        if (mini || !open) return -1;
        float k = getWidth() / (float) W, x = px / k, y = py / k - shift() - BTN_Y;
        if (y < -4) return -1;
        int row = y >= BTN_ROW - 2 ? 1 : 0;
        int col = Math.max(0, Math.min(COLS - 1, (int) ((x - 6) / ((W - 12) / (float) COLS))));
        return row * COLS + col;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = e.getRawX(); downY = lastY = e.getRawY();
                dragging = held = false;
                pressed = buttonAt(e.getX(), e.getY());
                if (pressed >= 0 && needsHold(pressed)) postDelayed(hold, 700);
                break;
            case MotionEvent.ACTION_MOVE:
                if (held) break;
                if (!dragging && Math.hypot(e.getRawX() - downX, e.getRawY() - downY)
                        > ViewConfiguration.get(getContext()).getScaledTouchSlop() * 1.5) {
                    dragging = true; pressed = -1; removeCallbacks(hold);
                }
                if (dragging) {
                    listener.onMove(Math.round(e.getRawX() - lastX), Math.round(e.getRawY() - lastY));
                    lastX = e.getRawX(); lastY = e.getRawY();
                }
                break;
            case MotionEvent.ACTION_UP:
                removeCallbacks(hold);
                int b = pressed;
                pressed = -1;
                if (dragging) listener.onMoveEnd();
                else if (!held) { if (b >= 0) listener.onButton(b, false); else performClick(); }
                break;
            case MotionEvent.ACTION_CANCEL:
                removeCallbacks(hold); pressed = -1;
        }
        invalidate();
        return true;
    }

    private void fire(int b) { listener.onButton(b, true); }

    @Override public boolean performClick() {
        super.performClick();
        listener.onToggle();
        return true;
    }
}
