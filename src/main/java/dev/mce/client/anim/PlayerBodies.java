package dev.mce.client.anim;

import dev.mce.client.GuiseEvent;
import dev.mce.data.model.Figure;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Build;
import dev.mce.runtime.anim.Miens;
import java.util.function.Supplier;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * What PlayerAnimator does not do for real players (D24): bent elbows, knees and spine, also in
 * armour, and the face.
 */
public final class PlayerBodies {
    private static final BodyPose STRAIGHT = new BodyPose();

    private final ClientAnims anims;
    private final Supplier<FaceLook> faces;

    /** {@code faces}: what the settings let a face do. */
    public PlayerBodies(ClientAnims anims, Supplier<FaceLook> faces) {
        this.anims = anims;
        this.faces = faces;
    }

    public void install(IEventBus modBus, IEventBus game) {
        modBus.addListener(EntityRenderersEvent.AddLayers.class, e -> {
            FaceMap.forget(); // resources were loaded again
            for (var model : e.getSkins()) {
                if (e.getSkin(model) instanceof PlayerRenderer r) {
                    r.addLayer(new FaceLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>>(
                            r, anims, p -> p instanceof Mannequin m && m.look() != null ? m.look() : look(p)));
                    r.addLayer(new WoundLayer(r));
                    r.addLayer(new dev.mce.client.play.PackLayer(r));
                }
            }
        });
        game.addListener(RenderPlayerEvent.Pre.class, e -> {
            if (e.getEntity() instanceof AbstractClientPlayer p) bend(e, anims.pose(p, e.getPartialTick()), Bodies.figure(p), Bodies.build(p));
        });
        // the next player is drawn with the same model
        game.addListener(RenderPlayerEvent.Post.class, e -> bend(e, STRAIGHT, Figure.USUAL, Build.USUAL));
    }

    /** Who plays a character of the story has their face. */
    private FaceLook look(AbstractClientPlayer p) {
        AbstractClientPlayer who = p instanceof Mannequin m ? m.real : p;
        FaceLook own = faces.get().and(who.getData(Miens.OF));
        if (p instanceof Mannequin m && m.themselves()) return own;
        var guise = NeoForge.EVENT_BUS.post(new GuiseEvent(p.getUUID())).look();
        return guise == null ? own : faces.get().and(guise.face());
    }

    private static void bend(RenderPlayerEvent e, BodyPose pose, Figure figure, Build build) {
        Folds.form(e.getRenderer().getModel(), figure, build);
        Folds.apply(e.getRenderer().getModel(), pose);
        for (var layer : e.getRenderer().layers) {
            if (!(layer instanceof HumanoidArmorLayer<?, ?, ?> armor)) continue;
            Folds.form(armor.innerModel, figure, build);
            Folds.form(armor.outerModel, figure, build);
            Folds.apply(armor.innerModel, pose);
            Folds.apply(armor.outerModel, pose);
        }
    }
}
