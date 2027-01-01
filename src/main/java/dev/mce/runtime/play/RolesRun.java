package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Hero;
import dev.mce.data.model.RealmDef.State;
import dev.mce.data.model.RoleDef;
import dev.mce.data.model.Roles;
import dev.mce.runtime.story.Actions;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** The window of characters (D257): who is there, what they can learn, their quests and their talks. */
public final class RolesRun extends OwnRun<Roles.Look> {
    private boolean over;

    RolesRun(Roles.Look what) {
        super(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (!where.equals("roles") && busy(p) && first) return false; // after the talk
        JsonArray list = new JsonArray();
        for (RoleBook.Seen s : RoleBook.all(p, what.only())) list.add(one(p, s));
        o.add("list", list);
        o.addProperty("open", first);
        what.at().ifPresent(a -> o.addProperty("at", a.toString()));
        return true;
    }

    private static JsonObject one(ServerPlayer p, RoleBook.Seen s) {
        RoleDef d = s.now();
        JsonObject e = new JsonObject();
        e.addProperty("id", s.id().toString());
        e.addProperty("hero", d.hero());
        d.name().or(() -> named(d.hero())).ifPresent(x -> e.addProperty("name", x));
        d.about().ifPresent(x -> e.addProperty("about", x));
        d.shut().ifPresent(x -> e.addProperty("shut", x));
        d.color().ifPresent(x -> e.addProperty("color", x));
        e.addProperty("room", d.room().id);
        e.addProperty("state", s.state().id);
        d.body().doing().ifPresent(x -> e.addProperty("doing", x.toString()));
        boolean now = RoleBook.who(p).equals(d.hero());
        e.addProperty("now", now);
        if (s.state() != State.OPEN) return e;
        e.addProperty("plays", d.plays() && !now);
        e.addProperty("price", RoleBook.price(d).id);
        e.addProperty("has", RoleBook.has(p, s.id(), d));
        JsonArray steps = new JsonArray(), tasks = new JsonArray(), talks = new JsonArray();
        RoleRun run = RoleBook.run(p.getUUID(), s.id());
        for (RoleDef.Step x : d.steps()) steps.add(step(p, s.id(), d, x, run == null ? 0 : run.learned(x.id())));
        for (RoleDef.Task x : d.tasks()) task(p, x).ifPresent(tasks::add);
        for (int i = 0; i < d.talks().size(); i++) {
            RoleDef.Talk x = d.talks().get(i);
            boolean heard = RoleBook.heard(p, x);
            if (!heard && x.require().filter(r -> !RoleBook.holds(p, r)).isPresent()) continue;
            JsonObject t = new JsonObject();
            t.addProperty("at", i);
            t.addProperty("name", x.name());
            x.with().ifPresent(w -> {
                t.addProperty("with", w.toString());
                named(w.toString()).ifPresent(n -> t.addProperty("called", n));
            });
            t.addProperty("points", x.points());
            t.addProperty("heard", heard);
            t.addProperty("may", !heard || x.again());
            talks.add(t);
        }
        e.add("steps", steps);
        e.add("tasks", tasks);
        e.add("talks", talks);
        return e;
    }

    private static Optional<String> named(String hero) {
        return hero.equals(Hero.ME) ? Optional.empty() : MceServices.get().npcs().name(ResourceLocation.parse(hero));
    }

    private static JsonObject step(ServerPlayer p, ResourceLocation id, RoleDef d, RoleDef.Step x, int has) {
        JsonObject t = new JsonObject();
        t.addProperty("id", x.id());
        t.addProperty("name", x.name());
        x.about().ifPresent(a -> t.addProperty("about", a));
        t.addProperty("item", x.item().toString());
        t.addProperty("cost", RoleBook.cost(x, has));
        t.addProperty("has", has);
        t.addProperty("times", x.times());
        t.addProperty("may", RoleBook.may(p, id, d, x));
        JsonArray needs = new JsonArray(), gives = new JsonArray();
        x.needs().forEach(needs::add);
        for (RoleDef.Gives g : x.gives()) {
            JsonObject one = new JsonObject();
            one.addProperty("what", g.what());
            one.addProperty("much", g.much());
            gives.add(one);
        }
        t.add("needs", needs);
        t.add("gives", gives);
        return t;
    }

    private static Optional<JsonObject> task(ServerPlayer p, RoleDef.Task x) {
        var quest = MceServices.get().stories().current().quests().get(x.quest());
        String state = MceServices.get().quests().state(p.getUUID(), x.quest());
        if (quest == null || fresh(state) && x.require().filter(r -> !RoleBook.holds(p, r)).isPresent()) return Optional.empty();
        JsonObject t = new JsonObject();
        t.addProperty("quest", x.quest().toString());
        t.addProperty("name", quest.title());
        quest.description().ifPresent(a -> t.addProperty("about", a));
        t.addProperty("state", fresh(state) ? "new" : state);
        t.addProperty("points", x.points());
        return Optional.of(t);
    }

    private static boolean fresh(String state) {
        return !state.matches("active|completed|failed");
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (o.has("close")) {
            over = true;
            return;
        }
        ResourceLocation id = ResourceLocation.parse(o.get("role").getAsString());
        if (!what.only().isEmpty() && !what.only().contains(id)) return;
        RoleBook.of(p, id).filter(s -> s.state() == State.OPEN).ifPresent(s -> does(p, s, o));
    }

    private void does(ServerPlayer p, RoleBook.Seen s, JsonObject o) {
        RoleDef d = s.now();
        if (o.has("learn")) {
            learn(p, s.id(), d, o.get("learn").getAsString());
            told = null;
        } else if (o.has("play")) {
            if (d.plays()) goes(p, d, List.of());
        } else if (o.has("quest")) {
            ResourceLocation quest = ResourceLocation.parse(o.get("quest").getAsString());
            if (d.tasks().stream().filter(t -> t.quest().equals(quest)).findFirst().flatMap(t -> task(p, t))
                    .filter(t -> t.get("state").getAsString().equals("new")).isPresent())
                goes(p, d, List.of(new Action.Quest(quest, Enums.QuestOp.START, Optional.empty())));
        } else if (o.has("talk")) {
            RoleDef.Talk t = d.talks().get(o.get("talk").getAsInt());
            boolean heard = RoleBook.heard(p, t);
            if (heard ? t.again() : t.require().filter(r -> !RoleBook.holds(p, r)).isEmpty())
                goes(p, d, List.of(new Action.OpenDialogue(t.dialogue())));
        }
    }

    /** The window closes; the player is this character first, where that is allowed. */
    private void goes(ServerPlayer p, RoleDef d, List<Action> then) {
        over = true;
        if (d.plays()) RoleRun.play(p, d, then);
        else Actions.run(p, then, "role " + d.hero());
    }

    private static void learn(ServerPlayer p, ResourceLocation id, RoleDef d, String which) {
        var step = d.steps().stream().filter(x -> x.id().equals(which)).findFirst();
        if (step.isEmpty() || !RoleBook.may(p, id, d, step.get()).equals("can")) return;
        RoleRun r = RoleBook.made(p, id);
        int cost = RoleBook.cost(step.get(), r.learned(which));
        switch (RoleBook.price(d)) {
            case FRAGMENTS -> Fragments.take(p, cost);
            case LEVELS -> p.giveExperienceLevels(-cost);
            case POINTS -> {}
        }
        r.learn(p, step.get(), cost);
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        return !over;
    }

    @Override
    protected void load(JsonObject o) {
        over = true; // the window is gone with the game
    }

    @Override
    protected void gone() {
        over = true;
    }
}
