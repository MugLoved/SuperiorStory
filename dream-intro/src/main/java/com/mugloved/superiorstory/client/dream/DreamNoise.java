package com.mugloved.superiorstory.client.dream;

import java.util.Random;

/**
 * Tileable fractal value-noise fields (0..1) that the mist is sampled from.
 * Built once on the CPU; sampling wraps, so the mist can drift forever without seams.
 */
final class DreamNoise {
    final int n;
    final float[] v;

    private DreamNoise(int n) {
        this.n = n;
        this.v = new float[n * n];
    }

    static DreamNoise fbm(int n, long seed, int[] octaves) {
        DreamNoise out = new DreamNoise(n);
        Random rng = new Random(seed);
        float amp = 1f, total = 0f;
        for (int cells : octaves) {
            float[] lat = new float[cells * cells];
            for (int i = 0; i < lat.length; i++) lat[i] = rng.nextFloat();
            for (int y = 0; y < n; y++) {
                float cy = y * (float) cells / n;
                int y0 = (int) cy;
                float fy = smooth(cy - y0);
                int y1 = (y0 + 1) % cells;
                y0 %= cells;
                for (int x = 0; x < n; x++) {
                    float cx = x * (float) cells / n;
                    int x0 = (int) cx;
                    float fx = smooth(cx - x0);
                    int x1 = (x0 + 1) % cells;
                    x0 %= cells;
                    float a = lat[y0 * cells + x0], b = lat[y0 * cells + x1];
                    float c = lat[y1 * cells + x0], d = lat[y1 * cells + x1];
                    out.v[y * n + x] += amp * ((a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy);
                }
            }
            total += amp;
            amp *= 0.5f;
        }
        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
        for (int i = 0; i < out.v.length; i++) {
            out.v[i] /= total;
            lo = Math.min(lo, out.v[i]);
            hi = Math.max(hi, out.v[i]);
        }
        for (int i = 0; i < out.v.length; i++) out.v[i] = (out.v[i] - lo) / (hi - lo);
        return out;
    }

    /** Bilinear sample with wrap-around; u and v are in texture repeats. */
    float sample(float u, float w) {
        float x = u * n, y = w * n;
        x -= (float) Math.floor(x / n) * n;
        y -= (float) Math.floor(y / n) * n;
        int x0 = (int) x, y0 = (int) y;
        float fx = x - x0, fy = y - y0;
        if (x0 >= n) x0 = n - 1;
        if (y0 >= n) y0 = n - 1;
        int x1 = x0 + 1 == n ? 0 : x0 + 1, y1 = y0 + 1 == n ? 0 : y0 + 1;
        float a = v[y0 * n + x0], b = v[y0 * n + x1], c = v[y1 * n + x0], d = v[y1 * n + x1];
        return (a + (b - a) * fx) * (1 - fy) + (c + (d - c) * fx) * fy;
    }

    private static float smooth(float f) {
        return f * f * (3 - 2 * f);
    }
}
