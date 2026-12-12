package me.ichiban.servergoals.display;

import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.config.Messages;
import me.ichiban.servergoals.config.Settings;
import me.ichiban.servergoals.goal.RunningGoal;
import me.ichiban.servergoals.util.Sounds;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;

public final class Announcer {

    private final ServerGoals plugin;

    public Announcer(ServerGoals plugin) {
        this.plugin = plugin;
    }

    public void started(RunningGoal goal) {
        TagResolver tags = GoalText.tags(messages(), goal, plugin.getGoals().now());
        broadcast("broadcast.started", tags);
        title("titles.started", tags);
        sound(settings().soundStart());
    }

    public void milestone(RunningGoal goal, int percent) {
        TagResolver tags = TagResolver.resolver(GoalText.tags(messages(), goal, plugin.getGoals().now()),
                Placeholder.unparsed("percent", String.valueOf(percent)));
        broadcast("broadcast.milestone", tags);
        title("titles.milestone", tags);
        sound(settings().soundMilestone());
    }

    public void completed(RunningGoal goal, List<String> top) {
        TagResolver tags = TagResolver.resolver(GoalText.tags(messages(), goal, plugin.getGoals().now()),
                Placeholder.unparsed("top", top.isEmpty() ? "-" : String.join(", ", top)));
        broadcast("broadcast.completed", tags);
        title("titles.completed", tags);
        sound(settings().soundComplete());
    }

    public void failed(RunningGoal goal) {
        broadcast("broadcast.failed", GoalText.tags(messages(), goal, plugin.getGoals().now()));
        sound(settings().soundFailed());
    }

    private void broadcast(String key, TagResolver tags) {
        for (Component line : messages().lines(key, tags))
            everyone(line);
    }

    public static void everyone(Component message) {
        for (Player player : Bukkit.getOnlinePlayers())
            player.sendMessage(message);
        Bukkit.getConsoleSender().sendMessage(message);
    }

    private void title(String key, TagResolver tags) {
        if (!settings().titles()) return;
        List<Component> lines = messages().lines(key, tags);
        if (lines.isEmpty()) return;
        Title title = Title.title(lines.get(0), lines.size() > 1 ? lines.get(1) : Component.empty(),
                Title.Times.times(Duration.ofMillis(400), Duration.ofMillis(2800), Duration.ofMillis(800)));
        for (Player player : Bukkit.getOnlinePlayers())
            player.showTitle(title);
    }

    private void sound(String spec) {
        for (Player player : Bukkit.getOnlinePlayers())
            Sounds.play(player, spec);
    }

    private Messages messages() {
        return plugin.getMessages();
    }

    private Settings settings() {
        return plugin.getSettings();
    }
}
