package dev.mce.client.anim;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.WoundsEvent;
import dev.mce.data.model.Wounds;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.IntStream;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;

/** Wounds and bandages over the skin of a player (D96), on whatever skin it is. */
final class WoundLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
    private static final ResourceLocation[][] WOUNDS = pictures(Wounds.Kind.values(), Wounds.WORST),
            CLOTH = pictures(Wounds.Cloth.values(), 4);

    WoundLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
        super(parent);
    }

    /** By the name of the kind and how much there is of it. */
    private static ResourceLocation[][] pictures(Enum<?>[] kinds, int n) {
        return Arrays.stream(kinds)
                .map(k -> IntStream.rangeClosed(1, n)
                        .mapToObj(i -> ResourceLocation.fromNamespaceAndPath(
                                "mce",
                                "textures/entity/wounds/" + k.name().toLowerCase(Locale.ROOT) + "_" + i + ".png"))
                        .toArray(ResourceLocation[]::new))
                .toArray(ResourceLocation[][]::new);
    }

    private ModelPart[] parts(int i) {
        var m = getParentModel();
        return switch (i) {
            case 0 -> new ModelPart[] {m.head, m.hat};
            case 1 -> new ModelPart[] {m.body, m.jacket};
            case 2 -> new ModelPart[] {m.rightArm, m.rightSleeve};
            case 3 -> new ModelPart[] {m.leftArm, m.leftSleeve};
            case 4 -> new ModelPart[] {m.rightLeg, m.rightPants};
            default -> new ModelPart[] {m.leftLeg, m.leftPants};
        };
    }

    @Override
    public void render(
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            AbstractClientPlayer who,
            float limb,
            float limbAmount,
            float partial,
            float age,
            float headYaw,
            float headPitch) {
        if (who.isInvisible()) return;
        var state = NeoForge.EVENT_BUS.post(new WoundsEvent(who.getUUID())).state();
        if (state == null) return;
        for (int i = 0; i < state.parts().length; i++) {
            var s = state.parts()[i];
            if (s.level() > 0) draw(WOUNDS[s.kind()][s.level() - 1], i, pose, buffers, light, who);
            if (s.cloth() > 0) draw(CLOTH[s.cloth()][s.much() - 1], i, pose, buffers, light, who);
        }
    }

    private void draw(
            ResourceLocation picture,
            int part,
            PoseStack pose,
            MultiBufferSource buffers,
            int light,
            AbstractClientPlayer who) {
        var to = buffers.getBuffer(RenderType.entityTranslucent(picture));
        int over = LivingEntityRenderer.getOverlayCoords(who, 0);
        for (ModelPart m : parts(part)) if (m.visible) m.render(pose, to, light, over);
    }
}
