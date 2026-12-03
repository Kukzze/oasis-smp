package net.voidsmp.jobs;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * Remembers blocks that players placed (or that formed from fluids or fell), so breaking them pays nothing.
 * Positions are kept per chunk in memory and stored in the chunk's persistent data when it unloads or saves.
 */
final class PlacedBlocks {

    private record ChunkId(World world, int x, int z) {}

    private static final class Entry {
        final Set<Long> positions;
        boolean dirty;

        Entry(Set<Long> positions) {
            this.positions = positions;
        }
    }

    private final NamespacedKey key;
    private final Map<ChunkId, Entry> cache = new HashMap<>();

    PlacedBlocks(NamespacedKey key) {
        this.key = key;
    }

    private static long pack(Block b) {
        return ((long) (b.getY() + 4096) << 8) | ((b.getX() & 15L) << 4) | (b.getZ() & 15L);
    }

    private Entry entry(Chunk chunk) {
        ChunkId id = new ChunkId(chunk.getWorld(), chunk.getX(), chunk.getZ());
        Entry e = cache.get(id);
        if (e == null) {
            Set<Long> set = new HashSet<>();
            long[] stored = chunk.getPersistentDataContainer().get(key, PersistentDataType.LONG_ARRAY);
            if (stored != null) for (long l : stored) set.add(l);
            e = new Entry(set);
            cache.put(id, e);
        }
        return e;
    }

    boolean isPlaced(Block b) {
        return entry(b.getChunk()).positions.contains(pack(b));
    }

    void mark(Block b) {
        Entry e = entry(b.getChunk());
        if (e.positions.add(pack(b))) e.dirty = true;
    }

    /** Removes the mark and returns whether the block was marked. */
    boolean unmark(Block b) {
        Entry e = entry(b.getChunk());
        boolean had = e.positions.remove(pack(b));
        if (had) e.dirty = true;
        return had;
    }

    private void write(Chunk chunk, Entry e) {
        PersistentDataContainer pdc = chunk.getPersistentDataContainer();
        if (e.positions.isEmpty()) pdc.remove(key);
        else pdc.set(key, PersistentDataType.LONG_ARRAY, e.positions.stream().mapToLong(Long::longValue).toArray());
        e.dirty = false;
    }

    /** Called when a chunk unloads: store it and drop it from memory. */
    void unload(Chunk chunk) {
        Entry e = cache.remove(new ChunkId(chunk.getWorld(), chunk.getX(), chunk.getZ()));
        if (e != null && e.dirty) write(chunk, e);
    }

    /** Stores every changed chunk that is still loaded and forgets chunks that are no longer loaded. */
    void flush() {
        Iterator<Map.Entry<ChunkId, Entry>> it = cache.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<ChunkId, Entry> m = it.next();
            ChunkId id = m.getKey();
            if (!id.world().isChunkLoaded(id.x(), id.z())) {
                it.remove();
                continue;
            }
            if (m.getValue().dirty) write(id.world().getChunkAt(id.x(), id.z()), m.getValue());
        }
    }
}
