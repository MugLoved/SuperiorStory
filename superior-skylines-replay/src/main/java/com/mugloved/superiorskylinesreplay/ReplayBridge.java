package com.mugloved.superiorskylinesreplay;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Talks to Replay Mod by reflection so this mod also loads without it.
 */
final class ReplayBridge {
    private static boolean resolved;
    private static Field instanceField;
    private static Method getReplayHandler;

    private ReplayBridge() {
    }

    /** The active replay handler, or null when no replay is open. */
    static Object activeHandler() {
        try {
            if (!resolved) {
                resolved = true;
                Class<?> replayModule = Class.forName("com.replaymod.replay.ReplayModReplay");
                instanceField = replayModule.getField("instance");
                getReplayHandler = replayModule.getMethod("getReplayHandler");
            }
            if (instanceField == null) {
                return null;
            }
            Object module = instanceField.get(null);
            return module == null ? null : getReplayHandler.invoke(module);
        } catch (ClassNotFoundException missing) {
            instanceField = null;
            return null;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failure) {
            instanceField = null;
            SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] could not read Replay Mod state", failure);
            return null;
        }
    }

    /** What the replay's metadata says about where it was recorded. */
    record Origin(boolean singleplayer, String serverName) {
    }

    static Origin origin(Object handler) {
        try {
            Object file = handler.getClass().getMethod("getReplayFile").invoke(handler);
            Object meta = file.getClass().getMethod("getMetaData").invoke(file);
            boolean singleplayer = (Boolean) meta.getClass().getMethod("isSingleplayer").invoke(meta);
            Object name = meta.getClass().getMethod("getServerName").invoke(meta);
            return new Origin(singleplayer, name == null ? "" : name.toString());
        } catch (ReflectiveOperationException | RuntimeException failure) {
            SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] could not read replay metadata; matching by terrain only", failure);
            return new Origin(true, "");
        }
    }
}
