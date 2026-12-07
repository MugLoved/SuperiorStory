package com.mugloved.superiorstory.client.dream;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import org.joml.Matrix4f;

/**
 * The dream behind the intro: the original blue, layered banks of mist lit from far above,
 * fine dust at many depths, and a world that reacts to each line (see {@link DreamMood}).
 *
 * The mist is computed on the CPU at low resolution and stretched with smooth filtering;
 * the dust is drawn as soft additive sprites at sub-pixel positions; the vignette goes on top.
 */
public final class DreamBackdrop {
    private DreamBackdrop() {}

    // the existing palette, plus the mist and dust colours
    private static final float[] TOP = rgb(0x1C2638), BOTTOM = rgb(0x05070B);
    private static final float[] FOG_DEEP = rgb(0x0A1322), FOG_LIT = rgb(0x56739E);
    private static final float[] DUST_A = rgb(0xCFE3F7), DUST_B = rgb(0xEEF1F2);

    private static final int FOG_W = 320, VIG_W = 160, SPRITE = 32;
    private static final ResourceLocation FOG_TEX = new ResourceLocation("superiorstory", "dream/fog");
    private static final ResourceLocation VIG_TEX = new ResourceLocation("superiorstory", "dream/vignette");
    private static final ResourceLocation DOT_TEX = new ResourceLocation("superiorstory", "dream/dot");
    private static final ResourceLocation HANDOFF = new ResourceLocation("superiorstory", "handoff");

    // mist layers: noise, scale, sideways drift, warp, density window (lo, hi; lo<0 = far haze), opacity
    private static final float[][] LAYERS = {
            {1.0f, 0.006f, 0.10f, -1f, -1f, 0.45f},
            {1.5f, 0.011f, 0.16f, 0.42f, 0.85f, 0.34f},
            {0.7f, 0.020f, 0.22f, 0.55f, 0.88f, 0.22f},
    };
    // vertical drift per layer: at rest, and the extra sink while "you won't survive" is on screen
    private static final double[] SINK_BASE = {-0.002, -0.004, -0.006}, SINK_PULL = {0.005, 0.009, 0.015};

    private static DreamNoise texA, texB, texC;
    private static DreamDust dust;
    private static final DreamMood mood = new DreamMood();
    private static final IntroProbe probe = new IntroProbe();

    private static DynamicTexture fog, vig;
    private static int fogW, fogH, vigW, vigH;
    private static double vigStrength = -1, vigDark = -1;
    private static boolean ready;

    private static double fogClock;
    private static final double[] fogOy = new double[3];
    private static long lastTime;
    private static double promptX = 0.89, promptY = 0.72;

    private static WeakReference<Object> intro = new WeakReference<>(null);
    private static int introLastBeat = -1, introBeatCount = 5;
    private static boolean plucked = true;

