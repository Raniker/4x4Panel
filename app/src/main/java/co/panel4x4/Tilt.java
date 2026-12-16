package co.panel4x4;

/**
 * Convierte el vector "arriba" medido por el teléfono en inclinación del vehículo.
 * Al nivelar se guarda la postura del soporte, así que el teléfono puede ir vertical,
 * horizontal o recostado. Supone que la pantalla mira hacia la parte de atrás del carro.
 */
final class Tilt {
    private final float[] up, fwd, right;

    /** @param g vector del acelerómetro/gravedad con el carro en terreno plano. */
    Tilt(float gx, float gy, float gz) {
        up = unit(new float[]{gx, gy, gz});
        // "Arriba" de la pantalla según cómo está montada, sin depender de la rotación de Android.
        float m = (float) Math.hypot(up[0], up[1]);
        float sx = 0, sy = 1;
        if (m > 0.2f) { sx = up[0] / m; sy = up[1] / m; }
        // Adelante = espalda del teléfono + borde superior, proyectado al plano horizontal.
        float[] v = {sx, sy, -1};
        float d = dot(v, up);
        fwd = unit(new float[]{v[0] - d * up[0], v[1] - d * up[1], v[2] - d * up[2]});
        right = new float[]{
                fwd[1] * up[2] - fwd[2] * up[1],
                fwd[2] * up[0] - fwd[0] * up[2],
                fwd[0] * up[1] - fwd[1] * up[0]};
    }

    float[] forward() { return fwd; }
    float[] upVector() { return up; }

    /** Grados; positivo = inclinado hacia la derecha. */
    float roll(float[] g) {
        return (float) Math.toDegrees(Math.atan2(-dot(g, right), dot(g, up)));
    }

    /** Grados; positivo = trompa hacia arriba. */
    float pitch(float[] g) {
        return (float) Math.toDegrees(Math.atan2(dot(g, fwd), Math.hypot(dot(g, up), dot(g, right))));
    }

    /** Ángulo total respecto a la postura nivelada; muy grande = movieron el teléfono. */
    float total(float[] g) {
        float c = dot(unit(g.clone()), up);
        return (float) Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, c))));
    }

    static float dot(float[] a, float[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    private static float[] unit(float[] a) {
        float n = (float) Math.sqrt(dot(a, a));
        if (n < 1e-6f) return new float[]{0, 1, 0};
        a[0] /= n; a[1] /= n; a[2] /= n;
        return a;
    }
}
