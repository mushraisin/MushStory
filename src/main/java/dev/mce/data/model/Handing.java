package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Things that go from hand to hand (D117). */
public sealed interface Handing extends Own {
    /**
     * A character holds something out and waits until the player takes it.
     *
     * @param title what it is called while the player looks at it; its own name without one
     * @param text what is said about it then
     * @param must the player cannot say no
     * @param looks the player holds it before the eyes before it goes into the bag
     * @param seconds so long they wait, 0 is until it is taken
     */
    record Offer(
            boolean on,
            ResourceLocation npc,
            ResourceLocation item,
            int count,
            Optional<String> title,
            Optional<String> text,
            boolean must,
            boolean looks,
            double seconds,
            List<Action> taken,
            List<Action> refused)
            implements Handing {
        @Override
        public String type() {
            return "offer";
        }

        @Override
        public String name() {
            return npc.toString();
        }

        @Override
        public void look(Seen s) {
            s.npc("npc", npc);
            s.item("item", item);
            title.ifPresent(t -> s.text("title", t));
            text.ifPresent(t -> s.text("text", t));
            s.actions("taken", taken);
            s.actions("refused", refused);
        }
    }

    /**
     * A character asks for something: the player chooses from what they have.
     *
     * @param takes things nobody has asked for are taken too
     * @param all they go on asking until they have got all of {@code wants}
     * @param roll the look of the roll with pockets; the usual one of the style without it
     * @param other the player gives something that is not in {@code wants}
     * @param then after the last thing
     */
    record Ask(
            boolean on,
            ResourceLocation npc,
            List<Want> wants,
            boolean takes,
            boolean all,
            Optional<Roll> roll,
            double seconds,
            List<Action> other,
            List<Action> refused,
            List<Action> then)
            implements Handing {
        @Override
        public String type() {
            return "ask";
        }

        @Override
        public String name() {
            return npc.toString();
        }

        @Override
        public void look(Seen s) {
            s.npc("npc", npc);
            if (wants.isEmpty() && !takes) s.error("wants", "nothing", "nothing would ever be right");
            for (int i = 0; i < wants.size(); i++) {
                String at = "wants[" + i + "].";
                if (!wants.get(i).item.tag())
                    s.item(at + "item", wants.get(i).item.id());
                s.actions(at + "do", wants.get(i).actions);
            }
            s.actions("other", other);
            s.actions("refused", refused);
            s.actions("then", then);
        }

        /** The one of {@code wants} this thing is meant for, or -1. */
        public int of(net.minecraft.world.item.ItemStack s, java.util.Set<Integer> done) {
            for (int i = 0; i < wants.size(); i++)
                if (!done.contains(i) && wants.get(i).is(s)) return i;
            return -1;
        }
    }

    /**
     * @param keep it is only shown, the player gets it back
     * @param mood how they look at it, already while the player holds it
     */
    record Want(IdOrTag item, int count, boolean keep, Enums.Mood mood, List<Action> actions) {
        static final Codec<Want> CODEC = RecordCodecBuilder.create(i -> i.group(
                        req("item", IdOrTag.CODEC).forGetter(Want::item),
                        opt("count", Primitives.intRange(1, 999), 1).forGetter(Want::count),
                        opt("keep", Codec.BOOL, false).forGetter(Want::keep),
                        opt("mood", Enums.Mood.CODEC, Enums.Mood.HAPPY).forGetter(Want::mood),
                        opt("do", KitCodecs.NESTED, List.<Action>of()).forGetter(Want::actions))
                .apply(i, Want::new));

        public boolean is(net.minecraft.world.item.ItemStack s) {
            return Handing.is(item, s);
        }
    }

    static boolean is(IdOrTag item, net.minecraft.world.item.ItemStack s) {
        return item.tag()
                ? s.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, item.id()))
                : net.minecraft.core.registries.BuiltInRegistries.ITEM
                        .getKey(s.getItem())
                        .equals(item.id());
    }

    enum Roll {
        NIGHT("night"),
        LEATHER("leather"),
        CLOTH("cloth");

        public static final Codec<Roll> CODEC = Primitives.enumOf(values(), o -> o.id);
        public final String id;

        Roll(String id) {
            this.id = id;
        }
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "offer",
                        RecordCodecBuilder.<Offer>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Offer::on),
                                        req("npc", Primitives.ID).forGetter(Offer::npc),
                                        req("item", Primitives.ID).forGetter(Offer::item),
                                        opt("count", Primitives.intRange(1, 999), 1)
                                                .forGetter(Offer::count),
                                        opt("title", Codec.STRING).forGetter(Offer::title),
                                        opt("text", Codec.STRING).forGetter(Offer::text),
                                        opt("must", Codec.BOOL, false).forGetter(Offer::must),
                                        opt("looks", Codec.BOOL, true).forGetter(Offer::looks),
                                        opt("seconds", Primitives.doubleRange(0, 3600), 0.0)
                                                .forGetter(Offer::seconds),
                                        opt("taken", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Offer::taken),
                                        opt("refused", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Offer::refused))
                                .apply(i, Offer::new)))
                .add(
                        "ask",
                        RecordCodecBuilder.<Ask>mapCodec(i -> i.group(
                                        opt("on", Codec.BOOL, true).forGetter(Ask::on),
                                        req("npc", Primitives.ID).forGetter(Ask::npc),
                                        opt("wants", Want.CODEC.listOf(), List.<Want>of())
                                                .forGetter(Ask::wants),
                                        opt("takes", Codec.BOOL, false).forGetter(Ask::takes),
                                        opt("all", Codec.BOOL, false).forGetter(Ask::all),
                                        opt("roll", Roll.CODEC).forGetter(Ask::roll),
                                        opt("seconds", Primitives.doubleRange(0, 3600), 0.0)
                                                .forGetter(Ask::seconds),
                                        opt("other", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Ask::other),
                                        opt("refused", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Ask::refused),
                                        opt("then", KitCodecs.NESTED, List.<Action>of())
                                                .forGetter(Ask::then))
                                .apply(i, Ask::new)));
    }
}
