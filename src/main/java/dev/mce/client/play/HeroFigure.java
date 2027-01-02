package dev.mce.client.play;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.MceServices;
import dev.mce.client.NpcLookEvent;
import dev.mce.client.anim.Mannequin;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Hero;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.anim.PlayList;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.npc.NpcEntity;
import java.util.Optional;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** Somebody who only stands in the picture where a hero is chosen (D91). */
final class HeroFigure {
    /** For a moment, in seconds: the longest one, and one of a 3D model that does not say how long it is. */
    private static final double LONGEST = 5, OWN = 2.4;

    private static final ResourceLocation BREATHE = ResourceLocation.parse("mce:breathe");

    /** The player as they are, whoever they play now. */
    private static final class Self extends Mannequin {
        private final boolean holds;

        Self(LocalPlayer real, boolean holds) {
            super(real);
            this.holds = holds;
            dress();
        }

        @Override
        protected ItemStack wears(EquipmentSlot slot) {
            return holds || slot.isArmor() ? super.wears(slot) : ItemStack.EMPTY;
        }

        @Override
        protected boolean blinks() {
            return true;
        }

        @Override
        public boolean themselves() {
            return true;
        }

        @Override
        public PlayerSkin getSkin() {
            var own = NeoForge.EVENT_BUS.post(new NpcLookEvent(NpcPayloads.OWN + getUUID())).look();
            if (own != null && own.skin() != null) // clothes a story has put on them
                return new PlayerSkin(
                        own.skin(), null, null, null, own.slim() ? PlayerSkin.Model.SLIM : PlayerSkin.Model.WIDE, true);
            var info = Minecraft.getInstance().getConnection().getPlayerInfo(getUUID());
            return info == null ? DefaultPlayerSkin.get(getUUID()) : info.getSkin();
        }
    }

    final LivingEntity body;
    private final PlayTools tools;
    private final HeroCard card;
    private final PlayList plays = new PlayList();
    private Play now;
    private double heard;

    HeroFigure(PlayTools tools, HeroCard card) {
        this(tools, card, true);
    }

    /** Somebody who only stands there. */
    static HeroFigure of(PlayTools tools, String who, String doing) {
        Optional<ResourceLocation> none = Optional.empty(),
                does = doing.isEmpty() ? none : Optional.of(ResourceLocation.parse(doing));
        return new HeroFigure(tools, new HeroCard(0, who, "", "", does, none, none, null));
    }

    /** @param holds the player has in their hands what they have */
    HeroFigure(PlayTools tools, HeroCard card, boolean holds) {
        this.tools = tools;
        this.card = card;
        Minecraft mc = Minecraft.getInstance();
        if (card.hero().equals(Hero.ME)) body = new Self(mc.player, holds);
        else {
            NpcEntity npc = new NpcEntity(MceServices.get().npcs().types().npc(), mc.level);
            npc.setNpcId(ResourceLocation.parse(card.hero()));
            body = npc;
        }
        AnimDef rest = tools.anims().def(BREATHE);
        tools.anims().bind(body, partial -> {
            BodyPose out = new BodyPose();
            out.add(rest, new Play(rest, 0, true, 1).time(ticks()), 1);
            plays.pose(out, ticks());
            return out;
        });
        act(card.doing(), true);
    }

    /** The moth has come to them, or has gone on. */
    void near(boolean near) {
        if (card.near().isPresent()) act(near ? card.near() : card.doing(), true);
    }

    /** @return for how long it is worth looking, in seconds */
    double taken() {
        if (card.taken().isEmpty()) return 0;
        act(card.taken(), false);
        AnimDef d = tools.anims().def(card.taken().get());
        return Math.min(LONGEST, d == PlayList.NOTHING ? OWN : d.length() / 20.0);
    }

    /** Something once, then as before. */
    void does(String id) {
        act(Optional.of(ResourceLocation.parse(id)), false);
    }

    /** An animation of a story, or one that their own 3D model has. */
    private void act(Optional<ResourceLocation> id, boolean again) {
        AnimDef d = id.map(tools.anims()::def).orElse(PlayList.NOTHING);
        now = new Play(d, ticks(), again || d.loop(), 1);
        heard = 0;
        plays.start(now);
        if (!(body instanceof NpcEntity npc)) return;
        if (id.isPresent() && d == PlayList.NOTHING) npc.playAnimation(id.get(), again, 1);
        else npc.stopAnimation();
    }

    /** Time goes on here while the world stands almost still. */
    static double ticks() {
        return Util.getMillis() % 10_000_000 / 50.0;
    }

    void put(Vec3 feet, float yaw, float look, float down) {
        if (body instanceof NpcEntity npc) {
            var own = NeoForge.EVENT_BUS.post(new NpcLookEvent(card.hero())).body();
            if (own != null) npc.measure(own.wide(), own.tall()); // known once the model has come
        }
        body.setPos(feet);
        body.setYRot(look);
        body.setXRot(down);
        body.setOldPosAndRot();
        body.yBodyRot = body.yBodyRotO = yaw;
        body.yHeadRot = body.yHeadRotO = look;
        body.tickCount = (int) ticks();
        double at = now.total(ticks());
        tools.anims().sounds(now, heard, at, body);
        heard = at;
    }

    void draw(Vec3 eye, PoseStack pose, MultiBufferSource to, int light) {
        Vec3 at = body.position().subtract(eye);
        float part = (float) (ticks() - (int) ticks());
        Minecraft.getInstance()
                .getEntityRenderDispatcher()
                .render(body, at.x, at.y, at.z, body.getYRot(), part, pose, to, light);
    }

    /** In blocks; that of a 3D model is known once it has come. */
    float tall() {
        return body.getBbHeight();
    }

    void gone() {
        tools.anims().unbind(body);
    }
}
