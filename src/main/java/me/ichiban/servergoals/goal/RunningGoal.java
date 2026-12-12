package me.ichiban.servergoals.goal;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

// changed on the main thread, but PlaceholderAPI can read it from any
public final class RunningGoal {

    private volatile GoalDefinition definition;
    private final Instant started;
    private final Instant ends;
    private final AtomicLong total = new AtomicLong();
    private final Map<UUID, Long> contributions = new ConcurrentHashMap<>();
    private final Map<UUID, String> names = new ConcurrentHashMap<>();
    private final Set<Integer> reached = ConcurrentHashMap.newKeySet();

    private volatile List<Map.Entry<UUID, Long>> ranking = List.of();
    private volatile long rankedAt;
    private volatile boolean rankingDirty = true;

    public RunningGoal(GoalDefinition definition, Instant started, Instant ends) {
        this.definition = definition;
        this.started = started;
        this.ends = ends;
    }

    public GoalDefinition getDefinition() { return definition; }

    void setDefinition(GoalDefinition definition) { this.definition = definition; }

    public String getId() { return definition.id(); }

    public Instant getStarted() { return started; }

    public Instant getEnds() { return ends; }

    public long getTotal() { return total.get(); }

    public long getTarget() { return definition.target(); }

    // 0 to 100, rounded down so 99.9% doesnt show as done
    public int getPercent() { return (int) Math.min(100, total.get() * 100 / Math.max(1, getTarget())); }

    public float getProgress() { return (float) Math.min(1.0, (double) total.get() / Math.max(1, getTarget())); }

    public long add(UUID player, String name, long amount) {
        contributions.merge(player, amount, Long::sum);
        if (name != null) names.put(player, name);
        rankingDirty = true;
        return total.addAndGet(amount);
    }

    long remove(UUID player, long amount) {
        long[] removed = {0};
        contributions.computeIfPresent(player, (id, had) -> {
            removed[0] = Math.min(had, amount);
            return had > removed[0] ? had - removed[0] : null;
        });
        if (removed[0] > 0) {
            total.addAndGet(-removed[0]);
            rankingDirty = true;
        }
        return removed[0];
    }

    public long contribution(UUID player) {
        return contributions.getOrDefault(player, 0L);
    }

    public String name(UUID player) {
        return names.getOrDefault(player, "?");
    }

    public Map<UUID, Long> getContributions() { return Map.copyOf(contributions); }

    public boolean reached(int percent) {
        return reached.contains(percent);
    }

    boolean markReached(int percent) {
        return reached.add(percent);
    }

    public Set<Integer> getReachedMilestones() { return Set.copyOf(reached); }

    // top helpers first, only sorted again once a second max so placeholders dont lag
    public List<Map.Entry<UUID, Long>> ranking() {
        long now = System.nanoTime();
        if (rankingDirty && now - rankedAt > 1_000_000_000L || ranking.isEmpty() && !contributions.isEmpty()) {
            List<Map.Entry<UUID, Long>> list = new ArrayList<>(Map.copyOf(contributions).entrySet());
            list.sort(Map.Entry.<UUID, Long>comparingByValue().reversed());
            ranking = List.copyOf(list);
            rankedAt = now;
            rankingDirty = false;
        }
        return ranking;
    }

    public List<Map.Entry<UUID, Long>> rankingNow() {
        rankingDirty = true;
        rankedAt = 0;
        return ranking();
    }

    public int rank(UUID player) {
        List<Map.Entry<UUID, Long>> list = ranking();
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).getKey().equals(player)) return i + 1;
        }
        return 0;
    }

    void restore(long savedTotal, Map<UUID, Long> savedContributions, Map<UUID, String> savedNames,
            Set<Integer> savedReached) {
        total.set(savedTotal);
        contributions.putAll(savedContributions);
        names.putAll(savedNames);
        reached.addAll(savedReached);
        rankingDirty = true;
    }
}
