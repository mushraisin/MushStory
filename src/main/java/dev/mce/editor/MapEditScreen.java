package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.play.ChartLand;
import dev.mce.client.play.ChartLater;
import dev.mce.client.play.ChartStage;
import dev.mce.client.ui.Deco;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * The places of a map on the map itself (D106): a click on the land makes one, a place is moved with the mouse, a click on
 * it opens it.
 */
final class MapEditScreen extends Screen {
    private static final int LEAST = 128, MOST = 4096;

    /** @param at in the world */
    private record Spot(int index, String name, String icon, Vec3 at) {}

    private final Screen back;
    private final EditorSession session;
    private final DocTree tree;
    private final String path, look;
    private final IntConsumer opens;
    private final ChartStage stage;

    private int x0, z0, size, asks, age;
    private final ChartLater later;
    private boolean more = true;
    private List<Spot> spots = List.of();
    private Spot hot, held;
    private int picked = -1;
    private Vec3 to;
    private boolean moves, turns;
    /** The name of the picked place, written at the bottom. */
    private EditBox name;

    private double pressX, pressY;

    /** @param opens shows one of the places in the window this one came from */
    MapEditScreen(Screen back, EditorSession session, DocTree tree, String path, IntConsumer opens) {
        super(Component.translatable("mce.editor.map.edit"));
        this.back = back;
        this.session = session;
        this.tree = tree;
        this.path = path;
        this.opens = opens;
        JsonObject o = action();
        look = o.has("look") ? o.get("look").getAsString() : "mist";
        stage = new ChartStage(look);
        later = new ChartLater(stage, look);
        read();
        around(0);
    }

    private JsonObject action() {
        return Form.row(tree, path).value().getAsJsonObject();
    }

    private Optional<AnchorFrame> frame(String anchor) {
        return session.known.place(anchor, Minecraft.getInstance().level);
    }

    private void read() {
        List<Spot> out = new ArrayList<>();
        if (action().get("places") instanceof JsonArray all)
            for (int i = 0; i < all.size(); i++) {
                JsonObject o = all.get(i).getAsJsonObject();
                V3 pos = V3.ZERO;
                if (o.has("pos"))
                    pos = V3.CODEC.parse(JsonOps.INSTANCE, o.get("pos")).getOrThrow();
                Vec3 at;
                if (o.has("anchor")) {
                    var f = frame(o.get("anchor").getAsString());
                    if (f.isEmpty()) continue; // not in this world
                    V3 w = f.get().toWorld(pos);
                    at = new Vec3(w.x(), w.y(), w.z());
                } else at = Minecraft.getInstance().player.position().add(pos.x(), pos.y(), pos.z());
                String key = o.has("name") ? o.get("name").getAsString() : "";
                out.add(new Spot(
                        i,
                        tree.text.getOrDefault(key, key),
                        o.has("icon") ? o.get("icon").getAsString() : "",
                        at));
            }
        spots = out;
    }

    /** The place goes to a point of the world. */
    private void put(int index, Vec3 at) {
        DocTree.Row r = Form.row(tree, path + ".places[" + index + "]");
        JsonObject o = r.value().getAsJsonObject().deepCopy();
        double x = Math.floor(at.x) + 0.5, z = Math.floor(at.z) + 0.5;
        if (!o.has("anchor")) o.addProperty("anchor", anchor()); // else it would be counted from the player
        V3 local = frame(o.get("anchor").getAsString()).orElseThrow().toLocal(new V3(x, at.y, z));
        JsonArray pos = new JsonArray();
        for (double v : new double[] {local.x(), local.y(), local.z()}) pos.add(Math.round(v * 100) / 100.0);
        o.add("pos", pos);
        tree.replace(r, o);
        read();
    }

    /** What new places are counted from: as the others of this map, or a new point where the author stands. */
    private String anchor() {
        if (action().get("places") instanceof JsonArray all)
            for (JsonElement e : all)
                if (e.getAsJsonObject().has("anchor")
                        && frame(e.getAsJsonObject().get("anchor").getAsString())
                                .isPresent())
                    return e.getAsJsonObject().get("anchor").getAsString();
        String name = tree.ns.replaceAll("[^a-z0-9_]", "_") + "_map";
        if (frame(name).isEmpty()) session.known.anchor(name);
        return name;
    }

    private void make(Vec3 at) {
        String anchor = anchor();
        DocTree.Row list = Form.row(tree, path + ".places");
        if (list == null) {
            tree.put(Form.row(tree, path), "places", new JsonArray());
            list = Form.row(tree, path + ".places");
        }
        JsonArray all = list.value().getAsJsonArray();
        JsonObject made =
                Pieces.make(MapPieces.PLACES.get(0), tree, session.known, all).getAsJsonObject();
        made.addProperty("anchor", anchor);
        tree.add(list, made);
        put(all.size() - 1, at);
        pick(all.size() - 1);
        setFocused(name); // its name is written at once
        name.setFocused(true);
    }

