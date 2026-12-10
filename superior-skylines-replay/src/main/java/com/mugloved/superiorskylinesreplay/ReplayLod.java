package com.mugloved.superiorskylinesreplay;

import com.alexh.superior_skylines.SuperiorSkylinesLocalRuntime;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import me.alexh.lod.commonImpl.WorldIdentifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraftforge.fml.loading.FMLPaths;

/**
 * Keeps track of which save belongs to the open replay and owns the read-only
 * LOD engine for it. All calls happen on the render thread.
 */
public final class ReplayLod {
    private static Object engineHandler;
    private static ReplayLodEngine engine;
    private static Object failedHandler;
    private static String failedDimension;

    private ReplayLod() {
    }

    private static final Object NO_HANDLER = new Object();
    private static boolean hookLogged;

    public static boolean replayActive() {
        if (!hookLogged) {
            hookLogged = true;
            SuperiorSkylinesReplay.LOGGER.info("[SuperiorSkylinesReplay] hooked into Skylines' renderer");
        }
        return ReplayBridge.active();
    }

    public static boolean hasEngine() {
        return engine != null;
    }

    public static boolean ownsLocalStorage() {
        return engine != null && SuperiorSkylinesLocalRuntime.storage() == engine;
    }

    /**
     * The read-only engine for the open replay and the identifier of the given
     * dimension's saved terrain, or null if this replay has no saved terrain
     * for that dimension.
     */
    public static Opened open(ResourceKey<Level> dimensionKey) {
        if (!ReplayBridge.active()) {
            return null;
        }
        Object handler = ReplayBridge.handler();
        if (handler == null) {
            handler = NO_HANDLER;
        }
        String dimensionText = String.valueOf(dimensionKey);
        if (handler == failedHandler && dimensionText.equals(failedDimension)) {
            return null;
        }
        if (engine != null && engineHandler != handler) {
            close("replay_changed");
        }
        if (engine == null) {
            Match match = findSave(ReplayBridge.origin(handler == NO_HANDLER ? null : handler), dimensionKey);
            if (match == null) {
                failedHandler = handler;
                failedDimension = dimensionText;
                return null;
            }
            try {
                engine = new ReplayLodEngine(match.save, match.seed);
            } catch (RuntimeException | LinkageError failure) {
                failedHandler = handler;
                failedDimension = dimensionText;
                SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] could not start the LOD engine: {}", failure.toString());
                return null;
            }
            engineHandler = handler;
            SuperiorSkylinesReplay.LOGGER.info("[SuperiorSkylinesReplay] showing saved LOD terrain from save '{}' (read-only)", match.save.getFileName());
        }
        WorldIdentifier identifier = new WorldIdentifier(dimensionKey, engine.seed, null);
        if (!Files.isRegularFile(ReplayLodEngine.storeFor(engine.saveFolder, identifier).resolve("CURRENT"))) {
            failedHandler = handler;
            failedDimension = dimensionText;
            SuperiorSkylinesReplay.LOGGER.info("[SuperiorSkylinesReplay] save '{}' has no LOD terrain for {}", engine.saveFolder.getFileName(), dimensionText);
            return null;
        }
        if (SuperiorSkylinesLocalRuntime.storage() != engine) {
            setLocalStorage(engine);
            SuperiorSkylinesReplay.LOGGER.info("[SuperiorSkylinesReplay] terrain for {} ready ({})", dimensionText, identifier.getWorldId());
        }
        return new Opened(engine, identifier);
    }

    private static final java.util.Set<String> LOGGED = new java.util.HashSet<>();

    public static void logOnce(String key, String message) {
        if (LOGGED.add(key)) {
            SuperiorSkylinesReplay.LOGGER.info(message);
        }
    }

    private static java.lang.reflect.Field storageField;

    private static void setLocalStorage(com.alexh.superior_skylines.storage.SuperiorSkylinesStorageEngine value) {
        try {
            if (storageField == null) {
                java.lang.reflect.Field field = SuperiorSkylinesLocalRuntime.class.getDeclaredField("storage");
                field.setAccessible(true);
                storageField = field;
            }
            storageField.set(null, value);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] could not hand the horizon to Skylines: {}", failure.toString());
        }
    }

    public record Opened(ReplayLodEngine engine, WorldIdentifier identifier) {
    }

    /** Detach the engine and shut it down off the render thread. */
    public static void close(String reason) {
        ReplayLodEngine closing = engine;
        engine = null;
        engineHandler = null;
        failedHandler = null;
        failedDimension = null;
        LOGGED.clear();
        if (closing == null) {
            return;
        }
        if (SuperiorSkylinesLocalRuntime.storage() == closing) {
            setLocalStorage(null);
        }
        SuperiorSkylinesReplay.LOGGER.info("[SuperiorSkylinesReplay] closing saved LOD terrain ({})", reason);
        Thread thread = new Thread(() -> {
            try {
                closing.shutdown();
            } catch (Throwable failure) {
                SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] saved LOD terrain did not close cleanly", failure);
            }
        }, "Superior Skylines Replay close");
        thread.setDaemon(true);
        thread.start();
    }

    private record Match(Path save, long seed, boolean nameMatches, FileTime modified) {
    }

    private static Match findSave(ReplayBridge.Origin origin, ResourceKey<Level> dimensionKey) {
        if (!origin.singleplayer()) {
            SuperiorSkylinesReplay.LOGGER.info("[SuperiorSkylinesReplay] replay was recorded on a server ('{}'); only singleplayer recordings have saved LOD terrain", origin.serverName());
            return null;
        }
        Path saves = FMLPaths.GAMEDIR.get().resolve("saves");
        Match best = null;
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(saves)) {
            for (Path save : stream) {
                Path levelDat = save.resolve("level.dat");
                if (!Files.isRegularFile(levelDat) || !Files.isDirectory(save.resolve("superior_skylines"))) {
                    continue;
                }
                LevelDat data;
                try {
                    data = LevelDat.read(levelDat);
                } catch (IOException | RuntimeException failure) {
                    SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] skipped save '{}': {}", save.getFileName(), failure.toString());
                    continue;
                }
                Path store = ReplayLodEngine.storeFor(save, new WorldIdentifier(dimensionKey, data.seed, null));
                Path current = store.resolve("CURRENT");
                if (!Files.isRegularFile(current)) {
                    continue;
                }
                String wanted = origin.serverName();
                boolean nameMatches = !wanted.isEmpty()
                    && (wanted.equals(save.getFileName().toString()) || wanted.equals(data.levelName));
                FileTime modified = Files.getLastModifiedTime(store);
                Match candidate = new Match(save, data.seed, nameMatches, modified);
                if (best == null
                    || candidate.nameMatches && !best.nameMatches
                    || candidate.nameMatches == best.nameMatches && candidate.modified.compareTo(best.modified) > 0) {
                    best = candidate;
                }
            }
        } catch (IOException failure) {
            SuperiorSkylinesReplay.LOGGER.warn("[SuperiorSkylinesReplay] could not list saves", failure);
            return null;
        }
        if (best == null) {
            SuperiorSkylinesReplay.LOGGER.info("[SuperiorSkylinesReplay] no save has LOD terrain for replay '{}' in {}", origin.serverName(), dimensionKey);
        } else if (!best.nameMatches) {
            SuperiorSkylinesReplay.LOGGER.info("[SuperiorSkylinesReplay] no save is named '{}'; using '{}' whose terrain matches", origin.serverName(), best.save.getFileName());
        }
        return best;
    }
}
