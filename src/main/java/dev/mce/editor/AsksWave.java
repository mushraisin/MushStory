package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** A wave runs through the ground (D280): from where, how high and fast, what it leaves behind. It runs in the picture all the time. */
final class AsksWave extends Asks {
    private static final int MIDDLE = 0xFFFFD070, EDGE = 0xFF70C8FF;

    /** What ground a wave leaves most often: the block, and what grows on it. */
    private static final Map<String, String[]> READY = new LinkedHashMap<>();

    private static final Map<String, int[]> TONES = Map.of(
            "bloom", new int[] {0xFF6BA53C, 0xFFD8483E, 0xFFF0D048, 0xFF6BA53C},
            "dry", new int[] {0xFF77553B, 0xFF94713F, 0xFF5E4630, 0xFF77553B},
            "snow", new int[] {0xFFF4FBFB, 0xFFD8E8F0, 0xFFFFFFFF, 0xFFF4FBFB},
            "sand", new int[] {0xFFDBD3A0, 0xFF5B8A3A, 0xFFC8BE88, 0xFFDBD3A0},
            "ash", new int[] {0xFF4B4B50, 0xFF5C5C60, 0xFF38383C, 0xFF4B4B50},
            "sculk", new int[] {0xFF0C1D24, 0xFF0B5A64, 0xFF29DFEB, 0xFF0C1D24},
            "crimson", new int[] {0xFF8A1E1E, 0xFFB83A2C, 0xFF5C1414, 0xFF8A1E1E});

    static {
        READY.put("bloom", "grass_block short_grass poppy dandelion cornflower azure_bluet fern".split(" "));
        READY.put("dry", "coarse_dirt dead_bush".split(" "));
        READY.put("snow", "snow_block".split(" "));
        READY.put("sand", "sand dead_bush".split(" "));
        READY.put("ash", "basalt".split(" "));
        READY.put("sculk", "sculk".split(" "));
        READY.put("crimson", "crimson_nylium crimson_roots crimson_fungus".split(" "));
    }

