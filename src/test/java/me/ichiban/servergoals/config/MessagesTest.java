package me.ichiban.servergoals.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MessagesTest {

    @Test
    void missingKeysComeFromTheJar(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("messages.yml");
        Files.writeString(file, "hello: mine\nhelp: one line\n");
        Messages messages = new Messages(file.toFile(),
                new StringReader("hello: theirs\nbye: cya\nlength: 12\nhelp: [a, b]\ntop: [x, y]\n"));

        assertEquals("mine", messages.string("hello"));
        assertEquals("cya", messages.string("bye"));
        assertEquals("", messages.string("nope"));
        assertEquals(12, messages.integer("length", 5));
        assertEquals(5, messages.integer("nope", 5));
        assertEquals(List.of("one line"), messages.list("help"));
        assertEquals(List.of("x", "y"), messages.list("top"));
    }
}
