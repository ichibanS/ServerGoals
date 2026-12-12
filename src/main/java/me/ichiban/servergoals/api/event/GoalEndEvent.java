package me.ichiban.servergoals.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** a goal ended, either completed (rewards are already given), out of time or stopped by an admin */
public final class GoalEndEvent extends Event {

    public enum Result {
        COMPLETED, FAILED, STOPPED
    }

    private static final HandlerList HANDLERS = new HandlerList();

    private final String goalId;
    private final Result result;
    private final long total;

    public GoalEndEvent(@NotNull String goalId, @NotNull Result result, long total) {
        this.goalId = goalId;
        this.result = result;
        this.total = total;
    }

    public @NotNull String getGoalId() { return goalId; }

    public @NotNull Result getResult() { return result; }

    public long getTotal() { return total; }

    @Override
    public @NotNull HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
