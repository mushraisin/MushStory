package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.DispatchCodec;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** What a story does with its worlds (D233). */
public sealed interface Crossing extends Own {

    /**
     * A world is open, locked or hidden for the player from now on, or they go there.
     *
     * @param all for everybody who plays now
     */
    record Realm(ResourceLocation realm, How how, boolean all) implements Crossing {
        public String type() {
            return "realm";
        }

        @Override
        public String name() {
            return realm.toString();
        }
    }

    /**
     * The player chooses a world, as at a gate.
     *
     * @param only these; without them all of the story
     */
    record Choose(List<ResourceLocation> only, Optional<String> title) implements Crossing {
        public String type() {
            return "realms";
        }

        @Override
        public void look(Seen s) {
            title.ifPresent(t -> s.text("title", t));
        }
    }

    enum How {
        OPEN("open"),
        LOCK("lock"),
        HIDE("hide"),
        /** As its document says. */
        USUAL("usual"),
        /** The player goes there, open or not. */
        GO("go");

        public final String id;

        How(String id) {
            this.id = id;
        }

        public static final Codec<How> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "realm",
                        RecordCodecBuilder.<Realm>mapCodec(i -> i.group(
                                        req("realm", Primitives.ID).forGetter(Realm::realm),
                                        opt("be", How.CODEC, How.OPEN).forGetter(Realm::how),
                                        opt("all", Codec.BOOL, false).forGetter(Realm::all))
                                .apply(i, Realm::new)))
                .add(
                        "realms",
                        RecordCodecBuilder.<Choose>mapCodec(i -> i.group(
                                        opt("only", IndexedListCodec.of(Primitives.ID, 0, 32), List.<ResourceLocation>of())
                                                .forGetter(Choose::only),
                                        opt("title", Primitives.TEXT_KEY).forGetter(Choose::title))
                                .apply(i, Choose::new)));
    }
}
