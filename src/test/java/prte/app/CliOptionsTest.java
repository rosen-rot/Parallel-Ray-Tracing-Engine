package prte.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class CliOptionsTest {

    private static CliOptions parse(String... args) {
        return CliOptions.parse(args, 7);
    }

    @Test
    void envUsesDefaultOrGivenThreads() {
        assertEquals(7, parse("env").threads());
        assertEquals(3, parse("env", "--threads", "3").threads());
    }

    @Test
    void renderDefaultsAndOutputName() {
        CliOptions o = parse("render", "--scene", "scenes/basic.scene");
        assertEquals(CliOptions.Command.RENDER, o.command());
        assertEquals(CliOptions.DEFAULT_WIDTH, o.width());
        assertEquals(CliOptions.DEFAULT_HEIGHT, o.height());
        assertEquals(CliOptions.DEFAULT_DEPTH, o.maxDepth());
        assertEquals(CliOptions.DEFAULT_TILE, o.tileSize());
        assertEquals(Path.of("output", "images", "basic.png"), o.out());
    }

    @Test
    void renderParsesAllOptions() {
        CliOptions o = parse("render", "--scene", "a.scene", "--width", "320", "--height", "200",
                "--depth", "0", "--tile", "8", "--out", "x.png");
        assertEquals(320, o.width());
        assertEquals(200, o.height());
        assertEquals(0, o.maxDepth());
        assertEquals(8, o.tileSize());
        assertEquals(Path.of("x.png"), o.out());
    }

    @Test
    void rejectsInvalidInput() {
        assertThrows(IllegalArgumentException.class, () -> parse());
        assertThrows(IllegalArgumentException.class, () -> parse("foo"));
        assertThrows(IllegalArgumentException.class, () -> parse("env", "--threads"));
        assertThrows(IllegalArgumentException.class, () -> parse("env", "--threads", "0"));
        assertThrows(IllegalArgumentException.class, () -> parse("env", "--threads", "x"));
        assertThrows(IllegalArgumentException.class, () -> parse("env", "--foo", "1"));
        assertThrows(IllegalArgumentException.class, () -> parse("render"));
        assertThrows(IllegalArgumentException.class, () -> parse("render", "--scene", "a", "--width", "0"));
        assertThrows(IllegalArgumentException.class, () -> parse("render", "--scene", "a", "--depth", "-1"));
        assertThrows(IllegalArgumentException.class, () -> parse("render", "--scene", "a", "--bar", "1"));
    }
}
