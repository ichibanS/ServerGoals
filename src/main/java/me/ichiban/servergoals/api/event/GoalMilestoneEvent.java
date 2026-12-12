package me.ichiban.servergoals.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** a goal reached one of its milestones, the rewards are already given */
public final class GoalMilestoneEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String goalId;
    private final int percent;

    public GoalMilestoneEvent(@NotNull String goalId, int percent) {
        this.goalId = goalId;
        this.percent = percent;
    }

    public @NotNull String getGoalId() { return goalId; }

    public int getPercent() { return percent; }

    @Override
    public @NotNull HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
