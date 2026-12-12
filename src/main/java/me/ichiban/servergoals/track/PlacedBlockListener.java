package me.ichiban.servergoals.track;

import me.ichiban.servergoals.ServerGoals;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.FallingBlock;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.event.world.WorldSaveEvent;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

// the mark moves with pistons and falling sand, or you could push a block once and farm it again
public final class PlacedBlockListener implements Listener {

    // what you get from lava and water
    private static final Set<Material> GENERATED = EnumSet.of(Material.COBBLESTONE, Material.STONE, Material.BASALT,
            Material.OBSIDIAN);

    private final ServerGoals plugin;
    private final PlacedBlocks placed;
    private final NamespacedKey fallingKey;

    public PlacedBlockListener(ServerGoals plugin, PlacedBlocks placed) {
        this.plugin = plugin;
        this.placed = placed;
        this.fallingKey = new NamespacedKey(plugin, "placed-falling");
    }

    // always registered even if anti-abuse.ignore-placed-blocks is off, so you can turn it on with a reload
    private boolean tracking() {
        return plugin.getSettings().ignorePlacedBlocks();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (!tracking()) return;
        // a bed is 1 placement but 2 blocks, so mark both or the other half counts when you break it
        if (event instanceof BlockMultiPlaceEvent multi) {
            multi.getReplacedBlockStates().forEach(state -> placed.mark(state.getBlock()));
        } else {
            placed.mark(event.getBlockPlaced());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        move(event.getBlocks(), facing(event.getBlock()));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        move(event.getBlocks(), facing(event.getBlock()).getOppositeFace());
    }

    // sand, gravel, anvils and so on keep the mark while they fall
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFall(EntityChangeBlockEvent event) {
        if (!(event.getEntity() instanceof FallingBlock falling)) return;
        Block block = event.getBlock();
        if (event.getTo().isAir()) {
            if (placed.isPlaced(block)) {
                placed.unmark(block);
                falling.getPersistentDataContainer().set(fallingKey, PersistentDataType.BYTE, (byte) 1);
            }
        } else if (falling.getPersistentDataContainer().has(fallingKey, PersistentDataType.BYTE)) {
            placed.mark(block);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onExplode(EntityExplodeEvent event) {
        event.blockList().forEach(placed::unmark);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().forEach(placed::unmark);
    }

    // generators make the same block in the same spot forever, so those count as placed
    // or you could farm any mining goal with a cobble generator
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onForm(BlockFormEvent event) {
        if (tracking() && GENERATED.contains(event.getNewState().getType())) placed.mark(event.getBlock());
    }

    // if you plant a sapling, mushroom or chorus flower, what grows out of it counts as natural
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGrow(StructureGrowEvent event) {
        placed.unmark(event.getLocation().getBlock());
        for (BlockState state : event.getBlocks())
            placed.unmark(state.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        placed.unmark(event.getBlock());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        placed.unload(event.getChunk());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldSave(WorldSaveEvent event) {
        placed.flush();
    }

    private void move(List<Block> blocks, BlockFace direction) {
        List<Block> moving = new ArrayList<>();
        for (Block block : blocks) {
            if (placed.isPlaced(block)) moving.add(block);
        }
        moving.forEach(placed::unmark);
        moving.forEach(block -> placed.mark(block.getRelative(direction)));
    }

    private static BlockFace facing(Block piston) {
        return piston.getBlockData() instanceof Directional d ? d.getFacing() : BlockFace.UP;
    }
}
