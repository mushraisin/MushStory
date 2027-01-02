package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.editor.Block.Group;
import dev.mce.editor.StudioStage.Aim;
import dev.mce.editor.StudioStage.Body;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;

/** A character: who they are, what they talk about, where they are during the day and what they do (D232). */
final class PersonPlan extends Plan {
    private static final String WHO = "name unknownName gender nameColor nameplate bond seenIf",
            LOOK = "model looks mainhand offhand wears aura light sign portraits",
            WAY = "idle walk run mood speed doors lookAt lively flies persistent invulnerable patrol senses",
            TALK = "dialogue interaction bubbles";
    static final String PLACE = Offers.STANDS, ROUND = "routine";

    PersonPlan(StudioScreen on) {
        super(on);
    }

    @Override
    List<Group> groups() {
        JsonObject d = tree.doc;
        List<Block> who = cards(), talks = cards(), day = cards(), round = cards(), says = cards();
        who.add(Block.own(Icon.NPC, GREEN, say("npc.who"), tree.name() + (d.has("unknownName") ? "\n" + text(d, "unknownName") : ""), WHO).of(tree.id));
        var stands = on.form.spots.spots.of(new DocTree.Row(PLACE, 0, d, d, PLACE, -1));
        boolean placed = stands.isPresent() && (stands.get().seen() || stands.get().ok());
        if (placed) who.add(Block.own(Icon.REACH, TEAL, say("npc.place"), stands.get().words(), PLACE));
        else who.add(Block.empty(Icon.REACH, say("npc.put"), () -> on.pick(Block.own(Icon.REACH, TEAL, "", "", PLACE))));
        if (!placed && PLACE.equals(on.only())) who.set(1, Block.own(Icon.REACH, TEAL, say("npc.place"), say("npc.nowhere"), PLACE));
        String hand = Suggest.text(d, "mainhand");
        Block look = Block.own(Icon.EYE, VIOLET, say("npc.look"), hand.isEmpty() ? say("npc.skin") : say("npc.holds", name("item", hand)), LOOK);
        who.add(hand.isEmpty() ? look : look.shows(thing(hand)));
        String speed = d.has("speed") ? "\n" + say("npc.speed", FormValues.number(d.get("speed").getAsDouble())) : "";
        who.add(Block.own(Icon.WALK, GOLD, say("npc.way"), (d.has("idle") ? name("animation", Suggest.text(d, "idle")) : say("npc.usual")) + speed, WAY));
        List<String> folks = session.known.folks(tree.id);
        for (String f : folks) who.add(Block.empty(Icon.STAR, say("npc.folk", name("folk", f)), () -> folk(f)));
        if (folks.isEmpty() && !session.known.of("folk").isEmpty()) who.add(Block.empty(Icon.STAR, say("npc.to_folk"), this::join));
        if (d.has("dialogue")) talks.add(Block.own(Icon.TALK, BLUE, say("npc.talk"), name("dialogue", Suggest.text(d, "dialogue")), TALK));
        else talks.add(Block.empty(Icon.TALK, say("npc.talk"), () -> on.offer("dialogue")));
        each(talks, "talks", Icon.TALK, BLUE, say("npc.talk_if"));
        if (d.has("dialogue")) talks.add(Block.empty(Icon.PLUS, say("npc.talk_more"), () -> on.list("talks")));
        List<JsonElement> hours = list("day");
        for (int i = 0; i < hours.size(); i++) {
            JsonObject o = hours.get(i).getAsJsonObject();
            String words = o.has("anim") ? name("animation", Suggest.text(o, "anim")) : o.has("how") ? EditorText.value("how", Suggest.text(o, "how")) : say("npc.stands");
            Vec3 at = at(o, "pos");
            day.add(Block.of(Icon.SKY, GOLD, EditorText.clock(o.get("at").getAsDouble()), big(words) + (at == null ? "" : "\n" + Spots.far(at)), "day[" + i + "]"));
        }
        day.add(Block.empty(Icon.PLUS, say(hours.isEmpty() ? "npc.all_day" : "npc.hour"), this::hour));
        if (d.get(ROUND) instanceof JsonObject r && r.get("steps") instanceof com.google.gson.JsonArray steps)
            for (int i = 0; i < steps.size(); i++) {
                JsonObject o = steps.get(i).getAsJsonObject();
                String path = "routine.steps[" + i + "]", gist = values.gist(o, path);
                Block b = Block.of(Icon.LOOP, TEAL, big(FormWords.piece("step", o, i)), gist, path);
                round.add(o.has("item") ? b.shows(thing(Suggest.text(o, "item"))) : b);
            }
        round.add(Block.empty(Icon.LOOP, say(round.isEmpty() ? "npc.no_round" : "npc.step"), this::step));
        each(says, "barks", Icon.TEXT, VIOLET, say("npc.bark"));
        each(says, "reacts", Icon.ALERT, RED, say("npc.react"));
        says.add(Block.empty(Icon.PLUS, say("npc.bark"), () -> element("barks", "bark")));
        says.add(Block.empty(Icon.ALERT, say("npc.react"), () -> on.list("reacts")));
        return List.of(
                new Group(say("npc.itself"), "", who),
                new Group(say("npc.talks"), "talks", talks),
                new Group(say("npc.day"), "day", day),
                new Group(say("npc.round"), "routine.steps", round),
                new Group(say("npc.says"), "", says));
    }

