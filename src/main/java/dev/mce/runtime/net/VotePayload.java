package dev.mce.runtime.net;

import dev.mce.runtime.vote.Ballot;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * How a vote stands (D204).
 *
 * @param scene it is a choice of a scene, {@code token} is its number; otherwise the token of the choice of a talk
 * @param left ticks left, -1 while nobody hurries
 * @param of how many have a voice; 0: it is an ordinary choice again
 * @param won the answer that will happen, or -1
 */
public record VotePayload(boolean scene, int token, int left, int of, int won, List<Voice> voices)
        implements CustomPacketPayload {
    public record Voice(UUID who, int answer) {}

    public static final Type<VotePayload> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath("mce", "vote"));
    public static final StreamCodec<RegistryFriendlyByteBuf, VotePayload> CODEC = CustomPacketPayload.codec(
            (p, buf) -> {
                buf.writeBoolean(p.scene);
                buf.writeVarInt(p.token);
                buf.writeVarInt(p.left + 1);
                buf.writeVarInt(p.of);
                buf.writeVarInt(p.won + 1);
                buf.writeCollection(p.voices, (b, v) -> {
                    UUIDUtil.STREAM_CODEC.encode(b, v.who);
                    b.writeVarInt(v.answer);
                });
            },
            buf -> new VotePayload(
                    buf.readBoolean(),
                    buf.readVarInt(),
                    buf.readVarInt() - 1,
                    buf.readVarInt(),
                    buf.readVarInt() - 1,
                    buf.readList(b -> new Voice(UUIDUtil.STREAM_CODEC.decode(b), b.readVarInt()))));

    public static VotePayload of(boolean scene, int token, Ballot b) {
        return new VotePayload(
                scene,
                token,
                b.left(),
                b.voters().size(),
                b.won(),
                b.voices().entrySet().stream().map(e -> new Voice(e.getKey(), e.getValue())).toList());
    }

    @Override
    public Type<VotePayload> type() {
        return TYPE;
    }
}
