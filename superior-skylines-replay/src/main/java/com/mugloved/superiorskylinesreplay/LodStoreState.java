package com.mugloved.superiorskylinesreplay;

import java.lang.reflect.Field;
import me.alexh.lod.common.world.WorldEngine;
import net.minecraft.resources.ResourceLocation;

/** Reads and writes Skylines' client LOD store state by reflection (no shadowing). */
public final class LodStoreState {
    private static Field clientSession;
    private static Field world;
    private static Field worldDimension;
    private static Field rendererMode;
    private static Field rendererReason;
    private static Field serverWorldAttached;
    private static boolean failed;

    private LodStoreState() {
    }

    private static boolean ready() {
        if (failed) {
            return false;
        }
        if (clientSession != null) {
            return true;
        }
        try {
            Class<?> store = Class.forName("com.alexh.superior_skylines.client.SuperiorSkylinesClientLodStore");
            clientSession = field(store, "clientSession");
            world = field(store, "world");
            worldDimension = field(store, "worldDimension");
            rendererMode = field(store, "rendererMode");
            rendererReason = field(store, "rendererReason");
            serverWorldAttached = field(store, "serverWorldAttached");
            return true;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            failed = true;
            clientSession = null;
            SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] this Skylines version is not supported: {}", failure.toString());
            return false;
        }
    }

    private static Field field(Class<?> owner, String name) throws NoSuchFieldException {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    public static boolean available() {
        return ready();
    }

    public static void ensureSession() throws IllegalAccessException {
        if (clientSession.get(null) == null) {
            clientSession.set(null, new Object());
        }
    }

    public static WorldEngine world() throws IllegalAccessException {
        return (WorldEngine) world.get(null);
    }

    public static ResourceLocation dimension() throws IllegalAccessException {
        return (ResourceLocation) worldDimension.get(null);
    }

    public static String mode() throws IllegalAccessException {
        return (String) rendererMode.get(null);
    }

    public static void attach(WorldEngine engineWorld, ResourceLocation dimension) throws IllegalAccessException {
        worldDimension.set(null, dimension);
        world.set(null, engineWorld);
        serverWorldAttached.setBoolean(null, true);
        rendererMode.set(null, "local_direct");
        rendererReason.set(null, "REPLAY_SAVED_LOD");
    }
}
