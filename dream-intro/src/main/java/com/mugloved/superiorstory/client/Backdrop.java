package com.mugloved.superiorstory.client;

import com.mugloved.superiorstory.client.dream.DreamBackdrop;
import net.minecraft.client.gui.GuiGraphics;

/**
 * The world behind the intro. Same entry point as before, so the intro and the reveal after it
 * call it unchanged; the drawing itself lives in {@link DreamBackdrop}.
 */
public final class Backdrop {
    private Backdrop() {}

    public static void draw(GuiGraphics g, int width, int height, float alpha, long time) {
        DreamBackdrop.draw(g, width, height, alpha, time);
    }
}
