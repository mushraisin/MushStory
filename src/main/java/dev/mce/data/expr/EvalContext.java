package dev.mce.data.expr;

import dev.mce.data.model.Target;
import dev.mce.data.model.Together;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Read-only view of the world an expression is evaluated against. Runtime supplies an
 * implementation bound to a player (or none, for global triggers); tests supply fakes.
 * Implementations must not mutate anything: evaluation is side-effect free.
 */
public interface EvalContext {
    /** Current value, or the declared default; {@code null} only for undeclared ids. */
    Value variable(ResourceLocation id);

    boolean hasItem(ResourceLocation item, int count, boolean tag);

    /** One of not_started, active, completed, failed. */
    String questState(ResourceLocation quest);

    boolean objectiveDone(ResourceLocation quest, String objective);

    double distanceTo(Target target);

    int playerCount(double range);

    /** Whether the player learned this NPC's name (DECISIONS D10). */
    boolean knows(ResourceLocation npc);

    /** Whether the player found this note (D42). */
    boolean hasNote(ResourceLocation note);

    /** Whether the player reached this chapter or found this ending (D54). */
    boolean reached(ResourceLocation id);

    /** Whether this character, or anybody near, has spotted the player (D31). */
    boolean seen(Optional<ResourceLocation> npc);

    /** Whether the player carries, leads or hugs this character now (D30). */
    boolean hasClue(String clue);

    /** The hour of the clock where the player is, 0 to 24 (D88). */
    double hour();

    /** Whom the player plays: an id, or "me" (D91). */
    String hero();

    /** How often the time has gone back for the player (D88). */
    int loops();

    /** @see Expr.Level */
    int level(String of, String what);

    /** @see Expr.Now */
    default boolean now(String of, String what) {
        return false;
    }

    /** @see Expr.Who */
    default boolean who(Expr.Who w) {
        return false;
    }

    /** @see Expr.There */
    default boolean there(Expr.There t) {
        return false;
    }

    boolean together(Optional<ResourceLocation> npc, Optional<Together> how);

    /** Reports a recoverable runtime problem; implementations log each code once. */
    void warnOnce(String code, String detail);
}
