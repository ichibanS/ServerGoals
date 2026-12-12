package me.ichiban.servergoals.config;

import me.ichiban.servergoals.util.Durations;
import org.bukkit.configuration.file.FileConfiguration;
import org.slf4j.Logger;

import java.time.Duration;
import java.util.List;

public record Settings(boolean rotation, boolean randomOrder, int atOnce, Duration pause, List<String> rotationGoals,
        boolean bossbar, int bossbarRefreshTicks, boolean actionbar, boolean titles, String soundStart,
        String soundMilestone, String soundComplete, String soundFailed, boolean ignorePlacedBlocks,
        boolean ignoreSpawnerMobs, boolean ignoreCreative, Duration afkAfter, Duration autosave, int historySize,
        int offlineRewardDays) {

    public static Settings load(FileConfiguration c, Logger log) {
        return new Settings(c.getBoolean("rotation.enabled", true),
                "random".equalsIgnoreCase(c.getString("rotation.order", "sequential")),
                Math.max(1, c.getInt("rotation.at-once", 1)), duration(c, "rotation.pause", "30m", log, true),
                c.getStringList("rotation.goals"), c.getBoolean("display.bossbar", true),
                Math.max(1, c.getInt("display.bossbar-refresh-ticks", 20)),
                c.getBoolean("display.contribution-actionbar", true), c.getBoolean("display.titles", true),
                c.getString("display.sounds.start", ""), c.getString("display.sounds.milestone", ""),
                c.getString("display.sounds.complete", ""), c.getString("display.sounds.failed", ""),
                c.getBoolean("anti-abuse.ignore-placed-blocks", true),
                c.getBoolean("anti-abuse.ignore-spawner-mobs", true), c.getBoolean("anti-abuse.ignore-creative", true),
                Duration.ofMinutes(Math.max(1, c.getLong("anti-abuse.afk-minutes", 5))),
                duration(c, "storage.autosave", "5m", log, false),
                Math.max(0, Math.min(7, c.getInt("storage.history-size", 7))),
                Math.max(0, c.getInt("storage.offline-rewards-days", 60)));
    }

    private static Duration duration(FileConfiguration c, String path, String fallback, Logger log, boolean zeroOk) {
        String raw = c.getString(path, fallback);
        if (zeroOk && ("0".equals(raw) || "0s".equals(raw))) return Duration.ZERO;
        Duration d = Durations.parse(raw);
        if (d == null) {
            log.warn("{} '{}' is not a time like 30m or 2h, using {}", path, raw, fallback);
            d = Durations.parse(fallback);
        }
        return d;
    }
}
