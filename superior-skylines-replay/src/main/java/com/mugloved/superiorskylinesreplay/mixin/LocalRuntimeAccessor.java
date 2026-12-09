package com.mugloved.superiorskylinesreplay.mixin;

import com.alexh.superior_skylines.storage.SuperiorSkylinesStorageEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "com.alexh.superior_skylines.SuperiorSkylinesLocalRuntime", remap = false)
public interface LocalRuntimeAccessor {
    @Accessor(value = "storage", remap = false)
    static void setStorage(SuperiorSkylinesStorageEngine storage) {
        throw new AssertionError();
    }
}
