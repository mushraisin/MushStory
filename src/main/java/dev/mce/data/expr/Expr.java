package dev.mce.data.expr;

import dev.mce.data.model.Target;
import dev.mce.data.model.Together;
import dev.mce.data.model.V3;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/**
 * Typed expression tree (DATA_FORMAT §5). Serialised as JSON, evaluated by {@link Evaluator}.
 * There is deliberately no string eval, reflection or scripting: new behaviour means a new
 * record here plus a case in the checker and evaluator.
 */
public sealed interface Expr {

    record Literal(Value value) implements Expr {}

    record Var(ResourceLocation id) implements Expr {}

    record Op(Operator op, List<Expr> args) implements Expr {
        public Op {
            args = List.copyOf(args);
        }
    }

    record All(List<Expr> args) implements Expr {
        public All {
            args = List.copyOf(args);
        }
    }

    record Any(List<Expr> args) implements Expr {
        public Any {
            args = List.copyOf(args);
        }
    }

    record Not(Expr arg) implements Expr {}

    /** Whitelisted functions; see {@link ExprCodec} for their JSON names. */
    sealed interface Fn extends Expr {}

    /** A character that keeps watch is sure about the player; without {@code npc} any one nearby. */
    record Seen(Optional<ResourceLocation> npc) implements Fn {}

    /** The player does something together with a character now; both parts may be left out. */
    record With(Optional<ResourceLocation> npc, Optional<Together> how) implements Fn {}

    record HasItem(ResourceLocation item, int count, boolean tag) implements Fn {}

    record Flag(ResourceLocation id) implements Fn {}

    record QuestState(ResourceLocation quest) implements Fn {}

    record ObjectiveDone(ResourceLocation quest, String objective) implements Fn {}

    record DistanceTo(Target target) implements Fn {}

    record PlayerCount(double range) implements Fn {}

    /** The player plays this character now; {@code me} is the player themselves (D91). */
    record Plays(String hero) implements Fn {}

    /** The day of a loop has begun anew so many times (D88). */
    record Looped(int times) implements Fn {}

    /** It is between two hours of the clock, also over midnight (D88). */
    record Hours(double from, double to) implements Fn {}

    /** How much of something the player has in them, 0 to 100 (D94): {@code fear}; {@code wounds} 0 to 3. */
    record Level(String of, String what) implements Fn {
        /** Those that are about the player alone. */
        public static final Set<String> PLAIN = Set.of(
                "fear", "hunger", "hidden", "hunted", "lit", "lens", "health", "armor", "light", "height", "xp",
                "still", "mobs", "day", "awake", "deaths", "purse", "luck");

        /** Those about the player and somebody or something else, by the field that names it. */
        public static final Map<String, String> ABOUT =
                Map.ofEntries(
                        Map.entry("bond", "npc"),
                        Map.entry("far_from", "npc"),
                        Map.entry("talked", "npc"),
                        Map.entry("away", "npc"),
                        Map.entry("since", "event"),
                        Map.entry("score", "board"),
                        Map.entry("role_points", "role"),
                        Map.entry("role_step", "role"),
                        Map.entry("standing", "folk"));
    }

    /**
     * Something is so around the player or was so with them (D178).
     *
     * @param of one of {@link #KEYS}
     * @param what a word of {@link #WORDS}, else an id
     */
    record Now(String of, String what) implements Fn {
        /** What it asks about, and the field that says what is wanted. */
        public static final Map<String, String> KEYS = Map.ofEntries(
                Map.entry("weather", "is"),
                Map.entry("moon", "is"),
                Map.entry("spot", "is"),
                Map.entry("doing", "is"),
                Map.entry("biome", "is"),
                Map.entry("dimension", "is"),
                Map.entry("mod", "is"),
                Map.entry("advancement", "is"),
                Map.entry("holds", "item"),
                Map.entry("wears", "item"),
                Map.entry("stands_on", "block"),
                Map.entry("looks_at", "block"),
                Map.entry("happened", "event"),
                Map.entry("dead", "npc"),
                Map.entry("heard", "dialogue"),
                Map.entry("chose", "answer"),
                Map.entry("realm_open", "realm"),
                Map.entry("role_open", "role"),
                Map.entry("folk_news", "folk"),
                Map.entry("realm_seen", "realm"));

        /** Where only some words are possible. */
        public static final Map<String, String> WORDS = Map.of(
                "weather", "clear rain snow thunder",
                "moon", "full waning new growing",
                "spot", "outside roof underground dark bright water deep",
                "doing", "sneaks runs swims climbs glides rides sleeps burns shield");
    }

    /**
     * A character does something at this moment or has something in its hands (D245).
     *
     * @param of one of {@link #KEYS}
     * @param what a word of {@link #WORDS}, else an item or #tag
     */
    record Who(String of, ResourceLocation npc, String what) implements Fn {
        public static final Map<String, String> KEYS = Map.of("npc_does", "is", "npc_holds", "item");
        public static final String WORDS = "walks stuck stands talks errand fights follows leads";
    }

    /**
     * Something is so at a place of the world (D178).
     *
     * @param of one of {@link #KEYS}
     * @param what a block, an item or a character; empty where nothing is asked
     * @param range how far around the place, in blocks
     */
    record There(String of, Optional<String> anchor, V3 pos, String what, int count, double range) implements Fn {
        public static final Map<String, String> KEYS = Map.of(
                "block_at", "block",
                "powered", "",
                "open_at", "",
                "lit_at", "",
                "chest_has", "item",
                "lies", "item",
                "npc_at", "npc",
                "player_at", "",
                "all_at", "");

        public boolean counts() {
            return of.equals("chest_has") || of.equals("lies");
        }

        /** It is about the block that stands there. */
        public boolean block() {
            return !of.equals("lies") && !ranges();
        }

        public boolean ranges() {
            return of.equals("lies") || of.equals("npc_at") || of.equals("player_at") || of.equals("all_at");
        }
    }

    record HasClue(String clue) implements Fn {}

    record Knows(ResourceLocation npc) implements Fn {}

    /** Whether the player has a note in the journal (D42). */
    record HasNote(ResourceLocation note) implements Fn {}

    /** Whether the player reached a chapter or found an ending (D54). */
    record Reached(ResourceLocation id) implements Fn {}

    static Expr lit(boolean b) {
        return new Literal(Value.of(b));
    }

    static Expr lit(long v) {
        return new Literal(new Value.Int(v));
    }

    static Expr lit(double v) {
        return new Literal(new Value.Flt(v));
    }

    static Expr lit(String s) {
        return new Literal(new Value.Str(s));
    }
}