    AsksWave(AskScreen on) {
        super(on);
        ask("land_wave.at", Icon.FIELD, GOLD)
                .says(() -> say("land_wave.radius") + ": " + n(num("radius", 32)) + "\n" + say(is("inward", false) ? "land_wave.in" : "land_wave.out"))
                .focus(this::all)
                .lines(this::ring)
                .marks(() -> List.of(new Ask.Mark(middle(), "", MIDDLE, to -> o().add("at", local(to)), null, null)))
                .puts(a -> put("at", local(a.at())))
                .card(c -> {
                    slide(c, say("land_wave.radius"), "radius", 32, 4, 64, 1, v -> n(v));
                    c.tile(Icon.ARROW, say("land_wave.out"), !is("inward", false), () -> way(false));
                    c.tile(Icon.BACK, say("land_wave.in"), is("inward", false), () -> way(true));
                });
        ask("land_wave.how", Icon.WAVE, RED)
                .says(() -> say("land_wave.height") + ": " + n(num("height", 1.2)) + "\n" + say("land_wave.speed") + ": " + n(num("speed", 12)))
                .focus(this::all)
                .lines(this::ring)
                .card(c -> {
                    slide(c, say("land_wave.height"), "height", 1.2, 0, 4, 0.1, v -> v == 0 ? say("land_wave.flat") : n(v));
                    slide(c, say("land_wave.speed"), "speed", 12, 2, 40, 1, v -> n(v));
                    slide(c, say("land_wave.times"), "times", 1, 1, 10, 1, v -> n(v));
                    if (num("times", 1) > 1) slide(c, say("land_wave.gap"), "gap", 1.5, 0.5, 20, 0.5, v -> say("sec", n(v)));
                });
        ask("land_wave.leaves", Icon.GROW, GREEN)
                .says(this::leaves)
                .thing(() -> o().has("block") ? new ItemStack(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(text("block", "")))) : ItemStack.EMPTY)
                .fields("plants")
                .focus(this::all)
                .lines(this::ring)
                .card(c -> {
                    c.tile(Icon.CROSS, say("land_wave.same"), !o().has("block") && !o().has("plants"), () -> ground(null));
                    READY.forEach((name, all) -> c.colors(TONES.get(name), say("land_wave." + name), name.equals(ready()), () -> ground(all)));
                    c.choice(say("land_wave.block"), o().has("block") ? on.form.values.name("block", text("block", "")) : say("nothing"), () -> on.pick(row("block")));
                    if (o().has("plants")) slide(c, say("land_wave.thick"), "thick", 0.3, 0.05, 1, 0.05, v -> Math.round(v * 100) + "%");
                    c.line(say("land_wave.about"));
                });
        ask("land_wave.who", Icon.NPC, VIOLET)
                .says(() -> say(is("throws", true) ? "land_wave.throws" : "land_wave.calm") + "\n" + say("harm.has", n(num("harm", 0) / 2)))
                .focus(this::all)
                .lines(this::ring)
                .card(c -> {
                    c.button(is("throws", true) ? Icon.CHECK : Icon.CROSS, say("land_wave.throws"), () -> turn("throws", true));
                    slide(c, say("harm"), "harm", 0, 0, 20, 1, v -> say("hearts", n(v / 2)));
                });
        ends("land_wave.then", "then", Icon.STAR, BLUE);
    }

    private void way(boolean in) {
        remember();
        if (in) o().addProperty("inward", true);
        else o().remove("inward");
        on.changed();
    }

    private Vec3 middle() {
        Vec3 at = o().has("at") ? world(o().getAsJsonArray("at")) : null;
        if (at == null) at = frame().map(f -> new Vec3(f.x(), f.y(), f.z())).orElse(null);
        return at == null ? Plan.before() : at;
    }

    private Focus all() {
        double r = Math.min(18, num("radius", 32));
        return new Focus(middle(), around(middle(), r), r, List.of());
    }

    private void ring(SpotLines l) {
        l.ring(middle(), num("radius", 32), EDGE);
    }

    // --- what it leaves ---

    private String leaves() {
        String ready = ready();
        if (!ready.isEmpty()) return say("land_wave." + ready);
        if (o().has("block")) return on.form.values.name("block", text("block", ""));
        return say(o().has("plants") ? "land_wave.plants" : "land_wave.same");
    }

    /** Which of the usual ones it is now. */
    private String ready() {
        for (var e : READY.entrySet()) if (is(e.getValue())) return e.getKey();
        return "";
    }

    private boolean is(String[] all) {
        return text("block", "").equals("minecraft:" + all[0]) && plants(all).equals(o().get("plants") instanceof JsonArray a ? a : new JsonArray());
    }

    private static JsonArray plants(String[] all) {
        JsonArray out = new JsonArray();
        for (int i = 1; i < all.length; i++) out.add(new JsonPrimitive("minecraft:" + all[i]));
        return out;
    }

    private void ground(String[] all) {
        remember();
        o().remove("block");
        o().remove("plants");
        o().remove("thick");
        if (all != null) {
            o().addProperty("block", "minecraft:" + all[0]);
            if (all.length > 1) o().add("plants", plants(all));
            if (all.length == 2) o().addProperty("thick", 0.05); // dead bushes stand alone
        }
        on.changed();
    }

    // --- it runs in the picture ---

    @Override
    void shows() {
        JsonObject o = o().deepCopy();
        o.remove("then");
        Vec3 m = middle();
        JsonArray at = new JsonArray();
        for (double v : new double[] {m.x, m.y, m.z}) at.add(v);
        o.add("middle", at);
        o.addProperty("look", true);
        NeoForge.EVENT_BUS.post(new TryPlayEvent("land_wave", true, o.toString()));
    }

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("land_wave", false, "{\"look\":true}"));
    }
}
