package co.panel4x4;

/** Suma distancia con el GPS sin contar el ruido que aparece con el carro quieto. */
final class Odometer {
    static final float MAX_ACCURACY = 25;
    private double lat = Double.NaN, lon;

    /** Metros recorridos desde el último punto aceptado. */
    double feed(double la, double lo, float accuracy, float speed) {
        if (accuracy > MAX_ACCURACY) return 0;
        if (Double.isNaN(lat)) { lat = la; lon = lo; return 0; }
        double d = Geo.distance(lat, lon, la, lo);
        if ((speed >= 1 && d >= 5) || d >= Math.max(30, 3 * accuracy)) {   // detenido: solo un salto claro
            lat = la; lon = lo;
            return d;
        }
        return 0;
    }
}
