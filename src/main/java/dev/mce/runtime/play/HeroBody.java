package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Hero;
import dev.mce.data.model.Own;
import dev.mce.data.model.Play;
import dev.mce.runtime.story.Actions;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/** What the player can do as one of the {@link HeroesRun}. */
final class HeroBody {
    private static final ResourceLocation MOD = ResourceLocation.fromNamespaceAndPath("mce", "hero");

    private static final double TALL = 1.8;

    private HeroBody() {}

    /** Health, speed and strength of this one. */
    static void body(ServerPlayer p, Hero.One o) {
        set(p, Attributes.MAX_HEALTH, o.health() - 20, AttributeModifier.Operation.ADD_VALUE);
        set(p, Attributes.MOVEMENT_SPEED, o.speed() - 1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        set(p, Attributes.ATTACK_DAMAGE, o.power() - 1, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        // the eyes are as high as those of their 3D model
        double tall = o.hero().equals(Hero.ME)
                ? TALL
                : MceServices.get()
                        .npcs()
                        .tall(ResourceLocation.parse(o.hero()))
                        .orElse((float) TALL);
        set(p, Attributes.SCALE, Math.clamp(tall / TALL, 0.25, 3) - 1, AttributeModifier.Operation.ADD_VALUE);
    }

    /** The game forgets hearts over the usual ones at the way out, so they are given back at the way in. */
    static void wake(ServerPlayer p, float life, Runnable gives) {
        boolean full = p.getHealth() >= p.getMaxHealth();
        gives.run();
        if (full && life > p.getHealth()) p.setHealth(Math.min(life, p.getMaxHealth()));
    }

    private static void set(ServerPlayer p, Holder<Attribute> what, double by, AttributeModifier.Operation how) {
        var a = p.getAttribute(what);
        if (a == null) return;
        if (by == 0) a.removeModifier(MOD);
        else a.addOrUpdateTransientModifier(new AttributeModifier(MOD, by, how));
    }

    /** What was begun for one character ends with them. */
    static void undo(ServerPlayer p, List<Action> all) {
        for (Action a : all) {
            switch (a) {
                case Own o -> MceServices.get().progress().own(o.type()).stop(p, o.name());
                case Play.Skills s -> Actions.run(p, List.of(new Play.Skills(false, false, 1)), "hero");
                case Action.Move m -> Actions.run(p, List.of(new Action.MoveFree(10)), "hero");
                case Action.Heart h -> Actions.run(p, List.of(new Action.HeartStop(10)), "hero");
                default -> {}
            }
        }
    }
}
