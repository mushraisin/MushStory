package dev.mce.client.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Contact;
import dev.mce.runtime.anim.Play;
import java.util.Optional;
import java.util.function.BiConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** What is heard and seen at the marks of an animation: a sound, a shake, particles, an effect. */
public final class AnimMarks {
    private static final double SHAKE_RANGE_SQR = 24 * 24;

    /** Shows an effect on somebody (D62). */
    public interface Effects {
        void show(ResourceLocation effect, LivingEntity who, Optional<Contact> at);
    }

    public Effects effects = (effect, who, at) -> {};
    private final BiConsumer<Float, Integer> shake;

    AnimMarks(BiConsumer<Float, Integer> shake) {
        this.shake = shake;
    }

    /** Plays the events between two moments of an animation. */
    void fire(Play p, double from, double to, Vec3 at, LivingEntity who) {
        if (p.def().events().isEmpty() || to <= from) return;
        double length = p.def().round(), into = p.def().into();
        double base = p.loop() ? Math.floor(Math.max(0, from - into) / length) * length : 0;
        for (AnimDef.Event e : p.def().events()) {
            if (e.t() < into) {
                if (e.t() > from && e.t() <= to) fire(p, e, at, who);
                continue;
            }
            double t = base + e.t();
            boolean now = t > from && t <= to || p.loop() && t + length > from && t + length <= to;
            if (now) fire(p, e, at, who);
        }
    }

    private void fire(Play p, AnimDef.Event e, Vec3 at, LivingEntity who) {
        fire(e, at);
        // a scene knows its effects beforehand
        if (who != null) e.effect().ifPresent(id -> effects.show(id, who, e.at()));
    }

    private void fire(AnimDef.Event e, Vec3 at) {
        Minecraft mc = Minecraft.getInstance();
        e.sound()
                .ifPresent(s -> mc.level.playLocalSound(
                        at.x,
                        at.y + 1,
                        at.z,
                        SoundEvent.createVariableRangeEvent(s),
                        SoundSource.PLAYERS,
                        (float) e.volume(),
                        1f,
                        false));
        if (e.shake() > 0 && mc.gameRenderer.getMainCamera().getPosition().distanceToSqr(at) < SHAKE_RANGE_SQR) {
            shake.accept((float) e.shake(), 10);
        }
        if (e.particle().map(BuiltInRegistries.PARTICLE_TYPE::get).orElse(null) instanceof SimpleParticleType type) {
            RandomSource r = mc.level.random;
            for (int i = 0; i < e.count(); i++) {
                mc.level.addParticle(
                        type,
                        at.x + r.nextGaussian() * 0.3,
                        at.y + 1 + r.nextGaussian() * 0.4,
                        at.z + r.nextGaussian() * 0.3,
                        0,
                        0.02,
                        0);
            }
        }
    }
}
