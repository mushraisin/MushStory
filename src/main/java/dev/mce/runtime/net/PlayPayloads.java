package dev.mce.runtime.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** What a way of playing tells the client, and what the player does in it (D84). One pair for all of them. */
public final class PlayPayloads {
    private static final int LONG = 524288, SHORT = 16384;

    private PlayPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", name));
    }

    static JsonObject read(String s) {
        return JsonParser.parseString(s).getAsJsonObject();
    }

    /**
     * @param part the type of its action
     * @param on it goes on; false is its end
     */
    public record Told(String part, boolean on, String what) implements CustomPacketPayload {
        public static final Type<Told> TYPE = typeOf("play");
        public static final StreamCodec<FriendlyByteBuf, Told> CODEC = StreamCodec.of(
                (b, t) -> {
                    b.writeUtf(t.part);
                    b.writeBoolean(t.on);
                    b.writeUtf(t.what, LONG);
                },
                b -> new Told(b.readUtf(), b.readBoolean(), b.readUtf(LONG)));

        public JsonObject json() {
            return read(what);
        }

        @Override
        public Type<Told> type() {
            return TYPE;
        }
    }

    public record Done(String part, String what) implements CustomPacketPayload {
        public static final Type<Done> TYPE = typeOf("play_done");
        public static final StreamCodec<FriendlyByteBuf, Done> CODEC = StreamCodec.of(
                (b, t) -> {
                    b.writeUtf(t.part, 64);
                    b.writeUtf(t.what, SHORT);
                },
                b -> new Done(b.readUtf(64), b.readUtf(SHORT)));

        public JsonObject json() {
            return read(what);
        }

        @Override
        public Type<Done> type() {
            return TYPE;
        }
    }
}
