package dev.mce.runtime.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Body animations (D23): the definitions of all stories, and what a player is doing now. */
public final class AnimPayloads {
    private static final int MAX_BYTES = 16 * 1024 * 1024;

    private AnimPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", path));
    }

    /** Gzipped {@code {"<id>": AnimDef, ...}}. */
    public record Table(byte[] json) implements CustomPacketPayload {
        public static final Type<Table> TYPE = typeOf("anim_table");
        public static final StreamCodec<RegistryFriendlyByteBuf, Table> CODEC = CustomPacketPayload.codec(
                (p, buf) -> buf.writeByteArray(p.json), buf -> new Table(buf.readByteArray(MAX_BYTES)));

        @Override
        public Type<Table> type() {
            return TYPE;
        }
    }

    /** What the player wants to move in their own face (D156). */
    public record Mine(dev.mce.data.model.Mien face) implements CustomPacketPayload {
        public static final Type<Mine> TYPE = typeOf("own_face");
        public static final StreamCodec<RegistryFriendlyByteBuf, Mine> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeBoolean(p.face.eyes());
                    buf.writeBoolean(p.face.brows());
                    buf.writeBoolean(p.face.mouth());
                },
                buf -> new Mine(
                        new dev.mce.data.model.Mien(buf.readBoolean(), buf.readBoolean(), buf.readBoolean())));

        @Override
        public Type<Mine> type() {
            return TYPE;
        }
    }

    /** A player starts an animation; {@code start} is the game time, so everyone sees the same moment. */
    public record Player(int entityId, String anim, boolean loop, double speed, long start)
            implements CustomPacketPayload {
        public static final Type<Player> TYPE = typeOf("anim_player");
        public static final StreamCodec<RegistryFriendlyByteBuf, Player> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.entityId);
                    buf.writeUtf(p.anim);
                    buf.writeBoolean(p.loop);
                    buf.writeDouble(p.speed);
                    buf.writeVarLong(p.start);
                },
                buf -> new Player(
                        buf.readVarInt(), buf.readUtf(), buf.readBoolean(), buf.readDouble(), buf.readVarLong()));

        @Override
        public Type<Player> type() {
            return TYPE;
        }
    }
}
