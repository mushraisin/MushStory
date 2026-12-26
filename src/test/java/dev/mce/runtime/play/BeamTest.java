package dev.mce.runtime.play;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

class BeamTest {
    private static final Beam.Walls OPEN = (a, b) -> b;

    private static Set<Integer> lit(double turn, Beam.Walls walls) {
        // south to the mirror, then to the east when it stands at 45 degrees between
        return Beam.of(
                        new Vec3(0, 0, 0),
                        0,
                        List.of(new Vec3(0, 0, 6)),
                        List.of(turn),
                        List.of(new Vec3(5, 1, 6)),
                        walls)
                .lit();
    }

    @Test
    void aMirrorSendsItOn() {
        assertEquals(Set.of(0), lit(-135, OPEN));
        assertEquals(Set.of(0), lit(45, OPEN)); // it has two sides
        assertEquals(Set.of(), lit(0, OPEN));
        assertEquals(Set.of(), lit(-90, OPEN));
    }

    @Test
    void aWallStopsIt() {
        assertEquals(Set.of(), lit(-135, (a, b) -> a.z < 1 ? new Vec3(0, 0, 3) : b));
        assertEquals(Set.of(), lit(-135, (a, b) -> a.z > 1 ? new Vec3(2, 0, 6) : b));
    }

    @Test
    void twoMirrorsFaceToFaceEnd() {
        var way = Beam.of(
                new Vec3(0, 0, 0),
                0,
                List.of(new Vec3(0, 0, 6), new Vec3(0, 0, 2)),
                List.of(180.0, 0.0),
                List.of(),
                OPEN);
        assertEquals(true, way.points().size() < 8);
    }
}
