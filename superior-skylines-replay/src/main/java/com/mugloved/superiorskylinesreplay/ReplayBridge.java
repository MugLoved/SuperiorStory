package com.mugloved.superiorskylinesreplay;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import net.minecraft.client.Minecraft;

/**
 * Talks to Replay Mod by reflection so this mod also loads without it.
 * A replay is detected by Replay Mod's camera entity being the client player,
 * which needs no class lookup; the replay handler (for the world name) is then
 * looked up through that entity's own class loader.
 */
final class ReplayBridge {
    private static final String CAMERA_CLASS = "com.replaymod.replay.camera.CameraEntity";
    private static Field instanceField;
    private static Method getReplayHandler;
    private static boolean lookupFailed;
    private static Boolean lastActive;

    private ReplayBridge() {
    }

    /** True while the client player is Replay Mod's replay camera. */
    static boolean active() {
        Minecraft mc = Minecraft.m_91087_();
        Object player = mc == null ? null : mc.f_91074_;
        boolean active = player != null && isCamera(player.getClass());
        if (lastActive == null || lastActive != active) {
            lastActive = active;
            SuperiorSkylinesReplay.LOGGER.info("[SuperiorSkylinesReplay] replay active={} (player={})", active, player == null ? "none" : player.getClass().getName());
        }
        return active;
    }

    private static boolean isCamera(Class<?> type) {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            if (c.getName().equals(CAMERA_CLASS)) {
                return true;
            }
        }
        return false;
    }

    /** The active replay handler, or null if it cannot be found. Identity changes per replay. */
    static Object handler() {
        Minecraft mc = Minecraft.m_91087_();
        Object player = mc == null ? null : mc.f_91074_;
        if (player == null) {
            return null;
        }
        try {
            if (instanceField == null && !lookupFailed) {
                Class<?> module = Class.forName("com.replaymod.replay.ReplayModReplay", true, player.getClass().getClassLoader());
                instanceField = module.getField("instance");
                getReplayHandler = module.getMethod("getReplayHandler");
            }
            if (instanceField == null) {
                return null;
            }
            Object module = instanceField.get(null);
            return module == null ? null : getReplayHandler.invoke(module);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            if (!lookupFailed) {
                lookupFailed = true;
                SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] could not read Replay Mod's handler; matching saves by terrain only: {}", failure.toString());
            }
            return null;
        }
    }

    /** What the replay's metadata says about where it was recorded. */
    record Origin(boolean singleplayer, String serverName) {
    }

    static Origin origin(Object handler) {
        if (handler == null) {
            return new Origin(true, "");
        }
        try {
            Object file = handler.getClass().getMethod("getReplayFile").invoke(handler);
            Object meta = file.getClass().getMethod("getMetaData").invoke(file);
            boolean singleplayer = (Boolean) meta.getClass().getMethod("isSingleplayer").invoke(meta);
            Object name = meta.getClass().getMethod("getServerName").invoke(meta);
            return new Origin(singleplayer, name == null ? "" : name.toString());
        } catch (ReflectiveOperationException | RuntimeException failure) {
            SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] could not read replay metadata; matching by terrain only: {}", failure.toString());
            return new Origin(true, "");
        }
    }
}
