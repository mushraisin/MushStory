package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.client.effect.EffectEvent;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Grip;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.timeline.EffectMath;
import dev.mce.runtime.timeline.Place;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.DoubleFunction;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/**
 * What goes along with an animation (D62): sounds, effects and shakes in a row under its keys. A mark is
 * pulled in time, and all about the picked one is in a panel beside the numbers.
 */
final class AnimEvents {
    static final int HEIGHT = 14;
    private static final int NONE = -1;

    private final DocTree tree;
    private final DopeSheet.Host host;
    private final DopeSheet sheet;
    private final SuggestBox box;
    private final KeyPanel panel;
    private int width, top, picked = NONE;
    private boolean held, moved;

    AnimEvents(
            DocTree tree, DopeSheet.Host host, DopeSheet sheet, Suggest.Known known, SuggestBox box, Runnable changed) {
        this.tree = tree;
        this.host = host;
        this.sheet = sheet;
        this.box = box;
        panel = new KeyPanel(tree, known, box, changed, null);
    }

    private List<JsonObject> all() {
        if (!tree.doc.has("events")) return List.of();
        return tree.doc.getAsJsonArray("events").asList().stream()
                .map(JsonElement::getAsJsonObject)
                .toList();
    }

    private static int time(JsonObject e) {
        return SceneKeys.number(e, "t");
    }

    /** @param high where the panel of the picked one begins */
    void layout(int width, int top, int high, int right, boolean open) {
        this.width = width;
        this.top = open ? top : Integer.MAX_VALUE;
        if (picked >= all().size()) picked = NONE;
        boolean shows = open && picked != NONE;
        panel.layout(right, high, top - 60, shows ? all().get(picked) : null, "events[" + picked + "]");
    }

    private boolean onLane(double my) {
        return my >= top && my < top + HEIGHT;
    }

    boolean over(double mx, double my) {
        return onLane(my) || panel.over(mx, my);
    }

    private int at(double mx, double my) {
        if (!onLane(my)) return NONE;
        int best = NONE;
        double near = 6;
        for (int i = 0; i < all().size(); i++) {
            double far = Math.abs(sheet.x(time(all().get(i))) - mx);
            if (far >= near) continue;
            near = far;
            best = i;
        }
        return best;
    }

    // --- the mouse ---

    boolean click(double mx, double my, int now) {
        if (panel.click(mx, my)) return true;
        if (!onLane(my)) return false;
        if (mx < DopeSheet.LEFT) {
            offer(now);
            return true;
        }
        picked = at(mx, my);
        held = picked != NONE;
        moved = false;
        host.seek(held ? time(all().get(picked)) : sheet.time(mx));
        return true;
    }

    /** Asks what shall happen at the time mark. */
    private void offer(int now) {
        List<Suggest.Option> kinds = PropPieces.EVENTS.stream()
                .map(p -> new Suggest.Option(p.label(), I18n.get("mce.editor.piece." + p.label())))
                .toList();
        box.near(DopeSheet.LEFT, top);
        box.open(kinds, o -> {
            JsonObject made = JsonParser.parseString(
                            PropPieces.EVENTS.get(kinds.indexOf(o)).json())
                    .getAsJsonObject();
            made.addProperty("t", now);
            host.begin();
            List<JsonObject> next = new ArrayList<>(all());
            next.add(made);
            put(next, made);
        });
    }

    /** Keeps them in the order of time. */
    private void put(List<JsonObject> next, JsonObject mine) {
        next.sort(Comparator.comparingInt(AnimEvents::time));
        JsonArray out = new JsonArray();
        next.forEach(out::add);
        if (next.isEmpty()) tree.doc.remove("events");
        else tree.doc.add("events", out);
        picked = NONE;
        for (int i = 0; i < next.size(); i++) if (next.get(i) == mine) picked = i;
        host.length(host.length()); // says that it changed
    }

    boolean drag(double mx) {
        if (panel.drag(mx)) return true;
        if (!held) return false;
        JsonObject mine = all().get(picked);
        int to = Math.clamp(sheet.time(mx), 0, host.length());
        if (to == time(mine)) return true;
        if (!moved) host.begin();
        moved = true;
        mine.addProperty("t", to);
        put(new ArrayList<>(all()), mine);
        host.seek(to);
        return true;
    }

    void release() {
        held = false;
        panel.release();
    }

    boolean scroll(double mx, double my, int way) {
        return panel.scroll(mx, my, -way);
    }

    // --- the keyboard ---

    boolean type(char c) {
        return panel.type(c);
    }

    boolean key(int code) {
        if (panel.key(code)) return true;
        if (picked == NONE || code != GLFW.GLFW_KEY_DELETE) return false;
        host.begin();
        List<JsonObject> next = new ArrayList<>(all());
        next.remove(picked);
        put(next, null);
        return true;
    }

    // --- heard and seen ---

    /** Plays the sounds of one moment. */
    static void sound(AnimDef anim, int now) {
        if (anim == null) return;
        for (AnimDef.Event e : anim.events())
            if (e.t() == now)
                e.sound()
                        .ifPresent(s -> Minecraft.getInstance()
                                .getSoundManager()
                                .play(SimpleSoundInstance.forUI(
                                        SoundEvent.createVariableRangeEvent(s), 1, (float) e.volume())));
    }

    /** The effects that are in the air at a moment, around a figure. */
    static List<EffectMath.Dot> dots(AnimDef anim, double now, DoubleFunction<BodyPose> pose) {
        List<EffectMath.Dot> out = new ArrayList<>();
        if (anim == null) return out;
        for (AnimDef.Event e : anim.events()) {
            if (e.effect().isEmpty() || now < e.t()) continue;
            EffectDef def =
                    NeoForge.EVENT_BUS.post(new EffectEvent(e.effect().get())).def();
            if (def == null) continue;
            DoubleFunction<Place> where =
                    t -> e.at().map(spot -> Grip.of(new Touches.Body(V3.ZERO, 0, 0, 0, pose.apply(e.t() + t)), spot))
                            .orElse(Place.HERE);
            EffectMath.dots(new EffectMath.Run(def, def.ticks(), 7, 1, where), now - e.t(), out);
        }
        return out;
    }

    // --- drawing ---

    void render(GuiGraphics g, Font font, double mx, double my) {
        boolean lane = onLane(my), add = lane && mx < DopeSheet.LEFT;
        Ui.panel(g, 8, top, width - 8, top + HEIGHT);
        Icon.PLUS.draw(g, 13, top + 3, add ? Ui.text() : Ui.green());
        String name = Ui.fit(font, I18n.get("mce.editor.pose.events"), DopeSheet.LEFT - 32);
        g.drawString(font, name, 25, top + 3, add ? Ui.text() : Ui.soft(), false);
        int hot = held ? picked : at(mx, my);
        for (int i = 0; i < all().size(); i++) {
            JsonObject e = all().get(i);
            float x = sheet.x(time(e));
            if (x < DopeSheet.LEFT || x > width - 12) continue;
            Icon icon = e.has("effect") || e.has("particle") ? Icon.EFFECT : e.has("sound") ? Icon.SOUND : Icon.SPARK;
            int color = i == picked ? Ui.gold() : i == hot ? Ui.text() : Ui.soft();
            icon.draw(g, x, top + HEIGHT / 2f, 9, 0, color, false);
        }
        panel.render(g, font, mx, my);
    }
}
