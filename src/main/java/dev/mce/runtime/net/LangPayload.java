package dev.mce.runtime.net;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Part of the story text table for the player's language (D2). A table is sent in
 * {@code chunks} parts of at most ~48 KB; the client publishes it when the last part arrives.
 */
public record LangPayload(int revision, String locale, int chunk, int chunks, Map<String, String> entries)
        implements CustomPacketPayload {
    public static final Type<LangPayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "story_lang"));
    public static final StreamCodec<RegistryFriendlyByteBuf, LangPayload> CODEC =
            CustomPacketPayload.codec(LangPayload::write, LangPayload::read);

    private static LangPayload read(RegistryFriendlyByteBuf buf) {
        int revision = buf.readVarInt();
        String locale = buf.readUtf(16);
        int chunk = buf.readVarInt();
        int chunks = buf.readVarInt();
        int n = buf.readVarInt();
        Map<String, String> entries = new HashMap<>(n);
        for (int i = 0; i < n; i++) entries.put(buf.readUtf(), buf.readUtf());
        return new LangPayload(revision, locale, chunk, chunks, entries);
    }

    private void write(RegistryFriendlyByteBuf buf) {
        buf.writeVarInt(revision);
        buf.writeUtf(locale, 16);
        buf.writeVarInt(chunk);
        buf.writeVarInt(chunks);
        buf.writeVarInt(entries.size());
        entries.forEach((k, v) -> {
            buf.writeUtf(k);
            buf.writeUtf(v);
        });
    }

    @Override
    public Type<LangPayload> type() {
        return TYPE;
    }
}
