package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** What a frightening story is made of (D95). */
public sealed interface Horror extends Own {
    /**
     * Lamps, torches and candles around a place give no light.
     *
     * @param pos the middle; without a place and an anchor the player
     * @param seconds how long it takes until all are out
     * @param stay seconds of darkness, 0: until the story ends it
     * @param then runs when the last one is out
     */
    record Lights(
            boolean on,
            String name,
            Way how,
            Optional<String> anchor,
            Optional<V3> pos,
            double radius,
            double seconds,
            double stay,
            List<Action> then)
            implements Horror {
        public String type() {
            return "lights";
        }

        @Override
        public void look(Seen s) {
            s.actions("then", then);
        }
    }

    enum Way {
        FLICKER("flicker"),
        ONCE("once"),
        TOWARDS("towards"),
        RANDOM("random");

        public final String id;

        Way(String id) {
            this.id = id;
        }

        public static final Codec<Way> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /**
     * Somebody rushes at the player and is gone.
     *
     * @param npc who; without it a dark double of the player
     * @param anim what they do
     * @param power 0 to 1: how loud and how hard the view is shaken
     */
    record Scare(
            Optional<ResourceLocation> npc,
            Optional<ResourceLocation> anim,
            Optional<ResourceLocation> sound,
            double power,
            List<Action> then)
            implements Horror {
        /** In ticks. */
        public static final int LONG = 24;

        public String type() {
            return "scare";
        }

        @Override
        public void look(Seen s) {
            npc.ifPresent(n -> s.npc("npc", n));
            anim.ifPresent(a -> {
                if (npc.isPresent()) s.anim("anim", npc.get(), a);
                else s.anim("anim", a);
            });
            s.actions("then", then);
        }
    }
}
