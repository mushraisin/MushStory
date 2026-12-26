package dev.mce.runtime.play;

import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Eyes and ears of whoever looks for the player, and what the player hears of them (D110). */
final class HuntSenses {
    /** How wrong they are about where a step came from. */
    private static final double WIDE = 2.5;

    private final List<ItemEntity> thrown = new ArrayList<>();
    private Vec3 was, stepped;

    void thrown(ItemEntity item) {
        thrown.add(item);
    }

    /** Things the player has thrown make a noise where they fall. */
    void things(Consumer<Vec3> heard) {
        thrown.removeIf(i -> {
            if (i.isRemoved() || i.getAge() > 200) return true;
            if (!i.onGround()) return false;
            i.level().playSound(null, i, SoundEvents.STONE_HIT, SoundSource.PLAYERS, 1, 0.7f);
            heard.accept(i.position());
            return true;
        });
    }

    /** Where they think the steps of the player come from, or null when nothing is heard. */
    Vec3 steps(NpcEntity npc, ServerPlayer p, double hears) {
        Vec3 now = p.position();
        double moved = was == null ? 0 : now.subtract(was).horizontalDistance();
        was = now;
        if (p.isCrouching() || moved < 0.03 || Hunts.hidden(p.getUUID())) return null;
        double far = hears * (p.isSprinting() ? 2 : 1) / (1 + GrowRun.more(p, "quiet"));
        if (npc.distanceTo(p) > far) return null;
        var r = npc.getRandom();
        return now.add((r.nextDouble() - 0.5) * WIDE, 0, (r.nextDouble() - 0.5) * WIDE);
    }

    /** @param wide how far to each side they see, in degrees */
    static boolean sees(NpcEntity npc, ServerPlayer p, double most, double wide) {
        if (p.isSpectator() || p.isInvisible() || p.level() != npc.level() || Hunts.hidden(p.getUUID())) return false;
        Vec3 eye = npc.getEyePosition(), way = p.getEyePosition().subtract(eye);
        double far = way.length();
        if (far > most) return false;
        double turned = Math.toDegrees(Math.atan2(-way.x, way.z)) - npc.getYHeadRot();
        if (far > 1.6 && Math.abs(Mth.wrapDegrees(turned)) > wide) return false;
        return clear(npc, eye, p.getEyePosition())
                || clear(npc, eye, p.position().add(0, 0.6, 0));
    }

    private static boolean clear(NpcEntity npc, Vec3 from, Vec3 to) {
        var line = new ClipContext(from, to, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, npc);
        return npc.level().clip(line).getType() == HitResult.Type.MISS;
    }

    /** How much surer a glance makes them, in one tick; at 1 they are sure. */
    static double glance(NpcEntity npc, ServerPlayer p, double most) {
        // who carries a light is seen from afar
        int hand = Handlights.light(p);
        double light =
                hand > 0 ? 1.5 : Mth.clamp(p.level().getMaxLocalRawBrightness(p.blockPosition()) / 10.0, 0.25, 1);
        double near = 1 - npc.distanceTo(p) / Math.max(1, most);
        return (0.02 + 0.1 * near) * (p.isCrouching() ? 0.5 : 1) * light / (1 + GrowRun.more(p, "quiet"));
    }

    static void sound(NpcEntity npc, SoundEvent what, float loud, float pitch) {
        npc.level().playSound(null, npc.getX(), npc.getY(), npc.getZ(), what, SoundSource.HOSTILE, loud, pitch);
    }

    /** Heavy steps, so that the player hears from where they come. */
    void walks(NpcEntity npc, boolean runs) {
        if (stepped == null) stepped = npc.position();
        if (npc.position().distanceTo(stepped) < (runs ? 1.5 : 1.05)) return;
        stepped = npc.position();
        sound(
                npc,
                SoundEvents.RAVAGER_STEP,
                runs ? 0.9f : 0.6f,
                0.62f + npc.getRandom().nextFloat() * 0.1f);
    }
}
