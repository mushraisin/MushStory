package dev.mce.runtime.net;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** Sounds of the stories themselves (D64). They are long, so the client asks for them piece by piece. */
public final class SoundPayloads {
    public static final int PIECE = 256 * 1024;

    private SoundPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", path));
    }

    /** Server -> client: every sound there is, with a number that changes when the sound does. */
    public record Table(Map<String, Integer> sounds) implements CustomPacketPayload {
        public static final Type<Table> TYPE = typeOf("sound_table");
        public static final StreamCodec<FriendlyByteBuf, Table> CODEC = CustomPacketPayload.codec(
                (p, b) -> b.writeMap(p.sounds, FriendlyByteBuf::writeUtf, FriendlyByteBuf::writeInt),
                b -> new Table(b.readMap(HashMap::new, FriendlyByteBuf::readUtf, FriendlyByteBuf::readInt)));

        @Override
        public Type<Table> type() {
            return TYPE;
        }
    }

    /** Client -> server: send me this piece. */
    public record Ask(String id, int index) implements CustomPacketPayload {
        public static final Type<Ask> TYPE = typeOf("sound_ask");
        public static final StreamCodec<FriendlyByteBuf, Ask> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeUtf(p.id, 256);
                    b.writeVarInt(p.index);
                },
                b -> new Ask(b.readUtf(256), b.readVarInt()));

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    /** Server -> client: a piece; {@code count} is 0 when there is no such sound. */
    public record Piece(String id, int index, int count, byte[] data) implements CustomPacketPayload {
        public static final Type<Piece> TYPE = typeOf("sound_piece");
        public static final StreamCodec<FriendlyByteBuf, Piece> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeUtf(p.id, 256);
                    b.writeVarInt(p.index);
                    b.writeVarInt(p.count);
                    b.writeByteArray(p.data);
                },
                b -> new Piece(b.readUtf(256), b.readVarInt(), b.readVarInt(), b.readByteArray(PIECE)));

        @Override
        public Type<Piece> type() {
            return TYPE;
        }
    }

    /** Server -> client: the music of the story from now on; without a sound the game has its own again. */
    public record Music(Optional<String> sound, float volume, int fade) implements CustomPacketPayload {
        /** Instead of {@code fade}: a single sound over the music, played to its end. */
        public static final int ONCE = -1;

        public static final Type<Music> TYPE = typeOf("music");
        public static final StreamCodec<FriendlyByteBuf, Music> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeOptional(p.sound, FriendlyByteBuf::writeUtf);
                    b.writeFloat(p.volume);
                    b.writeVarInt(p.fade);
                },
                b -> new Music(b.readOptional(FriendlyByteBuf::readUtf), b.readFloat(), b.readVarInt()));

        @Override
        public Type<Music> type() {
            return TYPE;
        }
    }
}
