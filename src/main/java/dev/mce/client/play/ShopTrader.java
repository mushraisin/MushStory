package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.runtime.story.VillagerTrades;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.Vec3;

/** Who stands behind the counter: a character of the story, or a villager of the world (D205). */
abstract class ShopTrader {
    abstract void put(Vec3 feet, float yaw, float look, float down);

    /** Glad of a deal, or not. */
    abstract void answers(boolean yes);

    abstract void draw(Vec3 eye, PoseStack pose, MultiBufferSource to, int light);

    abstract void gone();

    static ShopTrader of(PlayTools tools, String who) {
        if (who.isEmpty()) return null;
        if (!who.startsWith(VillagerTrades.BODY)) return new Told(HeroFigure.of(tools, who, ""));
        return real(who) instanceof AbstractVillager v ? new Folk(v) : null;
    }

    private static Entity real(String who) {
        return Minecraft.getInstance().level.getEntity(Integer.parseInt(who.substring(VillagerTrades.BODY.length())));
    }

    /** What a villager is called and how much they know of their trade; "" for all others. */
    static String title(String who) {
        if (!who.startsWith(VillagerTrades.BODY) || !(real(who) instanceof AbstractVillager v)) return "";
        String name = v.getDisplayName().getString();
        return v instanceof Villager w
                ? name + " - " + I18n.get("merchant.level." + w.getVillagerData().getLevel())
                : name;
    }

    private static final class Told extends ShopTrader {
        private final HeroFigure body;

        Told(HeroFigure body) {
            this.body = body;
        }

        @Override
        void put(Vec3 feet, float yaw, float look, float down) {
            body.put(feet, yaw, look, down);
        }

        @Override
        void answers(boolean yes) {
            body.does(yes ? "mce:nod" : "mce:shake_head");
        }

        @Override
        void draw(Vec3 eye, PoseStack pose, MultiBufferSource to, int light) {
            body.draw(eye, pose, to, light);
        }

        @Override
        void gone() {
            body.gone();
        }
    }

    /** A villager has no movements of a character: they nod and shake the head as the game lets them. */
    private static final class Folk extends ShopTrader {
        private static final double LONG = 14;

        private final LivingEntity body;
        private double said = -1000;
        private boolean yes;

        Folk(AbstractVillager real) {
            body = (LivingEntity) real.getType().create(real.level());
            if (body instanceof Villager v && real instanceof Villager r) v.setVillagerData(r.getVillagerData());
        }

        @Override
        void put(Vec3 feet, float yaw, float look, float down) {
            float t = (float) Mth.clamp((HeroFigure.ticks() - said) / LONG, 0, 1);
            float nod = yes ? 16 * Mth.sin(t * Mth.TWO_PI) * (1 - t) : 0;
            if (body instanceof AbstractVillager v) v.setUnhappyCounter(!yes && t < 1 ? 20 : 0);
            body.setPos(feet);
            body.setYRot(look);
            body.setXRot(down + nod);
            body.setOldPosAndRot();
            body.yBodyRot = body.yBodyRotO = yaw;
            body.yHeadRot = body.yHeadRotO = look;
            body.tickCount = (int) HeroFigure.ticks();
        }

        @Override
        void answers(boolean yes) {
            this.yes = yes;
            said = HeroFigure.ticks();
        }

        @Override
        void draw(Vec3 eye, PoseStack pose, MultiBufferSource to, int light) {
            Vec3 at = body.position().subtract(eye);
            float part = (float) (HeroFigure.ticks() - (int) HeroFigure.ticks());
            Minecraft.getInstance()
                    .getEntityRenderDispatcher()
                    .render(body, at.x, at.y, at.z, body.getYRot(), part, pose, to, light);
        }

        @Override
        void gone() {}
    }
}
