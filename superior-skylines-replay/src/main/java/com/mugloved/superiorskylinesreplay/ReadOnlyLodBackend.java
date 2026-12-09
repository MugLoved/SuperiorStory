package com.mugloved.superiorskylinesreplay;

import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import me.alexh.lod.common.config.storage.StorageBackend;
import me.alexh.lod.common.util.MemoryBuffer;
import org.rocksdb.ColumnFamilyDescriptor;
import org.rocksdb.ColumnFamilyHandle;
import org.rocksdb.ColumnFamilyOptions;
import org.rocksdb.DBOptions;
import org.rocksdb.Options;
import org.rocksdb.ReadOptions;
import org.rocksdb.RocksDB;
import org.rocksdb.RocksDBException;
import org.rocksdb.RocksIterator;

/**
 * Opens a Superior Skylines LOD store strictly read-only (RocksDB read-only mode:
 * no lock, no log, no compaction, no writes). Every write the LOD engine asks
 * for is dropped, so the save on disk is never changed.
 */
final class ReadOnlyLodBackend extends StorageBackend {
    private static final byte[] STORE_ID_KEY = "surface_store_identity".getBytes(StandardCharsets.UTF_8);
    private static final ThreadLocal<ByteBuffer> KEY_BUFFER = ThreadLocal.withInitial(() -> ByteBuffer.allocateDirect(8));

    private final RocksDB db;
    private final List<ColumnFamilyHandle> handles;
    private final ColumnFamilyHandle worldSections;
    private final ColumnFamilyHandle idMappings;
    private final ReadOptions readOptions;
    private final ColumnFamilyOptions familyOptions;
    private final DBOptions dbOptions;
    private final UUID identity;
    private boolean closed;

    ReadOnlyLodBackend(Path store) throws RocksDBException {
        RocksDB.loadLibrary();
        String path = store.toString();
        List<byte[]> names;
        try (Options listOptions = new Options()) {
            names = RocksDB.listColumnFamilies(listOptions, path);
        }
        this.familyOptions = new ColumnFamilyOptions();
        this.dbOptions = new DBOptions();
        this.readOptions = new ReadOptions();
        List<ColumnFamilyDescriptor> descriptors = new ArrayList<>();
        for (byte[] name : names) {
            descriptors.add(new ColumnFamilyDescriptor(name, this.familyOptions));
        }
        List<ColumnFamilyHandle> opened = new ArrayList<>();
        this.db = RocksDB.openReadOnly(this.dbOptions, path, descriptors, opened);
        this.handles = List.copyOf(opened);
        ColumnFamilyHandle sections = null;
        ColumnFamilyHandle mappings = null;
        for (int i = 0; i < names.size(); i++) {
            String name = new String(names.get(i), StandardCharsets.UTF_8);
            if (name.equals("world_sections")) {
                sections = opened.get(i);
            } else if (name.equals("id_mappings")) {
                mappings = opened.get(i);
            }
        }
        if (sections == null || mappings == null) {
            this.close();
            throw new IllegalStateException("Not a Superior Skylines LOD store: " + path);
        }
        this.worldSections = sections;
        this.idMappings = mappings;
        byte[] id = this.db.get(STORE_ID_KEY);
        if (id != null && id.length == 16) {
            ByteBuffer buffer = ByteBuffer.wrap(id);
            this.identity = new UUID(buffer.getLong(), buffer.getLong());
        } else {
            this.identity = UUID.randomUUID();
        }
    }

    @Override
    public MemoryBuffer getSectionData(long key, MemoryBuffer scratch) {
        ByteBuffer keyBuffer = KEY_BUFFER.get();
        keyBuffer.clear();
        keyBuffer.putLong(0, key);
        try {
            int size = this.db.get(this.worldSections, this.readOptions, keyBuffer, scratch.asByteBuffer());
            return size == -1 ? null : scratch.subSize((long) size);
        } catch (RocksDBException failure) {
            throw new RuntimeException(failure);
        }
    }

    @Override
    public void setSectionData(long key, MemoryBuffer data) {
        // read-only: replays never write into the save
    }

    @Override
    public void setSectionDataBatch(StorageBackend.SectionBatch batch) {
        // read-only
    }

    @Override
    public void deleteSectionData(long key) {
        // read-only
    }

    @Override
    public UUID storeIdentity() {
        return this.identity;
    }

    @Override
    public void putIdMapping(int id, ByteBuffer data) {
        // read-only: new ids live in memory for this replay only
    }

    @Override
    public Int2ObjectOpenHashMap<byte[]> getIdMappingsData() {
        Int2ObjectOpenHashMap<byte[]> out = new Int2ObjectOpenHashMap<>();
        try (RocksIterator iterator = this.db.newIterator(this.idMappings)) {
            iterator.seekToFirst();
            while (iterator.isValid()) {
                byte[] k = iterator.key();
                int id = (k[0] & 255) << 24 | (k[1] & 255) << 16 | (k[2] & 255) << 8 | (k[3] & 255);
                out.put(id, iterator.value());
                iterator.next();
            }
        }
        return out;
    }

    @Override
    public void flush() {
        // nothing to flush
    }

    @Override
    public synchronized void close() {
        if (this.closed) {
            return;
        }
        this.closed = true;
        for (ColumnFamilyHandle handle : this.handles == null ? List.<ColumnFamilyHandle>of() : this.handles) {
            handle.close();
        }
        if (this.db != null) {
            this.db.close();
        }
        this.readOptions.close();
        this.dbOptions.close();
        this.familyOptions.close();
    }
}
