package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.V3;
import dev.mce.editor.StudioStage.Body;
import dev.mce.editor.StudioStage.Focus;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.DoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the author is asked about one mechanic, one thing after another (D269). */
abstract class Asks {
    static final int GOLD = Plan.GOLD, BLUE = Plan.BLUE, GREEN = Plan.GREEN, VIOLET = Plan.VIOLET, RED = Plan.RED, TEAL = Plan.TEAL;
    /** What mostly happens at an end, with its picture. */
    private static final String[][] ENDS = {
        {"message", "TEXT"}, {"dialogue", "TALK"}, {"scene", "SCENE"}, {"quest", "QUEST"}, {"give", "GIVE"}, {"travel", "TELEPORT"}
    };

    final AskScreen on;
    final EditorSession session;
    final DocTree tree;
    final String path;
    final List<Ask> all = new ArrayList<>();

    Asks(AskScreen on) {
        this.on = on;
        session = on.session();
        tree = on.tree();
        path = on.path;
    }

    static Asks of(AskScreen on, String type) {
        return switch (type) {
            case "boss" -> new AsksFight(on);
            case "duel" -> new AsksDuel(on);
            case "chase" -> new AsksChase(on);
            case "hunt" -> new AsksHunt(on);
            case "beams" -> new AsksBeams(on);
            case "defend" -> new AsksDefend(on);
            case "happening" -> new AsksHappening(on);
            case "mover" -> new AsksMover(on);
            case "land_wave" -> new AsksWave(on);
            case "rift" -> new AsksRift(on);
            case "build" -> new AsksBuild(on);
            case "weightless" -> new AsksFloat(on);
            case "ray" -> new AsksRay(on);
            case "dome" -> new AsksDome(on);
            case "gun" -> new AsksGun(on);
            case "effort" -> new AsksEffort(on);
            case "haunt" -> new AsksHaunt(on);
            case "tape" -> new AsksTape(on);
            case "dolls" -> new AsksDolls(on);
            case "loose" -> new AsksLoose(on);
            case "shove" -> new AsksShove(on);
            case "glass" -> new AsksGlass(on);
            case "screen_text" -> new AsksWords(on);
            case "shadow" -> new AsksShadow(on);
            case "unearth" -> new AsksUnearth(on);
            case "lock", "code", "melody", "rune" -> new AsksRiddle(on, type);
            default -> new AsksSummon(on);
        };
    }

    /** Whether there are questions about this action. */
    static boolean has(JsonElement action) {
        if (!(action instanceof JsonObject o) || !o.has("type")) return false;
        boolean ends = o.has("on") && !o.get("on").getAsBoolean();
        return !ends && Suggest.text(o, "type").matches("boss|duel|chase|hunt|beams|lock|code|melody|rune|summon|defend|happening|screen_text|shadow|unearth|land_wave|build|glass") || Suggest.text(o, "type").equals("rift") && !o.has("close") || Suggest.text(o, "type").matches("weightless|ray|dome|gun|effort|haunt|tape|dolls|loose|shove") && !o.has("off") || Suggest.text(o, "type").equals("mover") && !ends && o.has("from");
    }

    /** What the mechanic shows in the world by itself, while it is made; called when something has changed. */
    void shows() {}

    /** What lies on the screen and not in the world, or null. */
    WordsHand hand() {
        return null;
    }

    /** A mechanic with a place of its own is in the picture instead of the world, and is turned there. */
    boolean own() {
        return false;
    }

    void turn(double dx, double dy) {}

    /** What the line at the bottom says about it. */
    String help() {
        return "help.turn";
    }

    /** More of the same kind, seen but not taken hold of. */
    List<JsonObject> beside() {
        return List.of();
    }

    /** The window is left. */
    void gone() {}

    // --- what is there ---

    final JsonObject o() {
        return row().value().getAsJsonObject();
    }

    final DocTree.Row row() {
        return Form.row(tree, path);
    }

    final DocTree.Row row(String field) {
        JsonElement v = o().get(field);
        return new DocTree.Row(path + "." + field, 0, v == null ? new JsonPrimitive("") : v, o(), field, -1);
    }

    final double num(String field, double usual) {
        return o().has(field) ? o().get(field).getAsDouble() : usual;
    }

    final String text(String field, String usual) {
        return o().has(field) ? o().get(field).getAsString() : usual;
    }

    final boolean is(String field, boolean usual) {
        return o().has(field) ? o().get(field).getAsBoolean() : usual;
    }

    final List<JsonObject> list(String field) {
        List<JsonObject> out = new ArrayList<>();
        if (o().get(field) instanceof JsonArray a) for (JsonElement e : a) if (e instanceof JsonObject x) out.add(x);
        return out;
    }

    final void remember() {
        tree.history.remember(tree);
    }

    final void put(String field, JsonElement v) {
        remember();
        o().add(field, v);
        on.changed();
    }

    final void put(String field, String v) {
        put(field, new JsonPrimitive(v));
    }

    final void turn(String field, boolean usual) {
        put(field, new JsonPrimitive(!is(field, usual)));
    }

