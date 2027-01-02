package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** The ground opens (D280): along which line, how wide and deep, what is on its floor. It opens in the picture again and again. */
final class AsksRift extends Asks {
    private static final int LINE = 0xFFFF7A50;
    private static final int MOST = 24;
    /** What lies on its floor most often. */
    private static final Map<String, int[]> FLOORS = new LinkedHashMap<>();

    static {
        FLOORS.put("lava", new int[] {0xFFD4591A, 0xFFF0A03C, 0xFFB43C10, 0xFFD4591A});
        FLOORS.put("water", new int[] {0xFF2F5FC8, 0xFF4C82E8, 0xFF2448A0, 0xFF2F5FC8});
        FLOORS.put("shroomlight", new int[] {0xFFF09A48, 0xFFFFC878, 0xFFD87430, 0xFFF09A48});
        FLOORS.put("amethyst_block", new int[] {0xFF8561C0, 0xFFB48CF0, 0xFF6A48A0, 0xFF8561C0});
        FLOORS.put("magma_block", new int[] {0xFF8E3F1F, 0xFFE07828, 0xFF3C2018, 0xFF8E3F1F});
        FLOORS.put("powder_snow", new int[] {0xFFF8FDFD, 0xFFDCECF4, 0xFFFFFFFF, 0xFFF8FDFD});
    }

    AsksRift(AskScreen on) {
        super(on);
        ask("rift.line", Icon.FIELD, RED)
                .says(() -> way("points").size() < 2 ? say("none") : say("rift.long", n(length(way("points")))))
                .lacks(() -> way("points").size() < 2)
                .focus(this::all)
                .lines(this::line)
                .marks(() -> points("points", 2, LINE))
                .puts(a -> {
                    if (way("points").size() < MOST) point("points", a.at());
                })
                .card(c -> {
                    c.line(say("rift.about"));
                    if (!way("points").isEmpty()) c.button(Icon.CROSS, say("rift.anew"), () -> put("points", new JsonArray()));
                });
        ask("rift.size", Icon.ARROW, GOLD)
                .says(() -> say("rift.width") + ": " + n(num("width", 4)) + "\n" + say("rift.depth") + ": " + n(num("depth", 14)))
                .focus(this::all)
                .lines(this::line)
                .card(c -> {
                    slide(c, say("rift.width"), "width", 4, 1, 16, 0.5, v -> n(v));
                    slide(c, say("rift.depth"), "depth", 14, 2, 48, 1, v -> n(v));
                    slide(c, say("rift.seconds"), "seconds", 5, 0, 60, 0.5, v -> say("sec", n(v)));
                });
        ask("rift.inside", Icon.FIT, VIOLET)
                .says(() -> o().has("inside") ? on.form.values.name("block", text("inside", "")) : say("rift.dark"))
                .focus(this::all)
                .lines(this::line)
                .card(c -> {
                    c.tile(Icon.CROSS, say("rift.dark"), !o().has("inside"), () -> inside(null));
                    FLOORS.forEach((b, tones) -> c.colors(
                            tones, say("rift." + b), text("inside", "").equals("minecraft:" + b), () -> inside("minecraft:" + b)));
                    c.button(Icon.PLUS, say("rift.other"), () -> on.pick(row("inside")));
                    if (o().has("inside")) slide(c, say("rift.fill"), "fill", 2, 1, Math.max(2, num("depth", 14) - 1), 1, v -> n(v));
                });
        ask("rift.closes", Icon.WAIT, BLUE)
                .says(() -> num("open", 0) == 0 ? say("rift.stays") : say("rift.after", n(num("open", 0))))
                .focus(this::all)
                .lines(this::line)
                .card(c -> {
                    slide(c, say("rift.open"), "open", 0, 0, 120, 1, v -> v == 0 ? say("rift.stays") : say("sec", n(v)));
                    c.line(say("rift.close.about"));
                });
        ends("rift.fell", "fell", Icon.ALERT, TEAL);
        ends("rift.then", "then", Icon.STAR, GREEN);
    }

    private void inside(String block) {
        remember();
        if (block == null) o().remove("inside");
        else o().addProperty("inside", block);
        on.changed();
    }

    private Focus all() {
        return over(way("points"), List.of());
    }

    private void line(SpotLines l) {
        l.way(way("points"), num("width", 4) / 2, LINE);
    }

    // --- it opens in the picture ---

    @Override
    void shows() {
        List<Vec3> way = way("points");
        if (way.size() < 2 || on.asks("rift.line")) { // the ground is clicked there
            gone();
            return;
        }
        JsonObject o = o().deepCopy();
        o.remove("then");
        o.remove("fell");
        JsonArray at = new JsonArray();
        for (Vec3 v : way) {
            JsonArray a = new JsonArray();
            for (double d : new double[] {v.x, v.y, v.z}) a.add(d);
            at.add(a);
        }
        o.add("way", at);
        o.addProperty("look", true);
        NeoForge.EVENT_BUS.post(new TryPlayEvent("rift", true, o.toString()));
    }

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("rift", false, "{\"look\":true}"));
    }
}
