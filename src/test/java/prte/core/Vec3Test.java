package prte.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

class Vec3Test {

    private static final double EPS = 1e-12;

    @Test
    void basicOperations() {
        Vec3 a = new Vec3(1, 2, 3);
        Vec3 b = new Vec3(4, -5, 6);
        assertEquals(new Vec3(5, -3, 9), a.add(b));
        assertEquals(new Vec3(-3, 7, -3), a.sub(b));
        assertEquals(new Vec3(2, 4, 6), a.scale(2));
        assertEquals(new Vec3(4, -10, 18), a.mul(b));
        assertEquals(12.0, a.dot(b), EPS);
    }

    @Test
    void crossFollowsRightHandRule() {
        assertEquals(new Vec3(0, 0, 1), new Vec3(1, 0, 0).cross(new Vec3(0, 1, 0)));
        assertEquals(new Vec3(1, 0, 0), new Vec3(0, 1, 0).cross(new Vec3(0, 0, 1)));
    }

    @Test
    void normalizeProducesUnitLength() {
        assertEquals(1.0, new Vec3(3, 4, 12).normalize().length(), EPS);
        assertThrows(ArithmeticException.class, () -> Vec3.ZERO.normalize());
    }

    @Test
    void reflectAboutNormal() {
        Vec3 d = new Vec3(1, -1, 0);
        Vec3 n = new Vec3(0, 1, 0);
        assertEquals(new Vec3(1, 1, 0), d.reflect(n));
    }
}
