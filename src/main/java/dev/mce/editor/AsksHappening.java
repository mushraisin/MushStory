package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** A large event (D277): where, when, its stages and what the players do in each of them. */
final class AsksHappening extends Asks {
    private static final int AREA = 0xFF7FC8FF, MOST = 30;
    private static final String BLOCK = "minecraft:shroomlight";
    /** What is mostly done together, with its picture. */
    private static final String[][] GOALS = {
        {"kill", "KILL"}, {"mine", "BREAK"}, {"get", "COLLECT"}, {"craft", "SET"}, {"build", "PUT"}, {"target", "MARK"}, {"signal", "SPARK"}
    };
    private static final int[] STARTS = {0, 60, 300, 600}, TIMES = {0, 30, 60, 180};

    private int stage;

    AsksHappening(AskScreen on) {
        super(on);
        ask("area", Icon.REACH, GREEN)
                .says(() -> say("area.reach", n(num("reach", 80))) + "\n" + say(is("joins", true) ? "area.joins" : "area.closed"))
                .focus(this::all)
                .lines(l -> ring(l, true))
                .marks(this::place)
                .puts(a -> {
                    remember();
                    o().add("at", local(a.at()));
                    on.changed();
                })
                .fields("title")
                .card(c -> {
                    slide(c, say("area.far"), "reach", 80, 10, 300, 5, v -> n(v));
                    boolean joins = is("joins", true);
                    c.button(joins ? Icon.CHECK : Icon.CROSS, say("area.late"), () -> turn("joins", true));
                });
        ask("begin", Icon.WAIT, GOLD)
                .says(() -> (num("start", 0) == 0 ? say("begin.now") : time(num("start", 0))) + (clocked() ? "\n" + say("begin.seen") : ""))
                .thing(() -> clocked() ? new ItemStack(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(clock("block", BLOCK)))) : ItemStack.EMPTY)
                .focus(this::sky)
                .lines(l -> ring(l, false))
                .card(this::begin);
        ask("stages", Icon.SCENE, BLUE)
                .says(() -> say("happening.has", list("stages").size()) + (now() == null ? "" : "\n" + called(now())))
                .lacks(() -> list("stages").isEmpty())
                .focus(this::all)
                .lines(l -> ring(l, true))
                .root(this::at)
                .fields("text", "once", "do")
                .card(this::stages);
        ask("task", Icon.GOAL, RED)
                .says(() -> now() == null ? "" : task(now()))
                .thing(() -> now() != null && goal() != null ? picture(goal()) : ItemStack.EMPTY)
                .lacks(() -> goal() != null && Suggest.text(goal(), "does").equals("signal") && !goal().has("of"))
                .focus(this::all)
                .lines(l -> ring(l, true))
                .card(this::task);
        ask("until", Icon.WAIT, TEAL)
                .says(() -> now() == null ? "" : until(now()))
                .focus(this::all)
                .lines(l -> ring(l, true))
                .card(this::until);
        ends("over", "then", Icon.STAR, BLUE);
        ends("toolate", "lost", Icon.LOOP, VIOLET);
    }

    // --- where ---

    private Vec3 middle() {
        Vec3 at = o().has("at") ? world(o().getAsJsonArray("at")) : null;
        return at != null ? at : frame().map(f -> new Vec3(f.x(), f.y(), f.z())).orElseGet(() -> Minecraft.getInstance().player.position());
    }

    private Focus all() {
        Vec3 at = middle();
        double r = Math.min(40, num("reach", 80));
        return over(List.of(at.add(-r, 0, -r), at.add(r, 0, r)), List.of());
    }

    private Focus sky() {
        if (!o().has("clock")) return all();
        Vec3 at = middle();
        double high = clock("high", 5), top = clock("up", 6) + high;
        return over(List.of(at.add(-high * 2, 0, 0), at.add(high * 2, top, 0)), List.of());
    }

    private void ring(SpotLines l, boolean wide) {
        l.ring(middle(), 1.2, AREA);
        if (wide) l.ring(middle(), num("reach", 80), AREA);
    }

    private List<Ask.Mark> place() {
        if (!o().has("at")) return List.of();
        return List.of(new Ask.Mark(middle(), say("area"), AREA, to -> o().add("at", local(to)), null, null));
    }

    // --- when ---

    static String time(double seconds) {
        int s = (int) seconds;
        return s < 60 ? say("sec", s) : s % 60 == 0 ? say("min", s / 60) : String.format("%d:%02d", s / 60, s % 60);
    }

    private double clock(String field, double usual) {
        return o().get("clock") instanceof JsonObject c && c.has(field) ? c.get(field).getAsDouble() : usual;
    }

    private boolean clocked() {
        return o().has("clock") && num("start", 0) > 0;
    }

    private String clock(String field, String usual) {
        return o().get("clock") instanceof JsonObject c && c.has(field) ? c.get(field).getAsString() : usual;
    }

    private void begin(Card c) {
        double now = num("start", 0);
        for (int s : STARTS) c.tile(s == 0 ? Icon.PLAY : Icon.WAIT, s == 0 ? say("begin.now") : time(s), now == s, () -> put("start", new JsonPrimitive(s)));
        slide(c, say("begin.in"), "start", 0, 0, 1800, 5, AsksHappening::time);
        if (now == 0) return; // nothing is left to count
        boolean seen = o().has("clock");
        c.button(seen ? Icon.CHECK : Icon.CROSS, say("begin.sky"), () -> {
            remember();
            if (seen) o().remove("clock");
            else o().add("clock", new JsonObject());
            on.changed();
        });
        if (!seen) return;
        JsonObject k = o().getAsJsonObject("clock");
        c.choice(say("begin.block"), on.form.values.name("block", clock("block", BLOCK)), () -> {
            if (!k.has("block")) k.addProperty("block", BLOCK);
            on.pick(Form.row(tree, path + ".clock.block"));
        });
        c.slider(say("begin.high"), n(clock("high", 5)), (clock("high", 5) - 2) / 28, part -> set(k, "high", Math.round(2 + part * 28)));
        c.slider(say("begin.up"), n(clock("up", 6)), clock("up", 6) / 60, part -> set(k, "up", Math.round(part * 60)));
    }

    private void set(JsonObject of, String field, long v) {
        of.addProperty(field, v);
        tree.dirty = true;
        on.changed();
    }

    // --- the stages ---

    private JsonObject now() {
        List<JsonObject> all = list("stages");
        stage = Math.clamp(stage, 0, Math.max(0, all.size() - 1));
        return all.isEmpty() ? null : all.get(stage);
    }

    /** Where the chosen one is in the document. */
    private String at() {
        return now() == null ? path : path + ".stages[" + stage + "]";
    }

    private JsonObject goal() {
        return now() != null && now().get("goal") instanceof JsonObject g ? g : null;
    }

    private String called(JsonObject s) {
        if (s.has("text")) return tree.text.getOrDefault(Suggest.text(s, "text"), "...").replace("\n", " ");
        if (s.has("scene")) return on.form.values.name("scene", Suggest.text(s, "scene"));
        return task(s);
    }

    /** All of them as tiles; not more than fit, the rest by going along. */
    private void row(Card c) {
        List<JsonObject> all = list("stages");
        now();
        int first = Math.clamp(stage - 2, 0, Math.max(0, all.size() - 5));
        for (int i = first; i < Math.min(all.size(), first + 5); i++) {
            int n = i;
            c.tile(all.get(i).has("goal") ? Icon.GOAL : all.get(i).has("scene") ? Icon.SCENE : Icon.WAIT, say("stage", i + 1), i == stage, () -> {
                stage = n;
                on.changed();
            });
        }
    }

    private void stages(Card c) {
        List<JsonObject> all = list("stages");
        row(c);
        if (all.size() < MOST) c.tile(Icon.PLUS, say("stage.more"), false, this::more);
        JsonObject s = now();
        if (s == null) return;
        c.choice(say("stage.scene"), s.has("scene") ? on.form.values.name("scene", Suggest.text(s, "scene")) : say("none"), () -> {
            if (!s.has("scene")) {
                remember();
                s.addProperty("scene", "");
            }
            on.pick(Form.row(tree, at() + ".scene"));
        });
        if (s.has("scene")) c.button(Icon.CROSS, say("stage.still"), () -> change(x -> x.remove("scene")));
        c.button(Icon.PLAY, say("stage.try"), this::tries);
        if (goal() != null && grows(goal()))
            c.slider(say("stage.as", n(asIf)), n(needs(goal())), (asIf - 1) / 29.0, part -> asIf = 1 + (int) Math.round(part * 29));
        if (stage > 0) c.button(Icon.UP, say("stage.earlier"), () -> {
            remember();
            JsonArray a = o().getAsJsonArray("stages");
            var moved = a.remove(stage);
            JsonArray out = new JsonArray();
            for (int i = 0; i < a.size(); i++) {
                if (i == stage - 1) out.add(moved);
                out.add(a.get(i));
            }
            o().add("stages", out);
            stage--;
            on.changed();
        });
        if (all.size() > 1) c.button(Icon.TRASH, say("stage.less"), () -> {
            remember();
            o().getAsJsonArray("stages").remove(stage);
            on.changed();
        });
    }

    private void more() {
        remember();
        if (!(o().get("stages") instanceof JsonArray)) o().add("stages", new JsonArray());
        JsonObject s = new JsonObject();
        s.addProperty("seconds", 30);
        o().getAsJsonArray("stages").add(s);
        stage = o().getAsJsonArray("stages").size() - 1;
        on.changed();
    }

    private void change(Consumer<JsonObject> how) {
        remember();
        how.accept(now());
        on.changed();
    }

    /** The try asks for as much as so many players would have to do (never written into the document). */
    private int asIf = 1;

    private double needs(JsonObject goal) {
        return grows(goal) ? Math.ceil(count(goal) * (1 + 0.6 * (asIf - 1))) : count(goal);
    }

    private static boolean grows(JsonObject goal) {
        return !goal.has("grows") || goal.get("grows").getAsBoolean();
    }

    /** Only from here on, at once. */
    private void tries() {
        on.form.enter();
        JsonObject o = o().deepCopy();
        o.addProperty("start", 3);
        JsonArray left = new JsonArray();
        for (int i = stage; i < o().getAsJsonArray("stages").size(); i++) {
            JsonObject s = o().getAsJsonArray("stages").get(i).getAsJsonObject().deepCopy();
            if (s.get("goal") instanceof JsonObject g) g.addProperty("count", (int) needs(g));
            left.add(s);
        }
        o.add("stages", left);
        session.trial.begin(tree, o);
    }

    // --- what is done in one ---

    private String task(JsonObject s) {
        if (!(s.get("goal") instanceof JsonObject g)) return say(s.has("seconds") ? "task.wait" : s.has("scene") ? "task.look" : "task.none");
        String of = Suggest.text(g, "of"), source = GrowPieces.of(does(g));
        String what = of.isEmpty() ? "" : ": " + (source.isEmpty() ? of : on.form.values.name(source, of));
        return Plan.big(EditorText.value("does", does(g))) + what + "\n" + say("task.times", n(count(g)));
    }

    private static String does(JsonObject goal) {
        return goal.has("does") ? Suggest.text(goal, "does") : "kill";
    }

    private static double count(JsonObject goal) {
        return goal.has("count") ? goal.get("count").getAsDouble() : 10;
    }

    private static ItemStack picture(JsonObject goal) {
        ResourceLocation of = ResourceLocation.tryParse(Suggest.text(goal, "of"));
        if (of == null || Suggest.text(goal, "of").isEmpty()) return ItemStack.EMPTY;
        if (GrowPieces.of(does(goal)).equals("entity")) return QuestPlan.egg(of.toString());
        return new ItemStack(BuiltInRegistries.ITEM.get(of));
    }

    private void task(Card c) {
        row(c);
        JsonObject s = now(), g = goal();
        if (s == null) return;
        c.line(say("task.what"));
        c.tile(Icon.EYE, say("task.nothing"), g == null, () -> change(x -> {
            x.remove("goal");
            if (!x.has("scene") && !x.has("seconds")) x.addProperty("seconds", 30);
        }));
        for (String[] k : GOALS) c.tile(Icon.valueOf(k[1]), say("task." + k[0]), g != null && does(g).equals(k[0]), () -> change(x -> {
            JsonObject to = g == null ? new JsonObject() : g;
            to.addProperty("does", k[0]);
            to.remove("of");
            if (k[0].equals("signal")) to.addProperty("of", "my_signal");
            if (!to.has("count")) to.addProperty("count", 10);
            x.add("goal", to);
        }));
        c.button(Icon.FIELD, g == null || List.of(GOALS).stream().anyMatch(k -> k[0].equals(does(g))) ? say("task.more") : Plan.big(EditorText.value("does", does(g))), () -> {
            if (g == null) change(x -> {
                JsonObject to = new JsonObject();
                to.addProperty("does", "kill");
                x.add("goal", to);
            });
            else if (!g.has("does")) g.addProperty("does", "kill");
            on.pick(Form.row(tree, at() + ".goal.does"));
        });
        if (g == null) {
            c.line(say("task.about"));
            return;
        }
        String source = GrowPieces.of(does(g)), of = Suggest.text(g, "of");
        if (!source.isEmpty())
            c.choice(say(does(g).matches("signal|target") ? "task.name" : "task.of"), of.isEmpty() ? say("task.any") : on.form.values.name(source, of), () -> {
                if (!g.has("of")) g.addProperty("of", "");
                on.pick(Form.row(tree, at() + ".goal.of"));
            });
        // few are set one by one, many in larger steps
        double k = Math.sqrt(count(g) / 500.0);
        c.slider(say("task.count"), n(count(g)), Math.min(1, k), part -> {
            double v = 500 * part * part;
            set(g, "count", Math.max(1, v < 20 ? Math.round(v) : v < 100 ? Math.round(v / 5) * 5 : Math.round(v / 25) * 25));
        });
        boolean grows = grows(g);
        c.button(grows ? Icon.CHECK : Icon.CROSS, say("task.grows"), () -> change(x -> g.addProperty("grows", !grows)));
    }

    private String until(JsonObject s) {
        int time = s.has("seconds") ? s.get("seconds").getAsInt() : 0;
        if (time == 0) return say(s.has("goal") ? "until.done" : s.has("scene") ? "until.scene" : "until.once");
        return s.has("goal") ? time(time) + "\n" + say("until." + late(s)) : time(time);
    }

    private static String late(JsonObject s) {
        return s.has("late") ? Suggest.text(s, "late") : "on";
    }

    private void until(Card c) {
        row(c);
        JsonObject s = now();
        if (s == null) return;
        int time = s.has("seconds") ? s.get("seconds").getAsInt() : 0;
        c.line(say("until.time"));
        for (int t : TIMES) c.tile(t == 0 ? Icon.LOOP : Icon.WAIT, t == 0 ? say("until.free") : time(t), time == t, () -> change(x -> {
            if (t == 0) x.remove("seconds");
            else x.addProperty("seconds", t);
        }));
        c.slider(say("until.long"), time(time), time / 600.0, part -> set(s, "seconds", Math.round(part * 120) * 5));
        if (s.has("goal") && time > 0) {
            c.line(say("until.late"));
            String now = late(s);
            for (String k : List.of("on:NEXT", "again:LOOP", "lost:CROSS")) {
                String[] e = k.split(":");
                c.tile(Icon.valueOf(e[1]), say("until." + e[0]), now.equals(e[0]), () -> change(x -> x.addProperty("late", e[0])));
            }
        }
        if (s.has("scene") && (s.has("goal") || time > 0)) {
            boolean loops = !s.has("loops") || s.get("loops").getAsBoolean();
            c.button(loops ? Icon.CHECK : Icon.CROSS, say("until.loops"), () -> change(x -> x.addProperty("loops", !loops)));
        }
    }

    // --- the clock hangs in the world while it is made ---

    @Override
    void shows() {
        if (!clocked()) {
            gone();
            return;
        }
        Vec3 at = middle();
        JsonObject o = new JsonObject();
        o.addProperty("type", "happening");
        o.addProperty("name", LOOK);
        o.add("clock", o().get("clock"));
        JsonArray p = new JsonArray();
        for (double v : new double[] {at.x, at.y, at.z}) p.add(v);
        o.add("place", p);
        o.addProperty("world", Minecraft.getInstance().level.dimension().location().toString());
        o.addProperty("stage", -1);
        o.addProperty("seconds", (int) num("start", 0));
        for (String k : List.of("done", "needs", "over")) o.addProperty(k, 0);
        NeoForge.EVENT_BUS.post(new TryPlayEvent("happening", true, o.toString()));
    }

    private static final String LOOK = "mce_look";

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("happening", false, "{\"name\":\"" + LOOK + "\"}"));
    }
}
