package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Aim;
import dev.mce.editor.StudioStage.Focus;
import dev.mce.runtime.play.Beam;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/**
 * A beam, mirrors and crystals put into the world with the mouse (D269). The mirrors turn themselves so that the light comes
 * to its end, and then are mixed up: what the author has made can always be solved.
 */
final class AsksBeams extends Asks {
    /** As on the server: the light goes so high above the ground. */
    private static final double HIGH = 1.25;

    private static final String NAME = "mce_ask";
    private static final int SOURCE = 0xFFFFE08A, MIRROR = 0xFF9AD0FF, CRYSTAL = 0xFF9AFFB0;

    private static final String[][] TONES = {
        {"warm", "#ffe08a"}, {"white", "#eef4ff"}, {"blue", "#7ab8ff"}, {"green", "#8affa0"}, {"violet", "#c79aff"}, {"red", "#ff8a7a"}
    };

    /** What a click puts. */
    private String tool = "mirror";
    /** The mirrors are seen as they have to be in the end, not as the player finds them. */
    private boolean answer = true;

    /** Everything in the world, as high as the light. */
    private record Land(Vec3 source, double yaw, List<Vec3> mirrors, List<Double> turns, List<Vec3> crystals, Optional<List<Double>> solved) {}

    private Land land;

    AsksBeams(AskScreen on) {
        super(on);
        ask("beams", Icon.RIDDLE, TEAL)
                .says(() -> say("beams.has", list("mirrors").size(), list("crystals").size()))
                .lacks(() -> land != null && land.solved.isEmpty())
                .focus(this::place)
                .marks(this::marks)
                .puts(this::put)
                .card(this::things);
        ask("color", Icon.SPARK, GOLD).says(this::tone).focus(this::place).fields("color").card(c -> {
            String now = text("color", "#ffe08a");
            for (String[] t : TONES) {
                int rgb = Integer.parseInt(t[1].substring(1), 16), dark = (rgb >> 1) & 0x7F7F7F;
                c.colors(new int[] {dark, rgb, dark, 0}, say("tone." + t[0]), now.equalsIgnoreCase(t[1]), () -> put("color", new JsonPrimitive(t[1])));
            }
        });
        ends("solved", "solved", Icon.STAR, BLUE);
    }

    private String tone() {
        String now = text("color", "#ffe08a");
        for (String[] t : TONES) if (t[1].equalsIgnoreCase(now)) return say("tone." + t[0]);
        return now;
    }

    private void things(Card c) {
        for (String[] t : new String[][] {{"source", "SPARK"}, {"mirror", "MIRROR"}, {"crystal", "STAR"}})
            c.tile(Icon.valueOf(t[1]), say("beams." + t[0]), tool.equals(t[0]), () -> {
                tool = t[0];
                on.changed();
            });
        boolean can = land != null && land.solved.isPresent(), empty = list("crystals").isEmpty();
        c.line(empty ? say("beams.no_end") : can ? say("beams.can") : "! " + say("beams.cannot"));
        c.tile(Icon.CHECK, say("beams.answer"), answer, () -> {
            answer = true;
            on.changed();
        });
        c.tile(Icon.START, say("beams.begin"), !answer, () -> {
            answer = false;
            on.changed();
        });
        c.tile(Icon.LOOP, say("beams.mix"), false, () -> {
            remember();
            aim(true);
            answer = false;
            on.changed();
        });
    }

    // --- what is in the document ---

    private double turned() {
        return frame().map(f -> (double) f.yaw()).orElse(0.0);
    }

    private static double turn(JsonObject o) {
        return o.has("turn") ? o.get("turn").getAsDouble() : 0;
    }

    private List<Vec3> places(String list) {
        List<Vec3> out = new ArrayList<>();
        for (JsonObject o : list(list)) {
            Vec3 at = o.has("pos") ? world(o.getAsJsonArray("pos")) : null;
            if (at != null) out.add(at.add(0, HIGH, 0));
        }
        return out;
    }

    private Land land() {
        JsonObject from = o().getAsJsonObject("from");
        Vec3 source = from == null || !from.has("pos") ? null : world(from.getAsJsonArray("pos"));
        if (source == null) return null;
        source = source.add(0, HIGH, 0);
        List<Vec3> mirrors = places("mirrors"), crystals = places("crystals");
        List<Double> turns = new ArrayList<>();
        for (JsonObject m : list("mirrors")) turns.add(turn(m) + turned());
        double yaw = turn(from) + turned();
        var solved = crystals.isEmpty() ? Optional.<List<Double>>empty() : Beam.solve(source, yaw, mirrors, turns, crystals, Beam.walls(Minecraft.getInstance().level));
        return new Land(source, yaw, mirrors, turns, crystals, solved);
    }

