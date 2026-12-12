package me.ichiban.servergoals;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import me.ichiban.servergoals.api.ServerGoalsApi;
import me.ichiban.servergoals.command.GoalsCommand;
import me.ichiban.servergoals.config.Messages;
import me.ichiban.servergoals.config.Settings;
import me.ichiban.servergoals.display.ActionBarCounter;
import me.ichiban.servergoals.display.Announcer;
import me.ichiban.servergoals.display.BossBars;
import me.ichiban.servergoals.goal.GoalDefinition;
import me.ichiban.servergoals.goal.GoalLoader;
import me.ichiban.servergoals.goal.Goals;
import me.ichiban.servergoals.hook.GoalsApi;
import me.ichiban.servergoals.hook.PlaceholderHook;
import me.ichiban.servergoals.menu.GoalsMenu;
import me.ichiban.servergoals.menu.MenuListener;
import me.ichiban.servergoals.reward.RewardRunner;
import me.ichiban.servergoals.storage.DataFile;
import me.ichiban.servergoals.track.AfkTracker;
import me.ichiban.servergoals.track.PlacedBlockListener;
import me.ichiban.servergoals.track.PlacedBlocks;
import me.ichiban.servergoals.track.ProgressListener;
import org.bukkit.Bukkit;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.time.Clock;
import java.util.Map;

public class ServerGoals extends JavaPlugin { // cant be final, MockBukkit extends it in the tests

    private Settings settings;
    private Messages messages;
    private Goals goals;
    private BossBars bars;
    private ActionBarCounter actionBar;
    private Announcer announcer;
    private PlacedBlocks placed;
    private DataFile data;
    private BukkitTask autosave;
    private BukkitTask barRefresh;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        for (String file : new String[]{"goals.yml", "messages.yml"}) {
            if (!new File(getDataFolder(), file).exists()) saveResource(file, false);
        }
        loadSettings();
        Map<String, GoalDefinition> definitions = loadGoals();
        if (definitions == null) {
            // starting without the goals would drop the running ones and overwrite their progress
            getSLF4JLogger().error("Not starting until goals.yml is fixed, the saved progress is safe");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        bars = new BossBars(this);
        actionBar = new ActionBarCounter(this);
        announcer = new Announcer(this);
        placed = new PlacedBlocks(this);
        data = new DataFile(this);

        goals = new Goals(this, Clock.systemUTC(), new RewardRunner(messages, getSLF4JLogger())::run);
        goals.definitions(definitions);
        goals.load(data.read());

        var pm = Bukkit.getPluginManager();
        pm.registerEvents(new ProgressListener(this, placed), this);
        pm.registerEvents(new PlacedBlockListener(this, placed), this);
        AfkTracker afk = new AfkTracker(this);
        pm.registerEvents(afk, this);
        pm.registerEvents(new MenuListener(this), this);
        for (Player player : Bukkit.getOnlinePlayers()) { // after a /reload or a plugin manager reload
            afk.markActive(player);
            bars.join(player);
        }

        GoalsCommand command = new GoalsCommand(this);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS,
                event -> command.register(event.registrar()));

        var scheduler = getServer().getScheduler();
        scheduler.runTaskTimer(this, goals::tick, 20L, 20L);
        scheduler.runTaskTimer(this, actionBar::flush, 10L, 10L);
        long minute = 20L * 60;
        scheduler.runTaskTimer(this, afk::countMinute, minute, minute);
        scheduleRepeating();

        getServer().getServicesManager().register(ServerGoalsApi.class, new GoalsApi(this), this,
                ServicePriority.Normal);
        if (pm.isPluginEnabled("PlaceholderAPI")) new PlaceholderHook(this).register();
    }

    @Override
    public void onDisable() {
        getServer().getScheduler().cancelTasks(this);
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (GoalsMenu.openFor(player.getOpenInventory()) != null) player.closeInventory();
        }
        if (goals != null && data != null) data.saveNow(goals.save());
        if (placed != null) placed.flush();
        if (bars != null) bars.clear();
    }

    public int reload() {
        loadSettings();
        goals.setRewards(new RewardRunner(messages, getSLF4JLogger())::run);
        Map<String, GoalDefinition> definitions = loadGoals();
        if (definitions != null) goals.definitions(definitions);
        bars.refresh();
        scheduleRepeating();
        return goals.getDefinitions().size();
    }

    private void loadSettings() {
        reloadConfig();
        settings = Settings.load(getConfig(), getSLF4JLogger());
        messages = new Messages(new File(getDataFolder(), "messages.yml"), getTextResource("messages.yml"));
    }

    // null if goals.yml cant be read
    private @Nullable Map<String, GoalDefinition> loadGoals() {
        YamlConfiguration file = new YamlConfiguration();
        try {
            file.load(new File(getDataFolder(), "goals.yml"));
        } catch (IOException | InvalidConfigurationException e) {
            getSLF4JLogger().error("goals.yml has a mistake, not loading it: {}", e.getMessage());
            return null;
        }
        Map<String, GoalDefinition> loaded = GoalLoader.load(file, getSLF4JLogger());
        getSLF4JLogger().info("Goals loaded: {}", loaded.size());
        return loaded;
    }

    // these times come from config.yml, so start them again on a reload
    private void scheduleRepeating() {
        if (autosave != null) autosave.cancel();
        if (barRefresh != null) barRefresh.cancel();
        long saveTicks = Math.max(20L * 30, settings.autosave().toSeconds() * 20);
        autosave = getServer().getScheduler().runTaskTimer(this, this::autosave, saveTicks, saveTicks);
        barRefresh = getServer().getScheduler().runTaskTimer(this, bars::refresh, settings.bossbarRefreshTicks(),
                settings.bossbarRefreshTicks());
    }

    private void autosave() {
        if (goals.isDirty()) data.saveAsync(goals.save());
        placed.flush();
    }

    public Settings getSettings() { return settings; }

    public Messages getMessages() { return messages; }

    public Goals getGoals() { return goals; }

    public BossBars getBars() { return bars; }

    public ActionBarCounter getActionBar() { return actionBar; }

    public Announcer getAnnouncer() { return announcer; }

    public PlacedBlocks getPlacedBlocks() { return placed; }
}
