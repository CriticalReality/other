package com.criticalreality.neoncam;

/**
 * Latest face landmarks from ML Kit (written by the analyzer), smoothed on the GL thread.
 * Layout of the 12 floats (uv, origin bottom-left, already mapped to the processed image):
 * eyeL.xy, eyeR.xy, nose.xy, mouth.xy, rect minX, minY, maxX, maxY
 */
public class FaceState {
    public static final int N = 12;
    private final float[] target = new float[N];
    private long lastSeenNanos = 0;

    // smoothed values, GL thread only
    public final float[] cur = new float[N];
    public float presence = 0f;

    public synchronized void setTarget(float[] v) {
        System.arraycopy(v, 0, target, 0, N);
        lastSeenNanos = System.nanoTime();
    }

    public synchronized void lost() { /* presence decays on its own */ }

    /** Called once per frame on the GL thread. */
    public void step() {
        float[] t = new float[N];
        long seen;
        synchronized (this) {
            System.arraycopy(target, 0, t, 0, N);
            seen = lastSeenNanos;
        }
        boolean visible = seen != 0 && (System.nanoTime() - seen) < 350_000_000L;
        float goal = visible ? 1f : 0f;
        boolean snap = presence < 0.05f;
        presence += (goal - presence) * (visible ? 0.25f : 0.12f);
        if (visible) {
            float a = snap ? 1f : 0.45f;
            for (int i = 0; i < N; i++) cur[i] += (t[i] - cur[i]) * a;
        }
    }
}
