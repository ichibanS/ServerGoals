package me.ichiban.servergoals;

import me.ichiban.servergoals.goal.Goals;
import me.ichiban.servergoals.goal.ObjectiveType;
import me.ichiban.servergoals.goal.RunningGoal;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockbukkit.mockbukkit.entity.PlayerMock;

import java.util.ArrayList;
import java.util.List;

public abstract class GoalsTestBase {

    protected ServerMock server;
    protected ServerGoals plugin;
    protected Goals goals;
    protected TestClock clock;
    protected PlayerMock ichiban;
    protected PlayerMock sayf;
    protected final List<String> ran = new ArrayList<>();

    @BeforeEach
    void startServer() {
        server = MockBukkit.mock();
        plugin = MockBukkit.load(ServerGoals.class);
        goals = plugin.getGoals();
        clock = new TestClock();
        goals.setClock(clock);
        goals.setRewards((player, action) -> ran.add(player.getName() + ": " + action));
        ichiban = server.addPlayer("Ichiban");
        sayf = server.addPlayer("SAYF");
    }

    @AfterEach
    void stopServer() {
        MockBukkit.unmock();
    }

    protected RunningGoal start(String id) {
        return goals.start(goals.definition(id));
    }

    protected void mineStone(Player player, long amount) {
        goals.progress(player, ObjectiveType.BREAK_BLOCKS, goal -> goal.targets().matches(Material.STONE), amount);
    }

    protected List<String> ranFor(String player) {
        return ran.stream().filter(line -> line.startsWith(player + ": "))
                .map(line -> line.substring(player.length() + 2)).toList();
    }
}
