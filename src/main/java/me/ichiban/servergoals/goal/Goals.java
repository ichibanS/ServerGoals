package me.ichiban.servergoals.goal;

import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.api.event.GoalEndEvent;
import me.ichiban.servergoals.api.event.GoalMilestoneEvent;
import me.ichiban.servergoals.api.event.GoalProgressEvent;
import me.ichiban.servergoals.api.event.GoalStartEvent;
import me.ichiban.servergoals.config.Settings;
import me.ichiban.servergoals.display.GoalText;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiConsumer;
import java.util.function.LongFunction;
import java.util.function.Predicate;

// main thread only
public final class Goals {

    public static final String CONTRIBUTE = "servergoals.contribute";

    private final ServerGoals plugin;
    private Clock clock;
    private BiConsumer<Player, String> rewards;

    // volatile because PlaceholderAPI reads these from other threads (they always get replaced, never edited)
    private volatile Map<String, GoalDefinition> definitions = new LinkedHashMap<>();
    private final Map<String, RunningGoal> active = new LinkedHashMap<>();
    private volatile List<RunningGoal> view = List.of();
    private volatile Set<ObjectiveType> tracking = EnumSet.noneOf(ObjectiveType.class);

    private int nextIndex;
    private String lastStarted;
    private volatile Instant nextStart; // null means start as soon as theres room
    private final Deque<PastGoal> history = new ArrayDeque<>();
    // rewards for players who are offline, since is when they got the first one
    private record Pending(List<String> actions, Instant since) {
    }

    private final Map<UUID, Pending> pending = new LinkedHashMap<>();
    private final Map<String, Long> travelLeftover = new HashMap<>();
    private boolean dirty;

    public Goals(ServerGoals plugin, Clock clock, BiConsumer<Player, String> rewards) {
        this.plugin = plugin;
        this.clock = clock;
        this.rewards = rewards;
    }

    public Instant now() {
        return clock.instant();
    }

    public void setClock(Clock clock) { this.clock = clock; }

    public void setRewards(BiConsumer<Player, String> rewards) { this.rewards = rewards; }

    public void definitions(Map<String, GoalDefinition> definitions) {
        this.definitions = new LinkedHashMap<>(definitions);
        for (RunningGoal goal : active.values()) {
            GoalDefinition updated = definitions.get(goal.getId());
            if (updated != null) goal.setDefinition(updated);
        }
        refreshView();
    }

    public Map<String, GoalDefinition> getDefinitions() { return Map.copyOf(definitions); }

    public GoalDefinition definition(String id) {
        GoalDefinition exact = definitions.get(id);
        if (exact != null) return exact;
        for (GoalDefinition def : definitions.values())
            if (def.id().equalsIgnoreCase(id)) return def;
        return null;
    }

    public List<RunningGoal> running() {
        return view;
    }

    public RunningGoal running(String id) {
        for (RunningGoal goal : view)
            if (goal.getId().equalsIgnoreCase(id)) return goal;
        return null;
    }

    public boolean isTracking(ObjectiveType type) {
        return tracking.contains(type);
    }

    public Optional<Instant> nextStart() {
        Settings s = plugin.getSettings();
        if (!s.rotation() || view.size() >= s.atOnce() || definitions.isEmpty()) return Optional.empty();
        return Optional.of(nextStart == null ? now() : nextStart);
    }

    public List<PastGoal> getHistory() { return List.copyOf(history); }

    public int pendingRewards(UUID player) {
        Pending waiting = pending.get(player);
        return waiting == null ? 0 : waiting.actions().size();
    }

    public boolean isDirty() { return dirty; }

    private void refreshView() {
        view = List.copyOf(active.values());
        Set<ObjectiveType> types = EnumSet.noneOf(ObjectiveType.class);
        for (RunningGoal goal : view)
            types.add(goal.getDefinition().type());
        tracking = types;
    }

    public void tick() {
        Instant now = now();
        for (RunningGoal goal : List.copyOf(active.values())) {
            if (!now.isBefore(goal.getEnds())) finish(goal, false);
        }
        Settings s = plugin.getSettings();
        if (s.rotation() && active.size() < s.atOnce() && (nextStart == null || !now.isBefore(nextStart))) {
            GoalDefinition next = pickNext();
            if (next != null) start(next);
        }
    }

    private GoalDefinition pickNext() {
        List<String> order = new ArrayList<>();
        List<String> configured = plugin.getSettings().rotationGoals();
        if (configured.isEmpty()) order.addAll(definitions.keySet());
        else
            for (String id : configured)
                if (definitions.containsKey(id)) order.add(id);
        if (order.isEmpty()) return null;

        if (plugin.getSettings().randomOrder()) {
            List<String> pool = new ArrayList<>(order);
            pool.removeIf(active::containsKey);
            if (pool.size() > 1) pool.remove(lastStarted);
            return pool.isEmpty() ? null : definitions.get(pool.get(ThreadLocalRandom.current().nextInt(pool.size())));
        }
        for (int i = 0; i < order.size(); i++) {
            int index = (nextIndex + i) % order.size();
            String id = order.get(index);
            if (!active.containsKey(id)) {
                nextIndex = (index + 1) % order.size();
                return definitions.get(id);
            }
        }
        return null;
    }

