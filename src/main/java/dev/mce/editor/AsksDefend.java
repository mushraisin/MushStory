package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/** Something is kept whole while enemies come in waves (D270): what, how strong, from where, who comes. */
final class AsksDefend extends Asks {
    private static final int GUARD = 0xFF7FE0A0, FROM = 0xFFFF6A50;
    private static final int MOST_WAVES = 30, MOST_FOES = 5;
    private static final int[] HEALTH = {250, 100, 50};
    private static final String[] NAMES = {"easy", "usual", "hard"};

    private int wave, foe;

    AsksDefend(AskScreen on) {
        super(on);
        ask("guard", Icon.NPC, GREEN)
                .says(() -> o().has("npc") ? called("npc", "npc") : say(o().has("at") ? "guard.place" : "guard.nobody"))
                .who(() -> text("npc", ""))
                .lacks(() -> o().has("npc") && !session.known.has("npc", text("npc", "")))
                .focus(this::all)
                .marks(this::place)
                .lines(this::ways)
                .puts(a -> {
                    if (o().has("npc")) on.stand(text("npc", ""), a.at());
                    else {
                        remember();
                        o().add("at", local(a.at()));
                        on.changed();
                    }
                })
                .fields("title")
                .card(this::guard);
        ask("whole", Icon.LOCK, GOLD)
                .says(() -> o().has("npc") || o().has("at") ? say("health") + ": " + n(num("health", 100)) + "\n" + say("mends.has", n(num("mends", 0))) : say("whole.nobody"))
                .focus(this::all)
                .lines(this::ways)
                .card(this::whole);
        ask("ways", Icon.ARROW, RED)
                .says(() -> way("from").isEmpty() ? say("ways.free") : say("round.points", way("from").size()))
                .focus(this::all)
                .lines(this::ways)
                .marks(() -> points("from", 0, FROM))
                .puts(a -> point("from", a.at()))
                .card(c -> {
                    c.line(say("ways.about"));
                    if (!way("from").isEmpty()) c.button(Icon.CROSS, say("ways.free"), () -> {
                        remember();
                        o().remove("from");
                        on.changed();
                    });
                });
        ask("waves", Icon.WAVE, TEAL)
                .says(this::waves)
                .thing(() -> list("waves").isEmpty() ? ItemStack.EMPTY : QuestPlan.egg(Suggest.text(foes(list("waves").get(0)).get(0), "entity")))
                .lacks(() -> list("waves").isEmpty())
                .focus(this::all)
                .lines(this::ways)
                .card(this::come);
        ends("held", "then", Icon.STAR, BLUE);
        ends("fell", "lost", Icon.LOOP, VIOLET);
    }

    // --- where ---

    /** What is guarded, or the author themselves. */
    private Vec3 middle() {
        if (o().has("npc")) return person(text("npc", ""), 0, "").at();
        Vec3 at = o().has("at") ? world(o().getAsJsonArray("at")) : null;
        return at != null ? at : frame().map(f -> new Vec3(f.x(), f.y(), f.z())).orElseGet(() -> Minecraft.getInstance().player.position());
    }

    private Focus all() {
        Vec3 at = middle();
        if (at == null) return Focus.HERE;
        List<Vec3> all = new ArrayList<>(way("from"));
        if (all.isEmpty()) for (int i = -1; i < 2; i += 2) all.add(at.add(8 * i, 0, 8 * i));
        all.add(at);
        return over(all, o().has("npc") ? person(text("npc", ""), 0, "").bodies() : List.of());
    }

    private void ways(SpotLines l) {
        Vec3 at = middle();
        if (at == null) return;
        l.ring(at, 1.6, GUARD);
        if (way("from").isEmpty()) l.ring(at, 16, FROM);
        for (Vec3 from : way("from")) {
            l.ring(from, 1.5, FROM);
            l.way(List.of(from, at), 0, FROM);
        }
    }

    private List<Ask.Mark> place() {
        Vec3 at = o().has("npc") || !o().has("at") ? null : world(o().getAsJsonArray("at"));
        return at == null ? List.of() : List.of(new Ask.Mark(at, say("guard.place"), GUARD, to -> o().add("at", local(to)), null, null));
    }

    // --- the cards ---

    private void guard(Card c) {
        boolean npc = o().has("npc"), place = !npc && o().has("at");
        c.tile(Icon.NPC, say("guard.npc"), npc, () -> {
            remember();
            o().addProperty("npc", session.known.of("npc").stream().map(Suggest.Option::value).findFirst().orElse(""));
            o().remove("at");
            on.changed();
        });
        c.tile(Icon.REACH, say("guard.place"), place, () -> {
            remember();
            o().remove("npc");
            if (!o().has("at")) o().add("at", local(Plan.before()));
            on.changed();
        });
        c.tile(Icon.EASE, say("guard.nobody"), !npc && !place, () -> {
            remember();
            o().remove("npc");
            o().remove("at");
            on.changed();
        });
        if (npc) pick(c, say("npc"), "npc", "npc");
        c.line(say(npc ? "guard.npc.about" : place ? "guard.place.about" : "guard.nobody.about"));
    }

