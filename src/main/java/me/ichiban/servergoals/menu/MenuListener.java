package me.ichiban.servergoals.menu;

import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.goal.RunningGoal;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;

public final class MenuListener implements Listener {

    private final ServerGoals plugin;

    public MenuListener(ServerGoals plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        GoalsMenu menu = GoalsMenu.openFor(event.getView());
        if (menu == null) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;

        int slot = event.getRawSlot(); // the players own slots come after the menu, so they never match anything
        if (menu.getKind() == GoalsMenu.Kind.MAIN) {
            String id = menu.goalAt(slot);
            RunningGoal goal = id == null ? null : plugin.getGoals().running(id);
            if (goal != null) later(() -> GoalsMenu.openTop(plugin, player, goal));
        } else if (slot == GoalsMenu.BACK_SLOT) {
            later(() -> GoalsMenu.openMain(plugin, player));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (GoalsMenu.openFor(event.getView()) != null) event.setCancelled(true);
    }

    // some plugins uncancel clicks, then players could steal the icons
    @EventHandler(priority = EventPriority.HIGHEST)
    public void keepClickCancelled(InventoryClickEvent event) {
        if (GoalsMenu.openFor(event.getView()) != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void keepDragCancelled(InventoryDragEvent event) {
        if (GoalsMenu.openFor(event.getView()) != null) event.setCancelled(true);
    }

    // opening another inventory inside the click event breaks stuff, so do it next tick
    private void later(Runnable task) {
        plugin.getServer().getScheduler().runTask(plugin, task);
    }
}