    public void skipPause() {
        nextStart = null;
        tick();
    }

    public RunningGoal start(GoalDefinition definition) {
        if (active.containsKey(definition.id())) return null;
        Instant now = now();
        RunningGoal goal = new RunningGoal(definition, now, now.plus(definition.duration()));
        active.put(definition.id(), goal);
        refreshView();
        lastStarted = definition.id();
        dirty = true;
        plugin.getBars().add(goal);
        plugin.getAnnouncer().started(goal);
        Bukkit.getPluginManager().callEvent(new GoalStartEvent(definition.id()));
        return goal;
    }

    public void stop(RunningGoal goal) {
        if (active.remove(goal.getId()) == null) return;
        refreshView();
        plugin.getBars().remove(goal);
        nextStart = now().plus(plugin.getSettings().pause());
        dirty = true;
        Bukkit.getPluginManager()
                .callEvent(new GoalEndEvent(goal.getId(), GoalEndEvent.Result.STOPPED, goal.getTotal()));
    }

    public void complete(RunningGoal goal) {
        GoalDefinition def = goal.getDefinition();
        for (GoalDefinition.Milestone m : def.milestones())
            reachMilestone(goal, m);
        finish(goal, true);
    }

    private void finish(RunningGoal goal, boolean completed) {
        if (active.remove(goal.getId()) == null) return;
        refreshView();
        GoalDefinition def = goal.getDefinition();
        List<Map.Entry<UUID, Long>> ranking = goal.rankingNow();
        List<String> top = new ArrayList<>();
        for (int i = 0; i < Math.min(3, ranking.size()); i++)
            top.add(goal.name(ranking.get(i).getKey()));

        if (completed) {
            // before the rewards, or they bury the message
            plugin.getAnnouncer().completed(goal, top);
            reward(goal, def.rewards().actions(), def.rewards().minContribution());
            def.topRewards().forEach((rank, actions) -> {
                if (rank <= ranking.size()) give(goal, ranking.get(rank - 1).getKey(), actions);
            });
        } else {
            plugin.getAnnouncer().failed(goal);
        }

        history.addFirst(new PastGoal(def.id(), def.name(), def.icon(), def.type(), completed, goal.getTotal(),
                def.target(), List.copyOf(top), now()));
        while (history.size() > Math.max(0, plugin.getSettings().historySize()))
            history.removeLast();
        travelLeftover.keySet().removeIf(k -> k.startsWith(goal.getId() + "|"));

        plugin.getBars().remove(goal);
        nextStart = now().plus(plugin.getSettings().pause());
        dirty = true;
        Bukkit.getPluginManager().callEvent(new GoalEndEvent(def.id(),
                completed ? GoalEndEvent.Result.COMPLETED : GoalEndEvent.Result.FAILED, goal.getTotal()));
    }

    public void progress(Player player, ObjectiveType type, Predicate<GoalDefinition> matches, long amount) {
        if (amount <= 0 || !tracking.contains(type) || !canContribute(player)) return;
        String world = player.getWorld().getName();
        for (RunningGoal goal : view) {
            GoalDefinition def = goal.getDefinition();
            if (def.type() != type || !def.countsIn(world) || !matches.test(def)) continue;
            contribute(goal, player, amount);
        }
    }

    // travel stats are in cm, so add the full blocks and keep the rest for later
    public void travel(Player player, Statistic statistic, long centimetres) {
        if (centimetres <= 0 || !tracking.contains(ObjectiveType.TRAVEL_BLOCKS) || !canContribute(player)) return;
        String world = player.getWorld().getName();
        for (RunningGoal goal : view) {
            GoalDefinition def = goal.getDefinition();
            if (def.type() != ObjectiveType.TRAVEL_BLOCKS || !def.countsIn(world) || !def.targets().matches(statistic))
                continue;
            String key = goal.getId() + "|" + player.getUniqueId();
            long cm = travelLeftover.getOrDefault(key, 0L) + centimetres;
            long blocks = cm / 100;
            travelLeftover.put(key, cm % 100);
            if (blocks > 0) contribute(goal, player, blocks);
        }
    }

