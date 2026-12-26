package dev.mce.data.expr;

import dev.mce.data.model.Target;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** In-memory {@link EvalContext} for expression tests. */
final class FakeContext implements EvalContext {
    final Map<ResourceLocation, Value> vars = new HashMap<>();
    final Map<ResourceLocation, Integer> items = new HashMap<>();
    final Map<ResourceLocation, String> quests = new HashMap<>();
    final List<String> warnings = new ArrayList<>();
    double distance = 5.0;
    int players = 3;

    FakeContext var(String id, Value v) {
        vars.put(ResourceLocation.parse(id), v);
        return this;
    }

    @Override
    public Value variable(ResourceLocation id) {
        return vars.get(id);
    }

    @Override
    public boolean hasItem(ResourceLocation item, int count, boolean tag) {
        return items.getOrDefault(item, 0) >= count;
    }

    @Override
    public String questState(ResourceLocation quest) {
        return quests.getOrDefault(quest, "not_started");
    }

    @Override
    public boolean objectiveDone(ResourceLocation quest, String objective) {
        return objective.equals("done");
    }

    @Override
    public double distanceTo(Target target) {
        return distance;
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
        return players;
    }

    @Override
    public boolean knows(ResourceLocation npc) {
        return npc.getPath().equals("friend");
    }

    @Override
    public boolean seen(java.util.Optional<ResourceLocation> npc) {
        return npc.isEmpty();
    }

    @Override
    public boolean together(
            java.util.Optional<ResourceLocation> npc, java.util.Optional<dev.mce.data.model.Together> how) {
        return npc.isPresent() && npc.get().getPath().equals("friend");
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
