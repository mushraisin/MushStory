package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.editor.StudioStage.Focus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;

/** A building comes or goes before all eyes (D90, D280): which one, in which way, how long. It does so in the picture all the time. */
final class AsksBuild extends Asks {
    private static final int ROOM = 0xFFFFD070;

    /** What the server says about the place, and for which one. */
    private JsonObject known = new JsonObject();
    private String asked = "";

    AsksBuild(AskScreen on) {
        super(on);
        session.onBuild = j -> {
            boolean other = !known.has("room") || !known.get("room").equals(j.get("room"));
            known = j;
            on.changed();
            if (other) on.see(true); // the place of the building is known only now
        };
        ask("build.what", Icon.FIELD, GOLD)
                .says(() -> !o().has("build") ? say("none") : called("build", "build") + (known.has("size") ? "\n" + say("build.size", known.get("size").getAsInt()) : ""))
                .lacks(() -> !o().has("build") || !session.known.has("build", text("build", "")))
                .focus(this::all)
                .lines(this::box)
                .card(c -> {
                    c.button(Icon.PLUS, say("build.mark"), () -> {
                        on.form.enter();
                        session.box.start(on, tree, o(), id -> put("build", id));
                    });
                    c.choice(say("build.saved"), called("build", "build"), () -> on.pick(row("build")));
                    c.line(say("build.about"));
                });
        ask("build.does", Icon.PLAY, RED)
                .says(() -> say(is("gone", false) ? "build.goes" : "build.comes") + "\n" + say("build.how." + text("how", "rise")))
                .focus(this::all)
                .lines(this::box)
                .card(c -> {
                    c.tile(Icon.PLUS, say("build.comes"), !is("gone", false), () -> gone(false));
                    c.tile(Icon.TRASH, say("build.goes"), is("gone", false), () -> gone(true));
                    for (String[] h : new String[][] {
                        {"rise", "UP"}, {"fall", "PUT"}, {"spread", "STAR"}, {"sweep", "WAVE"}, {"random", "SPARK"}, {"once", "TRIGGER"}, {"unseen", "EYE"}
                    }) c.tile(Icon.valueOf(h[1]), say("build.how." + h[0]), text("how", "rise").equals(h[0]), () -> put("how", h[0]));
                    if (!text("how", "rise").matches("once|unseen")) slide(c, say("build.seconds"), "seconds", 3, 0.5, 60, 0.5, v -> say("sec", n(v)));
                });
        ask("build.before", Icon.EYE, TEAL)
                .says(() -> !known.has("stands") ? say("none") : say(stands() ? "build.stands" : "build.hidden"))
                .focus(this::all)
                .lines(this::box)
                .card(c -> {
                    c.line(say("build.before.about"));
                    if (known.has("stands")) c.button(stands() ? Icon.CROSS : Icon.CHECK, say(stands() ? "build.hide" : "build.show"), () -> {
                        gone(); // the picture has changed the same blocks
                        session.request("build_turn", "", of());
                    });
                });
        ends("build.then", "then", Icon.STAR, GREEN);
    }

    private void gone(boolean goes) {
        remember();
        if (goes) o().addProperty("gone", true);
        else o().remove("gone");
        on.changed();
    }

    private boolean stands() {
        return known.has("stands") && known.get("stands").getAsBoolean();
    }

    /** As the server wants to be asked. */
    private String of() {
        StringBuilder s = new StringBuilder(text("build", "")).append(' ').append(text("anchor", "-"));
        JsonArray pos = o().get("pos") instanceof JsonArray a ? a : null;
        for (int i = 0; i < 3; i++) s.append(' ').append(pos == null ? 0 : pos.get(i).getAsDouble());
        return s.toString();
    }

    private AABB room() {
        if (!known.has("room")) return null;
        JsonArray r = known.getAsJsonArray("room");
        return new AABB(r.get(0).getAsInt(), r.get(1).getAsInt(), r.get(2).getAsInt(), r.get(3).getAsInt(), r.get(4).getAsInt(), r.get(5).getAsInt());
    }

    private Focus all() {
        AABB r = room();
        return r == null ? Focus.HERE : over(java.util.List.of(new Vec3(r.minX, r.minY, r.minZ), new Vec3(r.maxX, r.maxY, r.maxZ)), java.util.List.of());
    }

    private void box(SpotLines l) {
        if (room() != null) l.box(room(), ROOM);
    }

    // --- it comes in the picture ---

    @Override
    void shows() {
        if (!o().has("build")) return;
        if (!asked.equals(of())) {
            asked = of();
            known = new JsonObject();
            session.request("build", "", asked);
        }
        if (!known.has("blocks") || on.asks("build.before")) {
            gone();
            return;
        }
        JsonObject o = new JsonObject();
        o.addProperty("look", true);
        o.add("blocks", known.get("blocks"));
        o.addProperty("how", text("how", "rise"));
        o.addProperty("gone", is("gone", false));
        o.addProperty("seconds", num("seconds", 3));
        o.addProperty("seed", asked.hashCode());
        NeoForge.EVENT_BUS.post(new TryPlayEvent("build", true, o.toString()));
    }

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("build", false, "{\"look\":true}"));
    }
}
