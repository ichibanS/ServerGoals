package me.ichiban.servergoals.goal;

import me.ichiban.servergoals.util.Durations;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.slf4j.Logger;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

// a broken goal gets skipped, a typo in one target only gives a warning
public final class GoalLoader {

    private GoalLoader() {
    }

    public static Map<String, GoalDefinition> load(YamlConfiguration file, Logger log) {
        Map<String, GoalDefinition> goals = new LinkedHashMap<>();
        ConfigurationSection root = file.getConfigurationSection("goals");
        if (root == null) {
            log.warn("goals.yml has no 'goals:' section, no goals loaded");
            return goals;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            String where = "goals.yml, goal '" + id + "': ";
            try {
                GoalDefinition goal = read(id, s, msg -> log.warn(where + msg));
                if (goal != null) goals.put(id, goal);
            } catch (RuntimeException e) {
                log.warn("{}skipped ({})", where, e.getMessage());
            }
        }
        return goals;
    }

    private static GoalDefinition read(String id, ConfigurationSection s, Consumer<String> warn) {
        ObjectiveType type = ObjectiveType.fromKey(s.getString("objective.type"));
        if (type == null) {
            warn.accept("skipped, objective.type '" + s.getString("objective.type") + "' isn't a known type");
            return null;
        }
        long target = s.getLong("target", 0);
        if (target <= 0) {
            warn.accept("skipped, target must be a number above 0");
            return null;
        }
        Duration duration = Durations.parse(s.getString("duration", "1d"));
        if (duration == null) {
            warn.accept("duration '" + s.getString("duration") + "' isn't a time like 2d or 12h. Using 1d.");
            duration = Duration.ofDays(1);
        }

        Material icon = Material.matchMaterial(s.getString("icon", "NETHER_STAR"));
        if (icon == null || !icon.isItem() || icon.isAir()) {
            warn.accept("icon '" + s.getString("icon") + "' isn't an item. Using NETHER_STAR.");
            icon = Material.NETHER_STAR;
        }

        Targets targets = Targets.parse(type, s.getStringList("objective.targets"), warn);

        Set<String> worlds = new HashSet<>(s.getStringList("worlds"));

        BossBar.Color color = enumOr(BossBar.Color.class, s.getString("bossbar.color"), BossBar.Color.BLUE,
                "bossbar.color", warn);
        BossBar.Overlay style = enumOr(BossBar.Overlay.class, s.getString("bossbar.style"), BossBar.Overlay.NOTCHED_10,
                "bossbar.style", warn);

        List<GoalDefinition.Milestone> milestones = new ArrayList<>();
        ConfigurationSection ms = s.getConfigurationSection("milestones");
        if (ms != null) {
            for (String key : ms.getKeys(false)) {
                int percent;
                try {
                    percent = Integer.parseInt(key.replace("%", "").trim());
                } catch (NumberFormatException e) {
                    warn.accept("milestone '" + key + "' must be a percentage like 50");
                    continue;
                }
                if (percent <= 0 || percent >= 100) {
                    warn.accept("milestone " + key + " must be between 1 and 99 (100 is the completion rewards)");
                    continue;
                }
                milestones.add(
                        new GoalDefinition.Milestone(percent, Math.max(1, ms.getLong(key + ".min-contribution", 1)),
                                List.copyOf(ms.getStringList(key + ".rewards"))));
            }
        }
        milestones.sort(Comparator.comparingInt(GoalDefinition.Milestone::percent));

        GoalDefinition.Rewards rewards = new GoalDefinition.Rewards(
                Math.max(1, s.getLong("rewards.min-contribution", 1)), List.copyOf(s.getStringList("rewards.actions")));

        Map<Integer, List<String>> top = new TreeMap<>();
        ConfigurationSection ts = s.getConfigurationSection("top-rewards");
        if (ts != null) {
            for (String key : ts.getKeys(false)) {
                try {
                    int rank = Integer.parseInt(key.trim());
                    if (rank >= 1) top.put(rank, List.copyOf(ts.getStringList(key)));
                } catch (NumberFormatException e) {
                    warn.accept("top-rewards '" + key + "' must be a rank like 1, 2 or 3");
                }
            }
        }

        return new GoalDefinition(id, s.getString("name", id), List.copyOf(s.getStringList("description")), icon, type,
                targets, target, duration, Set.copyOf(worlds), color, style, List.copyOf(milestones), rewards,
                Map.copyOf(top));
    }

    private static <E extends Enum<E>> E enumOr(Class<E> type, String raw, E fallback, String path,
            Consumer<String> warn) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Enum.valueOf(type, raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            warn.accept(path + " '" + raw + "' isn't valid. Using " + fallback.name() + ".");
            return fallback;
        }
    }
}
