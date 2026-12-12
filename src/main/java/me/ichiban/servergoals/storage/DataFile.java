package me.ichiban.servergoals.storage;

import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicLong;

// writes to a temp file and swaps it, so a crash while saving doesnt leave half a file
public final class DataFile {

    private final Plugin plugin;
    private final Path file;
    private final Logger log;
    // every save gets a number, so if an old one finishes late it gets ignored
    private final AtomicLong saves = new AtomicLong();

    private long written;

    public DataFile(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml").toPath();
        this.log = plugin.getSLF4JLogger();
    }

    public YamlConfiguration read() {
        YamlConfiguration data = new YamlConfiguration();
        if (!Files.exists(file)) return data;
        try {
            data.loadFromString(Files.readString(file, StandardCharsets.UTF_8));
        } catch (IOException | InvalidConfigurationException e) {
            Path broken = file.resolveSibling("data.broken-" + System.currentTimeMillis() + ".yml");
            try {
                Files.move(file, broken);
                log.error("Could not read data.yml ({}), kept it as {} and starting fresh", e.getMessage(),
                        broken.getFileName());
            } catch (IOException moveError) {
                log.error("Could not read data.yml ({}) or rename it ({}). The next save replaces it, so copy it now",
                        e.getMessage(), moveError.getMessage());
            }
        }
        return data;
    }

    // turns it into text on the main thread (its fast) and writes it on another one
    public void saveAsync(YamlConfiguration data) {
        String text = data.saveToString();
        long number = saves.incrementAndGet();
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> write(text, number));
    }

    // for shutdown, async tasks dont run anymore by then
    public void saveNow(YamlConfiguration data) {
        write(data.saveToString(), saves.incrementAndGet());
    }

    private synchronized void write(String text, long number) {
        // an autosave thats still waiting cant overwrite the newer shutdown save
        if (number <= written) return;
        written = number;
        try {
            Files.createDirectories(file.getParent());
            Path tmp = file.resolveSibling("data.yml.tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            try {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            log.error("Could not save data.yml: {}", e.getMessage());
        }
    }
}
