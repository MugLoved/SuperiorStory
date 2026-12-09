# Superior Skylines Replay

Small client add-on so Superior Skylines draws its distant LOD horizon inside Replay Mod replays.

- In a replay there is no integrated server, so Skylines normally has no terrain to draw.
- This add-on finds the singleplayer save the replay was recorded in (by the replay's world name, confirmed by the save's seed matching a stored Skylines LOD folder) and opens that save's `superior_skylines/<id>/storage` in RocksDB **read-only** mode. Every write is dropped, the save is never changed.
- Outside replays it does nothing; Skylines runs exactly as before. The Skylines jar is not modified.
- Only singleplayer recordings work (server recordings have no local save).

Install: drop `superior_skylines_replay.jar` into the mods folder next to `superior_skylines.jar` and Replay Mod.

Build: `./build.sh path/to/superior_skylines.jar`
