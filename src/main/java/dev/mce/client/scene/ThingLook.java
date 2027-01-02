package dev.mce.client.scene;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.SheetedDecalTextureGenerator;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.data.model.Prop;
import dev.mce.data.model.V3;
import dev.mce.runtime.bag.Loops;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a thing of a scene looks like (D48): the stack, the block or the entity with its own data. Things
 * may come from any mod, so one that fails to draw is left out instead of taking the game down.
 */
final class ThingLook {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Things");

    /** A block and what its own renderer needs; {@code data} is null for a plain block. */
    private record Built(BlockState state, BlockEntity data) {}

    private final Prop prop;
    private Object what; // ItemStack, Built, Entity or null

    // where an animal was a tick ago: its legs move as far as it goes
    private V3 before;
    private int stepped;

    ThingLook(Prop prop) {
        this.prop = prop;
        guard(() -> what = create(Minecraft.getInstance(), prop));
    }

    private void guard(Runnable does) {
        try {
            does.run();
        } catch (RuntimeException e) {
            LOGGER.warn("Thing '{}' cannot be shown", prop.id(), e);
            what = null;
        }
    }

    boolean of(Prop p) {
        return prop.equals(p);
    }

    /** The stack of an item, which hands hold in their own way; otherwise null. */
    ItemStack stack() {
        return what instanceof ItemStack s ? s : null;
    }

    /** A lantern that gives light looks lit itself (D174). */
    int lit(int light, double power) {
        int own = what instanceof ItemStack s
                ? Loops.shines(s)
                : what instanceof Built b ? b.state.getLightEmission() : 0;
        if (own == 0 || power <= 0) return light;
        int now = (int) (own * Math.min(1, 0.4 + 0.6 * power));
        return LightTexture.pack(Math.max(LightTexture.block(light), now), LightTexture.sky(light));
    }

    void draw(V3 at, int age, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        Minecraft mc = Minecraft.getInstance();
        PoseStack own = new PoseStack(); // a renderer that fails half way leaves only this one crooked
        own.last().pose().set(pose.last().pose());
        own.last().normal().set(pose.last().normal());
        guard(() -> {
            if (what instanceof Built b) {
                own.translate(-0.5, 0, -0.5);
                block(mc, b.state, b.data, partial, own, buffers, light);
            } else if (what instanceof Entity e) {
                if (e instanceof LivingEntity l) step(l, at, age);
                entity(mc, e, at, age, partial, own, buffers, light);
            }
        });
    }

    /** Cracks of the game over a block that is being struck; the game paints them after all that is solid. */
    void cracks(PoseStack pose, float worn) {
        if (worn <= 0 || !(what instanceof Built b)) return;
        pose.pushPose();
        pose.translate(-0.5, 0, -0.5);
        Minecraft mc = Minecraft.getInstance();
        var type = ModelBakery.DESTROY_TYPES.get(Math.min(8, 1 + (int) (worn * 8)));
        guard(() -> mc.getBlockRenderer()
                .renderBreakingTexture(
                        b.state,
                        new BlockPos(0, mc.level.getMaxBuildHeight() + 8, 0), // nothing beside it hides a side
                        mc.level,
                        pose,
                        new SheetedDecalTextureGenerator(mc.renderBuffers().crumblingBufferSource().getBuffer(type), pose.last(), 1)));
        pose.popPose();
    }

    private void step(LivingEntity who, V3 at, int age) {
        int ticks = age - stepped;
        if (ticks == 0 && before != null) return;
        double moved = before == null || ticks < 0 ? 0 : Math.hypot(at.x() - before.x(), at.z() - before.z()) / ticks;
        before = at;
        stepped = age;
        if (moved > 2) moved = 0; // the time mark has jumped
        who.walkAnimation.update((float) Math.min(moved * 4, 1), 0.4f);
    }

