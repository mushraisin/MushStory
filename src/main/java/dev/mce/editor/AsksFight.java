package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.Vec3;

/** A fight with somebody strong: who, where, how strong, how they hit, what comes after it (D269). */
final class AsksFight extends Asks {
    private static final String[] BLOWS = {"strike:KILL", "spin:TURN", "leap:UP", "charge:ARROW", "wave:WAVE", "rain:BREAK", "call:NPC"};
    private static final int MOST = 4;
    /** Life, harm and speed of an easy, a usual and a hard fight. */
    private static final double[][] HARD = {{40, 3, 1}, {60, 5, 1.2}, {120, 8, 1.4}};

    private static final String[] NAMES = {"easy", "usual", "hard"};

    private int phase;
    /** The blow shown in the picture. */
    private String shown = "strike";

    AsksFight(AskScreen on) {
        super(on);
        who().card(c -> {
            pick(c, say("npc"), "npc", "npc");
            pick(c, say("weapon"), "item", "item");
            c.line(say("bar"));
            kinds(c, "look", "blade", "blade:SCISSORS", "horns:SPARK", "banner:MARK", "line:EASE");
        }).fields("name");
        ask("room", Icon.REACH, TEAL)
                .says(() -> say("blocks", n(num("room", 18))))
                .focus(() -> person(text("npc", ""), num("room", 18), ""))
                .puts(a -> on.stand(text("npc", ""), a.at()))
                .card(c -> {
                    c.line(say("room.about"));
                    slide(c, say("room.wide"), "room", 18, 4, 64, 1, AsksFight::n);
                });
        ask("strength", Icon.KILL, RED).says(this::strong).focus(() -> person(text("npc", ""), 0, "")).card(c -> {
            for (int i = 0; i < 3; i++) {
                double[] v = HARD[i];
                boolean is = num("health", 100) == v[0] && num("damage", 5) == v[1] && num("speed", 1.2) == v[2];
                c.tile(i == 0 ? Icon.EASE : i == 1 ? Icon.KILL : Icon.ALERT, say(NAMES[i]), is, () -> {
                    remember();
                    o().addProperty("health", (int) v[0]);
                    o().addProperty("damage", v[1]);
                    o().addProperty("speed", v[2]);
                    on.changed();
                });
            }
            slide(c, say("health"), "health", 100, 10, 400, 5, AsksFight::n);
            slide(c, say("damage"), "damage", 5, 0, 20, 0.5, AsksFight::n);
            slide(c, say("speed"), "speed", 1.2, 0.4, 2.5, 0.1, AsksFight::n);
            c.line(say("bears", n(Math.ceil(num("health", 100) / 6))));
            if (num("damage", 5) > 0) c.line(say("dies", n(Math.ceil(20 / num("damage", 5)))));
        });
        ask("blows", Icon.BREAK, GOLD).says(this::blows).focus(this::hits).lines(this::zone).card(this::phases);
        ends("won", "won", Icon.STAR, BLUE);
        ends("lost", "lost", Icon.LOOP, VIOLET);
    }

    private String strong() {
        for (int i = 0; i < 3; i++) if (num("health", 100) == HARD[i][0] && num("damage", 5) == HARD[i][1]) return say(NAMES[i]) + "\n" + numbers();
        return numbers();
    }

    private String numbers() {
        return say("health") + ": " + n(num("health", 100)) + "\n" + say("damage") + ": " + n(num("damage", 5));
    }

    // --- how they hit ---

    private List<JsonObject> stages() {
        List<JsonObject> out = list("phases");
        phase = Math.clamp(phase, 0, Math.max(0, out.size() - 1));
        return out;
    }

    private static List<String> moves(JsonObject phase) {
        List<String> out = new ArrayList<>();
        if (phase.get("moves") instanceof JsonArray a) for (JsonElement m : a) out.add(Suggest.text(m.getAsJsonObject(), "kind"));
        return out;
    }

    private String blows() {
        List<String> out = new ArrayList<>();
        for (JsonObject p : stages()) out.add(String.join(", ", moves(p).stream().map(k -> say("blow." + k)).toList()));
        return String.join("\n", out);
    }

