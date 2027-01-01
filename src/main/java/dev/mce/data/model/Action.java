package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.expr.Expr;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Inline consequences used by choices, quest hooks and triggers ({"type": "set", ...}). */
public sealed interface Action {
    String type();

    record SetVar(ResourceLocation var, Enums.SetOp op, Expr value) implements Action {
        public String type() {
            return "set";
        }
    }

    record Give(ResourceLocation item, int count, boolean take) implements Action {
        public String type() {
            return "give";
        }
    }

    record Quest(ResourceLocation quest, Enums.QuestOp action, Optional<String> objective) implements Action {
        public String type() {
            return "quest";
        }
    }

    record PlayScene(ResourceLocation scene) implements Action {
        public String type() {
            return "scene";
        }
    }

    record Reveal(ResourceLocation npc) implements Action {
        public String type() {
            return "reveal";
        }
    }

    record OpenDialogue(ResourceLocation dialogue) implements Action {
        public String type() {
            return "dialogue";
        }
    }

    /** Shows a short text to the player as a banner. */
    record Message(String text) implements Action {
        public String type() {
            return "message";
        }
    }

    /** Puts the player at a place of an anchor, or moves them by an offset. */
    record Teleport(V3 pos, Optional<V3> rot, Optional<String> anchor) implements Action {
        public String type() {
            return "teleport";
        }
    }

    /** A character holds hands with the player, is carried, hugs, hands something over (D30). */
    record Pair(Optional<ResourceLocation> npc, Together how, Optional<ResourceLocation> item, int count, boolean free)
            implements Action {
        public String type() {
            return "together";
        }
    }

    /** What the game itself does or shows; every host runs these the same way (D42). */
    sealed interface Kit extends Action
            permits Action.Note,
                    Action.Title,
                    Action.Words,
                    Action.Code,
                    Action.Door,
                    Action.Block,
                    Action.Sound,
                    Action.Chapter,
                    Action.Ending,
                    Action.Filter,
                    Action.Examine,
                    Action.Later,
                    Action.Move,
                    Action.Heart,
                    Action.HeartStop,
                    StepDone,
                    Action.MoveFree,
                    Action.Random,
                    Action.Timer,
                    Action.TimerStop,
                    Action.Shop,
                    Action.Check,
                    Action.Once,
                    Action.Act,
                    Action.Walk,
                    Action.Music,
                    Action.Effect,
                    Action.Function,
                    Journey.Step,
                    Play {}

    /** Puts a note into the journal, and opens it unless {@code open} is off. */
    record Note(ResourceLocation note, boolean open) implements Kit {
        public String type() {
            return "note";
        }
    }

    /** Large words over the picture: the name of a chapter, the end. */
    record Title(String text, Optional<String> sub, int ticks, Optional<TitleLook> look) implements Kit {
        public String type() {
            return "title";
        }
    }

    /** Words anywhere on the screen while the game goes on; several at once. */
    record Words(String text, int ticks, ScreenText look) implements Kit {
        public String type() {
            return "screen_text";
        }
    }

    /** Asks for a code or a word. {@code tries}: 0 for as many as the player wants. */
    /** @param look what it is entered with; without it a padlock with rings, for a long answer a typewriter */
    record Code(
            String text,
            String answer,
            int tries,
            Optional<Enums.LockLook> look,
            List<Action> right,
            List<Action> wrong)
            implements Kit {
        public String type() {
            return "code";
        }
    }

    /** Opens or closes a door, a trapdoor or a gate, iron ones too. */
    record Door(V3 pos, Optional<String> anchor, boolean open) implements Kit {
        public String type() {
            return "door";
        }
    }

    record Block(V3 pos, Optional<String> anchor, String block) implements Kit {
        public String type() {
            return "block";
        }
    }

    record Sound(ResourceLocation sound, float volume, float pitch) implements Kit {
        public String type() {
            return "sound";
        }
    }

    /** Shows a chapter of the story, {@code <story>:<id>}, and goes on with what it begins with (D54). */
    record Chapter(ResourceLocation chapter) implements Kit {
        public String type() {
            return "chapter";
        }
    }

    /** The player found an ending of the story, {@code <story>:<id>}. */
    record Ending(ResourceLocation ending) implements Kit {
        public String type() {
            return "ending";
        }
    }

    /**
     * Changes how the game looks for the player until the next one (D60); without {@code look} it is as usual again.
     *
     * @param ticks goes by itself after so long
     */
    record Filter(Optional<Enums.Look> look, float power, Optional<Integer> color, int blend, Optional<Integer> ticks)
            implements Kit {
        public String type() {
            return "filter";
        }
    }

    /** The player turns a thing in the hands; on one side there may be something to notice (D66). */
    record Examine(
            ResourceLocation item,
            Optional<String> text,
            Optional<Enums.ItemSide> side,
            Optional<String> secret,
            List<Action> found,
            List<Detail> details)
            implements Kit {
        /** Something to notice on a side of the thing. */
        public record Detail(Enums.ItemSide side, Optional<String> text, List<Action> actions) {}

        /** All there is to notice; {@code side} with {@code secret} is the short way to write one. */
        public List<Detail> all() {
            List<Detail> out = new java.util.ArrayList<>();
            side.ifPresent(s -> out.add(new Detail(s, secret, List.of())));
            out.addAll(details);
            return out;
        }

        public String type() {
            return "examine";
        }
    }

