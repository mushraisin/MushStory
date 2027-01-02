package dev.mce.runtime.net;

import io.netty.buffer.Unpooled;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.connection.ConnectionType;

/**
 * Payloads that grow with the story go in parts when they are large (D39), so a long scene or hundreds
 * of animations never break the connection. Packets keep their order, so one joiner per client is enough.
 */
final class Parts {
    static final int SIZE = 48 * 1024;

    private static final Map<ResourceLocation, StreamCodec<RegistryFriendlyByteBuf, ? extends CustomPacketPayload>>
            GROWING = Map.<ResourceLocation, StreamCodec<RegistryFriendlyByteBuf, ? extends CustomPacketPayload>>of(
                    ScenePayloads.Start.TYPE.id(), ScenePayloads.Start.CODEC,
                    CarryPayloads.Land.TYPE.id(), CarryPayloads.Land.CODEC,
                    AnimPayloads.Table.TYPE.id(), AnimPayloads.Table.CODEC,
                    EffectPayloads.Table.TYPE.id(), EffectPayloads.Table.CODEC,
                    NpcPayloads.Table.TYPE.id(), NpcPayloads.Table.CODEC,
                    EditorPayloads.Reply.TYPE.id(), EditorPayloads.Reply.CODEC.cast());

    private final ByteArrayOutputStream got = new ByteArrayOutputStream();
    private int next;

    record Part(ResourceLocation of, int index, int count, byte[] data) implements CustomPacketPayload {
        static final Type<Part> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "part"));
        static final StreamCodec<FriendlyByteBuf, Part> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeResourceLocation(p.of);
                    b.writeVarInt(p.index);
                    b.writeVarInt(p.count);
                    b.writeByteArray(p.data);
                },
                b -> new Part(b.readResourceLocation(), b.readVarInt(), b.readVarInt(), b.readByteArray(SIZE)));

        @Override
        public Type<Part> type() {
            return TYPE;
        }
    }

    /** The payload itself when it is small, or its parts. */
    @SuppressWarnings("unchecked")
    static List<CustomPacketPayload> of(CustomPacketPayload payload, RegistryAccess registries) {
        var codec = (StreamCodec<RegistryFriendlyByteBuf, CustomPacketPayload>)
                GROWING.get(payload.type().id());
        if (codec == null) return List.of(payload);
        var buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        codec.encode(buf, payload);
        if (buf.readableBytes() <= SIZE) return List.of(payload);
        byte[] all = new byte[buf.readableBytes()];
        buf.readBytes(all);
        int count = (all.length + SIZE - 1) / SIZE;
        List<CustomPacketPayload> out = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            byte[] data = Arrays.copyOfRange(all, i * SIZE, Math.min(all.length, (i + 1) * SIZE));
            out.add(new Part(payload.type().id(), i, count, data));
        }
        return out;
    }

    /** Takes a part; gives the whole payload with the last one. A lost beginning drops the rest. */
    Optional<CustomPacketPayload> join(Part p, RegistryAccess registries) {
        if (p.index == 0) {
            got.reset();
            next = 0;
        }
        var codec = GROWING.get(p.of);
        if (p.index != next || codec == null) return Optional.empty();
        next++;
        got.writeBytes(p.data);
        if (next < p.count) return Optional.empty();
        var buf = new RegistryFriendlyByteBuf(
                Unpooled.wrappedBuffer(got.toByteArray()), registries, ConnectionType.NEOFORGE);
        got.reset();
        next = -1;
        return Optional.of(codec.decode(buf));
    }
}
