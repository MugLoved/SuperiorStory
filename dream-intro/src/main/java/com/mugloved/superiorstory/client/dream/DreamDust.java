package com.mugloved.superiorstory.client.dream;

import java.util.Random;

/**
 * Fine dust suspended in the dream, at many depths. Positions are in screen heights
 * (x runs 0..aspect, y runs 0..1, down is +). Near motes drift further (parallax), all of
 * them sink slowly and wander; a few flat flakes catch the light as they turn.
 */
final class DreamDust {
    static final int PATH_MOTES = 80;

    final int n;
    final double[] x, y, vx, vy, z, par, sink, wa, bright, tint, spin, phase;
    final double[] wf0, wf1, wp0, wp1;
    final boolean[] flake, hit, onPath;
    final double[] pathS, pathSpeed, anchorX, anchorY;
    private final Random rng = new Random(5);
    double aspect;
    double clock;
    private boolean pathChosen;

    DreamDust(double aspect) {
        this.aspect = aspect;
        int[] counts = {230, 70, 9};
        double[][] ranges = {{0.40, 1.00}, {0.13, 0.40}, {0.00, 0.13}};
        n = counts[0] + counts[1] + counts[2];
        x = new double[n]; y = new double[n]; vx = new double[n]; vy = new double[n];
        z = new double[n]; par = new double[n]; sink = new double[n]; wa = new double[n];
        bright = new double[n]; tint = new double[n]; spin = new double[n]; phase = new double[n];
        wf0 = new double[n]; wf1 = new double[n]; wp0 = new double[n]; wp1 = new double[n];
        flake = new boolean[n]; hit = new boolean[n]; onPath = new boolean[n];
        pathS = new double[n]; pathSpeed = new double[n]; anchorX = new double[n]; anchorY = new double[n];
        int i = 0;
        for (int g = 0; g < 3; g++)
            for (int k = 0; k < counts[g]; k++) z[i++] = uni(ranges[g][0], ranges[g][1]);
        for (i = 0; i < n; i++) {
            x[i] = uni(0, aspect);
            y[i] = uni(-0.05, 1.05);
            par[i] = 1.45 - z[i]; // near things move further on screen
            sink[i] = uni(0.004, 0.011) * par[i];
            wf0[i] = uni(0.04, 0.17) * 2 * Math.PI;
            wf1[i] = uni(0.04, 0.17) * 2 * Math.PI;
            wp0[i] = uni(0, 2 * Math.PI);
            wp1[i] = uni(0, 2 * Math.PI);
            wa[i] = uni(0.003, 0.009) * par[i];
            bright[i] = uni(0.45, 1.0);
            tint[i] = rng.nextDouble();
            flake[i] = rng.nextDouble() < 0.10;
            spin[i] = uni(0.18, 0.5);
            phase[i] = uni(0, 2 * Math.PI);
        }
    }

    /** A fresh intro: forget the last one's disturbance and path. */
    void resetStory() {
        java.util.Arrays.fill(hit, false);
        java.util.Arrays.fill(onPath, false);
        pathChosen = false;
    }

    void setAspect(double a) {
        if (Math.abs(a - aspect) < 1e-6) return;
        for (int i = 0; i < n; i++) x[i] = x[i] / aspect * a;
        aspect = a;
    }

    void step(double dt, DreamMood m, double promptX, double promptY) {
        if (dt <= 0) return;
        clock += dt * m.speed;
        double c = clock;
        double curX = 0.010 * Math.sin(c * 0.07 + 1.0) + 0.005 * Math.sin(c * 0.13 + 4.0);
        double curY = 0.002 * Math.sin(c * 0.05);
        double turb = m.turbulence;
        double relax = 1 - Math.exp(-dt * 1.1);

        // the disturbance: a slow pressure wave from far below pushes motes up and outward
        double tdS = m.sinceDisturb / 1000.0;
        double sx = aspect * 0.5, sy = 1.35, front = 0.62 * tdS;

        for (int i = 0; i < n; i++) {
            double wx = wa[i] * turb * Math.sin(wf0[i] * c + wp0[i]);
            double wy = wa[i] * turb * 0.6 * Math.sin(wf1[i] * c + wp1[i]);
            double tx = (curX * par[i] + wx) * m.speed;
            double ty = (sink[i] + curY + wy + 0.030 * m.pull * par[i]) * m.speed;
            if (tdS > 0 && !hit[i]) {
                double dx = x[i] - sx, dy = y[i] - sy;
                double dist = Math.sqrt(dx * dx + dy * dy);
                if (dist < front) {
                    double k = 0.16 * Math.exp(-(dist - 0.4) / 0.9) * par[i];
                    vx[i] += k * dx / dist;
                    vy[i] += k * dy / dist;
                    hit[i] = true;
                }
            }
            vx[i] += (tx - vx[i]) * relax;
            vy[i] += (ty - vy[i]) * relax;
        }

        // the path: motes from all around slowly drift in and are absorbed by the prompt
        double p = m.path;
        if (p > 0) {
            if (!pathChosen) choosePath();
            double ex = promptX, ey = promptY;
            double k = 1 - Math.exp(-dt * 3.0 * p);
            for (int i = 0; i < n; i++) {
                if (!onPath[i]) continue;
                pathS[i] += pathSpeed[i] * dt * p;
                if (pathS[i] >= 1.0) { // absorbed: a new mote starts somewhere out in the dark
                    double ang = uni(0, 2 * Math.PI), r = uni(0.35, 0.65);
                    anchorX[i] = ex + Math.cos(ang) * r * 1.3;
                    anchorY[i] = ey + Math.sin(ang) * r;
                    x[i] = anchorX[i]; y[i] = anchorY[i];
                    vx[i] = vy[i] = 0;
                    pathS[i] = 0;
                }
                double u = Math.min(1, Math.max(0, pathS[i]));
                double e = u * u * (3 - 2 * u);
                double px = anchorX[i] + (ex - anchorX[i]) * e;
                double py = anchorY[i] + (ey - 0.012 - anchorY[i]) * e;
                double ax = (px - x[i]) * k / dt, ay = (py - y[i]) * k / dt;
                vx[i] = vx[i] * (1 - p) + ax * p;
                vy[i] = vy[i] * (1 - p) + ay * p;
            }
        }

        double spinRate = Math.max(0.15, m.speed);
        for (int i = 0; i < n; i++) {
            x[i] += vx[i] * dt;
            y[i] += vy[i] * dt;
            if (!onPath[i]) {
                if (y[i] > 1.06) y[i] -= 1.12;
                x[i] -= Math.floor(x[i] / aspect) * aspect;
            }
            phase[i] += spin[i] * dt * spinRate;
        }
    }

    private void choosePath() {
        pathChosen = true;
        int[] cand = new int[n];
        int nc = 0;
        for (int i = 0; i < n; i++) if (z[i] > 0.16 && z[i] < 0.75) cand[nc++] = i;
        for (int k = 0; k < Math.min(PATH_MOTES, nc); k++) { // partial shuffle
            int j = k + rng.nextInt(nc - k);
            int t = cand[k]; cand[k] = cand[j]; cand[j] = t;
            int i = cand[k];
            onPath[i] = true;
            anchorX[i] = x[i];
            anchorY[i] = y[i];
            pathS[i] = uni(0, 0.35);
            pathSpeed[i] = uni(0.10, 0.20);
        }
    }

    private double uni(double a, double b) {
        return a + (b - a) * rng.nextDouble();
    }
}
