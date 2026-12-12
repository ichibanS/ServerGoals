package me.ichiban.servergoals.api.event;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.NotNull;

/** a goal just started, from the rotation or an admin */
public final class GoalStartEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String goalId;

    public GoalStartEvent(@NotNull String goalId) {
        this.goalId = goalId;
    }

    public @NotNull String getGoalId() { return goalId; }

    @Override
    public @NotNull HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