    public static void draw(GuiGraphics g, int width, int height, float alpha, long time) {
        if (alpha <= 0.002f || width <= 0 || height <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        init(mc);

        // follow the story
        Object screen = mc.screen;
        if (probe.read(screen)) {
            if (intro.get() != screen) { // a new intro (first join or a replay)
                intro = new WeakReference<>(screen);
                mood.reset();
                dust.resetStory();
                plucked = false;
            }
            noteMoments();
            int iy = Math.min(height - 28, Math.max((int) (height * 0.62f), probe.textBottom + 34));
            promptX = (width / 2.0) / height;
            promptY = (iy + 13.0) / height;
        }

        // advance the simulation
        double dt = lastTime == 0 ? 0 : Math.min(0.1, Math.max(0, (time - lastTime) / 1000.0));
        lastTime = time;
        mood.at(time);
        if (dt > 0) {
            fogClock += dt * mood.fogSpeed;
            for (int l = 0; l < 3; l++) fogOy[l] += dt * mood.fogSpeed * (SINK_BASE[l] + SINK_PULL[l] * mood.pull);
            dust.setAspect(width / (double) height);
            dust.step(dt, mood, promptX, promptY);
        }

        g.flush();
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();

        drawFog(mc, g, width, height, alpha);
        drawDust(mc, g, width, height, alpha);
        drawVignette(mc, g, width, height, alpha);

        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    // ------------------------------------------------------------------ story

    private static void noteMoments() {
        int b = probe.beat;
        if (b < 0) return;
        introLastBeat = b;
        introBeatCount = probe.beatCount;
        String st = probe.stage;
        if (!(st.equals("TYPING") || st.equals("HOLD") || st.equals("INPUT") || st.equals("OUT"))) return;
        double start = probe.revealAt.length > 0 && probe.revealAt[0] != 0 ? probe.revealAt[0] : probe.stageAt;
        switch (b) {
            case 0 -> { if (mood.disturb >= DreamMood.NEVER) mood.disturb = probe.lastWordTime(); }
            case 1 -> {
                if (mood.b2Start >= DreamMood.NEVER) mood.b2Start = start;
                if (mood.b2End >= DreamMood.NEVER) mood.b2End = probe.lineEndTime();
            }
            case 2 -> { if (mood.b3Start >= DreamMood.NEVER) mood.b3Start = start; }
            case 3 -> { if (mood.b4Start >= DreamMood.NEVER) mood.b4Start = start; }
            case 4 -> {
                if (mood.b5Start >= DreamMood.NEVER) mood.b5Start = start;
                if (mood.tPath >= DreamMood.NEVER) mood.tPath = probe.lastWordTime();
            }
            default -> {}
        }
    }

    /** The intro hands off on its last line: play the transition pluck once as it closes. */
    private static void onTick(TickEvent.ClientTickEvent e) {
        if (e.phase != TickEvent.Phase.END || plucked) return;
        Object s = intro.get();
        if (s == null) return;
        if (Minecraft.getInstance().screen == s) return;
        if (introLastBeat == introBeatCount - 1 && "DONE".equals(IntroProbe.stageOf(s))) {
            plucked = true;
            playHandoff();
        }
    }

    private static void playHandoff() {
        try { // through the pack's sound system, like every other intro sound
            Class<?> audio = Class.forName("com.mugloved.superiorstory.client.StoryAudio");
            Method emit = audio.getDeclaredMethod("emit", ResourceLocation.class);
            emit.setAccessible(true);
            emit.invoke(null, HANDOFF);
            return;
        } catch (Throwable ignored) {
        }
        try {
            Minecraft.getInstance().getSoundManager()
                    .play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(new ResourceLocation("superiorstory", "ui.handoff")), 1f));
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ setup

    private static void init(Minecraft mc) {
        if (ready) return;
        ready = true;
        texA = DreamNoise.fbm(256, 11, new int[]{4, 8, 16, 32, 64});
        texB = DreamNoise.fbm(256, 23, new int[]{2, 4, 8, 16});
        texC = DreamNoise.fbm(256, 37, new int[]{3, 6, 12, 24, 48});
        dust = new DreamDust(16 / 9.0);
        DreamMood rest = new DreamMood();
        rest.at(0);
        for (int i = 0; i < 600; i++) dust.step(1 / 30.0, rest, promptX, promptY); // let the dust settle first
        dust.clock = 0;

        NativeImage dot = new NativeImage(NativeImage.Format.RGBA, SPRITE, SPRITE, false);
        double sig = SPRITE / 6.0;
        for (int y = 0; y < SPRITE; y++)
            for (int x = 0; x < SPRITE; x++) {
                double dx = x + 0.5 - SPRITE / 2.0, dy = y + 0.5 - SPRITE / 2.0;
                int a = (int) Math.round(255 * Math.exp(-(dx * dx + dy * dy) / (2 * sig * sig)));
                dot.setPixelRGBA(x, y, (a << 24) | 0xFFFFFF);
            }
        DynamicTexture dotTex = new DynamicTexture(dot);
        mc.getTextureManager().register(DOT_TEX, dotTex);
        dotTex.setFilter(true, false);

        MinecraftForge.EVENT_BUS.addListener(EventPriority.NORMAL, false, TickEvent.ClientTickEvent.class, DreamBackdrop::onTick);
    }

    // ------------------------------------------------------------------ mist

    private static void drawFog(Minecraft mc, GuiGraphics g, int width, int height, float alpha) {
        int w = FOG_W, h = Math.max(2, Math.round(FOG_W * height / (float) width));
        if (fog == null || w != fogW || h != fogH) {
            if (fog != null) mc.getTextureManager().release(FOG_TEX);
            fog = new DynamicTexture(w, h, false);
            mc.getTextureManager().register(FOG_TEX, fog);
            fogW = w;
            fogH = h;
        }
        NativeImage img = fog.getPixels();
        if (img == null) return;
        float t = (float) fogClock;
        float heave = (float) mood.heave, lightMul = (float) mood.light;
        float oy0 = (float) fogOy[0], oy1 = (float) fogOy[1], oy2 = (float) fogOy[2];
        for (int j = 0; j < h; j++) {
            float v = (j + 0.5f) / h;
            float k = (float) Math.pow(smooth(0f, 1f, v), 0.85);
            float br = TOP[0] + (BOTTOM[0] - TOP[0]) * k, bg = TOP[1] + (BOTTOM[1] - TOP[1]) * k, bb = TOP[2] + (BOTTOM[2] - TOP[2]) * k;
            float lightRow = (float) Math.exp(-v / 0.30f), band = 0.22f * (float) Math.exp(-sq((v - 0.40f) / 0.20f));
            for (int i = 0; i < w; i++) {
                float u = (i + 0.5f) / h;
                float lmod = texB.sample(u * 0.35f + t * 0.004f, v * 0.35f - t * 0.002f);
                float light = (lightRow * (0.50f + 0.90f * lmod) + band) * lightMul;
                float wu = texB.sample(u * 0.5f + t * 0.010f, v * 0.5f) - 0.5f;
                float wv = texB.sample(u * 0.5f + 0.37f, v * 0.5f + t * 0.008f) - 0.5f;
                float r = br, gg = bg, b = bb;
                for (int li = 0; li < 3; li++) {
                    float[] L = LAYERS[li];
                    float fq = L[0], wp = L[2];
                    float oy = li == 0 ? oy0 : (li == 1 ? oy1 : oy2);
                    DreamNoise tex = li == 1 ? texC : texA;
                    float d = tex.sample(u * fq * 0.42f + t * L[1] + wu * wp + li * 0.31f,
                            (v + heave * (0.5f + 0.35f * li)) * fq * 1.55f + oy + wv * wp + li * 0.57f);
                    if (L[3] < 0) d = 0.45f + 0.55f * smooth(0.15f, 0.85f, d); // far haze
                    else {
                        d = smooth(L[3], L[4], d);
                        if (li == 2) d = (float) Math.pow(d, 1.4);
                    }
                    float lit = Math.min(1.4f, Math.max(0f, light * (0.75f + 0.25f * li)));
                    float aa = L[5] * d;
                    r = r * (1 - aa) + (FOG_DEEP[0] + (FOG_LIT[0] - FOG_DEEP[0]) * lit) * aa;
                    gg = gg * (1 - aa) + (FOG_DEEP[1] + (FOG_LIT[1] - FOG_DEEP[1]) * lit) * aa;
                    b = b * (1 - aa) + (FOG_DEEP[2] + (FOG_LIT[2] - FOG_DEEP[2]) * lit) * aa;
                }
                img.setPixelRGBA(i, j, abgr(1f, r, gg, b));
            }
        }
        upload(fog, img);
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        g.blit(FOG_TEX, 0, 0, width, height, 0f, 0f, w, h, w, h);
        g.flush();
    }

    // ------------------------------------------------------------------ dust

    private static void drawDust(Minecraft mc, GuiGraphics g, int width, int height, float alpha) {
        double hPx = mc.getWindow().getHeight();
        double gs = hPx / height; // physical pixels per GUI unit
        double s = hPx / 720.0;
        Matrix4f mat = g.pose().last().pose();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, DOT_TEX);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        BufferBuilder buf = Tesselator.getInstance().getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        double p = mood.path;
        int drawn = 0;
        for (int i = 0; i < dust.n; i++) {
            double yy = dust.y[i], zi = dust.z[i];
            double X = dust.x[i] * height, Y = yy * height; // GUI units
            if (Y < -10 || Y > height + 10 || X < -10 || X > width + 10) continue;
            double sig, amp;
            if (zi > 0.40) { sig = (0.42 + 0.35 * (1 - zi)) * s; amp = 0.42; }
            else if (zi > 0.13) { sig = (0.75 + 0.9 * (0.40 - zi) / 0.27) * s; amp = 0.55; }
            else { sig = (2.4 + 3.0 * (0.13 - zi) / 0.13) * s; amp = 0.10; } // out of focus, barely there
            double light = Math.exp(-yy / 0.42) * 0.9 + 0.35;
            double b = amp * dust.bright[i] * Math.exp(-zi * 1.1) * light * mood.dustBright;
            if (dust.flake[i]) b *= 1 + 3.2 * Math.pow(Math.max(0.0, Math.cos(dust.phase[i])), 60);
            if (dust.onPath[i] && p > 0) {
                double sp = dust.pathS[i];
                double fade = Math.min(1.0, Math.min(sp / 0.08, (1 - sp) / 0.12));
                double pb = (0.55 + 0.45 * dust.bright[i]) * (0.25 + 0.95 * Math.max(0, fade)) * (0.55 + 0.45 * sp);
                b = b * (1 - p) + pb * p;
            } else if (p > 0) {
                b *= 1 - 0.25 * p;
            }
            if (b < 0.004) continue;
            // keep each mote's light constant even when it is smaller than a pixel
            double norm = sig < 0.4 ? Math.min(1.0, 1.0 / (2 * Math.PI * sig * sig)) : 1.0;
            double energy = b * norm * 2 * Math.PI * sig * sig;
            double se = Math.max(sig, 0.55);
            double peak = Math.min(1.0, energy / (2 * Math.PI * se * se)) * alpha;
            double half = 3 * se / gs; // the sprite spans +-3 sigma
            double tnt = dust.tint[i];
            float cr = (float) (DUST_A[0] + (DUST_B[0] - DUST_A[0]) * tnt);
            float cg = (float) (DUST_A[1] + (DUST_B[1] - DUST_A[1]) * tnt);
            float cb = (float) (DUST_A[2] + (DUST_B[2] - DUST_A[2]) * tnt);
            float a = (float) peak;
            float x0 = (float) (X - half), x1 = (float) (X + half), y0 = (float) (Y - half), y1 = (float) (Y + half);
            buf.vertex(mat, x0, y1, 0).uv(0, 1).color(cr, cg, cb, a).endVertex();
            buf.vertex(mat, x1, y1, 0).uv(1, 1).color(cr, cg, cb, a).endVertex();
            buf.vertex(mat, x1, y0, 0).uv(1, 0).color(cr, cg, cb, a).endVertex();
            buf.vertex(mat, x0, y0, 0).uv(0, 0).color(cr, cg, cb, a).endVertex();
            drawn++;
        }
        if (drawn > 0) BufferUploader.drawWithShader(buf.end());
        else buf.end().release();
        RenderSystem.defaultBlendFunc();
    }

    // ------------------------------------------------------------------ vignette

    private static void drawVignette(Minecraft mc, GuiGraphics g, int width, int height, float alpha) {
        int w = VIG_W, h = Math.max(2, Math.round(VIG_W * height / (float) width));
        boolean remake = vig == null || w != vigW || h != vigH;
        if (remake) {
            if (vig != null) mc.getTextureManager().release(VIG_TEX);
            vig = new DynamicTexture(w, h, false);
            mc.getTextureManager().register(VIG_TEX, vig);
            vigW = w;
            vigH = h;
        }
        NativeImage img = vig.getPixels();
        if (img == null) return;
        if (remake || Math.abs(vigStrength - mood.vignette) > 1e-4 || Math.abs(vigDark - mood.dark) > 1e-4) {
            vigStrength = mood.vignette;
            vigDark = mood.dark;
            for (int j = 0; j < h; j++) {
                float yy = (j + 0.5f) / h;
                for (int i = 0; i < w; i++) {
                    float xs = (i + 0.5f) / w;
                    float r = (float) Math.sqrt(sq((xs - 0.5f) / 0.5f) * 0.80f + sq((yy - 0.45f) / 0.5f));
                    float keep = (float) ((1 - vigStrength * smooth(0.30f, 1.15f, r)) * vigDark);
                    img.setPixelRGBA(i, j, abgr(1f - keep, 0f, 0f, 0f));
                }
            }
            upload(vig, img);
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, alpha);
        g.blit(VIG_TEX, 0, 0, width, height, 0f, 0f, w, h, w, h);
        g.flush();
    }

    // ------------------------------------------------------------------ helpers

    /** Upload with smooth (linear) filtering and clamped edges, so low-res layers stretch softly. */
    private static void upload(DynamicTexture tex, NativeImage img) {
        tex.bind();
        img.upload(0, 0, 0, 0, 0, img.getWidth(), img.getHeight(), true, true, false, false);
    }

    private static float smooth(float a, float b, float x) {
        float t = (x - a) / (b - a);
        t = t < 0 ? 0 : (t > 1 ? 1 : t);
        return t * t * (3 - 2 * t);
    }

    private static float sq(float v) {
        return v * v;
    }

    private static int abgr(float a, float r, float g, float b) {
        int ai = clamp255(a), ri = clamp255(r), gi = clamp255(g), bi = clamp255(b);
        return (ai << 24) | (bi << 16) | (gi << 8) | ri;
    }

    private static int clamp255(float v) {
        int i = Math.round(v * 255f);
        return i < 0 ? 0 : (i > 255 ? 255 : i);
    }

    private static float[] rgb(int hex) {
        return new float[]{((hex >> 16) & 255) / 255f, ((hex >> 8) & 255) / 255f, (hex & 255) / 255f};
    }
}
