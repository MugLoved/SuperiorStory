package com.mugloved.superiorskylinesreplay;

import com.alexh.superior_skylines.storage.SuperiorSkylinesStorageEngine;
import java.nio.file.Path;
import me.alexh.lod.common.config.compressors.ZSTDCompressor;
import me.alexh.lod.common.config.section.SectionSerializationStorage;
import me.alexh.lod.common.config.section.SectionStorage;
import me.alexh.lod.common.config.storage.other.CompressionStorageAdaptor;
import me.alexh.lod.commonImpl.WorldIdentifier;
import org.rocksdb.RocksDBException;

/**
 * A Skylines storage engine for one save that opens every LOD store read-only.
 * Uses exactly the same layout and section format Skylines writes:
 * save/superior_skylines/&lt;world id&gt;/storage, ZSTD-compressed sections.
 */
public final class ReplayLodEngine extends SuperiorSkylinesStorageEngine {
    final Path saveFolder;
    final long seed;

    ReplayLodEngine(Path saveFolder, long seed) {
        super(saveFolder);
        this.saveFolder = saveFolder;
        this.seed = seed;
    }

    static Path storeFor(Path saveFolder, WorldIdentifier identifier) {
        return saveFolder.resolve("superior_skylines").resolve(identifier.getWorldId()).resolve("storage");
    }

    @Override
    protected SectionStorage createStorage(WorldIdentifier identifier) {
        Path store = storeFor(this.saveFolder, identifier);
        try {
            return new SectionSerializationStorage(new CompressionStorageAdaptor(new ZSTDCompressor(1), new ReadOnlyLodBackend(store)));
        } catch (RocksDBException failure) {
            throw new RuntimeException("Could not open saved LOD terrain read-only at " + store, failure);
        }
    }
}
