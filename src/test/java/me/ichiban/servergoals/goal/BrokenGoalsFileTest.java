package me.ichiban.servergoals.goal;

import me.ichiban.servergoals.GoalsTestBase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BrokenGoalsFileTest extends GoalsTestBase {

    private static final String BROKEN = "goals:\n\tstone_age:\n"; // yaml hates tabs

    private Path file;

    @BeforeEach
    void startGoal() throws IOException {
        file = plugin.getDataFolder().toPath().resolve("goals.yml");
        start("stone_age");
        mineStone(ichiban, 100);
    }

    @Test
    void startingWithABrokenFileLeavesSavedProgressAlone() throws IOException {
        server.getPluginManager().disablePlugin(plugin);
        Files.writeString(file, BROKEN);
        server.getPluginManager().enablePlugin(plugin);

        assertFalse(plugin.isEnabled());
        String saved = Files.readString(file.resolveSibling("data.yml"));
        assertTrue(saved.contains(ichiban.getUniqueId() + ": 100"), saved);
    }

    @Test
    void reloadKeepsTheGoalsAlreadyLoaded() throws IOException {
        int before = goals.getDefinitions().size();
        Files.writeString(file, BROKEN);
        plugin.reload();
        assertNotEquals(0, before);
        assertEquals(before, goals.getDefinitions().size());
    }
}
