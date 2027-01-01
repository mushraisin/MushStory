package dev.mce.runtime.net;

import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.Enums;
import dev.mce.runtime.anim.Typing;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Dialogue payloads. Server → client carry translation keys (resolved by the client's
 * StoryLocale, D2) and a token; client → server echo the token so the server can reject stale or
 * forged replies.
 */
public final class DialoguePayloads {
    /** The token of a line that is only said by the way (D148). */
    public static final int PASSING = -1;

    private DialoguePayloads() {}

    /** Client → server: so many remarks of the line have come (D147). */
    public record Acted(int token, int count) implements CustomPacketPayload {
        public static final Type<Acted> TYPE = typeOf("dialogue_acted");
        public static final StreamCodec<RegistryFriendlyByteBuf, Acted> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.token);
                    buf.writeVarInt(p.count);
                },
                buf -> new Acted(buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<Acted> type() {
            return TYPE;
        }
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> typeOf(String path) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath("mce", path));
    }

    private static Optional<String> readOpt(FriendlyByteBuf buf) {
        return buf.readBoolean() ? Optional.of(buf.readUtf()) : Optional.empty();
    }

    private static void writeOpt(FriendlyByteBuf buf, Optional<String> s) {
        buf.writeBoolean(s.isPresent());
        s.ifPresent(buf::writeUtf);
    }

    /**
     * One line; {@code speaker} is the id of the npc. {@code autoTicks} < 0 means "wait for the player"; {@code portrait} is a texture
     * location; {@code skin} is a player-skin texture for the speaker's face ("default" or
     * {@code marks}: where its remarks are and how long each stops it (D147).
     * "default_slim" for the built-in skins); {@code nodeKey} identifies the line for skip-read ("dialogue#node").
     */
    /** Instead of a skin: the one the player wears. */
    public static final String OWN_SKIN = "@player";

    public record Line(
            int token,
            String nodeKey,
            Optional<String> speakerKey,
            int speakerColor,
            String textKey,
            Optional<String> portrait,
            Optional<String> skin,
            Optional<String> voice,
            int autoTicks,
            int cps,
            boolean skippable,
            boolean hud,
            Optional<String> speaker,
            String mood,
            List<Typing.Mark> marks,
            String letters)
            implements CustomPacketPayload {
        public static final Type<Line> TYPE = typeOf("dialogue_line");
        public static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC =
                CustomPacketPayload.codec(Line::write, Line::read);

        /** Said by the way. */
        public static Line passing(
                String nodeKey,
                Optional<String> name,
                int color,
                String text,
                Optional<String> skin,
                Optional<String> speaker,
                DialogueDef.Settings how,
                boolean high) {
            Optional<String> no = Optional.empty();
            String mood = Enums.Mood.NEUTRAL.id, letters = how.letters().of(high);
            int cps = how.typewriterCps();
            return new Line(
                    PASSING, nodeKey, name, color, text, no, skin, no, -1, cps, false, true, speaker, mood, List.of(),
                    letters);
        }

        private static Line read(RegistryFriendlyByteBuf buf) {
            return new Line(
                    buf.readVarInt(),
                    buf.readUtf(),
                    readOpt(buf),
                    buf.readInt(),
                    buf.readUtf(),
                    readOpt(buf),
                    readOpt(buf),
                    readOpt(buf),
                    buf.readVarInt(),
                    buf.readVarInt(),
                    buf.readBoolean(),
                    buf.readBoolean(),
                    readOpt(buf),
                    buf.readUtf(32),
                    buf.readList(b -> new Typing.Mark(b.readVarInt(), b.readVarInt())),
                    buf.readUtf(16));
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(token);
            buf.writeUtf(nodeKey);
            writeOpt(buf, speakerKey);
            buf.writeInt(speakerColor);
            buf.writeUtf(textKey);
            writeOpt(buf, portrait);
            writeOpt(buf, skin);
            writeOpt(buf, voice);
            buf.writeVarInt(autoTicks);
            buf.writeVarInt(cps);
            buf.writeBoolean(skippable);
            buf.writeBoolean(hud);
            writeOpt(buf, speaker);
            buf.writeUtf(mood);
            buf.writeCollection(marks, (b, m) -> {
                b.writeVarInt(m.word());
                b.writeVarInt(m.pause());
            });
            buf.writeUtf(letters);
        }

        @Override
        public Type<Line> type() {
            return TYPE;
        }
    }

    /** {@code by}: the gesture it is answered with, or empty (D123). */
    public record Option(int index, String textKey, boolean enabled, Optional<String> reasonKey, String by) {}

    /** A choice menu; {@code timeoutTicks} < 0 means no timer. */
    public record Choice(
            int token,
            Optional<String> promptKey,
            int timeoutTicks,
            boolean skippable,
            boolean hud,
            List<Option> options,
            String signs,
            int asks)
            implements CustomPacketPayload {
        /** Nothing can be said, only shown. */
        public boolean byHead() {
            return options.stream().noneMatch(o -> o.by().isEmpty());
        }

        public static final Type<Choice> TYPE = typeOf("dialogue_choice");
        public static final StreamCodec<RegistryFriendlyByteBuf, Choice> CODEC =
                CustomPacketPayload.codec(Choice::write, Choice::read);

        private static Choice read(RegistryFriendlyByteBuf buf) {
            int token = buf.readVarInt();
            Optional<String> prompt = readOpt(buf);
            int timeout = buf.readVarInt();
            boolean skippable = buf.readBoolean();
            boolean hud = buf.readBoolean();
            int n = Math.min(buf.readVarInt(), 16);
            List<Option> options = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                options.add(
                        new Option(buf.readVarInt(), buf.readUtf(), buf.readBoolean(), readOpt(buf), buf.readUtf()));
            }
            return new Choice(token, prompt, timeout, skippable, hud, options, buf.readUtf(), buf.readVarInt());
        }

        private void write(RegistryFriendlyByteBuf buf) {
            buf.writeVarInt(token);
            writeOpt(buf, promptKey);
            buf.writeVarInt(timeoutTicks);
            buf.writeBoolean(skippable);
            buf.writeBoolean(hud);
            buf.writeVarInt(options.size());
            for (Option o : options) {
                buf.writeVarInt(o.index());
                buf.writeUtf(o.textKey());
                buf.writeBoolean(o.enabled());
                writeOpt(buf, o.reasonKey());
                buf.writeUtf(o.by());
            }
            buf.writeUtf(signs);
            buf.writeVarInt(asks);
        }

        @Override
        public Type<Choice> type() {
            return TYPE;
        }
    }

    public record Close(int token) implements CustomPacketPayload {
        public static final Type<Close> TYPE = typeOf("dialogue_close");
        public static final StreamCodec<RegistryFriendlyByteBuf, Close> CODEC =
                CustomPacketPayload.codec((p, buf) -> buf.writeVarInt(p.token), buf -> new Close(buf.readVarInt()));

        @Override
        public Type<Close> type() {
            return TYPE;
        }
    }

    /** What the line has stopped for is done. */
    public record GoOn(int token, int mark) implements CustomPacketPayload {
        public static final Type<GoOn> TYPE = typeOf("dialogue_go_on");
        public static final StreamCodec<RegistryFriendlyByteBuf, GoOn> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.token);
                    buf.writeVarInt(p.mark);
                },
                buf -> new GoOn(buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<GoOn> type() {
            return TYPE;
        }
    }

    /** What the camera shows from now on (D63); {@code entity} is the one who speaks, or -1. */
    public record Shot(dev.mce.data.model.Enums.TalkView view, int entity, int blend) implements CustomPacketPayload {
        public static final Type<Shot> TYPE = typeOf("dialogue_shot");
        public static final StreamCodec<RegistryFriendlyByteBuf, Shot> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeEnum(p.view);
                    buf.writeInt(p.entity);
                    buf.writeVarInt(p.blend);
                },
                buf -> new Shot(
                        buf.readEnum(dev.mce.data.model.Enums.TalkView.class), buf.readInt(), buf.readVarInt()));

        @Override
        public Type<Shot> type() {
            return TYPE;
        }
    }

    /** Client → server: continue after a line, or leave the dialogue ({@code leave}). */
    public record Advance(int token, boolean leave) implements CustomPacketPayload {
        public static final Type<Advance> TYPE = typeOf("dialogue_advance");
        public static final StreamCodec<RegistryFriendlyByteBuf, Advance> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.token);
                    buf.writeBoolean(p.leave);
                },
                buf -> new Advance(buf.readVarInt(), buf.readBoolean()));

        @Override
        public Type<Advance> type() {
            return TYPE;
        }
    }

    /** Client → server: picked option {@code index} (position in the node's option list). */
    public record Choose(int token, int index) implements CustomPacketPayload {
        public static final Type<Choose> TYPE = typeOf("dialogue_choose");
        public static final StreamCodec<RegistryFriendlyByteBuf, Choose> CODEC = CustomPacketPayload.codec(
                (p, buf) -> {
                    buf.writeVarInt(p.token);
                    buf.writeVarInt(p.index);
                },
                buf -> new Choose(buf.readVarInt(), buf.readVarInt()));

        @Override
        public Type<Choose> type() {
            return TYPE;
        }
    }
}
