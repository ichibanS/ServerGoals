package me.ichiban.servergoals.goal;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Material;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

public record GoalDefinition(String id, String name, List<String> description, Material icon, ObjectiveType type,
        Targets targets, long target, Duration duration, Set<String> worlds, BossBar.Color barColor,
        BossBar.Overlay barStyle, List<Milestone> milestones, Rewards rewards, Map<Integer, List<String>> topRewards) {

    public record Milestone(int percent, long minContribution, List<String> actions) {
    }

    public record Rewards(long minContribution, List<String> actions) {
    }

    public boolean countsIn(String world) {
        return worlds.isEmpty() || worlds.contains(world);
    }
}