    /**
     * The source looks at the first mirror, each mirror at the next, the last at the crystal that has no light yet.
     *
     * @param mix they are turned away by some steps anew
     */
    private void aim(boolean mix) {
        Land l = land();
        if (l == null) return;
        var random = Minecraft.getInstance().level.random;
        List<JsonObject> all = list("mirrors");
        List<Vec3> way = new ArrayList<>(l.mirrors);
        if (!l.crystals.isEmpty()) way.add(l.crystals.get(l.crystals.size() - 1));
        if (way.isEmpty()) return;
        write(o().getAsJsonObject("from"), Beam.yaw(l.source, way.get(0)));
        for (int i = 0; i < all.size(); i++) {
            if (i + 1 >= way.size()) break;
            double right = Beam.between(i == 0 ? l.source : way.get(i - 1), way.get(i), way.get(i + 1));
            long off = Math.floorMod(Math.round((l.turns.get(i) - right) / Beam.STEP), (long) Beam.STEPS);
            if (mix || off == 0) off = 1 + random.nextInt(Beam.STEPS - 1);
            write(all.get(i), right + off * Beam.STEP);
        }
    }

    private void write(JsonObject o, double turn) {
        double t = ((turn - turned()) % 360 + 360) % 360;
        o.addProperty("turn", Math.round(t * 100) / 100.0);
    }

    // --- the mouse ---

    private void put(Aim a) {
        remember();
        JsonArray at = local(a.at());
        JsonObject o = new JsonObject();
        o.add("pos", at);
        switch (tool) {
            case "source" -> o().getAsJsonObject("from").add("pos", at);
            case "crystal" -> array("crystals").add(o);
            default -> array("mirrors").add(o);
        }
        aim(false);
        on.changed();
    }

    private JsonArray array(String list) {
        if (!(o().get(list) instanceof JsonArray)) o().add(list, new JsonArray());
        return o().getAsJsonArray(list);
    }

    private List<Ask.Mark> marks() {
        List<Ask.Mark> out = new ArrayList<>();
        JsonObject from = o().getAsJsonObject("from");
        Vec3 source = from == null || !from.has("pos") ? null : world(from.getAsJsonArray("pos"));
        if (source != null) out.add(new Ask.Mark(source, say("beams.source"), SOURCE, to -> moved(from, to), null, null));
        marks(out, "mirrors", MIRROR);
        marks(out, "crystals", CRYSTAL);
        return out;
    }

    private void marks(List<Ask.Mark> out, String list, int color) {
        List<JsonObject> all = list(list);
        boolean mirror = list.equals("mirrors");
        for (int i = 0; i < all.size(); i++) {
            JsonObject o = all.get(i);
            int n = i;
            Vec3 at = o.has("pos") ? world(o.getAsJsonArray("pos")) : null;
            if (at == null) continue;
            Runnable away = () -> {
                remember();
                array(list).remove(n);
                aim(false);
                on.changed();
            };
            Runnable turns = !mirror ? null : () -> { // as the player does it
                remember();
                write(o, turn(o) + turned() + Beam.STEP);
                answer = false;
                on.changed();
            };
            out.add(new Ask.Mark(at, mirror ? "" + (i + 1) : say("beams.crystal"), color, to -> moved(o, to), turns, all.size() > 1 ? away : null));
        }
    }

    private void moved(JsonObject o, Vec3 to) {
        o.add("pos", local(to));
        aim(false);
    }

    // --- the picture ---

    private Focus place() {
        List<Vec3> all = new ArrayList<>();
        for (Ask.Mark m : marks()) all.add(m.at());
        return over(all, List.of());
    }

    private static JsonArray json(List<Vec3> all) {
        JsonArray out = new JsonArray();
        for (Vec3 v : all) out.add(SceneKeys.vec(v.x, v.y, v.z));
        return out;
    }

    @Override
    void shows() {
        land = land();
        if (land == null) return;
        JsonObject o = new JsonObject();
        o.addProperty("name", NAME);
        o.add("source", json(List.of(land.source)).get(0));
        o.addProperty("yaw", land.yaw);
        o.add("places", json(land.mirrors));
        o.add("ends", json(land.crystals));
        JsonArray turns = new JsonArray();
        (answer ? land.solved.orElse(land.turns) : land.turns).forEach(turns::add);
        o.add("turns", turns);
        o.addProperty("color", text("color", "#ffe08a"));
        o.addProperty("done", false);
        o.addProperty("level", Minecraft.getInstance().level.dimension().location().toString());
        NeoForge.EVENT_BUS.post(new TryPlayEvent("beams", true, o.toString()));
    }

    @Override
    void gone() {
        JsonObject o = new JsonObject();
        o.addProperty("name", NAME);
        NeoForge.EVENT_BUS.post(new TryPlayEvent("beams", false, o.toString()));
    }
}
