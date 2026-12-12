package me.ichiban.servergoals.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.config.Messages;
import me.ichiban.servergoals.display.GoalText;
import me.ichiban.servergoals.goal.GoalDefinition;
import me.ichiban.servergoals.goal.ObjectiveType;
import me.ichiban.servergoals.goal.RunningGoal;
import me.ichiban.servergoals.menu.GoalsMenu;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

public final class GoalsCommand {

    private static final String ADMIN = "servergoals.admin";
    private static final String USE = "servergoals.use";

    private final ServerGoals plugin;

    public GoalsCommand(ServerGoals plugin) {
        this.plugin = plugin;
    }

    private Messages m() {
        return plugin.getMessages();
    }

    public void register(Commands commands) {
        SuggestionProvider<CommandSourceStack> running = (ctx, b) -> {
            plugin.getGoals().running().forEach(g -> b.suggest(g.getId()));
            return b.buildFuture();
        };
        SuggestionProvider<CommandSourceStack> notRunning = (ctx, b) -> {
            plugin.getGoals().getDefinitions().keySet().stream().filter(id -> plugin.getGoals().running(id) == null)
                    .forEach(b::suggest);
            return b.buildFuture();
        };
        SuggestionProvider<CommandSourceStack> players = (ctx, b) -> {
            Bukkit.getOnlinePlayers().forEach(p -> b.suggest(p.getName()));
            return b.buildFuture();
        };

        LiteralArgumentBuilder<CommandSourceStack> admin = Commands.literal("admin")
                .requires(src -> src.getSender().hasPermission(ADMIN))
                .executes(ctx -> help(ctx.getSource().getSender()))
                .then(Commands.literal("start")
                        .then(Commands.argument("goal", StringArgumentType.word()).suggests(notRunning).executes(
                                ctx -> start(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "goal")))))
                .then(Commands.literal("stop")
                        .then(Commands.argument("goal", StringArgumentType.word()).suggests(running).executes(
                                ctx -> stop(ctx.getSource().getSender(), StringArgumentType.getString(ctx, "goal")))))
                .then(Commands.literal("complete")
                        .then(Commands.argument("goal", StringArgumentType.word()).suggests(running)
                                .executes(ctx -> complete(ctx.getSource().getSender(),
                                        StringArgumentType.getString(ctx, "goal")))))
                // "*" needs its own literal, minecraft doesnt let you type it in a word argument
                .then(Commands.literal("add").then(Commands.literal("*").then(addTail(players, ctx -> "*")))
                        .then(Commands.argument("goal", StringArgumentType.word()).suggests(running)
                                .then(addTail(players, ctx -> StringArgumentType.getString(ctx, "goal")))))
                .then(Commands.literal("skip").executes(ctx -> skip(ctx.getSource().getSender())))
                .then(Commands.literal("reload").executes(ctx -> reload(ctx.getSource().getSender())));