    private void whole(Card c) {
        if (o().has("npc") || o().has("at")) {
            for (int i = 0; i < 3; i++) {
                int v = HEALTH[i];
                c.tile(i == 0 ? Icon.EASE : i == 1 ? Icon.LOCK : Icon.ALERT, say(NAMES[i]), num("health", 100) == v, () -> put("health", new JsonPrimitive(v)));
            }
            slide(c, say("health"), "health", 100, 10, 500, 10, AsksDefend::n);
            slide(c, say("mends"), "mends", 0, 0, 100, 5, v -> n(v) + "%");
            c.line(say("whole.about", n(Math.ceil(num("health", 100) / 3))));
        }
        boolean grows = is("grows", true);
        c.button(grows ? Icon.CHECK : Icon.CROSS, say(grows ? "grows.yes" : "grows.no"), () -> turn("grows", true));
    }

    private static List<JsonObject> foes(JsonObject wave) {
        List<JsonObject> out = new ArrayList<>();
        if (wave.get("foes") instanceof JsonArray a) a.forEach(x -> out.add(x.getAsJsonObject()));
        return out;
    }

    private static int count(JsonObject foe) {
        return foe.has("count") ? foe.get("count").getAsInt() : 3;
    }

    private String waves() {
        List<String> out = new ArrayList<>();
        for (JsonObject w : list("waves")) out.add(String.join(", ", foes(w).stream().map(f -> name(f) + " " + count(f)).toList()));
        return String.join("\n", out);
    }

    private void come(Card c) {
        List<JsonObject> all = list("waves");
        wave = Math.clamp(wave, 0, Math.max(0, all.size() - 1));
        // not more than fit: the rest by going along
        int first = Math.clamp(wave - 1, 0, Math.max(0, all.size() - 5));
        for (int i = first; i < Math.min(all.size(), first + 5); i++) {
            int n = i;
            c.tile(Icon.WAVE, say("wave", i + 1), i == wave, () -> {
                wave = n;
                on.changed();
            });
        }
        if (all.size() < MOST_WAVES) c.tile(Icon.PLUS, say("wave.more"), false, () -> more(all));
        if (all.isEmpty()) return;
        JsonObject w = all.get(wave);
        List<JsonObject> foes = foes(w);
        foe = Math.clamp(foe, 0, Math.max(0, foes.size() - 1));
        c.line(say("foes"));
        for (int i = 0; i < foes.size(); i++) {
            int n = i;
            c.tile(Icon.SPAWN, name(foes.get(i)) + " " + count(foes.get(i)), i == foe, () -> {
                foe = n;
                on.changed();
            });
        }
        if (foes.size() < MOST_FOES) c.tile(Icon.PLUS, say("foe.more"), false, () -> another(w, foes));
        if (!foes.isEmpty()) {
            JsonObject f = foes.get(foe);
            String at = path + ".waves[" + wave + "].foes[" + foe + "]";
            c.choice(say("foe.who"), name(f), () -> on.pick(Form.row(tree, at + ".entity")));
            c.slider(say("count"), n(count(f)), (count(f) - 1) / 23.0, part -> {
                f.addProperty("count", (int) Math.round(1 + part * 23));
                tree.dirty = true;
                on.changed();
            });
            if (foes.size() > 1) c.button(Icon.CROSS, say("foe.less", name(f)), () -> {
                remember();
                w.getAsJsonArray("foes").remove(foe);
                on.changed();
            });
        }
        double quiet = w.has("wait") ? w.get("wait").getAsDouble() : 160;
        c.slider(say("quiet"), say("sec", n(quiet / 20)), quiet / 1200, part -> {
            w.addProperty("wait", (int) Math.round(part * 60) * 20);
            tree.dirty = true;
            on.changed();
        });
        if (all.size() > 1) c.button(Icon.TRASH, say("wave.less"), () -> {
            remember();
            o().getAsJsonArray("waves").remove(wave);
            on.changed();
        });
    }

    private void another(JsonObject w, List<JsonObject> foes) {
        remember();
        JsonObject f = new JsonObject();
        f.addProperty("entity", foes.stream().anyMatch(x -> Suggest.text(x, "entity").endsWith(":skeleton")) ? "minecraft:spider" : "minecraft:skeleton");
        f.addProperty("count", 2);
        w.getAsJsonArray("foes").add(f);
        foe = foes.size();
        on.changed();
    }

    private String name(JsonObject foe) {
        return on.form.values.name("entity", Suggest.text(foe, "entity"));
    }

    /** The next one is the last once more, a little stronger. */
    private void more(List<JsonObject> all) {
        remember();
        if (!(o().get("waves") instanceof JsonArray)) o().add("waves", new JsonArray());
        JsonObject next = all.isEmpty() ? null : all.get(all.size() - 1).deepCopy();
        if (next == null) {
            next = new JsonObject();
            JsonArray foes = new JsonArray();
            JsonObject f = new JsonObject();
            f.addProperty("entity", "minecraft:zombie");
            f.addProperty("count", 3);
            foes.add(f);
            next.add("foes", foes);
        } else {
            next.remove("do");
            JsonObject f = foes(next).get(0);
            f.addProperty("count", Math.min(24, count(f) + 2));
        }
        o().getAsJsonArray("waves").add(next);
        wave = all.size();
        on.changed();
    }
}
