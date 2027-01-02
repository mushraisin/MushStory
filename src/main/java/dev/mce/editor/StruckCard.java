package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Prop;
import dev.mce.data.model.V3;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A thing of a live scene that players can strike (D278): how many blows it bears, and how large it is for them. */
final class StruckCard {
    private static final int POINTS = 64;
    private static final double HITS = 3, WIDE = 0.8, MOST_HITS = 200, MOST_WIDE = 16;

    private final TimelineScreen s;

    StruckCard(TimelineScreen s) {
        this.s = s;
    }

    private static String t(String key, Object... with) {
        return I18n.get("mce.editor.cut.thing.target" + key, with);
    }

    private static double number(JsonObject o, String field, double usual) {
        return o.has(field) ? o.get(field).getAsDouble() : usual;
    }

    void tile(Card card, JsonObject prop) {
        boolean on = prop.has("target");
        card.tile(Icon.MARK, t(""), on, () -> {
            s.history.remember(s.tree);
            if (on) prop.remove("target");
            else {
                JsonObject made = new JsonObject();
                made.addProperty("hits", (int) HITS);
                prop.add("target", made);
            }
            s.edited();
            s.told.say(t(on ? ".off" : ".on"));
        });
    }

    void sliders(Card card, JsonObject prop) {
        if (!(prop.get("target") instanceof JsonObject o)) return;
        double hits = number(o, "hits", HITS), wide = number(o, "wide", WIDE);
        card.slider(t(".hits"), Card.number(hits), Math.cbrt(hits / MOST_HITS), p -> {
            o.addProperty("hits", (int) Math.max(1, Math.round(p * p * p * MOST_HITS)));
            s.changed();
        });
        card.slider(t(".wide"), Card.number(wide), Math.sqrt(wide / MOST_WIDE), p -> {
            o.addProperty("wide", Math.max(0.2, Math.round(p * p * MOST_WIDE * 10) / 10.0));
            s.changed();
        });
    }

    /** A ring around what can be struck, as wide as it is. */
    void render(GuiGraphics g, Projection screen) {
        if (s.line() == null) return;
        var props = s.line().props();
        for (Prop p : props.all()) {
            if (p.target().isEmpty()) continue;
            var seen = props.at(p.id(), s.time, props.rough()).filter(x -> x.visible()).orElse(null);
            if (seen == null) continue;
            V3 at = s.place.frame().toWorld(seen.origin().point(p.turnsAround()));
            ring(g, screen, new Vec3(at.x(), at.y(), at.z()), p.target().get().wide() * seen.scale().x(), p.id().equals(s.view.picked));
        }
    }

    private void ring(GuiGraphics g, Projection screen, Vec3 at, double wide, boolean picked) {
        Vector3f to = at.subtract(screen.eye()).toVector3f();
        if (to.length() < wide) return;
        Vector3f right = new Vector3f(to).cross(0, 1, 0);
        if (right.lengthSquared() < 1e-4f) right.set(1, 0, 0);
        right.normalize();
        Vector3f top = new Vector3f(right).cross(to).normalize();
        for (int i = 0; i < POINTS; i++) {
            double a = 2 * Math.PI * i / POINTS, x = wide * Math.cos(a), y = wide * Math.sin(a);
            var spot = screen.of(s.width, s.height, at.add(right.x * x + top.x * y, right.y * x + top.y * y, right.z * x + top.z * y));
            if (spot.behind()) continue;
            int px = Math.round(spot.x() + s.width / 2f), py = Math.round(spot.y() + s.height / 2f);
            g.fill(px, py, px + 1, py + 1, picked ? Ui.gold() : Ui.fade(Ui.red(), 0.8f));
        }
    }
}
