package dev.mce.data.model;

import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** What begins a way of playing: a fight, a chase, a duel. Each says itself what it speaks of. */
public sealed interface Play extends Action.Kit
        permits Play.Skills, Play.Companion, Play.CompanionStop, Play.Duel, Play.Run, Play.Boss, Mover, Standing, Own {
    /** Takes what an action speaks of, with the field it is in; the validator looks whether it exists. */
    interface Seen {
        void npc(String field, ResourceLocation id);

        void item(String field, ResourceLocation id);

        void scene(String field, ResourceLocation id);

        void text(String field, String key);

        void actions(String field, List<Action> all);

        void anim(String field, ResourceLocation id);

        /** An animation of a character, who may bring their own. */
        void anim(String field, ResourceLocation npc, ResourceLocation id);

        void effect(String field, ResourceLocation id);

        void error(String field, String code, String why);
    }

    default void look(Seen s) {}

    /**
     * What the player can do in a fight from now on (D81); neither of them takes it away.
     *
     * @param power how much stronger the hit after a block in time is
     */
    record Skills(boolean dodge, boolean block, double power) implements Play {
        public String type() {
            return "skills";
        }
    }

    /**
     * A character goes with the player from now on (D82).
     *
     * @param damage 0 does not fight
     * @param orders whether the player tells them what to do
     * @param lost runs when they fall; they get up again
     */
    record Companion(
            ResourceLocation npc,
            float health,
            float damage,
            Optional<ResourceLocation> item,
            boolean orders,
            List<Action> lost)
            implements Play {
        public String type() {
            return "companion";
        }

        @Override
        public void look(Seen s) {
            s.npc("npc", npc);
            s.actions("lost", lost);
        }
    }

    /**
     * A duel: blows come slowly from one side and are answered in time (D83).
     *
     * @param lives how many blows the player bears, {@code foe} the other one
     * @param time ticks to answer in the first round; each next is a tick shorter
     */
    record Duel(
            ResourceLocation npc,
            int lives,
            int foe,
            int time,
            Optional<ResourceLocation> item,
            Enums.DuelLook look,
            List<Action> won,
            List<Action> lost)
            implements Play {
        public String type() {
            return "duel";
        }

        @Override
        public void look(Seen s) {
            s.npc("npc", npc);
            s.actions("won", won);
            s.actions("lost", lost);
        }
    }

    /** They stay where they are; without {@code npc} all of them. */
    record CompanionStop(Optional<ResourceLocation> npc) implements Play {
        public String type() {
            return "companion_stop";
        }

        @Override
        public void look(Seen s) {
            npc.ifPresent(n -> s.npc("npc", n));
        }
    }

    /** The player runs from something (D80). */
    record Run(Chase chase) implements Play {
        public String type() {
            return "chase";
        }

        @Override
        public void look(Seen s) {
            chase.npc().ifPresent(n -> s.npc("npc", n));
            s.actions("then", chase.then());
            s.actions("caught", chase.caught());
        }
    }

    /** A fight with a character of the story (D79). */
    record Boss(Fight fight) implements Play {
        public String type() {
            return "boss";
        }

        @Override
        public void look(Seen s) {
            fight.seen(s);
        }
    }
}
