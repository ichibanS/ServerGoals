package me.ichiban.servergoals.display;

import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.goal.RunningGoal;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

// "+12 mined · Stone Age · you: 340" above the hotbar
// shows twice a second max, so mining fast doesnt spam it
public final class ActionBarCounter {

    private record Pending(RunningGoal goal, long amount) {
    }

    private final ServerGoals plugin;
    private final Map<UUID, Pending> pending = new HashMap<>();

    public ActionBarCounter(ServerGoals plugin) {
        this.plugin = plugin;
    }

    public void add(Player player, RunningGoal goal, long amount) {
        if (!plugin.getSettings().actionbar()) return;
        pending.merge(player.getUniqueId(), new Pending(goal, amount),
                (old, now) -> old.goal() == now.goal() ? new Pending(now.goal(), old.amount() + now.amount()) : now);
    }

    public void flush() {
        Iterator<Map.Entry<UUID, Pending>> it = pending.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Pending> entry = it.next();
            it.remove();
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player == null) continue;
            RunningGoal goal = entry.getValue().goal();
            player.sendActionBar(plugin.getMessages().get("actionbar", TagResolver.resolver(
                    GoalText.tags(plugin.getMessages(), goal, plugin.getGoals().now()),
                    Placeholder.unparsed("amount", GoalText.number(entry.getValue().amount())),
                    Placeholder.unparsed("contribution", GoalText.number(goal.contribution(player.getUniqueId()))))));
        }
    }

    public void forget(UUID player) {
        pending.remove(player);
    }
}
