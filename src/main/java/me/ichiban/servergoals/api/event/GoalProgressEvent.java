package me.ichiban.servergoals.api.event;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;
import org.jetbrains.annotations.NotNull;

/**
 * a player is about to add progress to a goal
 * cancel it or change the amount, like double points for vips or during an event
 */
public final class GoalProgressEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private final String goalId;
    private long amount;
    private boolean cancelled;

    public GoalProgressEvent(@NotNull Player player, @NotNull String goalId, long amount) {
        super(player);
        this.goalId = goalId;
        this.amount = amount;
    }

    public @NotNull String getGoalId() { return goalId; }

    public long getAmount() { return amount; }

    public void setAmount(long amount) { this.amount = Math.max(0, amount); }

    @Override
    public boolean isCancelled() { return cancelled; }

    @Override
    public void setCancelled(boolean cancel) { this.cancelled = cancel; }

    @Override
    public @NotNull HandlerList getHandlers() { return HANDLERS; }

    public static HandlerList getHandlerList() { return HANDLERS; }
}
