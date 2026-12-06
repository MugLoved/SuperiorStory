package com.mugloved.superiorstory.client.dream;

/**
 * How the dream reacts to each line of the intro. Every reaction is a smooth function of
 * time, keyed to moments the intro reports as they happen (a beat starting, a word appearing).
 * Moments that haven't happened yet are "never", so their reactions stay at rest.
 *
 * Beat 0: "...disturbed."   a slow pressure wave through the dust, the mist lifts a little
 * Beat 1: "...meant to..."  the current loses its will and slows
 * Beat 2: "Except You."     everything holds its breath (partial stillness, a touch darker)
 * Beat 3: "...won't survive" the mist sinks gently, the dust dims a little
 * Beat 4: "...a path."      motes drift in from all around and are absorbed by the prompt
 */
final class DreamMood {
    static final double NEVER = 1e18;

    // moments, in Util.getMillis() time
    double disturb = NEVER, b2Start = NEVER, b2End = NEVER, b3Start = NEVER, b4Start = NEVER;
    double b5Start = NEVER, tPath = NEVER;

    // the current state, refreshed by at()
    double heave, turbulence = 1, still, pull, path;
    double speed = 1, fogSpeed = 1, dustBright = 1, light = 1, dark = 1, vignette = 0.62;
    double sinceDisturb = -1;

    void reset() {
        disturb = b2Start = b2End = b3Start = b4Start = b5Start = tPath = NEVER;
    }

    void at(double t) {
        double td = t - disturb;
        sinceDisturb = td;
        heave = td < 0 ? 0 : 0.05 * (1 - Math.exp(-td / 2600.0));
        turbulence = td > 0 ? 1 + 0.9 * Math.exp(-td / 5000.0) : 1;

        // estimates for moments the intro only reports once a line has finished typing
        double b2e = b2End < NEVER ? b2End : (b2Start < NEVER ? b2Start + 2270 : NEVER);
        double tp = tPath < NEVER ? tPath : (b5Start < NEVER ? b5Start + 1080 : NEVER);

        double slow = sstep(b2Start, b2e + 600, t) * (1 - sstep(b3Start, b3Start + 900, t));
        still = sstep(b3Start, b3Start + 900, t) * (1 - sstep(b4Start, b4Start + 1500, t));
        pull = sstep(b4Start, b4Start + 2200, t) * (1 - sstep(b5Start, b5Start + 2000, t));
        path = sstep(b5Start + 300, tp + 1600, t);

        speed = (1 - 0.45 * slow) * (1 - 0.60 * still);
        fogSpeed = (1 - 0.35 * slow) * (1 - 0.50 * still); // the mist never moves faster than at rest
        dustBright = (1 - 0.25 * still) * (1 - 0.15 * pull);
        light = 1 - 0.15 * still;
        dark = 1 - 0.07 * still;
        vignette = 0.62 + 0.08 * still; // back to normal once "Except You." is gone
    }

    static double sstep(double a, double b, double x) {
        if (a >= NEVER) return 0;
        double t = (x - a) / (b - a);
        t = t < 0 ? 0 : (t > 1 ? 1 : t);
        return t * t * (3 - 2 * t);
    }
}
