package dev.mce.runtime.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Story images the client cannot have in its own resources, such as NPC skins shipped in a
 * datapack or written in the world workspace (D17). The client asks once per id.
 */
public final class AssetPayloads {
    /** Most that is sent at once: pictures of models, and their forms and animations packed. */
    public static final int MAX_SENT = 900 * 1024;

    /** Largest skin; one of 64x64 is a few KiB, a finer one more. */
    public static final int MAX_BYTES = 256 * 1024;

    /** Skins are 64x64 or the same drawn two, four or eight times finer. */
    public static boolean skinSize(int width, int height) {
        return width == height && (width == 64 || width == 128 || width == 256 || width == 512);
    }

    private AssetPayloads() {}

    /** Client -> server: send me this image. */
    public record Ask(String id) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "asset_ask"));
        public static final StreamCodec<FriendlyByteBuf, Ask> CODEC =
                CustomPacketPayload.codec((p, b) -> b.writeUtf(p.id, 256), b -> new Ask(b.readUtf(256)));

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    /** Server -> client: a PNG, or JSON packed with gzip; empty when the server has no such file. */
    public record Data(String id, byte[] png) implements CustomPacketPayload {
        public static final Type<Data> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "asset_data"));
        public static final StreamCodec<FriendlyByteBuf, Data> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeUtf(p.id, 256);
                    b.writeByteArray(p.png);
                },
                b -> new Data(b.readUtf(256), b.readByteArray(MAX_SENT)));

        @Override
        public Type<Data> type() {
            return TYPE;
        }
    }
}
