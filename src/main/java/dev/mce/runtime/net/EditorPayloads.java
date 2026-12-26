package dev.mce.runtime.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Story editor payloads (M7b, D16). Bodies are gzip JSON. Saves from the client are split into
 * parts because a client packet may carry at most 32 KiB.
 */
public final class EditorPayloads {
    /** Bytes per save part, well under the client packet limit. */
    public static final int PART = 24 * 1024;

    private EditorPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", path));
    }

    /** Client -> server: {@code list}, {@code open}, {@code delete}, {@code play}, {@code close}. */
    public record Request(String action, String kind, String id) implements CustomPacketPayload {
        public static final Type<Request> TYPE = typeOf("editor_request");
        public static final StreamCodec<FriendlyByteBuf, Request> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeUtf(p.action, 16);
                    b.writeUtf(p.kind, 64);
                    b.writeUtf(p.id, 256);
                },
                b -> new Request(b.readUtf(16), b.readUtf(64), b.readUtf(256)));

        @Override
        public Type<Request> type() {
            return TYPE;
        }
    }

    /** Client -> server: one part of a gzip JSON save {@code {kind, id, doc, text: {locale: {key: text}}}}. */
    public record SavePart(int token, int part, int parts, byte[] data) implements CustomPacketPayload {
        public static final Type<SavePart> TYPE = typeOf("editor_save");
        public static final StreamCodec<FriendlyByteBuf, SavePart> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeVarInt(p.token);
                    b.writeVarInt(p.part);
                    b.writeVarInt(p.parts);
                    b.writeByteArray(p.data);
                },
                b -> new SavePart(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readByteArray(PART + 64)));

        @Override
        public Type<SavePart> type() {
            return TYPE;
        }
    }

    /** Server -> client: {@code what} is {@code list}, {@code doc} or {@code result}; body is gzip JSON. */
    public record Reply(String what, byte[] body) implements CustomPacketPayload {
        public static final Type<Reply> TYPE = typeOf("editor_reply");
        public static final StreamCodec<FriendlyByteBuf, Reply> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeUtf(p.what, 16);
                    b.writeByteArray(p.body);
                },
                b -> new Reply(b.readUtf(16), b.readByteArray(1 << 24)));

        @Override
        public Type<Reply> type() {
            return TYPE;
        }
    }
}
