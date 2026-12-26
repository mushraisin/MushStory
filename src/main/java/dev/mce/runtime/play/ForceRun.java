package dev.mce.runtime.play;

import com.mojang.logging.LogUtils;
import dev.mce.data.model.Force;
import dev.mce.data.model.Own;
import dev.mce.data.model.V3;
import dev.mce.runtime.story.Travel;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.phys.Vec3;

/** What happens to the player in one moment, at once and one after another: a push, a potion, a command (D201). */
public final class ForceRun {
    private ForceRun() {}

    /** @return false when it is something that lasts */
    public static boolean now(ServerPlayer p, Own what) {
        if (!(what instanceof Force force) || force instanceof Force.Summon) return false;
        act(p, force);
        return true;
    }

    private static void act(ServerPlayer p, Force what) {
        switch (what) {
            case Force.Push f -> push(p, f);
            case Force.Potion f -> potion(p, f);
            case Force.Command f ->
                p.server
                        .getCommands()
                        .performPrefixedCommand(
                                p.createCommandSourceStack().withPermission(2).withSuppressedOutput(),
                                f.run());
            case Force.Summon f -> {}
        }
    }

    private static void push(ServerPlayer p, Force.Push f) {
        Vec3 way = Vec3.directionFromRotation(0, p.getYRot());
        if (f.anchor().isPresent()) {
            var from = Travel.spot(p, new V3(0, 0, 0), f.anchor());
            if (from.isEmpty()) return;
            Vec3 d = p.position().subtract(from.get().pos()).multiply(1, 0, 1);
            if (d.lengthSqr() > 0.01) way = d.normalize();
        }
        p.setDeltaMovement(way.scale(f.forward() / 20).add(0, f.up() / 20, 0));
        p.hurtMarked = false;
        p.connection.send(new ClientboundSetEntityMotionPacket(p));
    }

    private static void potion(ServerPlayer p, Force.Potion f) {
        if (f.potion().isEmpty()) {
            if (!f.on()) p.removeAllEffects();
            return;
        }
        var effect = BuiltInRegistries.MOB_EFFECT.getHolder(f.potion().get());
        if (effect.isEmpty()) {
            LogUtils.getLogger().warn("No effect {}: the story goes on without it", f.potion().get());
        } else if (!f.on()) p.removeEffect(effect.get());
        else {
            int ticks = f.seconds() <= 0 ? MobEffectInstance.INFINITE_DURATION : (int) Math.round(f.seconds() * 20);
            p.addEffect(new MobEffectInstance(effect.get(), ticks, f.power() - 1, false, !f.quiet(), !f.quiet()));
        }
    }
}
