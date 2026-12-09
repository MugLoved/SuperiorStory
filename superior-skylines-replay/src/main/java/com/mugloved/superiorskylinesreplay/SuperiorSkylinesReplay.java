package com.mugloved.superiorskylinesreplay;

import net.minecraftforge.fml.common.Mod;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Superior Skylines Replay.
 *
 * Lets Superior Skylines draw its distant LOD horizon inside Replay Mod replays.
 * During a replay there is no integrated server, so Skylines never gets its
 * terrain. This add-on finds the singleplayer save the replay was recorded in
 * and opens that save's stored LOD terrain read-only for the replay viewer.
 * Nothing in the save is ever written.
 */
@Mod(SuperiorSkylinesReplay.MOD_ID)
public final class SuperiorSkylinesReplay {
    public static final String MOD_ID = "superior_skylines_replay";
    public static final Logger LOGGER = LoggerFactory.getLogger("SuperiorSkylinesReplay");

    public SuperiorSkylinesReplay() {
        LOGGER.info("[SuperiorSkylinesReplay] loaded; saved LOD terrain will be shown in replays");
    }
}
