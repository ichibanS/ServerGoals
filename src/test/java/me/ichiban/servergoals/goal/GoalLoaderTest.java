package me.ichiban.servergoals.goal;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.slf4j.Logger;
import org.slf4j.helpers.MessageFormatter;

import java.io.InputStreamReader;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GoalLoaderTest {

    private final List<String> warnings = new ArrayList<>();

    // SLF4J has no easy way to catch the logs, so a proxy collects the warnings
    private final Logger log = (Logger) Proxy.newProxyInstance(Logger.class.getClassLoader(),
            new Class<?>[]{Logger.class}, (proxy, method, args) -> {
                if (method.getName().equals("warn") && args != null && args[0] instanceof String message) {
                    Object[] rest = Arrays.copyOfRange(args, 1, args.length);
                    if (rest.length == 1 && rest[0] instanceof Object[] array) rest = array;
                    warnings.add(MessageFormatter.arrayFormat(message, rest).getMessage());
                }
                return method.getReturnType() == boolean.class ? Boolean.TRUE : null;
            });

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    private Map<String, GoalDefinition> load(String yaml) throws Exception {
        YamlConfiguration file = new YamlConfiguration();
        file.loadFromString(yaml);
        return GoalLoader.load(file, log);
    }

    @Test
    void theBundledGoalsAllLoad() {
        YamlConfiguration file = YamlConfiguration.loadConfiguration(
                new InputStreamReader(getClass().getResourceAsStream("/goals.yml"), StandardCharsets.UTF_8));
        Map<String, GoalDefinition> goals = GoalLoader.load(file, log);

        assertEquals(List.of("stone_age", "lumberjack_weekend", "monster_hunt", "harvest_festival", "gone_fishing",
                "vote_party"), List.copyOf(goals.keySet()));

        GoalDefinition stone = goals.get("stone_age");
        assertEquals(ObjectiveType.BREAK_BLOCKS, stone.type());
        assertEquals(25_000, stone.target());
        assertEquals(Duration.ofDays(3), stone.duration());
        assertEquals(Material.STONE_PICKAXE, stone.icon());
        assertEquals(List.of(25, 50, 75), stone.milestones().stream().map(GoalDefinition.Milestone::percent).toList());
        assertEquals(100, stone.rewards().minContribution());
        assertEquals(3, stone.topRewards().size());
        assertTrue(stone.targets().matches(Material.COBBLESTONE));
        assertFalse(stone.targets().matches(Material.DIRT));
        assertTrue(stone.worlds().isEmpty());
        assertEquals(BossBar.Overlay.NOTCHED_10, stone.barStyle());

        assertEquals(ObjectiveType.CUSTOM, goals.get("vote_party").type());
        assertTrue(goals.get("harvest_festival").targets().isAnything());
    }

    @Test
    void brokenGoalsAreSkippedWithAReason() throws Exception {
        Map<String, GoalDefinition> goals = load("""
                goals:
                  good:
                    objective: { type: break_blocks, targets: [STONE] }
                    target: 10
                  bad_type:
                    objective: { type: dance }
                    target: 10
                  no_target:
                    objective: { type: fish }
                """);
        assertEquals(List.of("good"), List.copyOf(goals.keySet()));
        assertTrue(warnings.stream().anyMatch(w -> w.contains("bad_type") && w.contains("dance")));
        assertTrue(warnings.stream().anyMatch(w -> w.contains("no_target") && w.contains("target")));
    }

    @Test
    void smallMistakesAreReportedButTheGoalStillLoads() throws Exception {
        Map<String, GoalDefinition> goals = load("""
                goals:
                  typo:
                    objective: { type: break_blocks, targets: [STONE, STONEE] }
                    target: 10
                    duration: forever
                    icon: NOT_AN_ITEM
                    bossbar: { color: ORANGE }
                    milestones:
                      150: { rewards: ["[console] say hi"] }
                      50: { rewards: ["[console] say half"] }
                """);
        GoalDefinition goal = goals.get("typo");
        assertTrue(goal.targets().matches(Material.STONE));
        assertEquals(Duration.ofDays(1), goal.duration());
        assertEquals(Material.NETHER_STAR, goal.icon());
        assertEquals(BossBar.Color.BLUE, goal.barColor());
        assertEquals(List.of(50), goal.milestones().stream().map(GoalDefinition.Milestone::percent).toList());
        assertTrue(warnings.stream().anyMatch(w -> w.contains("STONEE")));
        assertTrue(warnings.stream().anyMatch(w -> w.contains("150")));
    }

    @Test
    void mobKeywordsWork() throws Exception {
        GoalDefinition goal = load("""
                goals:
                  hunt:
                    objective: { type: kill_mobs, targets: [HOSTILE, COW] }
                    target: 10
                """).get("hunt");
        assertFalse(goal.targets().isAnything());
    }
}
