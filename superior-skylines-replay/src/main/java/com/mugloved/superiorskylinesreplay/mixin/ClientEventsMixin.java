package com.mugloved.superiorskylinesreplay.mixin;

import com.mugloved.superiorskylinesreplay.ReplayLod;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.alexh.superior_skylines.client.SuperiorSkylinesClientEvents", remap = false)
public abstract class ClientEventsMixin {
    @Inject(method = "onClientLogout", at = @At("TAIL"), remap = false)
    private static void superiorSkylinesReplay$closeOnLogout(CallbackInfo ci) {
        ReplayLod.close("logout");
    }
}
