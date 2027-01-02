package dev.mce.runtime.net;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Pieces of the world that live scenes carry through the air, and who stands on them (D276). */
public final class CarryPayloads {
    private static final int MOST = 8 << 20;

    private CarryPayloads() {}

    /** The blocks of one piece, sent before the scene begins: whoever comes later does not find them in the world. */
    public record Land(int scene, String prop, byte[] blocks) implements CustomPacketPayload {
        public static final Type<Land> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "carried_land"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Land> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeVarInt(p.scene);
                    b.writeUtf(p.prop);
                    b.writeByteArray(p.blocks);
                },
                b -> new Land(b.readVarInt(), b.readUtf(), b.readByteArray(MOST)));

        @Override
        public Type<Land> type() {
            return TYPE;
        }
    }

    /**
     * A thing of a live scene was struck (D278): to the server by the one who did it, from it to all who see it.
     *
     * @param left how many blows it still bears
     * @param now it has just happened; else the player has only now come to the scene
     */
    public record Struck(int scene, String prop, int left, boolean now) implements CustomPacketPayload {
        public static final Type<Struck> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "struck"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Struck> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeVarInt(p.scene);
                    b.writeUtf(p.prop, 64);
                    b.writeVarInt(Math.max(0, p.left));
                    b.writeBoolean(p.now);
                },
                b -> new Struck(b.readVarInt(), b.readUtf(64), b.readVarInt(), b.readBoolean()));

        @Override
        public Type<Struck> type() {
            return TYPE;
        }
    }

    /**
     * Somebody stands on a piece, at a place counted in the world as it was before it left; with an empty name they have
     * left it. To the server about oneself ({@code who} is not looked at), from it about the others.
     */
    public record Aboard(int who, int scene, String prop, double x, double y, double z) implements CustomPacketPayload {
        public static final Type<Aboard> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "aboard"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Aboard> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeVarInt(p.who);
                    b.writeVarInt(p.scene);
                    b.writeUtf(p.prop, 64);
                    b.writeDouble(p.x);
                    b.writeDouble(p.y);
                    b.writeDouble(p.z);
                },
                b -> new Aboard(
                        b.readVarInt(), b.readVarInt(), b.readUtf(64), b.readDouble(), b.readDouble(), b.readDouble()));

        @Override
        public Type<Aboard> type() {
            return TYPE;
        }
    }
}
