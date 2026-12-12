package me.ichiban.servergoals.menu;

import me.ichiban.servergoals.GoalsTestBase;
import org.bukkit.Material;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.simulate.entity.PlayerSimulation;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoalsMenuTest extends GoalsTestBase {

    private Inventory top() {
        return ichiban.getOpenInventory().getTopInventory();
    }

    @Test
    void mainMenuShowsTheRunningGoal() {
        start("stone_age");
        mineStone(ichiban, 12);
        GoalsMenu.openMain(plugin, ichiban);

        assertInstanceOf(GoalsMenu.class, top().getHolder());
        assertEquals(45, top().getSize());
        assertEquals(Material.STONE_PICKAXE, top().getItem(22).getType(), "one goal sits in the middle");
    }

    @Test
    void emptyMenuSaysWhenTheNextGoalStarts() {
        GoalsMenu.openMain(plugin, ichiban);
        assertEquals(Material.CLOCK, top().getItem(22).getType());
    }

    @Test
    void anotherPluginCantUncancelAClickInTheMenu() {
        start("stone_age");
        GoalsMenu.openMain(plugin, ichiban);
        server.getPluginManager().registerEvents(new Uncancel(), plugin);

        InventoryClickEvent click = new PlayerSimulation(ichiban).simulateInventoryClick(ichiban.getOpenInventory(),
                ClickType.LEFT, 4);
        assertTrue(click.isCancelled());
    }

    // acts like another plugin that uncancels every click
    public static final class Uncancel implements Listener {
        @EventHandler(priority = EventPriority.HIGH)
        public void onClick(InventoryClickEvent event) {
            event.setCancelled(false);
        }
    }

    @Test
    void menusAreReadOnlyAndAGoalOpensItsTopHelpers() {
        start("stone_age");
        mineStone(sayf, 30);
        mineStone(ichiban, 12);
        GoalsMenu.openMain(plugin, ichiban);

        InventoryClickEvent click = new PlayerSimulation(ichiban).simulateInventoryClick(ichiban.getOpenInventory(),
                ClickType.LEFT, 22);
        assertTrue(click.isCancelled());
        server.getScheduler().performOneTick();

        GoalsMenu menu = (GoalsMenu) top().getHolder();
        assertEquals(GoalsMenu.Kind.TOP, menu.getKind());
        assertEquals(Material.PLAYER_HEAD, top().getItem(20).getType(), "#1");
        assertEquals(Material.PLAYER_HEAD, top().getItem(21).getType(), "#2");
        assertTrue(top().getItem(22).getType() != Material.PLAYER_HEAD, "only two helpers so far");

        new PlayerSimulation(ichiban).simulateInventoryClick(ichiban.getOpenInventory(), ClickType.LEFT,
                GoalsMenu.BACK_SLOT);
        server.getScheduler().performOneTick();
        assertEquals(GoalsMenu.Kind.MAIN, ((GoalsMenu) top().getHolder()).getKind());
    }

    @Test
    void goalsAreCentered() {
        assertArrayEquals(new int[]{22}, GoalsMenu.centered(18, 1));
        assertArrayEquals(new int[]{21, 23}, GoalsMenu.centered(18, 2));
        assertArrayEquals(new int[]{21, 22, 23}, GoalsMenu.centered(18, 3));
        assertArrayEquals(new int[]{19, 21, 23, 25}, GoalsMenu.centered(18, 4));
        assertArrayEquals(new int[]{37, 38, 39, 40, 41, 42, 43}, GoalsMenu.centered(36, 7));
    }
}
