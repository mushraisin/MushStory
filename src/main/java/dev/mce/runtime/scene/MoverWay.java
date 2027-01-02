package dev.mce.runtime.scene;

import dev.mce.data.model.Mover;
import dev.mce.data.model.SceneDef;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/**
 * How a building would go from its first place to one of its stops (D279), for an author who is still making it.
 *
 * @param rooms the room it takes at each stop, the first place among them
 * @param hinge the block it turns around
 */
public record MoverWay(SceneDef scene, AnchorFrame frame, List<AABB> rooms, AABB hinge) {
    /** @param stop 0 for a building that only stands there */
    public static MoverWay of(Mover what, AnchorFrame frame, int stop) {
        Moving m = new Moving(what, "", Level.OVERWORLD, frame, "look");
        int to = Math.clamp(stop, 0, m.stops() - 1);
        return new MoverWay(
                m.way(to), m.ground(null).frame(), IntStream.range(0, m.stops()).mapToObj(m::room).toList(), m.hinge());
    }
}
