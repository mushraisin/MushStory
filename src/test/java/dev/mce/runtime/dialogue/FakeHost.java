package dev.mce.runtime.dialogue;

import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Value;
import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Target;
import dev.mce.runtime.variables.VariableStore;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;

/** Records what the runner shows; variables go to a real {@link VariableStore}. */
final class FakeHost implements DialogueHost {
    final UUID player = UUID.randomUUID();
    final VariableStore store;
    final List<String> shown = new ArrayList<>();
    final List<String> warnings = new ArrayList<>();
    final Set<String> picked = new HashSet<>();
    final Set<ResourceLocation> known = new HashSet<>();
    List<Offer> offers = List.of();
    Optional<ResourceLocation> ending;
    boolean closed;

    FakeHost(StoryRegistry registry) {
        store = new VariableStore(() -> registry);
    }

    @Override
    public void showLine(int token, DialogueNode.Line line) {
        shown.add("line:" + line.id());
    }

    @Override
    public void showChoice(int token, DialogueNode.Choice choice, List<Offer> offers) {
        this.offers = offers;
        shown.add("choice:" + choice.id());
    }

    @Override
    public void close(int token, Optional<ResourceLocation> ending) {
        closed = true;
        this.ending = ending;
    }

    @Override
    public void setVariable(ResourceLocation var, Enums.SetOp op, Value value) {
        store.apply(var, player, op, value);
    }

    @Override
    public void give(ResourceLocation item, int count, boolean take) {}

    @Override
    public void quest(ResourceLocation quest, Enums.QuestOp op, Optional<String> objective) {}

    boolean left;

    @Override
    public boolean left(Optional<ResourceLocation> npc) {
        return left;
    }

    boolean scenesStart = true;
    boolean suspended;

    @Override
    public boolean playScene(ResourceLocation scene) {
        shown.add("scene:" + scene);
        return scenesStart;
    }

    @Override
    public boolean lead(DialogueNode.Lead lead) {
        shown.add("lead:" + lead.npc());
        return scenesStart;
    }

    @Override
    public void suspend(int token) {
        suspended = true;
    }

    int said, acted, mimes;

    @Override
    public void said() {
        said++;
    }

    @Override
    public void acted(int count) {
        acted = count;
    }

    @Override
    public void mime(int token, DialogueNode.Mime m) {
        shown.add("act:" + m.id());
    }

    @Override
    public int mimes() {
        return mimes-- > 0 ? 1 : 0;
    }

    @Override
    public void remind(Optional<ResourceLocation> npc, String text) {
        shown.add("remind:" + text);
    }

    @Override
    public void openDialogue(ResourceLocation dialogue) {}

    @Override
    public void checkpoint(String name) {}

    @Override
    public void reveal(ResourceLocation npc) {
        known.add(npc);
    }

    @Override
    public boolean seen(java.util.Optional<ResourceLocation> npc) {
        return false;
    }

    @Override
    public boolean together(
            java.util.Optional<ResourceLocation> npc, java.util.Optional<dev.mce.data.model.Together> how) {
        return false;
    }

    @Override
    public boolean knows(ResourceLocation npc) {
        return known.contains(npc);
    }

    @Override
    public void cosmetic(DialogueNode node) {}

    @Override
    public int animate(DialogueNode.Animation a) {
        return 30;
    }

    @Override
    public boolean picked(String onceKey) {
        return picked.contains(onceKey);
    }

    @Override
    public void markPicked(String onceKey) {
        picked.add(onceKey);
    }

    @Override
    public Value variable(ResourceLocation id) {
        return store.get(id, player).orElse(null);
    }

    @Override
    public boolean hasItem(ResourceLocation item, int count, boolean tag) {
        return false;
    }

    @Override
    public String questState(ResourceLocation quest) {
        return "not_started";
    }

    @Override
    public boolean objectiveDone(ResourceLocation quest, String objective) {
        return false;
    }

    @Override
    public double distanceTo(Target target) {
        return 0;
    }

    @Override
    public boolean reached(ResourceLocation id) {
        return id.getPath().equals("found");
    }

    @Override
    public boolean hasNote(ResourceLocation note) {
        return note.getPath().equals("found");
    }

    @Override
    public int playerCount(double range) {
        return 1;
    }

    @Override
    public void warnOnce(String code, String detail) {
        warnings.add(code);
    }

    @Override
    public double hour() {
        return 12;
    }

    @Override
    public String hero() {
        return "me";
    }

    @Override
    public int level(String of, String what) {
        return 0;
    }

    @Override
    public int loops() {
        return 0;
    }

    @Override
    public boolean hasClue(String clue) {
        return false;
    }
}
