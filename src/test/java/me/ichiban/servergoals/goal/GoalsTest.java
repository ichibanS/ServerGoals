package me.ichiban.servergoals.goal;

import me.ichiban.servergoals.GoalsTestBase;
import me.ichiban.servergoals.api.ServerGoalsApi;
import me.ichiban.servergoals.api.event.GoalProgressEvent;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoalsTest extends GoalsTestBase {

    @Test
    void goalIdsIgnoreUpperAndLowerCase() {
        assertNotNull(goals.definition("STONE_AGE"));
        assertNotNull(goals.start(goals.definition("Stone_Age")));
        assertNotNull(goals.running("stone_AGE"));
    }

    @Test
    void progressAddsUpPerPlayer() {
        RunningGoal goal = start("stone_age");
        mineStone(ichiban, 10);
        mineStone(sayf, 4);
        mineStone(ichiban, 1);

        assertEquals(15, goal.getTotal());
        assertEquals(11, goal.contribution(ichiban.getUniqueId()));
        assertEquals(1, goal.rank(ichiban.getUniqueId()));
        assertEquals(2, goal.rank(sayf.getUniqueId()));
    }

    @Test
    void onlyMatchingTargetsCount() {
        RunningGoal goal = start("stone_age");
        goals.progress(ichiban, ObjectiveType.BREAK_BLOCKS, g -> g.targets().matches(Material.DIRT), 50);
        goals.progress(ichiban, ObjectiveType.KILL_MOBS, g -> true, 50);
        assertEquals(0, goal.getTotal());
    }

    @Test
    void milestonesRewardEveryoneWhoHelped() {
        RunningGoal goal = start("stone_age"); // 25,000 target, milestone at 25%
        mineStone(sayf, 1);
        mineStone(ichiban, 6_248); // 6,249, 1 away from 25%
        assertFalse(goal.reached(25));
        mineStone(ichiban, 1); // 6,250 = 25%

        assertTrue(goal.reached(25));
        assertEquals(List.of("[console] give Ichiban cooked_beef 16"), ranFor("Ichiban"));
        assertEquals(List.of("[console] give SAYF cooked_beef 16"), ranFor("SAYF"),
                "one block is enough for milestones");
    }

    @Test
    void aBigJumpReachesEveryMilestoneInOrder() {
        RunningGoal goal = start("stone_age");
        mineStone(ichiban, 20_000); // 80%
        assertTrue(goal.reached(25) && goal.reached(50) && goal.reached(75));
        assertEquals(List.of("[console] give Ichiban cooked_beef 16", "[console] give Ichiban iron_ingot 8",
                "[console] give Ichiban gold_ingot 8"), ranFor("Ichiban"));
    }

    @Test
    void completionGivesRewardsTopRewardsAndHistory() {
        start("stone_age");
        mineStone(sayf, 99); // under the 100 you need for the completion rewards
        mineStone(ichiban, 24_901);

        assertNull(goals.running("stone_age"), "the goal ends when the target is reached");
        List<String> mine = ranFor("Ichiban");
        assertTrue(mine.contains("[console] give Ichiban diamond 3"));
        assertTrue(
                mine.contains("[message] <#7ee08a>Stone Age complete! You mined <white>24,901</white> blocks (#1)."));
        assertTrue(mine.contains("[console] give Ichiban netherite_ingot 1"), "top 1 reward");
        assertFalse(mine.contains("[console] give Ichiban diamond_block 2"));

        List<String> theirs = ranFor("SAYF");
        assertFalse(theirs.contains("[console] give SAYF diamond 3"), "99 is under min-contribution 100");
        assertTrue(theirs.contains("[console] give SAYF diamond_block 2"), "but rank 2 still gets the top 2 reward");

        PastGoal last = goals.getHistory().get(0);
        assertTrue(last.completed());
        assertEquals(List.of("Ichiban", "SAYF"), last.top());
    }

    @Test
    void commandsGetPlainNumbersAndTextGetsCommas() {
        assertTrue(Goals.isCommand("eco give {player} {contribution}"));
        assertTrue(Goals.isCommand("[console] eco give {player} {contribution}"));
        assertTrue(Goals.isCommand(" [Player] spawn"));
        assertFalse(Goals.isCommand("[message] You mined {contribution}"));
        assertFalse(Goals.isCommand("[title] Done|{total} blocks"));
    }

    @Test
    void offlineRewardsExpireAfterTheConfiguredDays() {
        RunningGoal goal = start("stone_age");
        UUID gone = UUID.randomUUID();
        goals.addDirect(goal, gone, "Gone", 6_250);
        assertEquals(1, goals.pendingRewards(gone));

        clock.advance(Duration.ofDays(59));
        goals.save();
        assertEquals(1, goals.pendingRewards(gone), "kept for 60 days");
        clock.advance(Duration.ofDays(2));
        goals.save();
        assertEquals(0, goals.pendingRewards(gone), "dropped after 60 days");
    }

    @Test
    void offlinePlayersGetTheirRewardsWhenTheyJoin() {
        RunningGoal goal = start("stone_age");
        UUID offline = UUID.randomUUID();
        goals.addDirect(goal, offline, "Notch", 6_250); // 25% milestone while Notch is offline

        assertEquals(1, goals.pendingRewards(offline));
        assertTrue(ran.isEmpty());

        var notch = new org.mockbukkit.mockbukkit.entity.PlayerMock(server, "Notch", offline);
        server.addPlayer(notch);
        goals.deliverPending(notch);
        assertEquals(List.of("[console] give Notch cooked_beef 16"), ranFor("Notch"));
        assertEquals(0, goals.pendingRewards(offline));
    }

    @Test
    void goalsRunOutOfTime() {
        RunningGoal goal = start("monster_hunt"); // 1 day
        clock.advance(Duration.ofHours(23));
        goals.tick();
        assertNotNull(goals.running("monster_hunt"));

        clock.advance(Duration.ofHours(2));
        goals.tick();
        assertNull(goals.running("monster_hunt"));
        assertFalse(goals.getHistory().get(0).completed());
        assertEquals(goal.getTotal(), goals.getHistory().get(0).total());
    }

    @Test
    void rotationStartsGoalsInOrderWithAPause() {
        goals.tick(); // new server, the first goal starts right away
        assertEquals(List.of("stone_age"), goals.running().stream().map(RunningGoal::getId).toList());

        goals.complete(goals.running("stone_age"));
        assertTrue(goals.running().isEmpty());

        clock.advance(Duration.ofMinutes(10));
        goals.tick();
        assertTrue(goals.running().isEmpty(), "still in the 30 minute pause");

        clock.advance(Duration.ofMinutes(21));
        goals.tick();
        assertEquals(List.of("lumberjack_weekend"), goals.running().stream().map(RunningGoal::getId).toList());
    }

    @Test
    void skippingThePauseStartsTheNextGoalNow() {
        goals.tick();
        goals.complete(goals.running("stone_age"));
        goals.skipPause();
        assertEquals(List.of("lumberjack_weekend"), goals.running().stream().map(RunningGoal::getId).toList());
    }

    @Test
    void creativeModeAndMissingPermissionDontCount() {
        RunningGoal goal = start("stone_age");
        ichiban.setGameMode(GameMode.CREATIVE);
        mineStone(ichiban, 5);
        sayf.addAttachment(plugin, "servergoals.contribute", false);
        mineStone(sayf, 5);
        assertEquals(0, goal.getTotal());
    }

    @Test
    void otherPluginsCanChangeTheAmount() {
        server.getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void doublePoints(GoalProgressEvent event) {
                event.setAmount(event.getAmount() * 2);
            }
        }, plugin);
        RunningGoal goal = start("stone_age");
        mineStone(ichiban, 5);
        assertEquals(10, goal.getTotal());
    }

    @Test
    void customGoalsOnlyMoveThroughCommandsAndTheApi() {
        RunningGoal goal = start("vote_party");
        ServerGoalsApi api = server.getServicesManager().load(ServerGoalsApi.class);
        assertNotNull(api);
        assertTrue(api.addProgress("vote_party", ichiban.getUniqueId(), "Ichiban", 3));
        assertFalse(api.addProgress("stone_age", ichiban.getUniqueId(), "Ichiban", 3), "not running");
        assertEquals(3, goal.getTotal());
        assertEquals(3, api.contribution("vote_party", ichiban.getUniqueId()));
        assertEquals("Vote Party", api.runningGoals().get(0).name());
    }

    @Test
    void travelCountsWholeBlocksAndKeepsTheRest() {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("goals.walk.objective.type", "travel_blocks");
        yaml.set("goals.walk.target", 1000);
        goals.definitions(GoalLoader.load(yaml, plugin.getSLF4JLogger()));
        RunningGoal goal = start("walk");

        goals.travel(ichiban, org.bukkit.Statistic.WALK_ONE_CM, 250);
        assertEquals(2, goal.getTotal());
        goals.travel(ichiban, org.bukkit.Statistic.WALK_ONE_CM, 60); // 50 left over + 60 = 110
        assertEquals(3, goal.getTotal());
        goals.travel(ichiban, org.bukkit.Statistic.AVIATE_ONE_CM, 10_000); // elytra isnt in the default list
        assertEquals(3, goal.getTotal());
    }

    @Test
    void progressSurvivesARestart() {
        RunningGoal goal = start("stone_age");
        mineStone(ichiban, 7_000);
        mineStone(sayf, 300);
        goals.addDirect(goal, UUID.randomUUID(), "Offline", 1); // nothing new pending, 25% was already reached
        YamlConfiguration saved = goals.save();

        Goals fresh = new Goals(plugin, clock, (p, a) -> {
        });
        fresh.definitions(goals.getDefinitions());
        fresh.load(saved);

        RunningGoal restored = fresh.running("stone_age");
        assertNotNull(restored);
        assertEquals(7_301, restored.getTotal());
        assertEquals(7_000, restored.contribution(ichiban.getUniqueId()));
        assertEquals("SAYF", restored.name(sayf.getUniqueId()));
        assertTrue(restored.reached(25), "milestones aren't handed out twice after a restart");
        assertEquals(goal.getEnds(), restored.getEnds());
    }

    @Test
    void reloadingGoalsKeepsProgress() {
        RunningGoal goal = start("stone_age");
        mineStone(ichiban, 50);
        goals.definitions(goals.getDefinitions());
        assertEquals(50, goals.running("stone_age").getTotal());
        assertEquals(goal, goals.running("stone_age"));
    }
}
