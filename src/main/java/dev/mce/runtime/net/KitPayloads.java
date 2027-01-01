package dev.mce.runtime.net;

import dev.mce.data.model.Enums;
import dev.mce.data.model.NoteDef;
import io.netty.buffer.ByteBuf;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs;

/** Notes, large titles, code locks and hints over blocks (D42). */
public final class KitPayloads {
    private KitPayloads() {}

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", path));
    }

    private static final StreamCodec<ByteBuf, String> TEXT = ByteBufCodecs.STRING_UTF8;
    private static final StreamCodec<ByteBuf, Optional<String>> MAYBE = ByteBufCodecs.optional(TEXT);

    /** A note the player has; the texts are story keys. */
    public record Note(String id, String title, List<String> pages, Optional<String> from, String look) {
        static final StreamCodec<ByteBuf, Note> CODEC = StreamCodec.composite(
                TEXT,
                Note::id,
                TEXT,
                Note::title,
                TEXT.apply(ByteBufCodecs.list(64)),
                Note::pages,
                MAYBE,
                Note::from,
                TEXT,
                Note::look,
                Note::new);

        public static Note of(ResourceLocation id, NoteDef n) {
            return new Note(id.toString(), n.title(), n.pages(), n.from(), n.look().id);
        }
    }

    /**
     * Every note the player has, the newest last.
     *
     * @param fresh a note that was just found, or the one to read again
     * @param open whether to show it at once
     */
    public record Notes(List<Note> all, Optional<String> fresh, boolean open) implements CustomPacketPayload {
        public static final Type<Notes> TYPE = typeOf("notes");
        public static final StreamCodec<RegistryFriendlyByteBuf, Notes> CODEC = StreamCodec.composite(
                        Note.CODEC.apply(ByteBufCodecs.list()),
                        Notes::all,
                        MAYBE,
                        Notes::fresh,
                        ByteBufCodecs.BOOL,
                        Notes::open,
                        Notes::new)
                .cast();

        @Override
        public Type<Notes> type() {
            return TYPE;
        }
    }

    /** A chapter or an ending; one without a title is not known yet. */
    public record Mark(String title, Optional<String> text) {
        static final StreamCodec<ByteBuf, Mark> CODEC =
                StreamCodec.composite(TEXT, Mark::title, MAYBE, Mark::text, Mark::new);
    }

    public record Story(String title, List<Mark> chapters, List<Mark> endings) {
        static final StreamCodec<ByteBuf, Story> CODEC = StreamCodec.composite(
                TEXT,
                Story::title,
                Mark.CODEC.apply(ByteBufCodecs.list()),
                Story::chapters,
                Mark.CODEC.apply(ByteBufCodecs.list()),
                Story::endings,
                Story::new);
    }

    /** How far the player is in the stories that have begun (D54). */
    public record Stories(List<Story> all) implements CustomPacketPayload {
        public static final Type<Stories> TYPE = typeOf("stories");
        public static final StreamCodec<RegistryFriendlyByteBuf, Stories> CODEC = StreamCodec.composite(
                        Story.CODEC.apply(ByteBufCodecs.list()), Stories::all, Stories::new)
                .cast();

        @Override
        public Type<Stories> type() {
            return TYPE;
        }
    }

    public record Title(String text, Optional<String> sub, int ticks) implements CustomPacketPayload {
        public static final Type<Title> TYPE = typeOf("title");
        public static final StreamCodec<RegistryFriendlyByteBuf, Title> CODEC = StreamCodec.composite(
                        TEXT, Title::text, MAYBE, Title::sub, ByteBufCodecs.VAR_INT, Title::ticks, Title::new)
                .cast();

        @Override
        public Type<Title> type() {
            return TYPE;
        }
    }

    /** {@code look}: empty for the usual picture. {@code ticks}: 0 until the next one. */
    public record Picture(Optional<String> look, float power, int color, int blend, int ticks)
            implements CustomPacketPayload {
        public static final Type<Picture> TYPE = typeOf("picture");
        public static final StreamCodec<RegistryFriendlyByteBuf, Picture> CODEC = StreamCodec.composite(
                        MAYBE,
                        Picture::look,
                        ByteBufCodecs.FLOAT,
                        Picture::power,
                        ByteBufCodecs.INT,
                        Picture::color,
                        ByteBufCodecs.VAR_INT,
                        Picture::blend,
                        ByteBufCodecs.VAR_INT,
                        Picture::ticks,
                        Picture::new)
                .cast();

        @Override
        public Type<Picture> type() {
            return TYPE;
        }
    }

    /** {@code rate} 0: it calms down within {@code ticks}. Otherwise {@code ticks} 0 is until the next one. */
    public record Heart(int rate, float power, int ticks, boolean sound, boolean faint) implements CustomPacketPayload {
        public static final Type<Heart> TYPE = typeOf("heart");
        public static final StreamCodec<RegistryFriendlyByteBuf, Heart> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT,
                        Heart::rate,
                        ByteBufCodecs.FLOAT,
                        Heart::power,
                        ByteBufCodecs.VAR_INT,
                        Heart::ticks,
                        ByteBufCodecs.BOOL,
                        Heart::sound,
                        ByteBufCodecs.BOOL,
                        Heart::faint,
                        Heart::new)
                .cast();

        @Override
        public Type<Heart> type() {
            return TYPE;
        }
    }

    /**
     * Asks for a code of {@code length} signs; the answer itself stays on the server.
     *
     * @param signs what it can be made of, in the order of the alphabet
     */
    public record Lock(int token, String text, int length, String signs, Enums.LockLook look)
            implements CustomPacketPayload {
        public static final Type<Lock> TYPE = typeOf("lock");
        public static final StreamCodec<RegistryFriendlyByteBuf, Lock> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT,
                        Lock::token,
                        TEXT,
                        Lock::text,
                        ByteBufCodecs.VAR_INT,
                        Lock::length,
                        TEXT,
                        Lock::signs,
                        NeoForgeStreamCodecs.enumCodec(Enums.LockLook.class),
                        Lock::look,
                        Lock::new)
                .cast();

        @Override
        public Type<Lock> type() {
            return TYPE;
        }
    }

    /** Names and numbers for the texts of the stories, only what has changed (D179). */
    public record Values(Map<String, String> all) implements CustomPacketPayload {
        public static final Type<Values> TYPE = typeOf("values");
        public static final StreamCodec<RegistryFriendlyByteBuf, Values> CODEC = StreamCodec.composite(
                        ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.STRING_UTF8, 4096),
                        v -> new HashMap<>(v.all()),
                        Values::new)
                .cast();

        @Override
        public Type<Values> type() {
            return TYPE;
        }
    }

    /** A thing to turn in the hands (D66). */
    public record Examine(int token, ItemStack item, Optional<String> text, List<Hidden> details)
            implements CustomPacketPayload {
        public static final Type<Examine> TYPE = typeOf("examine");
        public static final StreamCodec<RegistryFriendlyByteBuf, Examine> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT,
                Examine::token,
                ItemStack.STREAM_CODEC,
                Examine::item,
                MAYBE,
                Examine::text,
                Hidden.CODEC.apply(ByteBufCodecs.list()).cast(),
                Examine::details,
                Examine::new);

        @Override
        public Type<Examine> type() {
            return TYPE;
        }
    }

    /** Something to notice on a side of the thing. */
    public record Hidden(Enums.ItemSide side, Optional<String> text) {
        static final StreamCodec<FriendlyByteBuf, Hidden> CODEC = StreamCodec.composite(
                NeoForgeStreamCodecs.enumCodec(Enums.ItemSide.class), Hidden::side, MAYBE, Hidden::text, Hidden::new);
    }

    /** Client -> server: the player has noticed it. */
    public record Examined(int token, int detail) implements CustomPacketPayload {
        public static final Type<Examined> TYPE = typeOf("examined");
        public static final StreamCodec<RegistryFriendlyByteBuf, Examined> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT, Examined::token, ByteBufCodecs.VAR_INT, Examined::detail, Examined::new)
                .cast();

        @Override
        public Type<Examined> type() {
            return TYPE;
        }
    }

    /** Time that runs out (D67). */
    public record Clock(Optional<String> text, int left, int ticks) {
        static final StreamCodec<ByteBuf, Clock> CODEC = StreamCodec.composite(
                MAYBE,
                Clock::text,
                ByteBufCodecs.VAR_INT,
                Clock::left,
                ByteBufCodecs.VAR_INT,
                Clock::ticks,
                Clock::new);
    }

    /** All timers of the player; {@code runs}: false while they stand still. */
    public record Clocks(List<Clock> all, boolean runs) implements CustomPacketPayload {
        public static final Type<Clocks> TYPE = typeOf("clocks");
        public static final StreamCodec<RegistryFriendlyByteBuf, Clocks> CODEC = StreamCodec.composite(
                        Clock.CODEC.apply(ByteBufCodecs.list()),
                        Clocks::all,
                        ByteBufCodecs.BOOL,
                        Clocks::runs,
                        Clocks::new)
                .cast();

        @Override
        public Type<Clocks> type() {
            return TYPE;
        }
    }

    /**
     * A player goes in another way, or as usual again when {@code on} is false (D69).
     *
     * @param plain the camera stays as they have it
     */
    public record Move(
            int entity,
            boolean on,
            Optional<String> gait,
            Optional<String> idle,
            boolean third,
            boolean plain,
            int blend,
            boolean run,
            boolean jump,
            Optional<Vec3> to,
            Optional<String> text)
            implements CustomPacketPayload {
        public static final Type<Move> TYPE = typeOf("move");
        public static final StreamCodec<RegistryFriendlyByteBuf, Move> CODEC = CustomPacketPayload.codec(
                (m, b) -> {
                    b.writeVarInt(m.entity);
                    b.writeBoolean(m.on);
                    MAYBE.encode(b, m.gait);
                    MAYBE.encode(b, m.idle);
                    b.writeBoolean(m.third);
                    b.writeBoolean(m.plain);
                    b.writeVarInt(m.blend);
                    b.writeBoolean(m.run);
                    b.writeBoolean(m.jump);
                    b.writeOptional(m.to, (out, v) -> out.writeVec3(v));
                    MAYBE.encode(b, m.text);
                },
                b -> new Move(
                        b.readVarInt(),
                        b.readBoolean(),
                        MAYBE.decode(b),
                        MAYBE.decode(b),
                        b.readBoolean(),
                        b.readBoolean(),
                        b.readVarInt(),
                        b.readBoolean(),
                        b.readBoolean(),
                        b.readOptional(in -> in.readVec3()),
                        MAYBE.decode(b)));

        @Override
        public Type<Move> type() {
            return TYPE;
        }
    }

    /** What came of a try. {@code left}: tries left, -1 without a limit. */
    public record LockResult(int token, boolean right, int left) implements CustomPacketPayload {
        public static final Type<LockResult> TYPE = typeOf("lock_result");
        public static final StreamCodec<RegistryFriendlyByteBuf, LockResult> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT,
                        LockResult::token,
                        ByteBufCodecs.BOOL,
                        LockResult::right,
                        ByteBufCodecs.INT,
                        LockResult::left,
                        LockResult::new)
                .cast();

        @Override
        public Type<LockResult> type() {
            return TYPE;
        }
    }

    /** Client to server: what the player entered. */
    public record LockTry(int token, String answer) implements CustomPacketPayload {
        public static final Type<LockTry> TYPE = typeOf("lock_try");
        public static final StreamCodec<RegistryFriendlyByteBuf, LockTry> CODEC = StreamCodec.composite(
                        ByteBufCodecs.VAR_INT,
                        LockTry::token,
                        ByteBufCodecs.stringUtf8(64),
                        LockTry::answer,
                        LockTry::new)
                .cast();

        @Override
        public Type<LockTry> type() {
            return TYPE;
        }
    }

    /** What a click on the block in front of the player does; empty when nothing special. */
    public record Prompt(Optional<String> text) implements CustomPacketPayload {
        public static final Type<Prompt> TYPE = typeOf("prompt");
        public static final StreamCodec<RegistryFriendlyByteBuf, Prompt> CODEC =
                StreamCodec.composite(MAYBE, Prompt::text, Prompt::new).cast();

        @Override
        public Type<Prompt> type() {
            return TYPE;
        }
    }
}
