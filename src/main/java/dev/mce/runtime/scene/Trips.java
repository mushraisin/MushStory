package dev.mce.runtime.scene;

import dev.mce.MceServices;
import dev.mce.data.model.Journey;
import dev.mce.data.model.V3;
import dev.mce.runtime.play.SkipRun;
import dev.mce.runtime.stage.Stages;
import dev.mce.runtime.story.Travel;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * A scene far away or in another world takes its players there in the dark and brings them back afterwards (D214).
 * Where they came from is kept with the player, so nobody is left behind when the game was closed meanwhile.
 */
final class Trips {
    private static final String BACK = "mce_scene_back";
    /** Land so far away may not be there for the client. */
    private static final double FAR = 128;
    /** No ground so far under the feet: they hang there while they watch. */
    private static final int DEEP = 4;

    /** Who is on the way back, and what waits for it. */
    private final Map<UUID, Runnable> returning = new HashMap<>();

    static boolean far(ServerPlayer p, ServerLevel level, AnchorFrame frame) {
        return p.serverLevel() != level || p.position().distanceTo(at(frame)) > FAR;
    }

    private static Vec3 at(AnchorFrame f) {
        return new Vec3(f.x(), f.y(), f.z());
    }

    /** They set off; {@code false} when all of them are there already. */
    boolean leave(SceneInstance s, List<ServerPlayer> all) {
        List<ServerPlayer> go = all.stream().filter(p -> far(p, s.level, s.frame)).toList();
        for (ServerPlayer p : go) {
            remember(p);
            returning.remove(p.getUUID());
            ride(p, s.level, at(s.frame), s.frame.yaw(), 0.5);
        }
        return !go.isEmpty();
    }

    /** Their way is over and the picture of the land is there. */
    boolean arrived(SceneInstance s, List<ServerPlayer> all) {
        if (all.stream().anyMatch(p -> SkipRun.on(p.getUUID()))) return false;
        Stages.air(s.level, at(s.frame));
        for (ServerPlayer p : all) if (away(p) && !far(p, s.level, s.frame)) hang(p);
        return true;
    }

    private static void hang(ServerPlayer p) {
        BlockPos on = p.blockPosition();
        for (int i = 0; i <= DEEP; i++) if (!p.level().getBlockState(on.below(i)).isAir()) return;
        p.setNoGravity(true);
        p.setDeltaMovement(Vec3.ZERO);
    }

    private static void ride(ServerPlayer p, ServerLevel to, Vec3 at, float yaw, double fade) {
        String place = SceneActions.place(at.x, at.y, at.z, yaw, to);
        MceServices.get()
                .progress()
                .own(
                        p,
                        new Journey.Skip(
                                Optional.empty(),
                                Optional.empty(),
                                Optional.of(place),
                                Optional.of(V3.ZERO),
                                Optional.empty(),
                                List.of(),
                                Optional.empty(),
                                Optional.empty(),
                                false,
                                Journey.Look.DARK,
                                Optional.of(0.2),
                                fade,
                                List.of(),
                                List.of()),
                        "a scene far away");
    }

    static boolean away(ServerPlayer p) {
        return p.getPersistentData().contains(BACK);
    }

    /** They come back to where they are now. */
    static void remember(ServerPlayer p) {
        if (away(p)) return;
        CompoundTag t = new CompoundTag();
        t.putString("at", SceneActions.place(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.serverLevel()));
        p.getPersistentData().put(BACK, t);
    }

    /** They stay where the scene has brought them. */
    static void stay(ServerPlayer p) {
        p.getPersistentData().remove(BACK);
        p.setNoGravity(false);
    }

    /** @param then when they are there, or at once when they have not been away */
    void home(ServerPlayer p, Runnable then) {
        if (!away(p) || p.isDeadOrDying()) {
            stay(p);
            then.run();
            return;
        }
        AnchorStore.Anchor a = SceneActions.read(p.getPersistentData().getCompound(BACK).getString("at")).orElseThrow();
        ServerLevel to = p.server.getLevel(a.dimension());
        returning.put(p.getUUID(), then);
        ride(p, to == null ? p.server.overworld() : to, at(a.frame()), a.yaw(), 0.2); // the place without the scene is hardly seen
    }

    /** @param cut it was stopped @param on another scene follows, so they come back after that one */
    void over(List<ServerPlayer> all, boolean stays, boolean cut, boolean on, Consumer<UUID> told) {
        for (ServerPlayer p : all) {
            if (stays) stay(p);
            if (cut) now(p);
            if (on) told.accept(p.getUUID());
            else home(p, () -> told.accept(p.getUUID()));
        }
    }

    /** Without the dark: an author has stopped it, or comes back into the game. */
    static void now(ServerPlayer p) {
        var skips = MceServices.get().progress().own("skip");
        if (skips != null) skips.stop(p, "");
        if (!away(p)) return;
        String at = p.getPersistentData().getCompound(BACK).getString("at");
        p.stopRiding();
        Travel.go(p, V3.ZERO, Optional.empty(), Optional.of(at));
        p.fallDistance = 0;
        stay(p);
    }

    void tick(MinecraftServer server) {
        for (UUID u : List.copyOf(returning.keySet())) {
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p != null && SkipRun.on(u)) continue;
            Runnable then = returning.remove(u);
            if (p == null) continue; // when they come again they are brought back
            stay(p);
            then.run();
        }
    }

    void clear() {
        returning.clear();
    }
}
