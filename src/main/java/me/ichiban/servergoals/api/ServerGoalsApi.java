package me.ichiban.servergoals.api;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * see the running goals and add progress from your own plugin
 *
 * <pre>{@code
 * ServerGoalsApi goals = Bukkit.getServicesManager().load(ServerGoalsApi.class);
 * if (goals != null) goals.addProgress("vote_party", player.getUniqueId(), player.getName(), 1);
 * }</pre>
 *
 * <p>only call these from the main thread. if you want to change or cancel progress
 * use {@link me.ichiban.servergoals.api.event.GoalProgressEvent} instead
 */
public interface ServerGoalsApi {

    /**
     * a running goal, just plain values so you can keep it
     *
     * @param id the id in goals.yml, like {@code stone_age}
     * @param name the name without colors, like {@code Stone Age}
     * @param objective what kind of goal it is, like {@code break_blocks} or {@code custom}
     * @param total how much is done so far
     * @param target how much it needs
     * @param ends when it runs out of time
     */
    record Goal(String id, String name, String objective, long total, long target, Instant ends) {
    }

    /**
     * the goals running right now, in the order they started
     *
     * @return a copy, it doesnt update when theres new progress
     */
    List<Goal> runningGoals();

    /**
     * how much a player added to a running goal
     *
     * @param goalId the goals id in goals.yml
     * @param player the players uuid
     * @return what they added, 0 if they didnt help or the goal isnt running
     */
    long contribution(String goalId, UUID player);

    /**
     * adds progress to a running goal like the player did it, milestones and completing
     * work like normal. the player can be offline, they get the rewards when they join
     *
     * @param goalId the goals id in goals.yml
     * @param player the players uuid
     * @param playerName their name, for the leaderboard and {@code {player}} in the rewards
     * @param amount how much to add, has to be above 0
     * @return true if it got added, false if the goal isnt running or the amount isnt above 0
     */
    boolean addProgress(String goalId, UUID player, String playerName, long amount);
}
