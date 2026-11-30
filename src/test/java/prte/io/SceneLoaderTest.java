package prte.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import prte.core.Scene;
import prte.core.Vec3;

class SceneLoaderTest {

    private static final String VALID = """
            # comentario
            camera 0 1 5  0 0 0  0 1 0  60
            background 0.1 0.2 0.3
            ambient 0.05 0.05 0.05   # comentario final
            material rojo 1 0 0  0.9 0.1 8 0.0
            sphere 0 0 0 1 rojo
            light 5 5 5  1 1 1
            """;

    @Test
    void parsesValidScene() {
        Scene s = SceneLoader.parse(VALID, "test");
        assertEquals(1, s.spheres().size());
        assertEquals(1, s.lights().size());
        assertEquals(new Vec3(0.1, 0.2, 0.3), s.background());
        assertEquals(60.0, s.camera().verticalFovDegrees());
        assertEquals(new Vec3(1, 0, 0), s.spheres().get(0).material().color());
    }

    @Test
    void backgroundAndAmbientDefaultToBlack() {
        Scene s = SceneLoader.parse("camera 0 0 5 0 0 0 0 1 0 45\n", "test");
        assertEquals(Vec3.ZERO, s.background());
        assertEquals(Vec3.ZERO, s.ambient());
    }

    @Test
    void errorsReportLineNumber() {
        assertError("camera 0 0 5 0 0 0 0 1 0 45\nsphere 0 0 0 1 nada\n", "test:2:");
        assertError("camera 0 0 5 0 0 0 0 1 0 45\nfoo 1 2 3\n", "test:2:");
        assertError("camera 0 0 5 0 0 0 0 1\n", "test:1:");
        assertError("camera 0 0 5 0 0 0 0 1 0 abc\n", "test:1:");
        assertError("camera 0 0 5 0 0 0 0 1 0 45\nmaterial m 1 1 1 1 0 8 2\n", "test:2:");
        assertError("camera 0 0 5 0 0 0 0 1 0 45\nmaterial m 1 1 1 1 0 8 0\nsphere 0 0 0 -1 m\n", "test:3:");
        assertError("camera 0 0 5 0 0 0 0 1 0 45\ncamera 0 0 5 0 0 0 0 1 0 45\n", "test:2:");
        assertError("camera 0 0 5 0 0 0 0 1 0 45\nmaterial m 1 1 1 1 0 8 0\nmaterial m 1 1 1 1 0 8 0\n", "test:3:");
        assertError("camera 0 0 0 0 0 0 0 1 0 45\n", "test:1:");
        assertError("background 0 0 0\n", "falta la directiva 'camera'");
    }

    @Test
    void loadsShippedBasicScene() throws IOException {
        Scene s = SceneLoader.load(Path.of("scenes", "basic.scene"));
        assertTrue(s.spheres().size() >= 2);
        assertTrue(s.lights().size() >= 1);
    }

    private static void assertError(String text, String expectedFragment) {
        SceneLoader.SceneFormatException e = assertThrows(SceneLoader.SceneFormatException.class,
                () -> SceneLoader.parse(text, "test"));
        assertTrue(e.getMessage().contains(expectedFragment),
                "mensaje '" + e.getMessage() + "' debería contener '" + expectedFragment + "'");
    }
}
