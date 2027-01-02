package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;

/**
 * Something the player does in the game that becomes a memory (D130). The same deed makes the same memory fresh again.
 *
 * @param name of the memory
 * @param kind of the memory, one of {@link Grow.Skills#kinds}
 * @param of only this: a creature, a block or an item, or a tag of them that begins with #; without it any
 * @param count how many times; after each time it takes more for a while
 */
public record Deed(String id, String name, String kind, Does does, Optional<String> of, int count) {
    /** What is counted. */
    public enum Does {
        /** Defeats somebody; without {@code of} a monster. */
        KILL("kill"),
        /** Defeats somebody while almost dead. */
        EDGE("edge"),
        /** Defeats somebody large. */
        GIANT("giant"),
        BREED("breed"),
        TAME("tame"),
        TRADE("trade"),
        /** Treats a wound. */
        TREAT("treat"),
        DIE("die"),
        /** An animal of the player dies. */
        LOSE("lose"),
        /** A tool wears out. */
        BREAK("break"),
        /** Is hurt; counted in points of health. */
        HURT("hurt"),
        /** Comes to a biome they have not been to lately. */
        PLACE("place"),
        /** Opens a chest nobody has opened. */
        CHEST("chest"),
        /** Goes; counted in blocks. */
        WALK("walk"),
        /** Comes to another dimension. */
        WORLD("world"),
        MINE("mine"),
        /** Takes ripe crops. */
        HARVEST("harvest"),
        CRAFT("craft"),
        BUILD("build"),
        FISH("fish"),
        /** Sleeps through the night, in a bed or at a camp. */
        SLEEP("sleep"),
        EAT("eat"),
        /** Picks something up. */
        GET("get"),
        /** A right click with a thing in the hand. */
        USE("use"),
        /** Throws a thing away. */
        DROP("drop"),
        /** Takes it out of a furnace. */
        SMELT("smelt"),
        /** Strikes somebody. */
        HIT("hit"),
        /** Sits down on a horse, in a boat. */
        RIDE("ride"),
        /** Meets a moth that carries this memory; counted in minutes on the way until one comes. */
        WANDER("wander"),
        /** Strikes a thing of a scene that can be struck, by its name (D278). */
        TARGET("target"),
        /** The story gives a signal with this name. */
        SIGNAL("signal");

        public final String id;

        Does(String id) {
            this.id = id;
        }

        /** What it is about is a name of the author, no creature, block or item. */
        public boolean named() {
            return this == TARGET || this == SIGNAL;
        }

        /** Whether a name is the wanted one, or one of its numbered copies; nothing wanted is any target. */
        public boolean fits(String name, java.util.Optional<String> of) {
            if (of.isEmpty()) return this == TARGET;
            return name.equals(of.get()) || this == TARGET && name.matches(java.util.regex.Pattern.quote(of.get()) + "_\\d+");
        }

        static final Codec<Does> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** Whether something is what the author has written: an id, or a tag that begins with #. */
    public static <T> boolean fits(Holder<T> of, String wanted) {
        var key = of.unwrapKey();
        if (key.isEmpty()) return false;
        ResourceLocation id = ResourceLocation.tryParse(wanted.startsWith("#") ? wanted.substring(1) : wanted);
        if (id == null) return false;
        return wanted.startsWith("#")
                ? of.is(TagKey.create(key.get().registryKey(), id))
                : key.get().location().equals(id);
    }

    static final Codec<Deed> CODEC = StrictCodec.of(RecordCodecBuilder.<Deed>mapCodec(i -> i.group(
                    req("id", Primitives.LOCAL).forGetter(Deed::id),
                    req("name", Primitives.TEXT_KEY).forGetter(Deed::name),
                    req("kind", Primitives.LOCAL).forGetter(Deed::kind),
                    req("does", Does.CODEC).forGetter(Deed::does),
                    opt("of", Codec.STRING).forGetter(Deed::of),
                    opt("count", Primitives.intRange(1, 100000), 1).forGetter(Deed::count))
            .apply(i, Deed::new)));

    /** Those of the mod. */
    public static final List<Deed> USUAL = List.of(
            usual("fight", "courage", Does.KILL, 12),
            usual("edge", "courage", Does.EDGE, 1),
            usual("giant", "courage", Does.GIANT, 1),
            usual("breed", "kindness", Does.BREED, 2),
            usual("tame", "kindness", Does.TAME, 1),
            usual("trade", "kindness", Does.TRADE, 6),
            usual("treat", "kindness", Does.TREAT, 3),
            usual("die", "loss", Does.DIE, 1),
            usual("lose", "loss", Does.LOSE, 1),
            usual("break", "loss", Does.BREAK, 1),
            usual("hurt", "loss", Does.HURT, 60),
            usual("place", "wonder", Does.PLACE, 2),
            usual("chest", "wonder", Does.CHEST, 2),
            usual("walk", "wonder", Does.WALK, 2500),
            usual("world", "wonder", Does.WORLD, 1),
            new Deed("ore", "mce.grow.deed.ore", "work", Does.MINE, Optional.of("#c:ores"), 16),
            usual("harvest", "work", Does.HARVEST, 32),
            usual("craft", "work", Does.CRAFT, 24),
            usual("build", "work", Does.BUILD, 150),
            usual("fish", "work", Does.FISH, 4),
            usual("hill", "courage", Does.WANDER, 30),
            usual("bread", "kindness", Does.WANDER, 30),
            usual("home", "loss", Does.WANDER, 30),
            usual("stars", "wonder", Does.WANDER, 30),
            usual("forge", "work", Does.WANDER, 30));

    private static Deed usual(String id, String kind, Does does, int count) {
        return new Deed(id, "mce.grow.deed." + id, kind, does, Optional.empty(), count);
    }
}
