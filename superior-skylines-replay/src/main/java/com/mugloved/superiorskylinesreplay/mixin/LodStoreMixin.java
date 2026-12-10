package com.mugloved.superiorskylinesreplay.mixin;

import com.alexh.superior_skylines.client.SuperiorSkylinesClientLodStore;
import com.mugloved.superiorskylinesreplay.ReplayLod;
import me.alexh.lod.common.world.WorldEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * During a replay, give the Skylines renderer the replay's saved LOD world
 * (read-only) the same way singleplayer gives it the integrated server's world.
 * Outside replays this does nothing and Skylines runs exactly as before.
 */
@Mixin(targets = "com.alexh.superior_skylines.client.SuperiorSkylinesClientLodStore", remap = false)
public abstract class LodStoreMixin {
    @Shadow(remap = false)
    private static Object clientSession;
    @Shadow(remap = false)
    private static ResourceLocation worldDimension;
    @Shadow(remap = false)
    private static WorldEngine world;
    @Shadow(remap = false)
    private static String rendererMode;
    @Shadow(remap = false)
    private static boolean serverWorldAttached;

    @Shadow(remap = false)
    private static void setMode(String mode, String reason, ResourceLocation dimension, boolean integrated, boolean bridge,
                                boolean serverWorldPresent, boolean serviceManagerPresent, boolean warn) {
        throw new AssertionError();
    }

    @Inject(method = "ensureWorld", at = @At("HEAD"), cancellable = true, remap = false)
    private static void superiorSkylinesReplay$ensureWorld(ResourceLocation dimension, CallbackInfoReturnable<WorldEngine> cir) {
        if (!ReplayLod.replayActive()) {
            if (ReplayLod.ownsLocalStorage()) {
                // a replay just ended without a logout event: let go of its terrain
                SuperiorSkylinesClientLodStore.shutdown();
                ReplayLod.close("replay_ended");
            }
            return;
        }
        Minecraft mc = Minecraft.m_91087_();
        ClientLevel level = mc.f_91073_;
        if (level == null || dimension == null || !dimension.equals(level.m_46472_().m_135782_())) {
            return;
        }
        if (clientSession == null) {
            // Replay Mod can swap levels without a login event
            clientSession = new Object();
        }
        if (world != null && dimension.equals(worldDimension) && "local_direct".equals(rendererMode) && ReplayLod.ownsLocalStorage()) {
            world.markActive();
            cir.setReturnValue(world);
            return;
        }
        ReplayLod.Opened opened = ReplayLod.open(level.m_46472_());
        if (opened == null) {
            return;
        }
        opened.engine().getOrCreate(opened.identifier(), dimension);
        WorldEngine saved = opened.engine().getExisting(dimension, true);
        if (saved == null) {
            ReplayLod.logOnce("world_null", "[SuperiorSkylinesReplay] saved LOD world could not be opened for " + dimension);
            return;
        }
        ReplayLod.logOnce("attached:" + dimension, "[SuperiorSkylinesReplay] horizon attached for " + dimension);
        SuperiorSkylinesClientLodStore.shutdown();
        worldDimension = dimension;
        world = saved;
        serverWorldAttached = true;
        setMode("local_direct", "REPLAY_SAVED_LOD", dimension, false, true, true, true, false);
        cir.setReturnValue(saved);
    }
}
