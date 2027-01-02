package dev.mce.runtime.physics;

import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.slf4j.LoggerFactory;

/**
 * Blocks that move as one heavy thing (D289). The mod Sable does the work; this is all of it the story engine asks for, so
 * that nothing else has to know that mod, and the game starts without it too.
 */
public interface Bodies {
    String MOD = "sable";

    /** Ties one body to a place of the world. */
    interface Tie {
        /** The place it is tied to goes there. */
        void move(Vec3 to);

        boolean holds();

        void cut();
    }

    /** How it is tied. */
    enum By {
        /** One point stays, everything turns around it. */
        ROPE,
        /** It only turns around a line, which is one of the three of the world. */
        HINGE,
        /** It does not turn at all, and goes where the tie goes. */
        STIFF,
        /** It is drawn there softly and can be held up. */
        SPRING
    }

    /** Whether there is anything of that kind at all. */
    static boolean there() {
        return Here.IT != null;
    }

    static Bodies get() {
        return Here.IT;
    }

    /** These blocks are not in the world any more, but one thing; null when that did not work. */
    UUID make(ServerLevel level, List<BlockPos> blocks);

    /** It is loaded. */
    boolean has(Level level, UUID id);

    /** It is gone with all its blocks, nothing drops. */
    void remove(ServerLevel level, UUID id);

    /** A place of its own as a place of the world, and the other way round. */
    Vec3 out(Level level, UUID id, Vec3 own, float partial);

    Vec3 in(Level level, UUID id, Vec3 world);

    /** Blocks a second. */
    Vec3 speed(ServerLevel level, UUID id);

    /** How heavy it is, by the count of usual blocks. */
    double weight(ServerLevel level, UUID id);

    /** It gets so much faster, in blocks a second, and turns by so much. */
    void push(ServerLevel level, UUID id, Vec3 by, Vec3 turn);

    /**
     * @param own the point of it that is tied, {@code to} the place in the world
     * @param axis of a hinge
     * @param force of a spring, how much it can hold; 0 without end
     */
    Tie tie(ServerLevel level, UUID id, By how, Vec3 own, Vec3 to, Vec3 axis, double force);

    AABB room(Level level, UUID id);

    /** What this block belongs to, or null. */
    UUID of(Level level, BlockPos at);

    final class Here {
        private static final Bodies IT = find();

        private Here() {}

        private static Bodies find() {
            if (!ModList.get().isLoaded(MOD)) return null;
            try {
                return new SableBodies();
            } catch (LinkageError e) {
                LoggerFactory.getLogger("MCE").error("This version of Sable is not known, physical things are off", e);
                return null;
            }
        }
    }
}