    /**
     * Does something after a while; the time goes on only while the player is here (D65).
     *
     * @param until then it also waits until this is so and the player is free (D178)
     */
    record Later(int ticks, Optional<Expr> until, List<Action> actions) implements Kit {
        public String type() {
            return "later";
        }
    }

    /**
     * The player goes in another way than usual until they come somewhere or {@link MoveFree} (D69): wounded, on all
     * fours, with a burden. The camera flies there from wherever it was, a scene too.
     *
     * @param gait one cycle of two steps
     * @param idle how the player stands
     * @param speed a part of the usual one
     * @param perspective without it an own gait is seen from behind, and who goes as usual keeps the view they have
     * @param blend how long the camera flies
     */
    record Move(
            Optional<ResourceLocation> gait,
            Optional<ResourceLocation> idle,
            double speed,
            Optional<Enums.Perspective> perspective,
            int blend,
            boolean run,
            boolean jump,
            Optional<To> to,
            Optional<String> text,
            List<Action> then)
            implements Kit {
        public String type() {
            return "move";
        }

        /** The camera stays as the player has it. */
        public boolean plain() {
            return perspective.isEmpty() && gait.isEmpty() && idle.isEmpty();
        }

        /** Only a place to come to: they run and jump as always. */
        public boolean free() {
            return plain() && speed == 1;
        }

        public boolean third() {
            return perspective.map(p -> p == Enums.Perspective.THIRD).orElse(!plain());
        }

        Optional<V3> pos() {
            return to.map(To::pos);
        }

        Optional<String> anchor() {
            return to.flatMap(To::anchor);
        }

        double radius() {
            return to.map(To::radius).orElse(2.0);
        }
    }

    /** Where the player has to come. */
    record To(V3 pos, Optional<String> anchor, double radius) {}

    /**
     * The player hears and sees the own heart (D72): the picture beats and sways, the edges go red, the world is dull.
     *
     * @param rate beats in a minute
     * @param ticks 0 until {@link HeartStop}
     * @param faint now and then it goes dark before the eyes
     */
    record Heart(int rate, float power, int ticks, boolean sound, boolean faint) implements Kit {
        public String type() {
            return "heart";
        }
    }

    /** The heart calms down. */
    record HeartStop(int blend) implements Kit {
        public String type() {
            return "heart_stop";
        }
    }

    /** The player goes as usual again. */
    record MoveFree(int blend) implements Kit {
        public String type() {
            return "move_free";
        }
    }

    /** One of the things that may happen; {@code chance} is its share among the others. */
    record Chance(int chance, List<Action> actions) {}

    /** Does one of several things, nobody knows which (D67). */
    record Random(List<Chance> chances) implements Kit {
        public String type() {
            return "random";
        }
    }

    /** Time that runs out before the eyes of the player (D67). One with the same name begins anew. */
    record Timer(String name, int ticks, Optional<String> text, List<Action> actions) implements Kit {
        public String type() {
            return "timer";
        }
    }

    /** The player has made it: the timer goes away and nothing happens. */
    record TimerStop(String name) implements Kit {
        public String type() {
            return "timer_stop";
        }
    }

    /**
     * Something to buy.
     *
     * @param pay what is given for it
     * @param limit how many times a player may buy it
     * @param require only then it lies there (D176)
     */
    record Ware(
            ResourceLocation item,
            int count,
            ResourceLocation pay,
            int price,
            Optional<Integer> limit,
            Optional<Expr> require,
            List<Action> actions) {}

    /**
     * The player may buy and swap things (D67).
     *
     * @param anchor before a counter the author has built (D172)
     * @param friends so many percent cheaper for the closest friend of the one who trades, less for others (D176)
     */
    record Shop(
            String text,
            Places.ShopLook look,
            Optional<String> anchor,
            Optional<ResourceLocation> npc,
            int friends,
            List<Ware> goods)
            implements Kit {
        public String type() {
            return "shop";
        }
    }

    /** Does one thing or another (D65). */
    record Check(Expr condition, List<Action> then, List<Action> otherwise) implements Kit {
        public String type() {
            return "check";
        }
    }

    /** Does it only once for each player, or once a day, however often the story comes here (D176). */
    record Once(Often often, List<Action> actions, List<Action> otherwise) implements Kit {
        public String type() {
            return "once";
        }
    }

    /** A character who stands in the world, or the player, shows an animation; without one stops it (D65). */
    record Act(Optional<ResourceLocation> npc, Optional<ResourceLocation> anim, boolean loop) implements Kit {
        public String type() {
            return "act";
        }
    }

    /** A character who stands in the world goes somewhere and stays there (D65). */
    record Walk(ResourceLocation npc, V3 pos, Optional<String> anchor, double speed, List<Action> then) implements Kit {
        public String type() {
            return "walk";
        }
    }

    /** The music of the story from now on (D64); without a sound the game has its own again. */
    record Music(Optional<ResourceLocation> sound, float volume, int fade) implements Kit {
        public static final Music NONE = new Music(Optional.empty(), 1, 40);

        public String type() {
            return "music";
        }
    }

    /** An effect of the story (D61): on a character, at a place, or on the player when neither is named. */
    record Effect(
            ResourceLocation effect,
            Optional<ResourceLocation> npc,
            Optional<Contact> at,
            Optional<V3> pos,
            Optional<String> anchor,
            Optional<Integer> ticks,
            double scale)
            implements Kit {
        public String type() {
            return "effect";
        }
    }

    /** Runs a function of a datapack as this player. */
    record Function(ResourceLocation function) implements Kit {
        public String type() {
            return "function";
        }
    }

    Codec<Action> CODEC = ActionCodecs.make();
}
