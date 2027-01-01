package dev.mce.core;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * The ready mechanics of a survival game: wounds, hunger, the bag, the hotbar, the map, skills, fragments (D237). They
 * are there only with the small mod {@code mce_mechanics}; without it there is the bare engine, where authors make their
 * own. Tools of a story, as scenes, talks or riddles, are never among them.
 */
public final class Ready {
    /** The mod that brings them. */
    public static final String MOD = "mce_mechanics";

    /** Types of actions. */
    private static final Set<String> ACTIONS = Set.of(
            "wounds", "hunger", "bag", "focus", "map", "map_place", "growth", "growth_open", "memory_moth", "purse", "scatter", "belt");
    /** Settings of a story. */
    private static final Set<String> RULES =
            Set.of("wounds", "hunger", "bag", "focus", "map", "growth", "fragments", "belt", "trade", "stall");

    private static final Pattern USES = Pattern.compile(
            "\"type\"\\s*:\\s*\"(" + String.join("|", ACTIONS) + ")\"|\"fn\"\\s*:\\s*\"(hunger|wounds|growth|purse)\"|\"mce:(fragment|bandage|backpack|leather_belt)\"");

    private static volatile boolean here = true;

    private Ready() {}

    /** Told once, when the game starts. */
    public static void here(boolean are) {
        here = are;
    }

    public static boolean here() {
        return here;
    }

    /** Whether an action of this type can be played now. */
    public static boolean action(String type) {
        return here || !ACTIONS.contains(type);
    }

    public static boolean rule(String name) {
        return here || !RULES.contains(name);
    }

    /** Whether something written in JSON needs nothing that is not there. */
    public static boolean plays(String json) {
        return here || !USES.matcher(json).find();
    }
}