    private void each(List<Block> out, String list, Icon icon, int color, String head) {
        List<JsonElement> all = list(list);
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i).getAsJsonObject();
            String path = list + "[" + i + "]", said = text(o, "text");
            out.add(Block.of(icon, color, head, said.isBlank() ? values.gist(o, path) : said, path));
        }
    }

    private void folk(String id) {
        new SideWays(session, () -> {}).open(on, "folk", id);
    }

    /** Into a group: it is opened with this one among the others, and saved there. */
    private void join() {
        on.ask(EditorText.named("folk", session.known.of("folk")), id -> {
            session.joins = tree.id;
            folk(id);
        });
    }

    /** One more hour: at first where they stand anyway, then a click in the picture moves it. */
    private void hour() {
        int n = list("day").size();
        element("day", "hour");
        if (list("day").size() == n) return;
        JsonObject o = list("day").get(n).getAsJsonObject();
        if (n > 0) o.addProperty("at", (list("day").get(n - 1).getAsJsonObject().get("at").getAsDouble() + 3) % 24);
        session.known.stands(tree.id, false).stream().findFirst().ifPresent(at -> o.add("pos", PointOut.local(FormEdit.frame(session, tree, o), at)));
        on.pick(Block.of(Icon.SKY, GOLD, "", "", "day[" + n + "]"));
    }

    /** One more thing they do all day; the first one makes the routine. */
    private void step() {
        if (!(tree.doc.get(ROUND) instanceof JsonObject)) {
            JsonObject r = new JsonObject();
            r.add("steps", new com.google.gson.JsonArray());
            tree.put(tree.root(), ROUND, r);
        }
        on.list("routine.steps");
    }

    @Override
    void tiles(Card c) {
        c.tile(Icon.EYE, say("npc.look_short"), false, () -> on.open(LOOK, "model.skin"));
        c.tile(Icon.NPC, say("npc.body"), false, on::body);
        c.tile(Icon.FACE, say("npc.face"), false, on::face);
        c.tile(Icon.REACH, say("npc.place"), false, () -> on.pick(Block.own(Icon.REACH, TEAL, "", "", PLACE)));
        c.tile(Icon.TALK, say("npc.talk"), false, () -> {
            if (tree.doc.has("dialogue")) on.list("talks");
            else on.offer("dialogue");
        });
        c.tile(Icon.SKY, say("npc.hour_short"), false, this::hour);
        c.tile(Icon.LOOP, say("npc.step_short"), false, this::step);
        c.tile(Icon.THING, say("npc.hand"), false, () -> on.offer("mainhand"));
        c.tile(Icon.PLUS, say("more"), false, () -> on.fields());
    }

    // --- in the world ---

    private JsonObject part(Block b) {
        return b != null && b.path().matches("(day|routine\\.steps)\\[\\d+]") ? Form.row(tree, b.path()).value().getAsJsonObject() : null;
    }

    private JsonObject owner(Block b) {
        return b.path().startsWith(ROUND) ? tree.doc.getAsJsonObject(ROUND) : part(b);
    }

    @Override
    Focus focus(Block b) {
        JsonObject o = part(b);
        String anim = o == null ? Suggest.text(tree.doc, "idle") : Suggest.text(o, "anim");
        if (o != null) {
            JsonObject of = o.deepCopy();
            if (!of.has("anchor") && owner(b).has("anchor")) of.add("anchor", owner(b).get("anchor"));
            Vec3 at = of.has("pos") ? at(of, "pos") : null;
            if (at != null) return new Focus(at, StudioStage.body(at), 0, List.of(new Body(tree.id, at, o.has("turn") ? o.get("turn").getAsFloat() : 0, anim)));
        }
        Focus f = person(tree.id);
        if (f.bodies().isEmpty()) return f;
        Body body = f.bodies().get(0);
        return new Focus(f.at(), null, 0, List.of(new Body(body.npc(), body.feet(), body.yaw(), anim)));
    }

    @Override
    String hint(Block b) {
        if (b != null && b.only().equals(PLACE)) return say("hint.stand", tree.name());
        return part(b) != null ? say("hint.step", tree.name()) : "";
    }

    @Override
    void aimed(Block b, Aim a) {
        JsonObject o = part(b);
        if (o == null) {
            on.form.spots.stand("move", a.at());
            return;
        }
        tree.history.remember(tree);
        boolean use = b.path().startsWith(ROUND) && Minecraft.getInstance().level != null && Suggest.text(o, "how").matches("use|open|sit|lie");
        Vec3 at = use ? a.block().getCenter() : a.at();
        o.add("pos", PointOut.local(FormEdit.frame(session, tree, owner(b)), at));
    }
}
