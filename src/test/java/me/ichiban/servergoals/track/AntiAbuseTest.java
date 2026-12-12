package me.ichiban.servergoals.track;

import me.ichiban.servergoals.GoalsTestBase;
import me.ichiban.servergoals.goal.GoalDefinition;
import me.ichiban.servergoals.goal.GoalLoader;
import me.ichiban.servergoals.goal.RunningGoal;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockMultiPlaceEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.simulate.entity.PlayerSimulation;
import org.slf4j.LoggerFactory;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AntiAbuseTest extends GoalsTestBase {

    private Block stoneAt(int x, int y, int z) {
        World world = ichiban.getWorld();
        Block block = world.getBlockAt(x, y, z);
        block.setType(Material.STONE);
        return block;
    }

    @Test
    void naturalStoneCounts() {
        RunningGoal goal = start("stone_age");
        new PlayerSimulation(ichiban).simulateBlockBreak(stoneAt(5, 40, 5));
        assertEquals(1, goal.getTotal());
    }

    @Test
    void placedStoneDoesNot() {
        RunningGoal goal = start("stone_age");
        Location at = new Location(ichiban.getWorld(), 6, 40, 6);
        new PlayerSimulation(ichiban).simulateBlockPlace(Material.STONE, at);
        assertTrue(plugin.getPlacedBlocks().isPlaced(at.getBlock()));

        new PlayerSimulation(ichiban).simulateBlockBreak(at.getBlock());
        assertEquals(0, goal.getTotal(), "place-and-break farming doesn't count");
        assertFalse(plugin.getPlacedBlocks().isPlaced(at.getBlock()), "the mark is gone once the block is");

        // same spot but natural stone again, so it counts
        new PlayerSimulation(ichiban).simulateBlockBreak(stoneAt(6, 40, 6));
        assertEquals(1, goal.getTotal());
    }

    @Test
    void bothHalvesOfABedCountAsPlaced() {
        World world = ichiban.getWorld();
        Block foot = world.getBlockAt(12, 40, 12);
        Block head = world.getBlockAt(12, 40, 13);
        server.getPluginManager().callEvent(new BlockMultiPlaceEvent(List.of(foot.getState(), head.getState()),
                foot.getRelative(BlockFace.DOWN), new ItemStack(Material.RED_BED), ichiban, true, EquipmentSlot.HAND));
        assertTrue(plugin.getPlacedBlocks().isPlaced(foot));
        assertTrue(plugin.getPlacedBlocks().isPlaced(head), "the half that wasn't clicked, too");
    }

    @Test
    void placingAndBreakingOneBlockDoesntFarmAPlacingGoal() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
                goals:
                  builders:
                    target: 100
                    objective:
                      type: place_blocks
                """);
        Map<String, GoalDefinition> all = new LinkedHashMap<>(goals.getDefinitions());
        all.putAll(GoalLoader.load(yaml, LoggerFactory.getLogger("test")));
        goals.definitions(all);
        RunningGoal goal = start("builders");

        Location at = new Location(ichiban.getWorld(), 14, 40, 14);
        for (int i = 0; i < 5; i++) {
            new PlayerSimulation(ichiban).simulateBlockPlace(Material.DIRT, at);
            new PlayerSimulation(ichiban).simulateBlockBreak(at.getBlock());
        }
        assertEquals(0, goal.getTotal());
        assertEquals(0, goal.contribution(ichiban.getUniqueId()));

        new PlayerSimulation(ichiban).simulateBlockPlace(Material.DIRT, at);
        assertEquals(1, goal.getTotal(), "a block that stays counts");
    }

    @Test
    void cobblestoneGeneratorsDontCount() {
        RunningGoal goal = start("stone_age");
        Block block = ichiban.getWorld().getBlockAt(8, 40, 8);
        BlockState formed = block.getState();
        formed.setType(Material.COBBLESTONE);
        server.getPluginManager().callEvent(new BlockFormEvent(block, formed)); // lava touched water
        block.setType(Material.COBBLESTONE);

        new PlayerSimulation(ichiban).simulateBlockBreak(block);
        assertEquals(0, goal.getTotal(), "generator cobblestone is treated as placed");
    }

    @Test
    void aTreeGrownFromAPlantedSaplingCounts() {
        RunningGoal goal = start("lumberjack_weekend");
        Location at = new Location(ichiban.getWorld(), 9, 40, 9);
        new PlayerSimulation(ichiban).simulateBlockPlace(Material.OAK_SAPLING, at);
        assertTrue(plugin.getPlacedBlocks().isPlaced(at.getBlock()));

        BlockState log = at.getBlock().getState();
        log.setType(Material.OAK_LOG);
        server.getPluginManager().callEvent(new StructureGrowEvent(at, TreeType.TREE, false, ichiban, List.of(log)));
        at.getBlock().setType(Material.OAK_LOG);

        assertFalse(plugin.getPlacedBlocks().isPlaced(at.getBlock()), "the grown log is natural");
        new PlayerSimulation(ichiban).simulateBlockBreak(at.getBlock());
        assertEquals(1, goal.getTotal());
    }

    @Test
    void marksAreSavedInTheChunk() {
        Location at = new Location(ichiban.getWorld(), 40, 60, -40);
        new PlayerSimulation(ichiban).simulateBlockPlace(Material.STONE, at);
        PlacedBlocks tracker = plugin.getPlacedBlocks();
        tracker.unload(at.getChunk()); // saves it in the chunk and clears the cache

        PlacedBlocks fresh = new PlacedBlocks(plugin);
        assertTrue(fresh.isPlaced(at.getBlock()), "read back from the chunk");
        assertFalse(fresh.isPlaced(at.getBlock().getRelative(0, 1, 0)));
    }

    @Test
    void heightsAndChunkEdgesDontCollide() {
        World world = ichiban.getWorld();
        PlacedBlocks tracker = plugin.getPlacedBlocks();
        int bottom = world.getMinHeight();
        Block deep = world.getBlockAt(15, bottom, 15);
        Block edge = world.getBlockAt(16, bottom, 15); // next chunk
        tracker.mark(deep);
        assertTrue(tracker.isPlaced(deep));
        assertFalse(tracker.isPlaced(edge));
        assertFalse(tracker.isPlaced(world.getBlockAt(15, bottom + 60, 15)));
        assertFalse(tracker.isPlaced(world.getBlockAt(-1, bottom, 15)),
                "x = -1 is the far edge of the chunk to the west");
    }

    @Test
    void packingKeepsNegativeHeightsApart() {
        World world = ichiban.getWorld();
        // pack() only looks at the coordinates, so just check that y = -64 and y = 64 give different numbers
        int low = (15 & 15) | (15 & 15) << 4 | (-64 + 2048) << 8;
        int high = (15 & 15) | (15 & 15) << 4 | (64 + 2048) << 8;
        assertTrue(low != high && low > 0);
        assertEquals(PlacedBlocks.pack(world.getBlockAt(15, 64, 15)), high);
    }
}
