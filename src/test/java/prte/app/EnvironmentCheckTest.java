package prte.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class EnvironmentCheckTest {

    @Test
    void availableProcessorsIsPositive() {
        assertTrue(Runtime.getRuntime().availableProcessors() >= 1);
    }

    @Test
    void probeCompletesAllTasksWithinPoolSize() throws InterruptedException {
        EnvironmentCheck.ProbeResult r = EnvironmentCheck.runProbe(4, 16);
        assertEquals(16, r.completedTasks());
        assertFalse(r.threadNames().isEmpty());
        assertTrue(r.threadNames().size() <= 4, "no debe usar más hilos que el tamaño del pool");
    }

    @Test
    void singleThreadPoolUsesOneThread() throws InterruptedException {
        EnvironmentCheck.ProbeResult r = EnvironmentCheck.runProbe(1, 8);
        assertEquals(8, r.completedTasks());
        assertEquals(1, r.threadNames().size());
    }

    @Test
    void probeRejectsInvalidArguments() {
        assertThrows(IllegalArgumentException.class, () -> EnvironmentCheck.runProbe(0, 4));
        assertThrows(IllegalArgumentException.class, () -> EnvironmentCheck.runProbe(2, 0));
    }

    @Test
    void parseThreadsHandlesDefaultsAndErrors() {
        assertEquals(7, Main.parseThreads(new String[] {}, 7));
        assertEquals(3, Main.parseThreads(new String[] {"--threads", "3"}, 7));
        assertThrows(IllegalArgumentException.class, () -> Main.parseThreads(new String[] {"--threads"}, 7));
        assertThrows(IllegalArgumentException.class, () -> Main.parseThreads(new String[] {"--threads", "0"}, 7));
        assertThrows(IllegalArgumentException.class, () -> Main.parseThreads(new String[] {"--threads", "x"}, 7));
        assertThrows(IllegalArgumentException.class, () -> Main.parseThreads(new String[] {"--foo"}, 7));
    }
}
