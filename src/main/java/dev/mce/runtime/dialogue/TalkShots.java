package dev.mce.runtime.dialogue;

import dev.mce.data.model.Enums.TalkView;
import dev.mce.data.model.V3;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * The camera of a dialogue (D63): which view comes when nobody says, and where the camera of a view stands.
 * Pure, so both sides and the tests use it.
 */
public final class TalkShots {
    /** After so many lines with a face on them, both are shown again. */
    private static final int REMIND = 5;

    /** Where the camera stands, what it looks at, how wide it sees. */
    public record Shot(V3 from, V3 to, double fov) {}

    private String talker = "";
    /** Everybody who has said something. */
    private final Set<ResourceLocation> spoke = new HashSet<>();

    private int since;
    private boolean told;

    /** The author has named a view: it stays for the next line. */
    void told() {
        told = true;
    }

    /** The view for a line of {@code speaker}, or nothing to leave the picture as it is. */
    Optional<TalkView> line(Optional<String> speaker) {
        boolean first = talker.isEmpty();
        boolean other = speaker.isPresent() && !speaker.get().equals(talker);
        speaker.ifPresent(s -> talker = s);
        speaker.map(ResourceLocation::tryParse).ifPresent(spoke::add);
        if (told) {
            told = false;
            since = 0;
            return Optional.empty();
        }
        if (speaker.isEmpty()) return Optional.empty();
        since++;
        if (first) return Optional.of(TalkView.BOTH);
        if (other) return Optional.of(TalkView.SHOULDER);
        if (since > REMIND) {
            since = 0;
            return Optional.of(TalkView.BOTH);
        }
        return Optional.of(TalkView.FACE);
    }

    /** The speaker of the last line, whom a view without a name is about. */
    String talker() {
        return talker;
    }

    Set<ResourceLocation> spoke() {
        return spoke;
    }

    /**
     * @param me the eyes of the player
     * @param them the eyes of the one who speaks
     * @param side 1 or -1: from which side
     * @param seconds since the view began; the camera comes nearer very slowly
     */
    public static Shot of(TalkView view, V3 me, V3 them, int side, double seconds) {
        double dx = them.x() - me.x(), dz = them.z() - me.z();
        double far = Math.hypot(dx, dz);
        if (far < 0.05) {
            dz = 1;
            far = 1;
        }
        double fx = dx / far, fz = dz / far; // from me to them
        double near = Math.min(0.3, Math.max(0, seconds) * 0.025);
        return switch (view) {
            case ME -> face(me, fx, fz, side, near);
            case SHOULDER -> {
                double back = 1.7 - near;
                V3 from = new V3(
                        me.x() - fx * back - fz * side * 0.85, me.y() + 0.2, me.z() - fz * back + fx * side * 0.85);
                yield new Shot(from, new V3(them.x(), them.y() - 0.3, them.z()), 48);
            }
            case BOTH -> beside(me, them, fx, fz, side, Math.max(2.8, far * 1.1) - near, 0.1, 50);
            case WIDE -> beside(me, them, fx, fz, side, Math.max(6, far * 1.8) - near * 2, 2.2, 55);
            default -> face(them, -fx, -fz, side, near);
        };
    }

    /** Before the face of {@code who}, who looks along {@code fx, fz}, a little from the side. */
    private static Shot face(V3 who, double fx, double fz, int side, double near) {
        double a = Math.toRadians(26 * side), d = 2.3 - near;
        double x = fx * Math.cos(a) - fz * Math.sin(a), z = fx * Math.sin(a) + fz * Math.cos(a);
        // lower than the eyes: the words cover the lower part of the picture
        V3 to = new V3(who.x(), who.y() - 0.25, who.z());
        return new Shot(new V3(who.x() + x * d, who.y() + 0.05, who.z() + z * d), to, 42);
    }

    private static Shot beside(V3 me, V3 them, double fx, double fz, int side, double d, double up, double fov) {
        V3 mid = new V3((me.x() + them.x()) / 2, (me.y() + them.y()) / 2, (me.z() + them.z()) / 2);
        // turned a little to the one who speaks
        double x = -fz * side * 0.94 - fx * 0.34, z = fx * side * 0.94 - fz * 0.34;
        return new Shot(
                new V3(mid.x() + x * d, mid.y() + up, mid.z() + z * d), new V3(mid.x(), mid.y() - 0.45, mid.z()), fov);
    }
}
