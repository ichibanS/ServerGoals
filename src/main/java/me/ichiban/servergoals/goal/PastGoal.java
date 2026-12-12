package me.ichiban.servergoals.goal;

import org.bukkit.Material;

import java.time.Instant;
import java.util.List;

public record PastGoal(String goalId, String name, Material icon, ObjectiveType type, boolean completed, long total,
        long target, List<String> top, Instant ended) {
}
