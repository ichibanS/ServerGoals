package me.ichiban.servergoals.hook;

import me.ichiban.servergoals.ServerGoals;
import me.ichiban.servergoals.api.ServerGoalsApi;
import me.ichiban.servergoals.display.GoalText;
import me.ichiban.servergoals.goal.RunningGoal;

import java.util.List;
import java.util.UUID;

/** what other plugins get when they load {@link ServerGoalsApi} */
public final class GoalsApi implements ServerGoalsApi {

    private final ServerGoals plugin;

    public GoalsApi(ServerGoals plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<Goal> runningGoals() {
        return plugin.getGoals().running().stream()
                .map(g -> new Goal(g.getId(), GoalText.plainName(plugin.getMessages(), g.getDefinition()),
                        g.getDefinition().type().getKey(), g.getTotal(), g.getTarget(), g.getEnds()))
                .toList();
    }

    @Override
    public long contribution(String goalId, UUID player) {
        RunningGoal goal = plugin.getGoals().running(goalId);
        return goal == null ? 0 : goal.contribution(player);
    }

    @Override
    public boolean addProgress(String goalId, UUID player, String playerName, long amount) {
        RunningGoal goal = plugin.getGoals().running(goalId);
        return goal != null && plugin.getGoals().addDirect(goal, player, playerName, amount);
    }
}
