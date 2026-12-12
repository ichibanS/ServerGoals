package me.ichiban.servergoals.track;

import io.papermc.paper.event.player.AsyncChatEvent;
import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.goal.ObjectiveType;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

// playtime goals only count a minute if the player wasnt afk
public final class AfkTracker implements Listener {

    private final ServerGoals plugin;
    private final Map<UUID, Long> lastActive = new ConcurrentHashMap<>();

    public AfkTracker(ServerGoals plugin) {
        this.plugin = plugin;
    }

    public void countMinute() {
        if (!plugin.getGoals().isTracking(ObjectiveType.PLAYTIME_MINUTES)) return;
        long now = System.currentTimeMillis();
        long afk = plugin.getSettings().afkAfter().toMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Long last = lastActive.get(player.getUniqueId());
            if (last != null && now - last < afk) {
                plugin.getGoals().progress(player, ObjectiveType.PLAYTIME_MINUTES, goal -> true, 1);
            }
        }
    }

    public void markActive(Player player) {
        lastActive.put(player.getUniqueId(), System.currentTimeMillis());
    }

    // only when they move to another block, not every small head turn
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (event.hasChangedBlock()) markActive(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        markActive(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        markActive(event.getPlayer());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        markActive(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        lastActive.remove(event.getPlayer().getUniqueId());
    }
}