        commands.register(
                Commands.literal("servergoals")
                        .requires(src -> src.getSender().hasPermission(USE) || src.getSender().hasPermission(ADMIN))
                        .executes(ctx -> open(ctx.getSource()))
                        .then(Commands.literal("help").executes(ctx -> help(ctx.getSource().getSender())))
                        .then(Commands.literal("list").executes(ctx -> list(ctx.getSource().getSender())))
                        .then(Commands.literal("bar").executes(ctx -> bar(ctx.getSource())))
                        .then(Commands.literal("top").executes(ctx -> top(ctx.getSource().getSender(), null))
                                .then(Commands.argument("goal", StringArgumentType.word()).suggests(running)
                                        .executes(ctx -> top(ctx.getSource().getSender(),
                                                StringArgumentType.getString(ctx, "goal")))))
                        .then(admin).build(),
                "Server-wide community goals", List.of("goals", "goal"));
    }

    private int open(CommandSourceStack source) {
        if (source.getExecutor() instanceof Player player) {
            GoalsMenu.openMain(plugin, player);
            return Command.SINGLE_SUCCESS;
        }
        return list(source.getSender());
    }

    private int help(CommandSender sender) {
        m().send(sender, "command.help", Placeholder.unparsed("version", plugin.getPluginMeta().getVersion()));
        if (sender.hasPermission(ADMIN)) m().send(sender, "command.admin-help");
        return Command.SINGLE_SUCCESS;
    }

    private int list(CommandSender sender) {
        List<RunningGoal> running = plugin.getGoals().running();
        if (running.isEmpty()) {
            m().send(sender, "command.list-none");
            return Command.SINGLE_SUCCESS;
        }
        m().send(sender, "command.list-header");
        for (RunningGoal goal : running)
            m().send(sender, "command.list-entry", GoalText.tags(m(), goal, plugin.getGoals().now()));
        return Command.SINGLE_SUCCESS;
    }

    private int bar(CommandSourceStack source) {
        if (!(source.getExecutor() instanceof Player player)) {
            m().send(source.getSender(), "errors.players-only");
            return 0;
        }
        m().send(player, plugin.getBars().toggle(player) ? "command.bar-hidden" : "command.bar-shown");
        return Command.SINGLE_SUCCESS;
    }

    private int top(CommandSender sender, String id) {
        RunningGoal goal = id == null ? first() : plugin.getGoals().running(id);
        if (goal == null) {
            m().send(sender, "errors.no-running-goal");
            return 0;
        }
        List<Map.Entry<UUID, Long>> ranking = goal.ranking();
        if (ranking.isEmpty()) {
            m().send(sender, "command.top-empty");
            return Command.SINGLE_SUCCESS;
        }
        m().send(sender, "command.top-header", GoalText.tags(m(), goal, plugin.getGoals().now()));
        String verb = GoalText.verb(m(), goal.getDefinition());
        for (int i = 0; i < Math.min(10, ranking.size()); i++) {
            m().send(sender, "command.top-entry", Placeholder.unparsed("rank", String.valueOf(i + 1)),
                    Placeholder.unparsed("player", goal.name(ranking.get(i).getKey())),
                    Placeholder.unparsed("contribution", GoalText.number(ranking.get(i).getValue())),
                    Placeholder.unparsed("verb", verb));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int start(CommandSender sender, String id) {
        GoalDefinition def = definition(sender, id);
        if (def == null) return 0;
        if (plugin.getGoals().start(def) == null) {
            m().send(sender, "errors.already-running", goalTag(def));
            return 0;
        }
        m().send(sender, "command.started", goalTag(def));
        return Command.SINGLE_SUCCESS;
    }

    private int stop(CommandSender sender, String id) {
        RunningGoal goal = runningOrComplain(sender, id);
        if (goal == null) return 0;
        plugin.getGoals().stop(goal);
        m().send(sender, "command.stopped", goalTag(goal.getDefinition()));
        return Command.SINGLE_SUCCESS;
    }

    private int complete(CommandSender sender, String id) {
        RunningGoal goal = runningOrComplain(sender, id);
        if (goal == null) return 0;
        plugin.getGoals().complete(goal);
        m().send(sender, "command.completed", goalTag(goal.getDefinition()));
        return Command.SINGLE_SUCCESS;
    }

    private RequiredArgumentBuilder<CommandSourceStack, String> addTail(SuggestionProvider<CommandSourceStack> players,
            Function<CommandContext<CommandSourceStack>, String> goal) {
        return Commands.argument("player", StringArgumentType.word()).suggests(players).then(
                Commands.argument("amount", LongArgumentType.longArg(1)).executes(ctx -> add(ctx, goal.apply(ctx))));
    }

    private int add(CommandContext<CommandSourceStack> ctx, String id) {
        CommandSender sender = ctx.getSource().getSender();
        String name = StringArgumentType.getString(ctx, "player");
        long amount = LongArgumentType.getLong(ctx, "amount");

        Player online = Bukkit.getPlayerExact(name);
        UUID uuid;
        String realName;
        if (online != null) {
            uuid = online.getUniqueId();
            realName = online.getName();
        } else {
            OfflinePlayer offline = Bukkit.getOfflinePlayerIfCached(name);
            if (offline == null) {
                m().send(sender, "errors.unknown-player", Placeholder.unparsed("player", name));
                return 0;
            }
            uuid = offline.getUniqueId();
            realName = offline.getName() == null ? name : offline.getName();
        }

        List<RunningGoal> targets;
        if (id.equals("*")) {
            // every custom goal thats running, so a vote plugin doesnt have to know which one it is
            targets = plugin.getGoals().running().stream().filter(g -> g.getDefinition().type() == ObjectiveType.CUSTOM)
                    .toList();
        } else {
            RunningGoal goal = plugin.getGoals().running(id);
            targets = goal == null ? List.of() : List.of(goal);
        }
        if (targets.isEmpty()) {
            if (!id.equals("*") && plugin.getGoals().definition(id) == null) {
                m().send(sender, "errors.unknown-goal", Placeholder.unparsed("id", id));
            } else {
                m().send(sender, "errors.no-running-goal");
            }
            return 0;
        }
        for (RunningGoal goal : targets) {
            plugin.getGoals().addDirect(goal, uuid, realName, amount);
            m().send(sender, "command.added", goalTag(goal.getDefinition()),
                    Placeholder.unparsed("amount", GoalText.number(amount)), Placeholder.unparsed("player", realName));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int skip(CommandSender sender) {
        plugin.getGoals().skipPause();
        m().send(sender, "command.skipped");
        return Command.SINGLE_SUCCESS;
    }

    private int reload(CommandSender sender) {
        int count = plugin.reload();
        m().send(sender, "command.reloaded", Placeholder.unparsed("count", String.valueOf(count)));
        return Command.SINGLE_SUCCESS;
    }

    private RunningGoal first() {
        List<RunningGoal> running = plugin.getGoals().running();
        return running.isEmpty() ? null : running.get(0);
    }

    private GoalDefinition definition(CommandSender sender, String id) {
        GoalDefinition def = plugin.getGoals().definition(id);
        if (def == null) m().send(sender, "errors.unknown-goal", Placeholder.unparsed("id", id));
        return def;
    }

    private RunningGoal runningOrComplain(CommandSender sender, String id) {
        RunningGoal goal = plugin.getGoals().running(id);
        if (goal != null) return goal;
        GoalDefinition def = definition(sender, id);
        if (def != null) m().send(sender, "errors.not-running", goalTag(def));
        return null;
    }

    private TagResolver goalTag(GoalDefinition def) {
        return Placeholder.component("goal", GoalText.name(m(), def));
    }
}