    // --- the land ---

    /** @param by one step wider, or closer when it is below 0 */
    private void around(int by) {
        double ax = Minecraft.getInstance().player.getX(),
                bx = ax,
                az = Minecraft.getInstance().player.getZ(),
                bz = az;
        if (!spots.isEmpty()) {
            ax = spots.stream().mapToDouble(s -> s.at.x).min().orElse(ax);
            bx = spots.stream().mapToDouble(s -> s.at.x).max().orElse(bx);
            az = spots.stream().mapToDouble(s -> s.at.z).min().orElse(az);
            bz = spots.stream().mapToDouble(s -> s.at.z).max().orElse(bz);
        }
        int fits = Mth.smallestEncompassingPowerOfTwo((int) Math.max(bx - ax, bz - az) + 80);
        if (size == 0) size = Mth.clamp(fits, LEAST * 2, MOST);
        else size = Mth.clamp(by > 0 ? size * 2 : size / 2, LEAST, MOST);
        x0 = Math.floorDiv((int) ((ax + bx) / 2) - size / 2 + 8, 16) * 16;
        z0 = Math.floorDiv((int) ((az + bz) / 2) - size / 2 + 8, 16) * 16;
        more = true;
        ask();
    }

    private void ask() {
        session.request("land", "", x0 + " " + z0 + " " + size + (look.equals("mist") ? " 256" : " 128"));
    }

    void land(JsonObject o) {
        if (o.get("x").getAsInt() != x0
                || o.get("z").getAsInt() != z0
                || o.get("size").getAsInt() != size) return;
        more = o.get("more").getAsBoolean();
        boolean flat = !look.equals("table") && !look.equals("mist");
        int x = x0, z = z0, wide = size, step = o.get("step").getAsInt();
        String told = o.get("land").getAsString();
        List<Vec3> at = spots.stream().map(p -> p.at).toList();
        later.show(
                () -> {
                    ChartLand l = new ChartLand(told, x, z, step, wide, flat);
                    for (Vec3 p : at) l.clear(p.x, p.z);
                    return l;
                },
                was -> {
                    if (was != null && was.x0 == x && was.z0 == z && was.cells * was.step == wide) return;
                    stage.focus = ChartLater.middle(stage.land);
                    stage.away = stage.land.cells * 1.45f;
                });
    }

    /** The point of the world a point of the map stands for; it is on the ground. */
    private Vec3 world(Vec3 at) {
        ChartLand l = stage.land;
        int x = Mth.clamp(Mth.floor(at.x), 0, l.cells - 1), z = Mth.clamp(Mth.floor(at.z), 0, l.cells - 1);
        return new Vec3(l.x0 + at.x * l.step, l.real[z * l.cells + x] + 1, l.z0 + at.z * l.step);
    }

    // --- the window ---

    @Override
    protected void init() {
        session.onLand = this::land;
        int y = height - 24;
        button("mce.editor.map.wider", width - 330, y, 104, Icon.WORLD, () -> around(1));
        button("mce.editor.map.closer", width - 222, y, 104, Icon.GOAL, () -> around(-1));
        button("gui.back", width - 114, y, 104, Icon.BACK, this::onClose);
        name = new EditBox(
                font, 10, y, Math.min(200, width - 350), 18, Component.translatable("mce.editor.key.place.name"));
        name.setMaxLength(60);
        addRenderableWidget(name);
        pick(picked);
    }

    private void button(String text, int x, int y, int w, Icon icon, Runnable does) {
        addRenderableWidget(new UiButton(Component.translatable(text), x, y, w, 18, does).icon(icon));
    }

    @Override
    public void tick() {
        age++;
        if (more && !later.busy() && ++asks % 10 == 0) ask();
    }

    /** The name of the place before is kept. */
    private void pick(int i) {
        named();
        picked = i;
        name.visible = i >= 0;
        name.setFocused(false);
        setFocused(null);
        DocTree.Row r = i < 0 ? null : Form.row(tree, path + ".places[" + i + "].name");
        name.setEditable(r != null);
        String now = r == null ? "" : tree.editText(r);
        name.setValue(now.equals("...") ? "" : now);
        name.setHint(Component.translatable("mce.editor.key.place.name"));
        name.moveCursorToStart(false);
    }

