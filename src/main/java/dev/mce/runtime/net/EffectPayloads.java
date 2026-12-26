package dev.mce.runtime.net;

import java.util.Optional;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Effects of small pictures (D61): what the stories have, and one that begins in the world. */
public final class EffectPayloads {
    private static final int MAX_BYTES = 8 * 1024 * 1024;

    private EffectPayloads() {}

    /** Gzipped {@code {"<id>": EffectDef, ...}}. */
    public record Table(byte[] json) implements CustomPacketPayload {
        public static final Type<Table> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "effect_table"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Table> CODEC = CustomPacketPayload.codec(
                (p, buf) -> buf.writeByteArray(p.json), buf -> new Table(buf.readByteArray(MAX_BYTES)));

        @Override
        public Type<Table> type() {
            return TYPE;
        }
    }

    /**
     * @param entity on whom it is, or -1
     * @param at the spot of their body
     * @param pos the place in the world, or away from the body: forward, up, right
     * @param ticks for how long new pictures come, 0 as the effect itself says
     */
    public record Show(String effect, int entity, Optional<String> at, Vec3 pos, float yaw, int ticks, float scale)
            implements CustomPacketPayload {
        public static final Type<Show> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "effect_show"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Show> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeUtf(p.effect);
                    buf.writeVarInt(p.entity);
                    buf.writeOptional(p.at, (b, s) -> b.writeUtf(s));
                    buf.writeVec3(p.pos);
                    buf.writeFloat(p.yaw);
                    buf.writeVarInt(p.ticks);
                    buf.writeFloat(p.scale);
                },
                buf -> new Show(
                        buf.readUtf(),
                        buf.readVarInt(),
                        buf.readOptional(b -> b.readUtf()),
                        buf.readVec3(),
                        buf.readFloat(),
                        buf.readVarInt(),
                        buf.readFloat()));

        @Override
        public Type<Show> type() {
            return TYPE;
        }
    }
}
