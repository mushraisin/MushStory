package dev.mce.client.npc;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.anim.FaceLayer;
import dev.mce.data.model.AnimDef;
import dev.mce.runtime.anim.Build;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.npc.NpcEntity;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws {@code mce:npc} with the player model (wide or slim arms) and its skin, then the name
 * this player knows it by and any speech bubble above it.
 */
public final class NpcRenderer extends EntityRenderer<NpcEntity> {
    private static final double NEAR_SQR = 8 * 8;
    private static final double ALWAYS_SQR = 32 * 32;

    private final ClientNpcs npcs;
    private final Body wide;
    private final Body slim;
    private final GeoNpcRenderer geo;
    private final ClientAnims anims;

    public NpcRenderer(EntityRendererProvider.Context ctx, ClientNpcs npcs, ClientAnims anims) {
        super(ctx);
        this.npcs = npcs;
        this.anims = anims;
        this.wide = new Body(ctx, false, npcs, anims);
        this.slim = new Body(ctx, true, npcs, anims);
        this.geo = new GeoNpcRenderer(ctx, npcs, anims);
        this.shadowRadius = 0.5f;
        npcs.hidden = npc -> anims.drawn.test(npc);
    }

    /** While a scene draws its actors itself, the real ones behind it are not in the picture. */
    @Override
    public boolean shouldRender(NpcEntity npc, Frustum frustum, double x, double y, double z) {
        // whoever walks through the eye of the player would only be a black wall for a moment
        boolean inside = npc.getBoundingBox().inflate(0.25, 0.1, 0.25).contains(x, y, z);
        return !inside && !anims.drawn.test(npc) && super.shouldRender(npc, frustum, x, y, z);
    }

    /** Has a 3D model of its own instead of the body of a player. */
    public boolean geo(NpcEntity npc) {
        return npcs.entry(npc).flatMap(NpcPayloads.Entry::geo).isPresent();
    }

    private Body body(NpcEntity npc) {
        return npcs.slim(npc) ? slim : wide;
    }

    /** From here on a name plate is as large as in the game itself, blocks. */
    private static final float FULL = 5;

    @Override
    public net.minecraft.world.phys.Vec3 getRenderOffset(NpcEntity npc, float partial) {
        return anims.aside(npc, partial);
    }

    @Override
    public void render(NpcEntity npc, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Optional<NpcPayloads.Entry> e = npcs.entry(npc);
        if (geo(npc)) geo.render(npc, yaw, partial, pose, buffers, light);
        else body(npc).render(npc, yaw, partial, pose, buffers, light);
        npcs.shine(
                npc, pose.last().pose().transformPosition(new org.joml.Vector3f(0, npc.getBbHeight() / 2, 0)), partial);
        if (e.isEmpty() || Minecraft.getInstance().options.hideGui) return;
        double d = entityRenderDispatcher.distanceToSqr(npc);
        int plate = e.get().nameplate();
        boolean showName = npcs.showNames()
                && npc.level().getEntity(npc.getId()) == npc // not somebody who is only drawn
                && npcs.fighting != npc.getId()
                && (plate == 0 && d < ALWAYS_SQR || plate == 1 && d < NEAR_SQR);
        if (showName) {
            Component name = Component.literal(npcs.text(e.get().nameKey()))
                    .withStyle(Style.EMPTY.withColor(TextColor.fromRgb(e.get().color())));
            tag(npc, name, pose, buffers, light, partial, d);
        }
        float above = (showName ? 0.3f : 0) + (npcs.bubble(npc).isPresent() ? 0.3f : 0);
        npcs.marks.above(npc, above);
        npcs.bubble(npc).ifPresent(b -> {
            pose.pushPose();
            pose.translate(0, showName ? 0.3 : 0, 0);
            tag(npc, Component.literal(npcs.text(b.textKey())), pose, buffers, light, partial, d);
            pose.popPose();
        });
    }

    /** Near by it does not grow any more: it would cover the face. */
    private void tag(
            NpcEntity npc,
            Component text,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            float partial,
            double sqr) {
        float s = Math.clamp((float) Math.sqrt(sqr) / FULL, 0.3f, 1);
        pose.pushPose();
        double low = geo(npc) ? 0 : Math.min(0, anims.pose(npc, partial).moved(AnimDef.Bone.ROOT).y() / 16 * npcs.grown(npc));
        pose.translate(0, (npc.tall() + 0.35f) * (1 - s) + low, 0); // over those who sit
        pose.scale(s, s, s);
        // in the dark black letters would lie on a black plate
        int seen = LightTexture.pack(Math.max(LightTexture.block(light), 11), LightTexture.sky(light));
        renderNameTag(npc, text, pose, buffers, seen, partial);
        pose.popPose();
    }

    @Override
    public ResourceLocation getTextureLocation(NpcEntity npc) {
        return npcs.skin(npc);
    }

    /** The model half: a humanoid renderer with the player model. */
    private static final class Body extends HumanoidMobRenderer<NpcEntity, PlayerModel<NpcEntity>> {
        private final ClientNpcs npcs;

        Body(EntityRendererProvider.Context ctx, boolean slim, ClientNpcs npcs, ClientAnims anims) {
            super(
                    ctx,
                    new NpcModel(
                            ctx.bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER),
                            slim,
                            anims,
                            npcs.statues,
                            npcs::figure,
                            npc -> Build.of(npcs.grown(npc))),
                    0.5f);
            this.npcs = npcs;
            addLayer(new FaceLayer<>(this, anims, npcs::face));
            addLayer(new NpcArmor(this, ctx, slim, npcs, anims));
        }

        @Override
        public ResourceLocation getTextureLocation(NpcEntity npc) {
            return npcs.skin(npc);
        }

        @Override
        protected boolean shouldShowName(NpcEntity npc) {
            return false;
        }
    }
}
