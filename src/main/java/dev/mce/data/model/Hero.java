package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Who the player is and what is with them (D91). */
public sealed interface Hero extends Own {
    /** Instead of an id: the player as they are. */
    String ME = "me";

    record Thing(ResourceLocation item, int count) {}

    /**
     * One of those who can be played.
     *
     * @param hero a character of the story, or {@link #ME}
     * @param about a few words below the name: where they are now or what is with them
     * @param doing an animation they are busy with while somebody else is played
     * @param near an animation for the moment the player looks at them in the choice
     * @param taken an animation for the moment they are chosen
     * @param pos where they are in the beginning; without it where this character stands in the world
     * @param items what they have in the beginning
     * @param health in half hearts
     * @param speed a part of the usual one
     * @param power how much stronger they hit
     * @param can what they can do; it goes on only while they are played
     */
    record One(
            String hero,
            Optional<String> about,
            Optional<ResourceLocation> doing,
            Optional<ResourceLocation> near,
            Optional<ResourceLocation> taken,
            Optional<V3> pos,
            Optional<String> anchor,
            List<Thing> items,
            int health,
            double speed,
            double power,
            List<Action> can) {
        public static One of(String hero) {
            return new One(
                    hero,
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    List.of(),
                    20,
                    1,
                    1,
                    List.of());
        }
    }

    enum Open {
        ONCE("once"),
        /** Whenever they like, until the story ends it. */
        ALWAYS("always"),
        /** The story takes the choice away. */
        NEVER("never");

        public final String id;

        Open(String id) {
            this.id = id;
        }

        public static final Codec<Open> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /**
     * The player is one of several characters and becomes another where the story wants it; each has an own place, things
     * and health.
     *
     * @param as the player becomes this one now
     * @param offer the player may choose one of these now; an empty list is everybody
     * @param open how often they may
     * @param must the choice opens by itself and has to be made; else a key opens it when the player wants
     * @param seconds after so many the offer is gone, 0 is never
     * @param fly the camera flies from one to the other
     * @param then after the player has become another
     */
    record Heroes(
            boolean on,
            List<One> cast,
            Optional<String> as,
            Optional<List<String>> offer,
            Open open,
            boolean must,
            double seconds,
            boolean fly,
            List<Action> then)
            implements Hero {
        public String type() {
            return "heroes";
        }

        @Override
        public void look(Seen s) {
            as.ifPresent(a -> who(s, "as", a));
            offer.ifPresent(o -> {
                for (int i = 0; i < o.size(); i++) who(s, "offer[" + i + "]", o.get(i));
            });
            for (int i = 0; i < cast.size(); i++) {
                String at = "cast[" + i + "].";
                One o = cast.get(i);
                who(s, at + "hero", o.hero);
                for (int j = 0; j < o.items.size(); j++) s.item(at + "items[" + j + "].item", o.items.get(j).item);
                s.actions(at + "can", o.can);
                o.about.ifPresent(t -> s.text(at + "about", t));
                o.doing.ifPresent(a -> does(s, at + "doing", o.hero, a));
                o.near.ifPresent(a -> does(s, at + "near", o.hero, a));
                o.taken.ifPresent(a -> does(s, at + "taken", o.hero, a));
            }
            s.actions("then", then);
            if (on && cast.isEmpty() && as.isEmpty() && offer.isEmpty() && open != Open.NEVER) s.error("cast", "missing", "nobody to play");
        }

        private static void does(Seen s, String field, String who, ResourceLocation anim) {
            ResourceLocation id = who.equals(ME) ? null : ResourceLocation.tryParse(who);
            if (id == null) s.anim(field, anim);
            else s.anim(field, id, anim);
        }

        private static void who(Seen s, String field, String who) {
            if (who.equals(ME)) return;
            ResourceLocation id = who.indexOf(':') < 0 ? null : ResourceLocation.tryParse(who);
            if (id == null) s.error(field, "invalid_value", "a character or \"me\"");
            else s.npc(field, id);
        }
    }
}
