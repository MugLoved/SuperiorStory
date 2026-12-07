package com.mugloved.superiorstory.client.dream;

import java.lang.reflect.Field;

/**
 * Reads the intro's progress (which beat, how far the line has typed, where the text sits)
 * straight from the open IntroScreen, so the dream can react without the intro being changed.
 * If the fields are ever renamed, the probe quietly reports nothing and the dream stays calm.
 */
final class IntroProbe {
    static final String INTRO = "com.mugloved.superiorstory.client.IntroScreen";

    int beat = -1, beatCount = 5, revealed, textBottom;
    String stage = "", text = "";
    long stageAt;
    long[] revealAt = new long[0];

    private static Class<?> cls;
    private static Field fBeat, fStage, fStageAt, fRevealAt, fRevealed, fText, fTextBottom, fBeats;
    private static boolean broken;

    static boolean isIntro(Object screen) {
        return screen != null && screen.getClass().getName().equals(INTRO);
    }

    /** Fill this probe from the given intro screen; false if it can't be read. */
    boolean read(Object screen) {
        if (broken || !isIntro(screen)) return false;
        try {
            if (cls != screen.getClass()) bind(screen.getClass());
            beat = fBeat.getInt(screen);
            Object s = fStage.get(screen);
            stage = s == null ? "" : ((Enum<?>) s).name();
            stageAt = fStageAt.getLong(screen);
            Object r = fRevealAt.get(screen);
            revealAt = r instanceof long[] a ? a : new long[0];
            revealed = fRevealed.getInt(screen);
            Object t = fText.get(screen);
            text = t == null ? "" : t.toString();
            textBottom = fTextBottom.getInt(screen);
            Object b = fBeats.get(screen);
            beatCount = b instanceof Object[] arr ? arr.length : 5;
            return true;
        } catch (Throwable e) {
            broken = true;
            return false;
        }
    }

    /** The intro's stage name, read from a screen that may already have closed. */
    static String stageOf(Object screen) {
        try {
            if (cls != screen.getClass()) bind(screen.getClass());
            Object s = fStage.get(screen);
            return s == null ? "" : ((Enum<?>) s).name();
        } catch (Throwable e) {
            return "";
        }
    }

    private static void bind(Class<?> c) throws ReflectiveOperationException {
        fBeat = field(c, "beat");
        fStage = field(c, "stage");
        fStageAt = field(c, "stageAt");
        fRevealAt = field(c, "revealAt");
        fRevealed = field(c, "revealed");
        fText = field(c, "text");
        fTextBottom = field(c, "textBottom");
        fBeats = field(c, "beats");
        cls = c;
    }

    private static Field field(Class<?> c, String name) throws NoSuchFieldException {
        Field f = c.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    /** When the first letter of the line's last word appeared, or NEVER if not yet. */
    double lastWordTime() {
        String t = text.stripTrailing();
        int i = t.lastIndexOf(' ') + 1;
        if (i >= revealAt.length || revealed <= i || revealAt[i] == 0) return DreamMood.NEVER;
        return revealAt[i];
    }

    /** When the line finished typing, or NEVER if it's still going. */
    double lineEndTime() {
        int last = revealAt.length - 1;
        if (last < 0 || revealed <= last || revealAt[last] == 0) return DreamMood.NEVER;
        return revealAt[last];
    }
}
