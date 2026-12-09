package com.mugloved.superiorskylinesreplay;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPInputStream;

/**
 * Reads the world seed and level name from a save's level.dat without touching
 * Minecraft's own classes. Read-only.
 */
final class LevelDat {
    final long seed;
    final String levelName;

    private LevelDat(long seed, String levelName) {
        this.seed = seed;
        this.levelName = levelName;
    }

    static LevelDat read(Path levelDat) throws IOException {
        try (InputStream raw = Files.newInputStream(levelDat);
             DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw)))) {
            if (in.readByte() != 10) {
                throw new IOException("level.dat root is not a compound");
            }
            in.readUTF();
            Result result = new Result();
            readCompound(in, 0, result);
            if (!result.hasSeed) {
                throw new IOException("level.dat has no Data.WorldGenSettings.seed");
            }
            return new LevelDat(result.seed, result.levelName == null ? "" : result.levelName);
        }
    }

    private static final class Result {
        boolean hasSeed;
        long seed;
        String levelName;
    }

    // path: 0 = root, 1 = Data, 2 = Data.WorldGenSettings, -1 = anything else
    private static void readCompound(DataInputStream in, int path, Result result) throws IOException {
        while (true) {
            byte type = in.readByte();
            if (type == 0) {
                return;
            }
            String name = in.readUTF();
            if (type == 10) {
                int child = -1;
                if (path == 0 && name.equals("Data")) {
                    child = 1;
                } else if (path == 1 && name.equals("WorldGenSettings")) {
                    child = 2;
                }
                readCompound(in, child, result);
            } else if (type == 4 && path == 2 && name.equals("seed")) {
                result.seed = in.readLong();
                result.hasSeed = true;
            } else if (type == 8 && path == 1 && name.equals("LevelName")) {
                result.levelName = in.readUTF();
            } else {
                skip(in, type);
            }
        }
    }

    private static void skip(DataInputStream in, byte type) throws IOException {
        switch (type) {
            case 1 -> in.skipNBytes(1);
            case 2 -> in.skipNBytes(2);
            case 3, 5 -> in.skipNBytes(4);
            case 4, 6 -> in.skipNBytes(8);
            case 7 -> in.skipNBytes(in.readInt());
            case 8 -> in.skipNBytes(in.readUnsignedShort());
            case 9 -> {
                byte element = in.readByte();
                int count = in.readInt();
                for (int i = 0; i < count; i++) {
                    if (element == 10) {
                        readCompound(in, -1, new Result());
                    } else {
                        skip(in, element);
                    }
                }
            }
            case 10 -> readCompound(in, -1, new Result());
            case 11 -> in.skipNBytes(4L * in.readInt());
            case 12 -> in.skipNBytes(8L * in.readInt());
            default -> throw new IOException("Unknown NBT tag " + type);
        }
    }
}
