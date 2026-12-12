package me.ichiban.servergoals.display;

import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.goal.RunningGoal;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// one bossbar per goal, if a player hides them its saved on the player so it stays after a restart without a database
public final class BossBars {

    private final ServerGoals plugin;
    private final NamespacedKey hiddenKey;
    private final Map<String, BossBar> bars = new ConcurrentHashMap<>();

    public BossBars(ServerGoals plugin) {
        this.plugin = plugin;
        this.hiddenKey = new NamespacedKey(plugin, "bossbar-hidden");
    }

    public void add(RunningGoal goal) {
        if (!plugin.getSettings().bossbar() || bars.containsKey(goal.getId())) return;
        BossBar bar = BossBar.bossBar(text(goal), goal.getProgress(), goal.getDefinition().barColor(),
                goal.getDefinition().barStyle());
        bars.put(goal.getId(), bar);
        for (Player player : Bukkit.getOnlinePlayers())
            if (!isHidden(player)) player.showBossBar(bar);
    }

    public void remove(RunningGoal goal) {
        BossBar bar = bars.remove(goal.getId());
        if (bar != null) for (Player player : Bukkit.getOnlinePlayers())
            player.hideBossBar(bar);
    }

    public void refresh() {
        if (!plugin.getSettings().bossbar()) {
            clear();
            return;
        }
        for (RunningGoal goal : plugin.getGoals().running()) {
            BossBar bar = bars.get(goal.getId());
            if (bar == null) {
                add(goal);
                continue;
            }
            bar.name(text(goal));
            bar.progress(goal.getProgress());
            bar.color(goal.getDefinition().barColor());
            bar.overlay(goal.getDefinition().barStyle());
        }
    }

    public void join(Player player) {
        if (isHidden(player)) return;
        bars.values().forEach(player::showBossBar);
    }

    public boolean isHidden(Player player) {
        return player.getPersistentDataContainer().has(hiddenKey, PersistentDataType.BYTE);
    }

    public boolean toggle(Player player) {
        if (isHidden(player)) {
            player.getPersistentDataContainer().remove(hiddenKey);
            bars.values().forEach(player::showBossBar);
            return false;
        }
        player.getPersistentDataContainer().set(hiddenKey, PersistentDataType.BYTE, (byte) 1);
        bars.values().forEach(player::hideBossBar);
        return true;
    }

    public void clear() {
        for (BossBar bar : bars.values())
            for (Player player : Bukkit.getOnlinePlayers())
                player.hideBossBar(bar);
        bars.clear();
    }

    public int size() {
        return bars.size();
    }

    private Component text(RunningGoal goal) {
        return plugin.getMessages().get("bossbar", GoalText.tags(plugin.getMessages(), goal, plugin.getGoals().now()));
    }
}