    private static int below(JsonObject p) {
        return p.has("below") ? p.get("below").getAsInt() : 100;
    }

    private void phases(Card c) {
        List<JsonObject> all = stages();
        for (int i = 0; i < all.size(); i++) {
            int n = i;
            c.tile(Icon.LOOP, i == 0 ? say("phase.first") : say("phase.at", below(all.get(i))), i == phase, () -> {
                phase = n;
                on.changed();
            });
        }
        if (all.size() < MOST) c.tile(Icon.PLUS, say("phase.more"), false, this::more);
        if (all.isEmpty()) return;
        JsonObject p = all.get(phase);
        c.line(say("phase.does"));
        List<String> now = moves(p);
        for (String b : BLOWS) {
            String[] k = b.split(":");
            c.tile(Icon.valueOf(k[1]), say("blow." + k[0]), now.contains(k[0]), () -> toggle(p, k[0]));
        }
        if (phase > 0) {
            int most = below(all.get(phase - 1)) - 5, least = phase + 1 < all.size() ? below(all.get(phase + 1)) + 5 : 5;
            c.slider(say("phase.below"), below(p) + "%", (below(p) - least) / (double) Math.max(1, most - least), part -> {
                p.addProperty("below", (int) (least + Math.round(part * (most - least) / 5) * 5));
                on.changed();
            });
        }
        double pause = p.has("pause") ? p.get("pause").getAsDouble() : 30;
        c.slider(say("phase.pause"), say("sec", n(pause / 20)), pause / 80, part -> {
            p.addProperty("pause", (int) Math.round(part * 16) * 5);
            on.changed();
        });
        if (phase > 0) c.button(Icon.TRASH, say("phase.less"), () -> {
            remember();
            o().getAsJsonArray("phases").remove(phase--);
            on.changed();
        });
    }

    private void more() {
        remember();
        List<JsonObject> all = stages();
        JsonObject p = new JsonObject();
        int last = all.isEmpty() ? 100 : below(all.get(all.size() - 1));
        if (!all.isEmpty()) p.addProperty("below", Math.max(5, last / 2 / 5 * 5));
        p.addProperty("pause", 20);
        JsonArray moves = new JsonArray();
        JsonObject m = new JsonObject();
        m.addProperty("kind", "spin");
        moves.add(m);
        p.add("moves", moves);
        o().getAsJsonArray("phases").add(p);
        phase = all.size();
        shown = "spin";
        on.changed();
    }

    /** The last one stays: a stage without blows would be a fight without one. */
    private void toggle(JsonObject p, String kind) {
        remember();
        JsonArray moves = p.getAsJsonArray("moves");
        int at = moves(p).indexOf(kind);
        shown = kind;
        if (at < 0) {
            JsonObject m = new JsonObject();
            m.add("kind", new JsonPrimitive(kind));
            moves.add(m);
        } else if (moves.size() > 1) moves.remove(at);
        else on.tell("! " + say("blow.last"));
        on.changed();
    }

    /** They show the blow that was touched last. */
    private Focus hits() {
        return person(text("npc", ""), 0, "mce:boss_" + shown);
    }

    private void zone(SpotLines lines) {
        Vec3 at = hits().at();
        if (at == null) return;
        Vec3 ahead = Vec3.directionFromRotation(0, facing(at));
        switch (shown) {
            case "strike" -> lines.ring(at.add(ahead.scale(2)), 1.9, 0xFFFF7050);
            case "spin" -> lines.ring(at, 4, 0xFFFF7050);
            case "leap" -> lines.ring(at.add(ahead.scale(5)), 3, 0xFFFF7050);
            case "charge" -> lines.way(List.of(at, at.add(ahead.scale(9))), 1.3, 0xFFFF7050);
            case "wave" -> {
                for (int i = 2; i < 12; i += 3) lines.ring(at, i, 0xFFFF7050);
            }
            case "rain" -> {
                for (int i = 0; i < 4; i++) lines.ring(at.add(ahead.yRot(i * 1.6f).scale(3 + i)), 2, 0xFFFF7050);
            }
            default -> {}
        }
    }
}
