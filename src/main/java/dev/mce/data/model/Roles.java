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

/** What a story does with the characters of the player (D257). */
public sealed interface Roles extends Own {

    /**
     * A character is open, locked or hidden from now on, is given points, learns something or is played.
     *
     * @param much so many points, also fewer than none
     * @param step what they learn
     * @param all for everybody who plays now
     */
    record Role(ResourceLocation role, How how, int much, Optional<String> step, boolean all) implements Roles {
        public String type() {
            return "role";
        }

        @Override
        public String name() {
            return role.toString();
        }
    }

    /** The window of characters opens. @param only these; without them all of the story, @param at whom it shows first */
    record Look(List<ResourceLocation> only, Optional<ResourceLocation> at) implements Roles {
        public String type() {
            return "roles";
        }
    }

    enum How {
        OPEN("open"),
        LOCK("lock"),
        HIDE("hide"),
        /** As the document says. */
        USUAL("usual"),
        POINTS("points"),
        LEARN("learn"),
        /** All they have learned is gone, what it cost comes back. */
        FORGET("forget"),
        PLAY("play");

        public final String id;

        How(String id) {
            this.id = id;
        }

        public static final Codec<How> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    static DispatchCodec.Builder<Action> add(DispatchCodec.Builder<Action> b) {
        return b.add(
                        "role",
                        RecordCodecBuilder.<Role>mapCodec(i -> i.group(
                                        req("role", Primitives.ID).forGetter(Role::role),
                                        opt("be", How.CODEC, How.OPEN).forGetter(Role::how),
                                        opt("much", Primitives.intRange(-9999, 9999), 1).forGetter(Role::much),
                                        opt("step", Primitives.LOCAL).forGetter(Role::step),
                                        opt("all", Codec.BOOL, false).forGetter(Role::all))
                                .apply(i, Role::new)))
                .add(
                        "roles",
                        RecordCodecBuilder.<Look>mapCodec(i -> i.group(
                                        opt("only", IndexedListCodec.of(Primitives.ID, 0, 32), List.<ResourceLocation>of())
                                                .forGetter(Look::only),
                                        opt("at", Primitives.ID).forGetter(Look::at))
                                .apply(i, Look::new)));
    }
}
