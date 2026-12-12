package me.ichiban.servergoals.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.display.GoalText;
import me.ichiban.servergoals.goal.RunningGoal;
import me.ichiban.servergoals.util.Durations;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.time.Duration;
import java.util.List;

// %servergoals_running%                 how many goals are running
// %servergoals_next_in%                 how long until the next goal starts
// %servergoals_<goal>_<field>%          goal = current (the first one running), 1, 2 and so on, or the goal id
//   fields: name, progress, target, percent, time_left, bar, verb,
//           contribution, rank (for the player), progress_raw, target_raw
//
// like %servergoals_current_percent% or %servergoals_stone_age_contribution%
public final class PlaceholderHook extends PlaceholderExpansion {

    private static final List<String> FIELDS = List.of("progress_raw", "target_raw", "contribution", "time_left",
            "progress", "percent", "target", "name", "rank", "verb", "bar");
    // PlaceholderAPI only takes normal text, so the colors have to be section codes
    // hex uses the repeated x form because thats what scoreboard and hologram plugins understand
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.builder()
            .character(LegacyComponentSerializer.SECTION_CHAR).hexColors().useUnusualXRepeatedCharacterHexFormat()
            .build();

    private final ServerGoals plugin;

    public PlaceholderHook(ServerGoals plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() { return "servergoals"; }

    @Override
    public @NotNull String getAuthor() { return "Ichiban"; }

    @Override
    public @NotNull String getVersion() { return plugin.getPluginMeta().getVersion(); }

    @Override
    public boolean persist() {
        return true; // stay after /papi reload
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (params.equals("running")) return String.valueOf(plugin.getGoals().running().size());
        if (params.equals("next_in")) {
            return plugin.getGoals().nextStart()
                    .map(at -> Durations.format(Duration.between(plugin.getGoals().now(), at))).orElse("");
        }
        for (String field : FIELDS) {
            if (!params.endsWith("_" + field)) continue;
            RunningGoal goal = find(params.substring(0, params.length() - field.length() - 1));
            if (goal == null) return "";
            return value(goal, field, player);
        }
        return null; // not ours, PlaceholderAPI leaves it how it was typed
    }

    private RunningGoal find(String slot) {
        List<RunningGoal> running = plugin.getGoals().running();
        if (slot.equals("current")) return running.isEmpty() ? null : running.get(0);
        try {
            int index = Integer.parseInt(slot) - 1;
            return index >= 0 && index < running.size() ? running.get(index) : null;
        } catch (NumberFormatException e) {
            return plugin.getGoals().running(slot);
        }
    }

    private String value(RunningGoal goal, String field, OfflinePlayer player) {
        return switch (field) {
            case "name" -> legacy(GoalText.name(plugin.getMessages(), goal.getDefinition()));
            case "progress" -> GoalText.number(goal.getTotal());
            case "progress_raw" -> String.valueOf(goal.getTotal());
            case "target" -> GoalText.number(goal.getTarget());
            case "target_raw" -> String.valueOf(goal.getTarget());
            case "percent" -> String.valueOf(goal.getPercent());
            case "time_left" -> GoalText.timeLeft(goal, plugin.getGoals().now());
            case "bar" -> legacy(GoalText.bar(plugin.getMessages(), goal.getProgress()));
            case "verb" -> GoalText.verb(plugin.getMessages(), goal.getDefinition());
            case "contribution" -> player == null ? "0" : GoalText.number(goal.contribution(player.getUniqueId()));
            case "rank" -> {
                int rank = player == null ? 0 : goal.rank(player.getUniqueId());
                yield rank > 0 ? String.valueOf(rank) : "-";
            }
            default -> "";
        };
    }

    private static String legacy(Component component) {
        return LEGACY.serialize(component);
    }
}