    /** What one of these is about, on its card among the others. */
    static java.util.Optional<String> gist(JsonObject o) {
        return java.util.Optional.ofNullable(switch (Suggest.text(o, "type")) {
            case "boss" -> say("health") + ": " + n(o.has("health") ? o.get("health").getAsDouble() : 100);
            case "chase" -> say("kind." + (o.has("kind") ? Suggest.text(o, "kind") : "collapse"));
            case "defend" -> say("defend.has", size(o, "waves"));
            case "happening" -> say("happening.has", size(o, "stages"));
            case "mover" -> o.has("from") ? say("route.has", size(o, "stops")) : null;
            case "land_wave" -> say("land_wave.radius") + ": " + n(o.has("radius") ? o.get("radius").getAsDouble() : 32);
            case "rift" -> o.has("close") ? null : say("rift.depth") + ": " + n(o.has("depth") ? o.get("depth").getAsDouble() : 14);
            case "weightless" -> o.has("off") ? null : o.has("self") ? say("float.self") : say("power.radius") + ": " + n(o.has("radius") ? o.get("radius").getAsDouble() : 12);
            case "ray" -> o.has("off") ? null : say("ray.width") + ": " + n(o.has("width") ? o.get("width").getAsDouble() : 2);
            case "dome" -> o.has("off") ? null : say("power.radius") + ": " + n(o.has("radius") ? o.get("radius").getAsDouble() : 10);
            case "gun" -> o.has("off") ? null : say("gun.harm") + ": " + n(o.has("harm") ? o.get("harm").getAsDouble() : 20);
            case "effort" -> o.has("off") ? null : say("effort.people", n(o.has("need") ? o.get("need").getAsDouble() : 1));
            case "haunt" -> o.has("off") ? null : AsksHaunt.often(o.has("every") ? o.get("every").getAsDouble() : 12);
            case "tape" -> o.has("off") ? null : say(o.has("live") && !o.get("live").getAsBoolean() ? "tape.past" : "tape.now");
            case "dolls" -> o.has("off") ? null : say("dolls.has", size(o, "points"));
            case "loose" -> o.has("off") ? null : say("holds." + (o.has("holds") ? Suggest.text(o, "holds") : "falls"));
            case "beams" -> say("beams.has", size(o, "mirrors"), size(o, "crystals")).replace("\n", ", ");
            case "lock" -> say("level." + (o.has("level") ? o.get("level").getAsInt() : 2));
            case "shadow" -> AsksShadow.names(o);
            case "rune" -> o.has("drawing") ? say("rune.own") : say("shape." + (o.has("shape") ? Suggest.text(o, "shape") : "circle"));
            default -> null;
        });
    }

    private static int size(JsonObject o, String list) {
        return o.get(list) instanceof JsonArray a ? a.size() : 0;
    }

    // --- words ---

    static String say(String key, Object... with) {
        return I18n.get("mce.editor.ask." + key, with);
    }

    static String n(double v) {
        return FormValues.number(Math.round(v * 10) / 10.0);
    }

    final String called(String source, String field) {
        String id = text(field, "");
        return id.isEmpty() ? say("none") : on.form.values.name(source, id);
    }

    // --- the parts of a card ---

    final Ask ask(String key, Icon icon, int color) {
        Ask a = new Ask(key, icon, color);
        all.add(a);
        return a;
    }

    /** One of the things the game or the story knows. */
    final void pick(Card c, String words, String source, String field) {
        c.choice(words, called(source, field), () -> on.pick(row(field)));
    }

    /** @param usual what the game takes when nothing is written */
    final void slide(Card c, String words, String field, double usual, double min, double max, double step, DoubleFunction<String> says) {
        double now = num(field, usual);
        c.slider(words, says.apply(now), (now - min) / (max - min), step / (max - min), part -> {
            double v = Math.round((min + part * (max - min)) / step) * step;
            v = Math.round(v * 100) / 100.0;
            if (v == Math.rint(v)) o().addProperty(field, (long) v);
            else o().addProperty(field, v);
            tree.dirty = true;
            on.changed();
        });
    }

    /** One of a few, each with its picture: {@code "horns:SPARK"}. */
    final void kinds(Card c, String field, String usual, String... each) {
        String now = text(field, usual);
        for (String e : each) {
            String[] k = e.split(":");
            c.tile(Icon.valueOf(k[1]), say(field + "." + k[0]), now.equals(k[0]), () -> put(field, k[0]));
        }
    }

    final Ask who() {
        return ask("who", Icon.NPC, GREEN)
                .says(() -> called("npc", "npc"))
                .who(() -> text("npc", ""))
                .lacks(() -> !session.known.has("npc", text("npc", "")))
                .focus(() -> person(text("npc", ""), 0, ""))
                .card(c -> pick(c, say("npc"), "npc", "npc"));
    }

