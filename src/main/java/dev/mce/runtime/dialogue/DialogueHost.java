package dev.mce.runtime.dialogue;

import dev.mce.runtime.story.Steps;
import dev.mce.data.expr.EvalContext;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Action;
import dev.mce.data.model.ChoiceOption;
import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.Enums;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Everything a {@link DialogueRunner} needs from the outside: presentation to one player and the
 * side effects of nodes. The server binds it to a player; tests use a fake.
 */
public interface DialogueHost extends EvalContext {
    /** An option as shown to the player; {@code index} is the position in the node's list. */
    record Offer(int index, ChoiceOption option, boolean enabled) {}

    void showLine(int token, DialogueNode.Line line);

    /** So many remarks of the line have come (D147). */
    default void acted(int count) {}

    /** The line is over: what was to be done in it is done now. */
    default void said() {}

    /** Whether somebody the last line sent out is still on the way (D229). */
    default boolean going() {
        return false;
    }

    /** A node without words begins; {@link #mimes} goes on with it. */
    default void mime(int token, DialogueNode.Mime m) {}

    /** @return ticks until it is worth asking again, 0 when all is done */
    default int mimes() {
        return 0;
    }

    /** Somebody reminds the player of what the talk waits for (D148). */
    default void remind(Optional<ResourceLocation> npc, String text) {}

    /** They were with this one in the talk and have gone away since: nothing is said to them from there. */
    default boolean left(Optional<ResourceLocation> npc) {
        return false;
    }

    void showChoice(int token, DialogueNode.Choice choice, List<Offer> offers);

    /** The dialogue is over (end node, abort or error); the UI must close. */
    void close(int token, Optional<ResourceLocation> ending);

    void setVariable(ResourceLocation var, Enums.SetOp op, Value value);

    void give(ResourceLocation item, int count, boolean take);

    void quest(ResourceLocation quest, Enums.QuestOp op, Optional<String> objective);

    /** Starts a scene for this player; false if it could not start (unknown, already watching). */
    boolean playScene(ResourceLocation scene);

    /** Starts an NPC lead (D12); false if the NPC is not near the player. */
    boolean lead(DialogueNode.Lead lead);

    /** Hides the dialogue UI while the dialogue waits for something else (a scene). */
    void suspend(int token);

    /** Queues another dialogue to start after this one closes. */
    void openDialogue(ResourceLocation dialogue);

    void checkpoint(String name);

    /** Introduces an NPC to the player (its real name is shown from now on). */
    void reveal(ResourceLocation npc);

    /** Holds hands, carries, hugs and so on (D30). */
    default void together(dev.mce.data.model.Action.Pair what) {}

    /** Puts the player somewhere else: in the space of an anchor, or as an offset from where they stand. */
    default void teleport(
            dev.mce.data.model.V3 pos,
            java.util.Optional<dev.mce.data.model.V3> rot,
            java.util.Optional<String> anchor) {}

    /** Notes, titles, locks, doors and so on (D42). */
    default void run(dev.mce.data.model.Action.Kit what) {}

    /** Shows a short story text to the player (banner). */
    default void message(String textKey) {}

    /** Camera, sound, animation, spawn, despawn, teleport: presentation-only nodes. */
    void cosmetic(DialogueNode node);

    /** Starts an animation and says how many ticks it lasts; 0 when nobody can tell. */
    int animate(DialogueNode.Animation a);

    /** Whether a {@code once} option was already picked by this player. */
    boolean picked(String onceKey);

    void markPicked(String onceKey);

    /** The player is on the way through the dark to somewhere else (D169); the talk goes on there. */
    /** Begins something the player has to get through (D215). */
    default void step(DialogueNode.Do d) {
        apply(who() == null ? d.actions() : Steps.begin(who(), hashCode() + d.id(), d.actions()), d.id());
    }

    /** The player is through with it; what was lost begins anew. */
    default boolean stepped(DialogueNode.Do d) {
        if (who() == null) return true;
        if (Steps.lost(who(), hashCode() + d.id())) step(d);
        return Steps.over(who(), hashCode() + d.id(), d.actions());
    }

    /** Whose it is; null: nobody's, nothing is waited for. */
    default java.util.UUID who() {
        return null;
    }

    default boolean travels() {
        return false;
    }

    /** The player gives this answer; the words are a text key. */
    default void chose(String words) {}

    /** @param at which node or answer of the talk they belong to */
    default void apply(List<Action> all, String at) {
        all.forEach(this::apply);
    }

    /** One consequence of an answer or of a node. */
    default void apply(Action a) {
        switch (a) {
            case Action.SetVar s -> setVariable(s.var(), s.op(), Evaluator.eval(s.value(), this));
            case Action.Give g -> give(g.item(), g.count(), g.take());
            case Action.Quest q -> quest(q.quest(), q.action(), q.objective());
            case Action.PlayScene s -> playScene(s.scene());
            case Action.OpenDialogue d -> openDialogue(d.dialogue());
            case Action.Reveal r -> reveal(r.npc());
            case Action.Pair p -> together(p);
            case Action.Teleport t -> teleport(t.pos(), t.rot(), t.anchor());
            case Action.Kit k -> run(k);
            case Action.Message m -> message(m.text());
        }
    }
}
