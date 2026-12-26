package dev.mce.runtime.net;

import dev.mce.MceMod;
import dev.mce.data.model.Chase;
import dev.mce.runtime.fight.Zone;
import dev.mce.data.model.Enums;
import io.netty.buffer.ByteBuf;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

/** Server -> client: a fight with a character (D79). */
public final class FightPayloads {
    private FightPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(MceMod.MOD_ID, path));
    }

    /**
     * @param name a text key
     * @param part of the health that is left
     * @param marks where the phases begin
     * @param open it can be hurt more right now
     * @param on false takes the bar away
     */
    public record Bar(
            int entity,
            Optional<String> name,
            float part,
            List<Float> marks,
            boolean open,
            boolean on,
            Enums.BossLook look)
            implements CustomPacketPayload {
        public static final Type<Bar> TYPE = typeOf("fight_bar");
        private static final StreamCodec<ByteBuf, Optional<String>> NAME =
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs::optional);
        private static final StreamCodec<ByteBuf, List<Float>> MARKS =
                ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list(8));
        /** Longer than what {@code composite} can hold. */
        public static final StreamCodec<ByteBuf, Bar> CODEC = StreamCodec.of(
                (buf, b) -> {
                    ByteBufCodecs.VAR_INT.encode(buf, b.entity);
                    NAME.encode(buf, b.name);
                    buf.writeFloat(b.part);
                    MARKS.encode(buf, b.marks);
                    buf.writeByte((b.open ? 1 : 0) | (b.on ? 2 : 0) | b.look.ordinal() << 2);
                },
                buf -> {
                    int entity = ByteBufCodecs.VAR_INT.decode(buf);
                    Optional<String> name = NAME.decode(buf);
                    float part = buf.readFloat();
                    List<Float> marks = MARKS.decode(buf);
                    int bits = buf.readByte();
                    var looks = Enums.BossLook.values();
                    return new Bar(
                            entity,
                            name,
                            part,
                            marks,
                            (bits & 1) != 0,
                            (bits & 2) != 0,
                            looks[Math.clamp(bits >> 2, 0, looks.length - 1)]);
                });

        @Override
        public Type<Bar> type() {
            return TYPE;
        }
    }

    public enum Order {
        FOLLOW,
        WAIT,
        GO,
        ATTACK
    }

    /**
     * Somebody goes with the player (D82).
     *
     * @param down how long they still lie, 1..0
     */
    public record Beside(
            int entity, Optional<String> name, float part, Order order, float down, boolean orders, boolean on)
            implements CustomPacketPayload {
        public static final Type<Beside> TYPE = typeOf("beside");
        public static final StreamCodec<FriendlyByteBuf, Beside> CODEC = StreamCodec.of(
                (b, s) -> {
                    b.writeVarInt(s.entity);
                    b.writeOptional(s.name, FriendlyByteBuf::writeUtf);
                    b.writeFloat(s.part);
                    b.writeEnum(s.order);
                    b.writeFloat(s.down);
                    b.writeBoolean(s.orders);
                    b.writeBoolean(s.on);
                },
                b -> new Beside(
                        b.readVarInt(),
                        b.readOptional(FriendlyByteBuf::readUtf),
                        b.readFloat(),
                        b.readEnum(Order.class),
                        b.readFloat(),
                        b.readBoolean(),
                        b.readBoolean()));

        @Override
        public Type<Beside> type() {
            return TYPE;
        }
    }

    public record Give(Order order) implements CustomPacketPayload {
        public static final Type<Give> TYPE = typeOf("order");
        public static final StreamCodec<FriendlyByteBuf, Give> CODEC =
                StreamCodec.of((b, s) -> b.writeEnum(s.order), b -> new Give(b.readEnum(Order.class)));

        @Override
        public Type<Give> type() {
            return TYPE;
        }
    }

    /** What the player can do in a fight; {@code news} shows the keys for it (D81). */
    public record Skills(boolean dodge, boolean block, boolean news) implements CustomPacketPayload {
        public static final Type<Skills> TYPE = typeOf("skills");
        public static final StreamCodec<FriendlyByteBuf, Skills> CODEC = StreamCodec.of(
                (b, s) -> b.writeBoolean(s.dodge).writeBoolean(s.block).writeBoolean(s.news),
                b -> new Skills(b.readBoolean(), b.readBoolean(), b.readBoolean()));

        @Override
        public Type<Skills> type() {
            return TYPE;
        }
    }

    /** A blow was blocked. */
    public record Blocked(boolean inTime) implements CustomPacketPayload {
        public static final Type<Blocked> TYPE = typeOf("blocked");
        public static final StreamCodec<FriendlyByteBuf, Blocked> CODEC =
                StreamCodec.of((b, s) -> b.writeBoolean(s.inTime), b -> new Blocked(b.readBoolean()));

        @Override
        public Type<Blocked> type() {
            return TYPE;
        }
    }

    public enum Way {
        LEFT,
        RIGHT,
        AHEAD,
        BACK
    }

    public record Dodge(Way way) implements CustomPacketPayload {
        public static final Type<Dodge> TYPE = typeOf("dodge");
        public static final StreamCodec<FriendlyByteBuf, Dodge> CODEC =
                StreamCodec.of((b, s) -> b.writeEnum(s.way), b -> new Dodge(b.readEnum(Way.class)));

        @Override
        public Type<Dodge> type() {
            return TYPE;
        }
    }

    public record Guard(boolean on) implements CustomPacketPayload {
        public static final Type<Guard> TYPE = typeOf("guard");
        public static final StreamCodec<FriendlyByteBuf, Guard> CODEC =
                StreamCodec.of((b, s) -> b.writeBoolean(s.on), b -> new Guard(b.readBoolean()));

        @Override
        public Type<Guard> type() {
            return TYPE;
        }
    }

    /**
     * The player runs from something (D80).
     *
     * @param near 0 is far away, 1 is right behind
     * @param next where to run
     * @param front where it is now, {@code yaw} is where it goes, {@code width} to each side of that
     * @param taken it has come to the player: for a moment nothing else happens
     */
    public record Chased(
            boolean on,
            float near,
            Chase.Kind kind,
            Optional<Vec3> next,
            Vec3 front,
            float yaw,
            float width,
            boolean taken)
            implements CustomPacketPayload {
        public static final Type<Chased> TYPE = typeOf("chased");
        public static final StreamCodec<FriendlyByteBuf, Chased> CODEC = StreamCodec.of(
                (b, c) -> {
                    b.writeBoolean(c.on);
                    b.writeFloat(c.near);
                    b.writeEnum(c.kind);
                    b.writeOptional(c.next, (x, v) -> x.writeVec3(v));
                    b.writeVec3(c.front);
                    b.writeFloat(c.yaw);
                    b.writeFloat(c.width);
                    b.writeBoolean(c.taken);
                },
                b -> new Chased(
                        b.readBoolean(),
                        b.readFloat(),
                        b.readEnum(Chase.Kind.class),
                        b.readOptional(x -> x.readVec3()),
                        b.readVec3(),
                        b.readFloat(),
                        b.readFloat(),
                        b.readBoolean()));

        @Override
        public Type<Chased> type() {
            return TYPE;
        }
    }

    /** @param ticks until it hits; a ring runs that long. 0 takes all of them away. */
    public record Mark(Zone zone, int ticks) implements CustomPacketPayload {
        public static final Type<Mark> TYPE = typeOf("fight_mark");
        public static final StreamCodec<FriendlyByteBuf, Mark> CODEC = StreamCodec.of(
                (b, m) -> {
                    Zone z = m.zone;
                    b.writeEnum(z.shape());
                    b.writeVec3(z.pos());
                    b.writeFloat(z.yaw());
                    b.writeFloat(z.size());
                    b.writeFloat(z.length());
                    b.writeVarInt(m.ticks);
                },
                b -> new Mark(
                        new Zone(
                                b.readEnum(Zone.Shape.class),
                                b.readVec3(),
                                b.readFloat(),
                                b.readFloat(),
                                b.readFloat()),
                        b.readVarInt()));

        public static final Mark NONE = new Mark(Zone.disc(Vec3.ZERO, 0), 0);

        @Override
        public Type<Mark> type() {
            return TYPE;
        }
    }
}
