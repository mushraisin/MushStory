package dev.mce.runtime.authoring;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Camp;
import dev.mce.data.model.Enums;
import dev.mce.data.model.VariableDecl;
import dev.mce.runtime.command.ResetCommand;
import dev.mce.runtime.npc.NpcNow;
import dev.mce.runtime.play.BondRun;
import dev.mce.runtime.story.Actions;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** How far a story is for one player: the author looks at it and changes it to try any part of the story (D180). */
public final class StoryState {
    private StoryState() {}

    /** @param how empty to look only, else what is changed: {@code var}, {@code bond}, {@code folk}, {@code quest}, {@code event}, {@code people}, {@code reset}, {@code back} to a moment */
    public static JsonObject answer(ServerPlayer p, String how, String what) {
        int at = what.indexOf('=');
        String id = at < 0 ? what : what.substring(0, at);
        if (!how.isEmpty()) change(p, how, id, at < 0 ? "" : what.substring(at + 1));
        return of(p, id.contains(":") ? id.substring(0, id.indexOf(':')) : id);
    }

    private static void change(ServerPlayer p, String how, String what, String to) {
        MceServices mce = MceServices.get();
        if (how.equals("back")) {
            mce.scenes().rewind.go(p, Integer.parseInt(what));
            return;
        }
        if (how.equals("reset")) {
            if (!ResetCommand.begin(p, what)) ResetCommand.reset(p, what);
            return;
        }
        ResourceLocation id = ResourceLocation.parse(what);
        switch (how) {
            case "var" ->
                mce.stories().current().variable(id).flatMap(d -> value(d, to)).ifPresent(v -> mce.variables()
                        .set(id, p.getUUID(), v));
            case "bond" ->
                Actions.run(p, List.of(new Camp.Bond(id, 0, Optional.of(Double.parseDouble(to)), true, Optional.empty())), id.getNamespace() + ":state");
            case "folk" -> mce.progress().folks().run(p, new dev.mce.data.model.Standing(id, 0, Optional.of(Double.parseDouble(to)), true, false, Optional.empty()));
            case "quest" -> {
                mce.quests().reset(p, id);
                if (!to.equals("not_started")) mce.quests().start(p, id);
                if (to.equals("completed")) mce.quests().apply(p, id, Enums.QuestOp.COMPLETE, Optional.empty());
                if (to.equals("failed")) mce.quests().apply(p, id, Enums.QuestOp.FAIL, Optional.empty());
            }
            case "people" -> NpcNow.meet(p, id, to.equals("here"));
            case "event" -> mce.triggers().mark(p, id, Boolean.parseBoolean(to));
            default -> {}
        }
    }

    /** What was written as a value of this type; nothing when it can be none. */
    static Optional<Value> value(VariableDecl d, String to) {
        try {
            return Optional.of(
                    switch (d.type()) {
                        case BOOL -> Value.of(Boolean.parseBoolean(to));
                        case INT -> new Value.Int(Long.parseLong(to.strip()));
                        case FLOAT -> new Value.Flt(Double.parseDouble(to.strip().replace(',', '.')));
                        default -> new Value.Str(to);
                    });
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static JsonObject of(ServerPlayer p, String story) {
        MceServices mce = MceServices.get();
        StoryRegistry r = mce.stories().current();
        UUID who = p.getUUID();
        JsonObject out = new JsonObject();
        out.addProperty("story", story);
        JsonArray vars = new JsonArray(), bonds = new JsonArray(), quests = new JsonArray(), events = new JsonArray();
        for (ResourceLocation id : own(r.variables().keySet(), story)) {
            VariableDecl d = r.variables().get(id);
            if (d.scope() == VariableDecl.Scope.QUEST) continue;
            JsonObject o = row(id, mce.variables().get(id, who).map(StoryState::words).orElse(""));
            o.addProperty("type", d.type().id);
            JsonArray all = new JsonArray();
            d.values().forEach(all::add);
            if (!all.isEmpty()) o.add("all", all);
            vars.add(o);
        }
        JsonArray people = new JsonArray();
        for (ResourceLocation id : own(r.npcs().keySet(), story)) people.add(NpcNow.of(p, id));
        for (ResourceLocation id : own(r.npcs().keySet(), story))
            bonds.add(row(id, Long.toString(Math.round(BondRun.of(who, id)))));
        for (ResourceLocation id : own(r.quests().keySet(), story))
            quests.add(row(id, mce.quests().state(who, id)));
        for (ResourceLocation id : own(r.triggers().keySet(), story)) {
            JsonObject o = row(id, Boolean.toString(mce.triggers().happened(p, id)));
            mce.triggers().why(p, id).entrySet().forEach(e -> o.add(e.getKey(), e.getValue()));
            events.add(o);
        }
        out.add("back", back(mce.scenes().rewind.list(p), story));
        out.add("people", people);
        out.add("var", vars);
        out.add("bond", bonds);
        JsonArray folks = new JsonArray();
        for (ResourceLocation id : own(r.folks().keySet(), story)) folks.add(row(id, Long.toString(Math.round(mce.progress().folks().much(who, id)))));
        out.add("folk", folks);
        out.add("quest", quests);
        out.add("event", events);
        return out;
    }

    private static JsonArray back(JsonArray all, String story) {
        JsonArray out = new JsonArray();
        for (var e : all) if (e.getAsJsonObject().get("id").getAsString().startsWith(story + ":")) out.add(e);
        return out;
    }

    private static String words(Value v) {
        return switch (v) {
            case Value.Bool b -> Boolean.toString(b.value());
            case Value.Int i -> Long.toString(i.value());
            case Value.Flt f -> Double.toString(f.value());
            case Value.Str s -> s.value();
        };
    }

    private static JsonObject row(ResourceLocation id, String now) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id.toString());
        o.addProperty("now", now);
        return o;
    }

    private static Set<ResourceLocation> own(Set<ResourceLocation> all, String story) {
        Set<ResourceLocation> out = new TreeSet<>();
        for (ResourceLocation id : all) if (id.getNamespace().equals(story)) out.add(id);
        return out;
    }
}