    private static void entity(
            Minecraft mc,
            Entity e,
            V3 at,
            int age,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light) {
        e.setPos(at.x(), at.y(), at.z());
        e.setOldPosAndRot();
        e.tickCount = age;
        var d = mc.getEntityRenderDispatcher();
        d.setRenderShadow(false); // it would turn together with the thing
        try {
            d.render(e, 0, 0, 0, 0, partial, pose, buffers, light);
        } finally {
            d.setRenderShadow(true);
        }
    }

    /** The model and what the block draws by itself; chests and many blocks of mods have only the second. */
    static void block(
            Minecraft mc,
            BlockState state,
            BlockEntity data,
            float partial,
            PoseStack pose,
            MultiBufferSource buffers,
            int light) {
        int plain = OverlayTexture.NO_OVERLAY;
        var renderer = data == null ? null : mc.getBlockEntityRenderDispatcher().getRenderer(data);
        if (state.getRenderShape() == RenderShape.MODEL || renderer == null) {
            int own = state.getLightEmission();
            if (own > 0) { // what shines by itself has no dark side
                light = LightTexture.pack(Math.max(LightTexture.block(light), own), LightTexture.sky(light));
                if (own >= 10) pose.last().normal().set(shining(pose.last().pose()));
            }
            ModelData model = data == null ? ModelData.EMPTY : data.getModelData();
            mc.getBlockRenderer().renderSingleBlock(state, pose, buffers, light, plain, model, null);
        }
        if (renderer != null) renderer.render(data, partial, pose, buffers, light, plain);
    }

    /** Every side that can be seen is lit as the upper one. */
    private static Matrix3f shining(Matrix4f pose) {
        Vector3f eye = new Matrix4f(pose).invert().transformPosition(new Vector3f()).sub(0.5f, 0.5f, 0.5f);
        return new Matrix3f(0, Math.signum(eye.x), 0, 0, Math.signum(eye.y), 0, 0, Math.signum(eye.z), 0);
    }

    /** Only what the block draws by itself. */
    static void own(
            Minecraft mc, BlockEntity data, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        var renderer = mc.getBlockEntityRenderDispatcher().getRenderer(data);
        if (renderer != null) renderer.render(data, partial, pose, buffers, light, OverlayTexture.NO_OVERLAY);
    }

    // --- making ---

    private static Object create(Minecraft mc, Prop p) {
        CompoundTag data = p.data().map(ThingLook::tag).orElseGet(CompoundTag::new);
        if (p.item().isPresent()) {
            ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(p.item().get()));
            if (!data.isEmpty())
                DataComponentPatch.CODEC
                        .parse(mc.level.registryAccess().createSerializationContext(NbtOps.INSTANCE), data)
                        .resultOrPartial(e -> LOGGER.warn("Data of thing '{}': {}", p.id(), e))
                        .ifPresent(s::applyComponents);
            return s;
        }
        if (p.entity().isPresent()) {
            Entity e = BuiltInRegistries.ENTITY_TYPE
                    .getOptional(p.entity().get())
                    .map(t -> (Entity) t.create(mc.level))
                    .orElse(null);
            if (e != null && !data.isEmpty()) e.load(data);
            return e;
        }
        BlockState state;
        try {
            state = BlockStateParser.parseForBlock(
                            BuiltInRegistries.BLOCK.asLookup(), p.block().orElse("minecraft:stone"), false)
                    .blockState();
        } catch (CommandSyntaxException e) {
            return null; // the checks told the author
        }
        BlockEntity made = state.getBlock() instanceof EntityBlock b
                ? b.newBlockEntity(BlockPos.containing(mc.player.position()), state)
                : null;
        if (made != null) {
            made.setLevel(mc.level);
            if (!data.isEmpty()) made.loadCustomOnly(data, mc.level.registryAccess());
        }
        return new Built(state, made);
    }

    private static CompoundTag tag(String snbt) {
        try {
            return TagParser.parseTag(snbt);
        } catch (CommandSyntaxException e) {
            return new CompoundTag();
        }
    }
}
