package com.mugloved.superiorskylinesreplay.mixin;

import com.alexh.superior_skylines.client.SuperiorSkylinesClientLodStore;
import com.mugloved.superiorskylinesreplay.LodStoreState;
import com.mugloved.superiorskylinesreplay.ReplayLod;
import me.alexh.lod.common.world.WorldEngine;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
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
    @Inject(method = "ensureWorld", at = @At("HEAD"), cancellable = true, remap = false)
    private static void superiorSkylinesReplay$ensureWorld(ResourceLocation dimension, CallbackInfoReturnable<WorldEngine> cir) {
        try {
            if (!ReplayLod.replayActive()) {
                if (ReplayLod.hasEngine()) {
                    if (ReplayLod.ownsLocalStorage()) {
                        SuperiorSkylinesClientLodStore.shutdown();
                    }
                    ReplayLod.close("replay_ended");
                }
                return;
            }
            if (!LodStoreState.available()) {
                return;
            }
            Minecraft mc = Minecraft.m_91087_();
            ClientLevel level = mc.f_91073_;
            if (level == null || dimension == null || !dimension.equals(level.m_46472_().m_135782_())) {
                return;
            }
            LodStoreState.ensureSession();
            WorldEngine current = LodStoreState.world();
            if (current != null && dimension.equals(LodStoreState.dimension()) && "local_direct".equals(LodStoreState.mode()) && ReplayLod.ownsLocalStorage()) {
                current.markActive();
                cir.setReturnValue(current);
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
            SuperiorSkylinesClientLodStore.shutdown();
            LodStoreState.attach(saved, dimension);
            ReplayLod.logOnce("attached:" + dimension, "[SuperiorSkylinesReplay] horizon attached for " + dimension);
            cir.setReturnValue(saved);
        } catch (Throwable failure) {
            ReplayLod.logOnce("error:" + failure, "[SuperiorSkylinesReplay] error, falling back to normal Skylines: " + failure);
        }
    }
}
