package dev.mce.client.npc;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.anim.OwnMove;
import dev.mce.client.sky.SkyStage;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.StoryAnim;
import dev.mce.runtime.story.GeoFiles;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.animation.Animation;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.keyframe.BoneAnimation;
import software.bernie.geckolib.animation.keyframe.event.data.CustomInstructionKeyframeData;
import software.bernie.geckolib.animation.keyframe.event.data.ParticleKeyframeData;
import software.bernie.geckolib.animation.keyframe.event.data.SoundKeyframeData;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.model.data.EntityModelData;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.util.Color;

/**
 * GeckoLib body for {@code geckolib} model NPCs; asset ids come from the NPC table. Ids are
 * full asset paths, e.g. {@code demo:mce/models/wolf.geo.json}; {@link Geos} knows where they are.
 */
final class GeoNpcRenderer extends GeoEntityRenderer<NpcEntity> {
    private static final ResourceLocation MISSING = ResourceLocation.withDefaultNamespace("missingno");

    private static final Color IN_PACK = Color.ofRGB(0.40f, 0.49f, 0.60f);

    private final ClientNpcs npcs;

    GeoNpcRenderer(EntityRendererProvider.Context ctx, ClientNpcs npcs, ClientAnims anims) {
        super(ctx, new Model(npcs, anims));
        this.npcs = npcs;
        addRenderLayer(new GlassDepth(this, npc -> glass(npcs, npc)));
    }

    @Override
    public void scaleModelForRender(
            float wide,
            float tall,
            PoseStack pose,
            NpcEntity npc,
            BakedGeoModel model,
            boolean again,
            float partial,
            int light,
            int overlay) {
        float by = scale(npcs, npc);
        super.scaleModelForRender(wide * by, tall * by, pose, npc, model, again, partial, light, overlay);
    }

    private static boolean glass(ClientNpcs npcs, NpcEntity npc) {
        return npcs.entry(npc)
                .flatMap(NpcPayloads.Entry::geo)
                .filter(NpcPayloads.Geo::glass)
                .isPresent();
    }

    /** Glass is seen through and shines by itself. */
    @Override
    public RenderType getRenderType(NpcEntity npc, ResourceLocation picture, MultiBufferSource buffers, float partial) {
        return glass(npcs, npc)
                ? RenderType.entityTranslucentEmissive(picture)
                : super.getRenderType(npc, picture, buffers, partial);
    }

    @Override
    public void render(NpcEntity npc, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        super.render(npc, yaw, partial, pose, buffers, glass(npcs, npc) ? LightTexture.FULL_BRIGHT : light);
    }

    /** Shader packs make what shines several times as bright; glass would be a white spot then. */
    @Override
    public Color getRenderColor(NpcEntity npc, float partial, int light) {
        return SkyStage.throughPack() && glass(npcs, npc)
                ? IN_PACK
                : super.getRenderColor(npc, partial, light);
    }

    private static float scale(ClientNpcs npcs, NpcEntity npc) {
        return npcs.entry(npc)
                .flatMap(NpcPayloads.Entry::geo)
                .map(NpcPayloads.Geo::scale)
                .orElse(1f);
    }

    private static final class Model extends GeoModel<NpcEntity> {
        /** Stands still: for a model without the animation somebody asked for. */
        private static final Animation REST = new Animation(
                "mce.rest",
                20,
                Animation.LoopType.LOOP,
                new BoneAnimation[0],
                new Animation.Keyframes(
                        new SoundKeyframeData[0], new ParticleKeyframeData[0], new CustomInstructionKeyframeData[0]));

        private final ClientNpcs npcs;
        private final ClientAnims anims;
        private final GeoBones bones = new GeoBones();
        private final Map<NpcEntity, Integer> seen = new WeakHashMap<>();
        private BakedGeoModel shown;

        Model(ClientNpcs npcs, ClientAnims anims) {
            this.npcs = npcs;
            this.anims = anims;
        }

