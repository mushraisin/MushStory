package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;
import static dev.mce.data.model.KitCodecs.NESTED;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Talks with somebody who is not here: by radio, by phone, in a mirror (D105). */
public sealed interface Far extends Own {
    /** The band of a radio. */
    double LOW = 88, HIGH = 108;

    /** What one talks with; each is used in its own way. */
    enum By {
        /** A signal is looked for with a knob. */
        RADIO("radio"),
        /** Messages come and stay in it. */
        PHONE("phone"),
        /** The mist on it is wiped away, and who is far is seen. */
        MIRROR("mirror");

        public final String id;

        By(String id) {
            this.id = id;
        }

        public static final Codec<By> CODEC = Primitives.enumOf(values(), o -> o.id);

        public ResourceLocation item() {
            return ResourceLocation.fromNamespaceAndPath("mce", id);
        }
    }

    /**
     * Somebody who can be reached.
     *
     * @param name what stands there when it is not a character, or not to be known
     * @param talk what is said; without it there is nothing but noise, or old messages
     * @param at where on the band of a radio
     * @param pos from where a radio sends; it is heard up to {@code far} blocks from there
     * @param require only when this is so
     */
    record Contact(
            Optional<ResourceLocation> npc,
            Optional<String> name,
            Optional<ResourceLocation> talk,
            Optional<Double> at,
            Optional<V3> pos,
            Optional<String> anchor,
            double far,
            Optional<Expr> require) {
        static final Codec<Contact> CODEC = StrictCodec.of(RecordCodecBuilder.<Contact>mapCodec(i -> i.group(
                        opt("npc", Primitives.ID).forGetter(Contact::npc),
                        opt("name", Primitives.TEXT_KEY).forGetter(Contact::name),
                        opt("talk", Primitives.ID).forGetter(Contact::talk),
                        opt("at", Primitives.doubleRange(LOW, HIGH)).forGetter(Contact::at),
                        opt("pos", V3.CODEC).forGetter(Contact::pos),
                        opt("anchor", Primitives.ANCHOR).forGetter(Contact::anchor),
                        opt("far", Primitives.doubleRange(1, 10000), 60.0).forGetter(Contact::far),
                        opt("require", ExprCodec.CODEC).forGetter(Contact::require))
                .apply(i, Contact::new)));

        /** The same one in another action, too. */
        public String key() {
            return Far.key(npc, name);
        }

        public boolean placed() {
            return pos.isPresent() || anchor.isPresent();
        }
    }

    static String key(Optional<ResourceLocation> npc, Optional<String> name) {
        return npc.map(ResourceLocation::toString).or(() -> name).orElse("?");
    }

    /** Where on the band somebody is whose place the author has not said; always the same. */
    static double usual(String key) {
        return LOW + 1 + Math.floorMod(key.hashCode() * 31, 37) * 0.5;
    }

    /**
     * The player has it and can reach these.
     *
     * @param look which one it is; without it the usual one
     * @param gives who does not have the thing itself gets it
     */
    record Device(boolean on, By by, Optional<String> look, boolean gives, List<Contact> contacts) implements Far {
        public String type() {
            return "device";
        }

        @Override
        public String name() {
            return by.id;
        }

        @Override
        public void look(Seen s) {
            for (int i = 0; i < contacts.size(); i++) {
                Contact c = contacts.get(i);
                String at = "contacts[" + i + "].";
                c.npc.ifPresent(n -> s.npc(at + "npc", n));
                c.name.ifPresent(n -> s.text(at + "name", n));
                if (c.npc.isEmpty() && c.name.isEmpty())
                    s.error(at + "npc", "nobody", "a character or a name is needed");
            }
        }
    }

    /**
     * Somebody wants to talk.
     *
     * @param called instead of the name of the character
     * @param seconds how long they wait; 0 until the player answers
     * @param missed when they waited in vain
     * @param then after the talk
     */
    record Call(
            By by,
            Optional<String> look,
            Optional<ResourceLocation> npc,
            Optional<String> called,
            ResourceLocation talk,
            Optional<Double> at,
            double seconds,
            List<Action> missed,
            List<Action> then)
            implements Far {
        public String type() {
            return "call";
        }

        @Override
        public String name() {
            return by.id;
        }

        @Override
        public void look(Seen s) {
            npc.ifPresent(n -> s.npc("npc", n));
            called.ifPresent(n -> s.text("name", n));
            if (npc.isEmpty() && called.isEmpty()) s.error("npc", "nobody", "a character or a name is needed");
            s.actions("missed", missed);
            s.actions("then", then);
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "device",
                        RecordCodecBuilder.<Device>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Device::on),
                                        opt("by", By.CODEC, By.RADIO).forGetter(Device::by),
                                        opt("look", Primitives.LOCAL).forGetter(Device::look),
                                        opt("gives", Codec.BOOL, true).forGetter(Device::gives),
                                        opt("contacts", IndexedListCodec.of(Contact.CODEC, 0, 12), List.<Contact>of())
                                                .forGetter(Device::contacts))
                                .apply(i, Device::new)))
                .add(
                        "call",
                        RecordCodecBuilder.<Call>mapCodec(i -> i.group(
                                        opt("by", By.CODEC, By.PHONE).forGetter(Call::by),
                                        opt("look", Primitives.LOCAL).forGetter(Call::look),
                                        opt("npc", Primitives.ID).forGetter(Call::npc),
                                        opt("name", Primitives.TEXT_KEY).forGetter(Call::called),
                                        req("talk", Primitives.ID).forGetter(Call::talk),
                                        opt("at", Primitives.doubleRange(LOW, HIGH))
                                                .forGetter(Call::at),
                                        opt("seconds", Primitives.doubleRange(0, 600), 20.0)
                                                .forGetter(Call::seconds),
                                        opt("missed", NESTED, List.<Action>of()).forGetter(Call::missed),
                                        opt("then", NESTED, List.<Action>of()).forGetter(Call::then))
                                .apply(i, Call::new)));
    }
}
