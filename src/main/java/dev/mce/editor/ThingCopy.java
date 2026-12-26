package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.MceMod;
import dev.mce.data.model.Prop;
import java.util.Optional;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** Things for a scene copied from the world with all that makes them special (D48). */
final class ThingCopy {
    private static final double FAR = 24;
    /** What an entity knows about its place and its day, not about its looks. */
    private static final String[] NOT_LOOKS = {
        "Pos",
        "Motion",
        "Rotation",
        "UUID",
        "Passengers",
        "Air",
        "Fire",
        "OnGround",
        "FallDistance",
        "PortalCooldown",
        "Brain"
    };

    /** @param whole false when it knows too much to carry along, so only its kind is taken */
    record Copy(JsonObject prop, String name, boolean whole) {}

    private ThingCopy() {}

    static Copy of(ItemStack s, LocalPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("item", BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
        CompoundTag data = new CompoundTag();
        if (!s.getComponentsPatch().isEmpty())
            data = DataComponentPatch.CODEC
                    .encodeStart(p.registryAccess().createSerializationContext(NbtOps.INSTANCE), s.getComponentsPatch())
                    .result()
                    .map(CompoundTag.class::cast)
                    .orElse(data);
        return with(o, data, s.getHoverName().getString());
    }

    private static Copy with(JsonObject o, CompoundTag data, String name) {
        String text = data.toString();
        boolean fits = text.length() <= Prop.MOST_DATA;
        if (!data.isEmpty() && fits) o.addProperty("data", text);
        return new Copy(o, name, fits);
    }

    /** The entity or the block the player looks at. */
    static Optional<Copy> seen(LocalPlayer p) {
        Vec3 eye = p.getEyePosition(), look = p.getLookAngle();
        HitResult block = p.pick(FAR, 1, false);
        double far = block.getType() == HitResult.Type.MISS
                ? FAR
                : block.getLocation().distanceTo(eye);
        var hit = ProjectileUtil.getEntityHitResult(
                p.level(),
                p,
                eye,
                eye.add(look.scale(far)),
                p.getBoundingBox().expandTowards(look.scale(far)).inflate(1),
                e -> !(e instanceof Player) && !e.isSpectator());
        try {
            if (hit != null) return entity(hit.getEntity(), p);
            if (block.getType() == HitResult.Type.MISS) return Optional.empty();
            return Optional.of(block(((BlockHitResult) block).getBlockPos(), p));
        } catch (RuntimeException e) { // an entity or a block of a mod that cannot be written down here
            return Optional.empty();
        }
    }

    private static Optional<Copy> entity(Entity e, LocalPlayer p) {
        if (e instanceof ItemEntity i) return Optional.of(of(i.getItem(), p));
        var id = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
        if (id.getNamespace().equals(MceMod.MOD_ID)) return Optional.empty(); // characters are actors
        JsonObject o = new JsonObject();
        o.addProperty("entity", id.toString());
        CompoundTag data = e.saveWithoutId(new CompoundTag());
        for (String k : NOT_LOOKS) data.remove(k);
        return Optional.of(with(o, data, e.getName().getString()));
    }

    private static Copy block(BlockPos pos, LocalPlayer p) {
        BlockState state = p.level().getBlockState(pos);
        JsonObject o = new JsonObject();
        o.addProperty("block", BlockStateParser.serialize(state));
        var data = p.level().getBlockEntity(pos);
        CompoundTag tag = data == null ? new CompoundTag() : data.saveCustomOnly(p.registryAccess());
        return with(o, tag, state.getBlock().getName().getString());
    }
}