        private ResourceLocation pick(NpcEntity npc, Function<NpcPayloads.Geo, String> part) {
            return npcs.entry(npc)
                    .flatMap(NpcPayloads.Entry::geo)
                    .map(part)
                    .filter(s -> !s.isEmpty())
                    .map(ResourceLocation::tryParse)
                    .orElse(MISSING);
        }

        @Override
        public ResourceLocation getModelResource(NpcEntity npc) {
            return pick(npc, NpcPayloads.Geo::model);
        }

        @Override
        public ResourceLocation getTextureResource(NpcEntity npc) {
            ResourceLocation known = npcs.geos.picture(pick(npc, NpcPayloads.Geo::texture));
            return known != null ? npcs.statues.skin(npc, known) : MISSING;
        }

        @Override
        public ResourceLocation getAnimationResource(NpcEntity npc) {
            return pick(npc, NpcPayloads.Geo::animations);
        }

        @Override
        public BakedGeoModel getBakedModel(ResourceLocation id) {
            BakedGeoModel model = id.equals(MISSING) ? Geos.NOTHING : npcs.geos.model(id);
            if (model != shown) {
                bones.undo(); // the old one is shown again later
                getAnimationProcessor().setActiveModel(model);
                bones.of(model);
                shown = model;
            }
            return model;
        }

        // --- which animation ---

        private BakedAnimations moves(NpcEntity npc) {
            return npcs.geos.moves(getAnimationResource(npc));
        }

        @Override
        public Animation getAnimation(NpcEntity npc, String name) {
            BakedAnimations all = moves(npc);
            if (name.equals("idle")) {
                Animation own = npcs.entry(npc)
                        .flatMap(e -> e.manner().idle())
                        .map(id -> all.getAnimation(id.getPath()))
                        .orElse(null);
                if (own != null) return own;
            }
            Animation a = all.getAnimation(name);
            return a != null ? a : name.equals("idle") ? REST : getAnimation(npc, "idle");
        }

        private boolean has(NpcEntity npc, String name) {
            return moves(npc).getAnimation(name) != null;
        }

        /** Whether one of the model's own animations is playing what the story asked for. */
        private boolean busy(NpcEntity npc) {
            StoryAnim a = npc.storyAnim();
            return a != null && has(npc, a.path());
        }

        // --- moving ---

        @Override
        public void handleAnimations(NpcEntity npc, long id, AnimationState<NpcEntity> state, float partial) {
            GeoFiles.Size size = npcs.geos.size(getModelResource(npc).toString());
            if (npc instanceof GeoDoll doll) doll.size = size;
            bones.undo();
            if (npcs.statues.is(npc)) {
                bones.rest();
                over(npc, state, state.getData(DataTickets.ENTITY_MODEL_DATA), partial);
                return;
            }
            EntityModelData head = state.getData(DataTickets.ENTITY_MODEL_DATA);
            List<OwnMove> scene = anims.moves(npc, partial);
            if (scene != null) {
                float by = scale(npcs, npc);
                npc.measure(size.width() * by, size.height() * by); // nobody else tells a stand-in
                bones.rest();
                for (OwnMove m : scene) {
                    Animation a = m.name().equals("idle")
                            ? getAnimation(npc, "idle")
                            : moves(npc).getAnimation(m.name());
                    if (a != null) GeoMoves.apply(m, a, bones);
                }
                over(npc, state, head, partial);
                return;
            }
            Integer known = seen.put(npc, npcs.geos.version());
            if (known != null && known != npcs.geos.version())
                npc.getAnimatableInstanceCache()
                        .getManagerForId(id)
                        .getAnimationControllers()
                        .values()
                        .forEach(AnimationController::forceAnimationReset);
            super.handleAnimations(npc, id, state, partial);
            if (!busy(npc)) over(npc, state, head, partial);
        }

        /** What the engine adds: looking, walking for those who have no walk, poses for bones it knows. */
        private void over(NpcEntity npc, AnimationState<NpcEntity> state, EntityModelData head, float partial) {
            if (head != null) bones.look(-head.netHeadYaw(), -head.headPitch());
            if (!has(npc, "walk")) bones.walk(state.getLimbSwing(), state.getLimbSwingAmount());
            bones.pose(anims.pose(npc, partial));
        }
    }
}
