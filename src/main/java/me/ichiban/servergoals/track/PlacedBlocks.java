package me.ichiban.servergoals.track;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

// remembers which blocks players placed, so you cant farm by placing and breaking the same one
// saved inside the chunk itself (1 int per block), so no database, and chunks where nobody built cost nothing
public final class PlacedBlocks {

    private record ChunkId(UUID world, int x, int z) {
    }

    private final NamespacedKey key;
    private final Map<ChunkId, Set<Integer>> cache = new HashMap<>();
    private final Set<ChunkId> dirty = new HashSet<>();

    public PlacedBlocks(Plugin plugin) {
        this.key = new NamespacedKey(plugin, "placed");
    }

    public boolean isPlaced(Block block) {
        return blocks(block).contains(pack(block));
    }

    public void mark(Block block) {
        if (blocks(block).add(pack(block))) dirty.add(id(block));
    }

    public void unmark(Block block) {
        Set<Integer> set = blocks(block);
        if (!set.isEmpty() && set.remove(pack(block))) dirty.add(id(block));
    }

    public void unload(Chunk chunk) {
        ChunkId id = new ChunkId(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
        if (dirty.remove(id)) write(chunk.getPersistentDataContainer(), cache.get(id));
        cache.remove(id);
    }

    public void flush() {
        Iterator<ChunkId> it = dirty.iterator();
        while (it.hasNext()) {
            ChunkId id = it.next();
            World world = Bukkit.getWorld(id.world());
            if (world != null && world.isChunkLoaded(id.x(), id.z())) {
                write(world.getChunkAt(id.x(), id.z()).getPersistentDataContainer(), cache.get(id));
            }
            it.remove();
        }
    }

    // reads the chunk once and keeps it until it unloads
    // empty ones too, so mining in the wild doesnt read the chunk on every block
    private Set<Integer> blocks(Block block) {
        ChunkId id = id(block);
        Set<Integer> set = cache.get(id);
        if (set == null) {
            set = new HashSet<>();
            int[] stored = block.getChunk().getPersistentDataContainer().get(key, PersistentDataType.INTEGER_ARRAY);
            if (stored != null) for (int packed : stored)
                set.add(packed);
            cache.put(id, set);
        }
        return set;
    }

    private void write(PersistentDataContainer pdc, Set<Integer> set) {
        if (set == null || set.isEmpty()) {
            pdc.remove(key);
            return;
        }
        int[] array = new int[set.size()];
        int i = 0;
        for (int packed : set)
            array[i++] = packed;
        pdc.set(key, PersistentDataType.INTEGER_ARRAY, array);
    }

    private static ChunkId id(Block block) {
        return new ChunkId(block.getWorld().getUID(), block.getX() >> 4, block.getZ() >> 4);
    }

    // x and z in the chunk (4 bits each), y is moved up so negative heights fit
    static int pack(Block block) {
        return (block.getX() & 15) | (block.getZ() & 15) << 4 | (block.getY() + 2048) << 8;
    }
}