    /** What happens when it is over: the usual things as tiles, all of them under it as lines. */
    final Ask ends(String key, String field, Icon icon, int color) {
        return ask(key, icon, color)
                .fields(field)
                .says(() -> {
                    List<JsonObject> does = list(field);
                    if (does.isEmpty()) return say("nothing");
                    List<String> out = new ArrayList<>();
                    for (int i = 0; i < does.size(); i++) out.add(Plan.big(FormWords.piece("action:" + Suggest.text(does.get(i), "type"), does.get(i), i)));
                    return String.join("\n", out);
                })
                .card(c -> {
                    for (String[] e : ENDS)
                        c.tile(Icon.valueOf(e[1]), Plan.say("does." + (e[0].equals("dialogue") ? "dialogue" : e[0])), false, () -> ActionPieces.ACTIONS.stream()
                                .filter(p -> p.name().equals(e[0]))
                                .findFirst()
                                .ifPresent(p -> does(field, p)));
                    c.button(Icon.PLUS, say("more"), () -> on.menu.open(AddGroups.actions(), p -> does(field, p)));
                });
    }

    private void does(String field, Piece p) {
        if (!(o().get(field) instanceof JsonArray)) tree.put(row(), field, new JsonArray());
        on.form.edits.element(Form.row(tree, path + "." + field), p, on::added);
    }

    // --- where ---

    /** What its places are counted from, when that is in this world. */
    final Optional<AnchorFrame> frame() {
        String name = text("anchor", tree.doc.has("anchor") ? Suggest.text(tree.doc, "anchor") : "");
        return name.isEmpty() ? Optional.empty() : session.known.place(name, Minecraft.getInstance().level);
    }

    /** The same, and a new place here when there is none: something is going to be written. */
    final AnchorFrame made() {
        return FormEdit.frame(session, tree, o());
    }

    final Vec3 world(JsonArray pos) {
        V3 v = new V3(pos.get(0).getAsDouble(), pos.get(1).getAsDouble(), pos.get(2).getAsDouble());
        V3 w = frame().map(f -> f.toWorld(v)).orElse(null);
        return w == null ? null : new Vec3(w.x(), w.y(), w.z());
    }

    final JsonArray local(Vec3 at) {
        return PointOut.local(made(), at);
    }

    /** Somebody where they stand, or before the author; with room around them. */
    final Focus person(String npc, double ring, String anim) {
        if (npc.isEmpty()) return Focus.HERE;
        Optional<Vec3> stands = session.known.stands(npc, false).stream().findFirst();
        Vec3 at = stands.orElseGet(Plan::before);
        return new Focus(at, ring > 0 ? around(at, ring) : null, ring, List.of(new Body(npc, at, facing(at), anim)));
    }

    /** They look a little past the eye, which comes from the south. */
    static float facing(Vec3 at) {
        return 18;
    }

    static AABB around(Vec3 at, double ring) {
        return new AABB(at.x - ring, at.y, at.z - ring, at.x + ring, at.y + 0.1, at.z + ring);
    }

    /** All of some places. */
    static Focus over(List<Vec3> places, List<Body> bodies) {
        if (places.isEmpty()) return bodies.isEmpty() ? Focus.HERE : new Focus(bodies.get(0).feet(), null, 0, bodies);
        AABB a = new AABB(places.get(0), places.get(0));
        for (Vec3 p : places) a = a.minmax(new AABB(p, p));
        Vec3 mid = a.getCenter();
        return new Focus(new Vec3(mid.x, a.minY, mid.z), a.inflate(1, 0, 1), -1, bodies);
    }

    // --- ways of points ---

    /** The points of a way in the world. */
    final List<Vec3> way(String field) {
        List<Vec3> out = new ArrayList<>();
        if (o().get(field) instanceof JsonArray a)
            for (JsonElement e : a) {
                Vec3 at = world(e.getAsJsonArray());
                if (at != null) out.add(at);
            }
        return out;
    }

    /** They are pulled, and taken away while more than {@code least} are left. */
    final List<Ask.Mark> points(String field, int least, int color) {
        List<Ask.Mark> out = new ArrayList<>();
        List<Vec3> at = way(field);
        for (int i = 0; i < at.size(); i++) {
            int n = i;
            Runnable away = at.size() <= least ? null : () -> {
                remember();
                o().getAsJsonArray(field).remove(n);
                on.changed();
            };
            out.add(new Ask.Mark(at.get(i), "" + (i + 1), color, to -> o().getAsJsonArray(field).set(n, local(to)), null, away));
        }
        return out;
    }

    final void point(String field, Vec3 at) {
        remember();
        JsonArray pos = local(at);
        if (!(o().get(field) instanceof JsonArray)) o().add(field, new JsonArray());
        o().getAsJsonArray(field).add(pos);
        on.changed();
    }

    /** The author goes the way in the world instead. */
    final void walked(Card c, String field) {
        c.button(Icon.WALK, say("walk"), () -> {
            on.form.enter();
            session.way.start(on, made(), points -> put(field, points));
        });
    }

    static double length(List<Vec3> way) {
        double out = 0;
        for (int i = 1; i < way.size(); i++) out += way.get(i).distanceTo(way.get(i - 1));
        return out;
    }
}