    private void named() {
        DocTree.Row r = picked < 0 ? null : Form.row(tree, path + ".places[" + picked + "].name");
        if (r == null || !name.visible) return;
        if (name.getValue().isBlank() || name.getValue().equals(tree.editText(r))) return;
        tree.set(r, name.getValue().strip());
        read();
    }

    private Spot at(double mx, double my) {
        Spot best = null;
        double near = 14;
        for (Spot s : spots) {
            Vec3 p = stage.seen(stage.land.spot(s.at.x, s.at.z).add(0, 2.5 * stage.scale(), 0));
            double d = Math.hypot(p.x - mx, p.y - my);
            if (d < near) {
                near = d;
                best = s;
            }
        }
        return best;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        g.fill(0, 0, width, height, 0xFF010102);
        if (stage.land != null) {
            stage.rise = 1000;
            double low = stage.ground(stage.focus.x, stage.focus.z).y - stage.focus.y;
            stage.focus = stage.focus.add(0, low * 0.2, 0);
            stage.aim(width, height);
            if (held == null && !moves && !turns) hot = at(mx, my);
            if (held != null) to = stage.under(mx, my);
            List<ChartStage.Piece> all = new ArrayList<>();
            for (Spot s : spots) {
                boolean on = s == hot || s.index == picked;
                Vec3 p = s == held && to != null ? to.add(0, 2 * stage.scale(), 0) : stage.land.spot(s.at.x, s.at.z);
                all.add(new ChartStage.Piece(p, ChartStage.item(s.icon), on ? 6.6f : 5.6f, 0, 20 - stage.turn));
            }
            stage.draw(g, all, null, 0, List.of(), 6000);
            for (Spot s : spots) {
                Vec3 p = s == held && to != null ? to : stage.land.spot(s.at.x, s.at.z);
                Vec3 at = stage.seen(p.add(0, -0.6, 0));
                String called = s.index == picked && !name.getValue().isBlank() ? name.getValue() : s.name;
                int w = Ui.ink(font, called), x = (int) at.x - w / 2, y = (int) at.y + 5;
                g.fill(x - 4, y - 3, x + w + 4, y + 10, 0xC0060A16);
                g.drawString(font, called, x, y, s.index == picked ? Ui.gold() : s == hot ? -1 : Ui.text());
            }
        }
        g.fill(0, 0, width, 22, 0xC0060A16);
        g.fill(0, height - 30, width, height, 0xC0060A16);
        Deco.title(g, font, title.getString() + (tree.dirty ? " *" : ""), 10, 7);
        String wide = I18n.get("mce.editor.map.size", size) + (more ? " ..." : "");
        g.drawString(font, wide, width - 10 - font.width(wide), 7, Ui.soft());
        String tip = I18n.get(picked >= 0 ? "mce.editor.map.tip.place" : "mce.editor.map.tip");
        g.drawString(font, tip, (width - font.width(tip)) / 2, 7, Ui.soft());
        for (var r : renderables) r.render(g, mx, my, partial);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button) || stage.land == null) return true;
        if (name.isFocused()) pick(picked);
        pressX = mx;
        pressY = my;
        if (button == 1) turns = true;
        else {
            held = at(mx, my);
            moves = held == null;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (stage.land == null) return true;
        if (turns) stage.turned(dx, dy);
        else if (moves) stage.moved(mx, my, dx, dy);
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        boolean click = Math.hypot(mx - pressX, my - pressY) < 3;
        if (stage.land != null && button == 0) {
            Vec3 at = stage.under(mx, my);
            if (held != null && click && held.index == picked) {
                int i = picked;
                onClose();
                opens.accept(i);
            } else if (held != null) {
                pick(held.index);
                if (!click && stage.land.known(Mth.floor(at.x), Mth.floor(at.z))) put(held.index, world(at));
            } else if (moves && click) {
                if (picked >= 0) pick(-1);
                else if (stage.land.known(Mth.floor(at.x), Mth.floor(at.z))) make(world(at));
            }
        }
        held = null;
        to = null;
        moves = turns = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (stage.land != null) stage.zoomed(sy);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (name.isFocused()) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) pick(picked);
            else name.keyPressed(key, scan, mods);
            return true;
        }
        if (key == GLFW.GLFW_KEY_DELETE && picked >= 0) {
            int i = picked;
            pick(-1);
            tree.remove(Form.row(tree, path + ".places[" + i + "]"));
            read();
            return true;
        }
        if (tree.history.key(tree, key, mods)) {
            picked = -1; // what is written belongs to the state before
            pick(-1);
            if (Form.row(tree, path) == null) onClose();
            else read();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void removed() {
        session.onLand = o -> {};
        later.gone();
    }

    @Override
    public void onClose() {
        if (Form.row(tree, path) != null) named();
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
