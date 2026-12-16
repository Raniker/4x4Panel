package co.panel4x4;

/** Máximo que se sostuvo al menos un segundo: un bache o un golpe no cuentan. */
final class Peak {
    private static final int SLOTS = 10;   // 10 x 100 ms
    float max;
    private final float[] ring = new float[SLOTS];
    private int count, idx;
    private long bucket = -1;
    private float bucketMin;

    void feed(long ms, float v) {
        long b = ms / 100;
        if (b == bucket) { bucketMin = Math.min(bucketMin, v); return; }
        if (bucket >= 0 && b == bucket + 1) push(bucketMin);
        else if (bucket >= 0) count = 0;    // hubo un salto en el tiempo
        bucket = b;
        bucketMin = v;
    }

    /** Sin lectura válida (teléfono movido o sin nivelar). */
    void pause() { count = 0; bucket = -1; }

    void reset() { max = 0; pause(); }

    private void push(float v) {
        ring[idx] = v;
        idx = (idx + 1) % SLOTS;
        if (count < SLOTS) count++;
        if (count < SLOTS) return;
        float m = ring[0];
        for (float r : ring) m = Math.min(m, r);
        if (m > max) max = m;
    }
}