    // takes progress back but never under 0, so you cant farm a placing goal by placing and breaking the same block
    public void takeBack(Player player, ObjectiveType type, Predicate<GoalDefinition> matches, long amount) {
        if (amount <= 0 || !tracking.contains(type)) return;
        String world = player.getWorld().getName();
        for (RunningGoal goal : view) {
            GoalDefinition def = goal.getDefinition();
            if (def.type() != type || !def.countsIn(world) || !matches.test(def)) continue;
            if (goal.remove(player.getUniqueId(), amount) > 0) dirty = true;
        }
    }

    public boolean addDirect(RunningGoal goal, UUID player, String name, long amount) {
        if (amount <= 0 || !active.containsKey(goal.getId())) return false;
        Player online = Bukkit.getPlayer(player);
        if (online != null) {
            contribute(goal, online, amount);
        } else {
            goal.add(player, name, amount);
            dirty = true;
            afterAdd(goal);
        }
        return true;
    }

    private boolean canContribute(Player player) {
        if (plugin.getSettings().ignoreCreative()) {
            GameMode mode = player.getGameMode();
            if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) return false;
        }
        return player.hasPermission(CONTRIBUTE);
    }

    private void contribute(RunningGoal goal, Player player, long amount) {
        if (GoalProgressEvent.getHandlerList().getRegisteredListeners().length > 0) {
            GoalProgressEvent event = new GoalProgressEvent(player, goal.getId(), amount);
            Bukkit.getPluginManager().callEvent(event);
            if (event.isCancelled() || event.getAmount() <= 0) return;
            amount = event.getAmount();
        }
        goal.add(player.getUniqueId(), player.getName(), amount);
        dirty = true;
        plugin.getActionBar().add(player, goal, amount);
        afterAdd(goal);
    }

    private void afterAdd(RunningGoal goal) {
        if (!active.containsKey(goal.getId())) return;
        int percent = goal.getPercent();
        for (GoalDefinition.Milestone milestone : goal.getDefinition().milestones()) {
            if (percent >= milestone.percent()) reachMilestone(goal, milestone);
        }
        if (goal.getTotal() >= goal.getTarget()) finish(goal, true);
    }

    private void reachMilestone(RunningGoal goal, GoalDefinition.Milestone milestone) {
        if (!goal.markReached(milestone.percent())) return;
        reward(goal, milestone.actions(), milestone.minContribution());
        plugin.getAnnouncer().milestone(goal, milestone.percent());
        dirty = true;
        Bukkit.getPluginManager().callEvent(new GoalMilestoneEvent(goal.getId(), milestone.percent()));
    }

    private void reward(RunningGoal goal, List<String> actions, long minContribution) {
        if (actions.isEmpty()) return;
        goal.getContributions().forEach((player, amount) -> {
            if (amount >= minContribution) give(goal, player, actions);
        });
    }

    static boolean isCommand(String action) {
        String a = action.trim().toLowerCase(Locale.ROOT);
        return !a.startsWith("[") || a.startsWith("[console]") || a.startsWith("[player]");
    }

    // offline players get it when they join again
    private void give(RunningGoal goal, UUID player, List<String> actions) {
        if (actions.isEmpty()) return;
        String name = goal.name(player);
        String goalName = GoalText.plainName(plugin.getMessages(), goal.getDefinition());
        long contribution = goal.contribution(player);
        List<String> resolved = new ArrayList<>();
        for (String action : actions) {
            // commands need plain numbers ("eco give x 8700"), messages get "8,700"
            LongFunction<String> num = isCommand(action) ? String::valueOf : GoalText::number;
            resolved.add(action.replace("{player}", name).replace("{goal}", goalName)
                    .replace("{contribution}", num.apply(contribution))
                    .replace("{rank}", String.valueOf(goal.rank(player))).replace("{total}", num.apply(goal.getTotal()))
                    .replace("{target}", num.apply(goal.getTarget())));
        }
        Player online = Bukkit.getPlayer(player);
        if (online != null && online.isOnline()) {
            resolved.forEach(action -> rewards.accept(online, action));
        } else {
            Pending waiting = pending.computeIfAbsent(player, k -> new Pending(new ArrayList<>(), now()));
            waiting.actions().addAll(resolved);
            dirty = true;
        }
    }

    public void deliverPending(Player player) {
        Pending waiting = pending.remove(player.getUniqueId());
        if (waiting == null || waiting.actions().isEmpty()) return;
        dirty = true;
        waiting.actions().forEach(action -> rewards.accept(player, action));
    }

    // storage.offline-rewards-days, 0 keeps them forever
    private void expirePending() {
        int days = plugin.getSettings().offlineRewardDays();
        if (days <= 0) return;
        Instant cutoff = now().minus(Duration.ofDays(days));
        int before = pending.size();
        pending.values().removeIf(waiting -> waiting.since().isBefore(cutoff));
        int dropped = before - pending.size();
        if (dropped > 0) {
            plugin.getSLF4JLogger().info("Dropped offline rewards older than {} days for {} players", days, dropped);
        }
    }

    public YamlConfiguration save() {
        YamlConfiguration out = new YamlConfiguration();
        out.set("saved-at", now().toEpochMilli());
        out.set("rotation.next-index", nextIndex);
        out.set("rotation.last-started", lastStarted);
        out.set("rotation.next-start", nextStart == null ? -1 : nextStart.toEpochMilli());
        for (RunningGoal goal : active.values()) {
            String path = "running." + goal.getId();
            out.set(path + ".started", goal.getStarted().toEpochMilli());
            out.set(path + ".ends", goal.getEnds().toEpochMilli());
            out.set(path + ".total", goal.getTotal());
            out.set(path + ".milestones", new ArrayList<>(goal.getReachedMilestones()));
            goal.getContributions().forEach((uuid, amount) -> {
                out.set(path + ".contributions." + uuid, amount);
                out.set(path + ".names." + uuid, goal.name(uuid));
            });
        }
        expirePending();
        pending.forEach((uuid, waiting) -> {
            out.set("pending-rewards." + uuid + ".since", waiting.since().toEpochMilli());
            out.set("pending-rewards." + uuid + ".actions", waiting.actions());
        });
        List<Map<String, Object>> past = new ArrayList<>();
        for (PastGoal h : history) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("goal", h.goalId());
            m.put("name", h.name());
            m.put("icon", h.icon().name());
            m.put("type", h.type().getKey());
            m.put("completed", h.completed());
            m.put("total", h.total());
            m.put("target", h.target());
            m.put("top", h.top());
            m.put("ended", h.ended().toEpochMilli());
            past.add(m);
        }
        out.set("history", past);
        dirty = false;
        return out;
    }

    public void load(YamlConfiguration data) {
        active.clear();
        pending.clear();
        history.clear();
        nextIndex = data.getInt("rotation.next-index", 0);
        lastStarted = data.getString("rotation.last-started");
        long next = data.getLong("rotation.next-start", -1);
        nextStart = next < 0 ? null : Instant.ofEpochMilli(next);

        ConfigurationSection running = data.getConfigurationSection("running");
        if (running != null) {
            for (String id : running.getKeys(false)) {
                GoalDefinition def = definitions.get(id);
                if (def == null) {
                    plugin.getSLF4JLogger().warn("Goal '{}' was running but is not in goals.yml anymore, dropped it",
                            id);
                    continue;
                }
                ConfigurationSection s = running.getConfigurationSection(id);
                RunningGoal goal = new RunningGoal(def, Instant.ofEpochMilli(s.getLong("started")),
                        Instant.ofEpochMilli(s.getLong("ends")));
                Map<UUID, Long> contributions = new HashMap<>();
                Map<UUID, String> names = new HashMap<>();
                ConfigurationSection cs = s.getConfigurationSection("contributions");
                if (cs != null) {
                    for (String key : cs.getKeys(false)) {
                        try {
                            UUID uuid = UUID.fromString(key);
                            contributions.put(uuid, cs.getLong(key));
                            names.put(uuid, s.getString("names." + key, "?"));
                        } catch (IllegalArgumentException ignored) {
                            // if someone edits data.yml by hand there can be keys that arent player ids
                        }
                    }
                }
                goal.restore(s.getLong("total"), contributions, names, new HashSet<>(s.getIntegerList("milestones")));
                active.put(id, goal);
            }
        }
        ConfigurationSection ps = data.getConfigurationSection("pending-rewards");
        if (ps != null) {
            for (String key : ps.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    pending.put(uuid, new Pending(new ArrayList<>(ps.getStringList(key + ".actions")),
                            Instant.ofEpochMilli(ps.getLong(key + ".since", now().toEpochMilli()))));
                } catch (IllegalArgumentException ignored) {
                    // same thing, not a player id
                }
            }
        }
        for (Map<?, ?> m : data.getMapList("history")) {
            try {
                Material icon = Material.matchMaterial(String.valueOf(m.get("icon")));
                ObjectiveType type = ObjectiveType.fromKey(String.valueOf(m.get("type")));
                List<String> top = new ArrayList<>();
                if (m.get("top") instanceof List<?> list) list.forEach(o -> top.add(String.valueOf(o)));
                history.addLast(new PastGoal(String.valueOf(m.get("goal")), String.valueOf(m.get("name")),
                        icon == null ? Material.PAPER : icon, type == null ? ObjectiveType.CUSTOM : type,
                        Boolean.TRUE.equals(m.get("completed")), ((Number) m.get("total")).longValue(),
                        ((Number) m.get("target")).longValue(), top,
                        Instant.ofEpochMilli(((Number) m.get("ended")).longValue())));
            } catch (RuntimeException ignored) {
                // one broken history line isnt worth crashing for
            }
        }
        refreshView();
        for (RunningGoal goal : view)
            plugin.getBars().add(goal);
        dirty = false;
    }
}
