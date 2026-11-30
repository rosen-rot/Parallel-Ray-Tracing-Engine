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
    void renderStrategyOptions() {
        CliOptions seq = parse("render", "--scene", "a.scene");
        assertEquals(CliOptions.Strategy.SEQUENTIAL, seq.strategy());
        assertEquals(1, seq.threads());

        CliOptions block = parse("render", "--scene", "a.scene", "--strategy", "static");
        assertEquals(CliOptions.Strategy.STATIC, block.strategy());
        assertEquals(7, block.threads(), "por defecto usa los procesadores disponibles");
        assertEquals(CliOptions.NO_CHUNK, block.chunk());

        CliOptions cyclic = parse("render", "--scene", "a.scene", "--strategy", "static", "--threads", "4", "--chunk", "8");
        assertEquals(4, cyclic.threads());
        assertEquals(8, cyclic.chunk());
    }

    @Test
    void allStrategiesAndEffectiveChunks() {
        assertEquals(0, parse("render", "--scene", "a", "--strategy", "static").effectiveChunk());
        assertEquals(4, parse("render", "--scene", "a", "--strategy", "static", "--chunk", "4").effectiveChunk());
        assertEquals(1, parse("render", "--scene", "a", "--strategy", "dynamic").effectiveChunk());
        assertEquals(8, parse("render", "--scene", "a", "--strategy", "dynamic", "--chunk", "8").effectiveChunk());
        assertEquals(1, parse("render", "--scene", "a", "--strategy", "guided").effectiveChunk());
        assertEquals(CliOptions.Strategy.FORKJOIN, parse("render", "--scene", "a", "--strategy", "forkjoin").strategy());
    }

    @Test
    void benchOptions() {
        CliOptions b = parse("bench", "--scene", "a.scene", "--strategy", "dynamic", "--threads", "2",
                "--warmup", "0", "--reps", "7", "--csv", "r.csv", "--verify", "--cooldown-ms", "500");
        assertEquals(CliOptions.Command.BENCH, b.command());
        assertEquals(0, b.warmup());
        assertEquals(7, b.reps());
        assertEquals(Path.of("r.csv"), b.csv());
        assertEquals(true, b.verify());
        assertEquals(500, b.cooldownMs());
        assertEquals(null, b.out(), "bench no escribe imagen");

        CliOptions d = parse("bench", "--scene", "a.scene");
        assertEquals(CliOptions.DEFAULT_WARMUP, d.warmup());
        assertEquals(CliOptions.DEFAULT_REPS, d.reps());
        assertEquals(false, d.verify());

        assertThrows(IllegalArgumentException.class, () -> parse("bench", "--scene", "a", "--out", "x.png"));
        assertThrows(IllegalArgumentException.class, () -> parse("render", "--scene", "a", "--reps", "3"));
        assertThrows(IllegalArgumentException.class, () -> parse("render", "--scene", "a", "--verify"));
        assertThrows(IllegalArgumentException.class, () -> parse("bench", "--scene", "a", "--reps", "0"));
    }

    @Test
    void rejectsInvalidStrategyCombinations() {
        assertThrows(IllegalArgumentException.class, () -> parse("render", "--scene", "a", "--strategy", "magic"));
        assertThrows(IllegalArgumentException.class, () -> parse("render", "--scene", "a", "--threads", "4"));
        assertThrows(IllegalArgumentException.class, () -> parse("render", "--scene", "a", "--chunk", "4"));
        assertThrows(IllegalArgumentException.class,
                () -> parse("render", "--scene", "a", "--strategy", "static", "--chunk", "0"));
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
