package co.panel4x4;

/** Todo lo que el panel dibuja. NaN = sin dato. */
final class PanelState {
    boolean calibrated, moved;          // moved: el teléfono cambió de postura, hay que nivelar
    float roll, pitch;
    int limRoll = Prefs.DEF_ROLL, limPitch = Prefs.DEF_PITCH;
    boolean alarm, sound = true, night;
    float speedKmh = Float.NaN, heading = Float.NaN;
    boolean headingGps;
    double altitude = Double.NaN, lat = Double.NaN, lon = Double.NaN;
    float accuracy = Float.NaN;
    boolean hasHome;
    double homeDist = Double.NaN, homeBearing = Double.NaN;
    boolean hasDest, destApprox;
    String destName = "";
    double destDist = Double.NaN, destBearing = Double.NaN;
    double trip;                        // m, odómetro parcial
    boolean recording, back;
    int trackPoints;
    double backDist = Double.NaN, backBearing = Double.NaN, backOff = Double.NaN;
    long[] sun;
}
