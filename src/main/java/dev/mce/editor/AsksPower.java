package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.List;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** What a place without weight, a ray and a shield are asked alike (D282): where, in which colour, for how long. All of them are seen in the picture. */
abstract class AsksPower extends Asks {
    static final int MIDDLE = 0xFFFFD060, EDGE = 0xFF7FB8FF;
    static final String BLUE_ONE = "#7fb8ff";

    private static final String[][] TONES = {
        {"blue", BLUE_ONE}, {"white", "#eef4ff"}, {"warm", "#ffe08a"}, {"green", "#8affa0"}, {"violet", "#c79aff"}, {"red", "#ff6a5a"}
    };

    AsksPower(AskScreen on) {
        super(on);
    }

    // --- where ---

    final Vec3 middle() {
        Vec3 at = origin();
        if (at == null) at = o().has("at") ? world(o().getAsJsonArray("at")) : null;
        if (at == null) at = frame().map(f -> new Vec3(f.x(), f.y(), f.z())).orElse(null);
        return at == null ? Plan.before() : at;
    }

    /** Where it is when that is not written as one place, or null. */
    Vec3 origin() {
        return null;
    }

    final Focus round(double most, double radius) {
        double r = Math.min(most, radius);
        return new Focus(middle(), around(middle(), r), r, List.of());
    }

    /** Its middle, pulled with the mouse. */
    final List<Ask.Mark> mark() {
        return List.of(new Ask.Mark(middle(), "", MIDDLE, this::to, null, null));
    }

    /** It comes to this place. */
    void to(Vec3 at) {
        o().add("at", local(at));
    }

    // --- its colour ---

    final void tones(Card c) {
        String now = text("color", BLUE_ONE);
        for (String[] t : TONES) {
            int rgb = 0xFF000000 | Integer.parseInt(t[1].substring(1), 16);
            int dark = 0xFF000000 | (rgb >> 1 & 0x7F7F7F);
            c.colors(new int[] {dark, rgb, dark, 0}, say("tone." + t[0]), now.equalsIgnoreCase(t[1]), () -> put("color", new JsonPrimitive(t[1])));
        }
        c.button(Icon.PLUS, say("power.tone"), () -> on.pick(row("color")));
    }

    // --- for how long ---

    final Ask time(String off) {
        return ask("power.time", Icon.WAIT, BLUE)
                .says(() -> num("lasts", 0) == 0 ? say("power.stays") : say("power.for", n(num("lasts", 0))))
                .focus(this::all)
                .lines(this::edge)
                .card(c -> {
                    slide(c, say("power.lasts"), "lasts", 0, 0, 300, 5, v -> v == 0 ? say("power.endless") : say("sec", n(v)));
                    slide(c, say("power.comes"), "seconds", usualSeconds(), 0, 20, 0.5, v -> say("sec", n(v)));
                    c.line(say("power.off", net.minecraft.client.resources.language.I18n.get("mce.editor.piece." + off)));
                });
    }

    double usualSeconds() {
        return 2;
    }

    abstract Focus all();

    void edge(SpotLines l) {}

    // --- it is there in the picture ---

    static JsonArray numbers(Vec3 v) {
        JsonArray a = new JsonArray();
        for (double d : new double[] {v.x, v.y, v.z}) a.add(d);
        return a;
    }

    /** What else the picture has to know. */
    void more(JsonObject look) {}

    /** Where it comes from, when it does. */
    Vec3 source() {
        return middle();
    }

    @Override
    void shows() {
        JsonObject what = o().deepCopy(), look = new JsonObject();
        for (String later : List.of("then", "entered", "hit", "broken", "used", "lost", "anchor")) what.remove(later);
        look.add("what", what);
        look.add("at", numbers(middle()));
        look.add("from", numbers(source()));
        look.addProperty("look", true);
        more(look);
        NeoForge.EVENT_BUS.post(new TryPlayEvent("power", true, look.toString()));
    }

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("power", false, "{\"look\":true}"));
    }
}
