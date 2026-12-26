package dev.mce.runtime.net;

import dev.mce.data.model.Enums;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** A duel (D83). */
public final class DuelPayloads {
    private DuelPayloads() {}

    /** As the player sees it. */
    public enum Side {
        LEFT,
        UP,
        RIGHT
    }

    public enum Step {
        READY,
        WAIT,
        BLOW,
        AFTER,
        WON,
        LOST
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", name));
    }

    /** @param right the last answer was right and in time */
    public record State(
            boolean on,
            int entity,
            Optional<String> name,
            Step step,
            int ticks,
            Side side,
            int mine,
            int foes,
            int mineOf,
            int foesOf,
            boolean right,
            Enums.DuelLook look)
            implements CustomPacketPayload {
        public static final Type<State> TYPE = typeOf("duel");
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of(
                (b, s) -> {
                    b.writeBoolean(s.on);
                    b.writeVarInt(s.entity);
                    b.writeOptional(s.name, FriendlyByteBuf::writeUtf);
                    b.writeEnum(s.step);
                    b.writeVarInt(s.ticks);
                    b.writeEnum(s.side);
                    b.writeVarInt(s.mine);
                    b.writeVarInt(s.foes);
                    b.writeVarInt(s.mineOf);
                    b.writeVarInt(s.foesOf);
                    b.writeBoolean(s.right);
                    b.writeEnum(s.look);
                },
                b -> new State(
                        b.readBoolean(),
                        b.readVarInt(),
                        b.readOptional(FriendlyByteBuf::readUtf),
                        b.readEnum(Step.class),
                        b.readVarInt(),
                        b.readEnum(Side.class),
                        b.readVarInt(),
                        b.readVarInt(),
                        b.readVarInt(),
                        b.readVarInt(),
                        b.readBoolean(),
                        b.readEnum(Enums.DuelLook.class)));

        @Override
        public Type<State> type() {
            return TYPE;
        }
    }

    public record Answer(Side side) implements CustomPacketPayload {
        public static final Type<Answer> TYPE = typeOf("duel_answer");
        public static final StreamCodec<FriendlyByteBuf, Answer> CODEC =
                StreamCodec.of((b, s) -> b.writeEnum(s.side), b -> new Answer(b.readEnum(Side.class)));

        @Override
        public Type<Answer> type() {
            return TYPE;
        }
    }
}
