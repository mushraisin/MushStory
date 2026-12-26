package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** What a story shows about itself: memories of what has happened, and its credits (D107). */
public sealed interface Reel extends Own permits Reel.Moment, Reel.Previously, Reel.Credits, Comic {
    Codec<List<Action>> NESTED = IndexedListCodec.of(Codec.lazyInitialized(() -> Action.CODEC), 0, 64);

    /**
     * Something worth remembering has happened: what the player sees is kept as a picture.
     *
     * @param picture shown instead of what the player saw
     * @param after how many ticks later the picture is taken
     * @param kind what it is about; with one it can be put into a skill ({@link Grow})
     * @param lasts for how many minutes of play it can be used there, 0: always; without it as the skills say
     */
    record Moment(
            String text, Optional<ResourceLocation> picture, int after, Optional<String> kind, Optional<Integer> lasts)
            implements Reel {
        public String type() {
            return "moment";
        }

        /** Each text is one memory. */
        @Override
        public String name() {
            return text;
        }

        @Override
        public void look(Seen s) {
            s.text("text", text);
        }
    }

    /**
     * The memories of the player pass by.
     *
     * @param title large at the beginning; without it "Previously"
     * @param last how many of the newest ones
     */
    record Previously(Optional<String> title, int last, Optional<TitleLook> look, List<Action> then) implements Reel {
        public String type() {
            return "previously";
        }

        @Override
        public void look(Seen s) {
            title.ifPresent(t -> s.text("title", t));
            s.actions("then", then);
        }
    }

    /**
     * One line of the credits.
     *
     * @param npc stands there
     * @param name large; without it the name of the character
     * @param role small, what they did
     * @param text more lines below
     * @param move an animation of the character
     */
    record Credit(
            Optional<ResourceLocation> npc,
            Optional<String> name,
            Optional<String> role,
            Optional<String> text,
            Optional<ResourceLocation> move) {
        static final Codec<Credit> CODEC = StrictCodec.of(RecordCodecBuilder.<Credit>mapCodec(i -> i.group(
                        opt("npc", Primitives.ID).forGetter(Credit::npc),
                        opt("name", Primitives.TEXT_KEY).forGetter(Credit::name),
                        opt("role", Primitives.TEXT_KEY).forGetter(Credit::role),
                        opt("text", Primitives.TEXT_KEY).forGetter(Credit::text),
                        opt("move", Primitives.ID).forGetter(Credit::move))
                .apply(i, Credit::new)));
    }

    /**
     * The credits.
     *
     * @param speed 1 is the usual one
     */
    record Credits(List<Credit> lines, double speed, Optional<TitleLook> look, List<Action> then) implements Reel {
        public String type() {
            return "credits";
        }

        @Override
        public void look(Seen s) {
            for (int i = 0; i < lines.size(); i++) {
                Credit c = lines.get(i);
                String at = "lines[" + i + "].";
                c.npc.ifPresent(n -> s.npc(at + "npc", n));
                c.name.ifPresent(t -> s.text(at + "name", t));
                c.role.ifPresent(t -> s.text(at + "role", t));
                c.text.ifPresent(t -> s.text(at + "text", t));
                c.move.ifPresent(
                        m -> c.npc.ifPresentOrElse(n -> s.anim(at + "move", n, m), () -> s.anim(at + "move", m)));
            }
            s.actions("then", then);
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "moment",
                        RecordCodecBuilder.<Moment>mapCodec(i -> i.group(
                                        req("text", Primitives.TEXT_KEY).forGetter(Moment::text),
                                        opt("picture", Primitives.ID).forGetter(Moment::picture),
                                        opt("after", Primitives.intRange(0, 200), 10)
                                                .forGetter(Moment::after),
                                        opt("kind", Primitives.LOCAL).forGetter(Moment::kind),
                                        opt("lasts", Primitives.intRange(0, 10000))
                                                .forGetter(Moment::lasts))
                                .apply(i, Moment::new)))
                .add("comic", Comic.CODEC)
                .add(
                        "previously",
                        RecordCodecBuilder.<Previously>mapCodec(i -> i.group(
                                        opt("title", Primitives.TEXT_KEY).forGetter(Previously::title),
                                        opt("last", Primitives.intRange(1, 12), 4)
                                                .forGetter(Previously::last),
                                        opt("look", TitleLook.CODEC).forGetter(Previously::look),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Previously::then))
                                .apply(i, Previously::new)))
                .add(
                        "credits",
                        RecordCodecBuilder.<Credits>mapCodec(i -> i.group(
                                        opt("lines", IndexedListCodec.of(Credit.CODEC, 0, 60), List.<Credit>of())
                                                .forGetter(Credits::lines),
                                        opt("speed", Primitives.doubleRange(0.3, 4), 1.0)
                                                .forGetter(Credits::speed),
                                        opt("look", TitleLook.CODEC).forGetter(Credits::look),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Credits::then))
                                .apply(i, Credits::new)));
    }
}
