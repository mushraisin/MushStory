package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.data.expr.Expr;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.Uses;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Where an event happens is seen and chosen in the world; what is written into the file follows by itself (D142). */
final class SpotEdit {
    /** Nearer than this the author sees it by turning round. */
    private static final double NEAR = 12;
    /** Whoever comes over marked blocks of the floor is still in the place while jumping. */
    private static final double TALL = 3;

    private static final double USUAL = 3;

    private final EditorSession session;
    private final DocTree tree;
    final Spots spots;
    /** What the place belongs to: the event, or an action in it (D181). */
    private JsonObject on;

    /** Writes the document down; a character is put into the world only after that. */
    Runnable saves = () -> {};

    SpotEdit(EditorSession session, DocTree tree) {
        this.session = session;
        this.tree = tree;
        on = tree.doc;
        spots = new Spots(session, tree);
    }

    /** A new character asks who it is, a new world where it leads, a new event asks for its block or place at once; {@code then} goes on, also when nothing was clicked. */
    static void first(EditorSession session, DocTree tree, Runnable then) {
        if (tree.kind.equals("npc")) {
            Newcomer.begin(tree, tree.name(), session);
            PersonScreen.ask(session, tree, true, () -> {
                session.add(tree, tree.name()); // talks and quests made from here on know them
                then.run();
            });
            return;
        }
        if (tree.kind.equals("realm") && !tree.doc.has("anchor")) {
            Places.pick(Minecraft.getInstance().screen, session, "mce.editor.studio.realm.where", "", to -> {
                tree.doc.addProperty("anchor", to);
                then.run();
            });
            return;
        }
        if (tree.kind.equals("trigger") && asks(tree.doc.get("require"))) {
            new SpotEdit(session, tree).where(tree.doc.getAsJsonObject("require"), then);
            return;
        }
        if (!tree.kind.equals("trigger") || !tree.doc.has("shape")) {
            then.run();
            return;
        }
        SpotEdit e = new SpotEdit(session, tree);
        Screen back = Minecraft.getInstance().screen;
        session.spot.start(back, e.mode(), null, USUAL, false, pick -> {
            pick.ifPresent(e::take);
            then.run();
        });
    }

    /** Whether it is a condition about a place (D178). */
    static boolean asks(JsonElement c) {
        return c instanceof JsonObject o && o.has("fn") && Expr.There.KEYS.containsKey(Suggest.text(o, "fn"));
    }

    /** The place a condition is about is shown in the world; {@code then} goes on, also when nothing was clicked. */
    void where(JsonObject c, Runnable then) {
        boolean block = !c.has("range");
        double wide = block ? USUAL : c.get("range").getAsDouble();
        Screen back = Minecraft.getInstance().screen;
        session.spot.start(
                back, block ? SpotPick.Mode.BLOCK : SpotPick.Mode.PLACE, null, wide, false, pick -> {
                    pick.ifPresent(p -> {
                        var level = Minecraft.getInstance().level;
                        tree.history.remember(tree);
                        String own = PlaceBox.own(tree); // counted from the place of this document
                        if (session.known.place(own, level).isPresent()) c.addProperty("anchor", own);
                        else c.remove("anchor");
                        AnchorFrame f = FormEdit.frame(session, tree, c);
                        c.add("pos", PointOut.local(f, block ? p.block().getCenter() : Uses.surface(level, p.block())));
                        if (!block) c.addProperty("range", p.radius());
                    });
                    then.run();
                });
    }

    private SpotPick.Mode mode() {
        return Spots.block(on) ? SpotPick.Mode.BLOCK : SpotPick.Mode.PLACE;
    }

    /** What can be done about the place, the usual thing first. */
    void ask(SuggestBox box, DocTree.Row r) {
        on = r.parent().getAsJsonObject();
        Optional<Spots.Spot> now = spots.of(r);
        boolean block = Spots.block(on), seen = now.isPresent() && now.get().seen();
        List<Suggest.Option> how = new ArrayList<>();
        how.add(option(block ? "choose_block" : "choose_place"));
        how.add(option("corners"));
        if (!block) how.add(option("stand"));
        if (seen) how.add(option("look"));
        if (seen && far(now.get())) how.add(option("go"));
        box.open(how, o -> {
            switch (o.value()) {
                case "corners" -> session.box.mark(Minecraft.getInstance().screen, this::corners);
                case "stand" -> stand();
                case "look" -> show(now.get());
                case "go" -> go(now.get());
                default -> choose(now.orElse(null));
            }
        });
    }

    private Optional<Spots.Spot> stands() {
        return spots.of(new DocTree.Row(Offers.STANDS, 0, tree.doc, tree.doc, Offers.STANDS, -1));
    }

    /** Whether the character is somewhere in a world. */
    boolean stood() {
        return stands().filter(s -> s.seen() || s.ok()).isPresent();
    }

    void stand(SuggestBox box) {
        if (stood()) stands(box);
        else pick("move", null);
    }

    private void pick(String how, Spots.Spot now) {
        session.spot.start(Minecraft.getInstance().screen, SpotPick.Mode.STAND, now, 0, false, pick -> pick.ifPresent(p ->
                stand(how, Uses.surface(Minecraft.getInstance().level, p.block()))));
    }

    /** A character is put into the world, moved or taken away (D146). */
    void stands(SuggestBox box) {
        Optional<Spots.Spot> now = stands();
        boolean seen = now.isPresent() && now.get().seen(), any = seen || now.isPresent() && now.get().ok();
        List<Suggest.Option> how = new ArrayList<>();
        how.add(body(any ? "move" : "put"));
        how.add(body(any ? "move_here" : "put_here"));
        if (seen) how.add(option("look"));
        if (seen && far(now.get())) how.add(option("go"));
        if (any) how.add(body("more"));
        if (any) how.add(body("away"));
        box.open(how, o -> {
            switch (o.value()) {
                case "look" -> show(now.get());
                case "go" -> go(now.get());
                case "away" -> stand("away", null);
                case "put_here", "move_here" ->
                    stand("move", Minecraft.getInstance().player.position());
                default -> pick(o.value().equals("more") ? "more" : "move", now.orElse(null));
            }
        });
    }

    void stand(String how, Vec3 at) {
        if (tree.dirty || !session.known.has("npc", tree.id)) saves.run();
        session.request("stand", at == null ? how : how + " " + round(at.x) + " " + round(at.y) + " " + round(at.z), tree.id);
    }

    private static Suggest.Option body(String what) {
        return new Suggest.Option(what, I18n.get("mce.editor.stands.do." + what));
    }

    private static Suggest.Option option(String what) {
        return new Suggest.Option(what, I18n.get("mce.editor.spot.do." + what));
    }

    private static boolean far(Spots.Spot s) {
        return s.middle().distanceTo(Minecraft.getInstance().player.position()) > NEAR;
    }

    private void choose(Spots.Spot now) {
        double wide = now != null && now.radius() > 0 ? now.radius() : USUAL;
        session.spot.start(
                Minecraft.getInstance().screen, mode(), now, wide, false, pick -> pick.ifPresent(this::take));
    }

    /** The look turns to it; nothing is changed. */
    void show(Spots.Spot now) {
        session.spot.start(Minecraft.getInstance().screen, SpotPick.Mode.SHOW, now, 0, true, pick -> {});
    }

    /** The author is put before it. */
    private void go(Spots.Spot now) {
        BlockPos at = now.block() != null ? now.block() : BlockPos.containing(now.middle());
        session.request("go", "", at.getX() + " " + at.getY() + " " + at.getZ());
        session.spot.start(Minecraft.getInstance().screen, SpotPick.Mode.SHOW, now, 0, false, pick -> {});
    }

    // --- into the file ---

    void take(SpotPick.Pick pick) {
        if (Spots.block(on)) box(Spots.whole(pick.block()));
        else round(Uses.surface(Minecraft.getInstance().level, pick.block()), pick.radius());
    }

    private void stand() {
        round(Minecraft.getInstance().player.position(), USUAL);
    }

    private void corners(AABB b) {
        boolean flat = !Spots.block(on) && b.getYsize() < TALL;
        box(flat ? b.setMaxY(b.minY + TALL) : b);
    }

    private void round(Vec3 middle, double radius) {
        JsonObject round = new JsonObject(), shape = new JsonObject();
        tree.history.remember(tree);
        round.add("center", PointOut.local(frame(), middle));
        round.addProperty("radius", radius);
        shape.add("sphere", round);
        put(shape);
    }

    private void box(AABB b) {
        JsonObject box = new JsonObject(), shape = new JsonObject();
        tree.history.remember(tree);
        AnchorFrame f = frame();
        V3 one = f.toLocal(new V3(b.minX, b.minY, b.minZ)), two = f.toLocal(new V3(b.maxX, b.maxY, b.maxZ));
        if (Math.abs(f.yaw() / 90 - Math.round(f.yaw() / 90)) > 0.001) { // askew to the blocks: round the middle
            V3 m = f.toLocal(new V3(b.getCenter().x, b.getCenter().y, b.getCenter().z));
            double x = b.getXsize() / 2, y = b.getYsize() / 2, z = b.getZsize() / 2, wide = Math.max(x, z);
            one = new V3(m.x() - wide, m.y() - y, m.z() - wide);
            two = new V3(m.x() + wide, m.y() + y, m.z() + wide);
        }
        box.add("min", corner(one, two, false));
        box.add("max", corner(one, two, true));
        shape.add("box", box);
        put(shape);
    }

    private static com.google.gson.JsonArray corner(V3 a, V3 b, boolean high) {
        return high
                ? SceneKeys.vec(
                        round(Math.max(a.x(), b.x())), round(Math.max(a.y(), b.y())), round(Math.max(a.z(), b.z())))
                : SceneKeys.vec(
                        round(Math.min(a.x(), b.x())), round(Math.min(a.y(), b.y())), round(Math.min(a.z(), b.z())));
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private void put(JsonObject shape) {
        on.add("shape", shape);
        tree.errors.keySet().removeIf(k -> k.startsWith("shape") || k.equals("anchor"));
    }

    /**
     * What the place is counted from. A place others are counted from is never moved: when it is not here, this
     * event gets one of its own.
     */
    private AnchorFrame frame() {
        var level = Minecraft.getInstance().level;
        String name = Suggest.text(on, "anchor");
        if (session.known.place(name, level).isEmpty()) {
            name = PlaceBox.name(tree, session.known.of("anchor"));
            session.known.anchor(name);
            on.addProperty("anchor", name);
        }
        return session.known.place(name, level).orElseThrow();
    }

    /** An event that may happen anywhere again. */
    void clear(DocTree.Row r) {
        on = r.parent().getAsJsonObject();
        tree.history.remember(tree);
        on.remove("shape");
        on.remove("anchor");
    }

    /** The numbers of the game, for whoever wants them, while the mouse is over the line. */
    void tip(GuiGraphics g, Font font, DocTree.Row r, int mx, int my) {
        spots.of(r).filter(Spots.Spot::seen).ifPresent(s -> {
            BlockPos b = s.block() != null ? s.block() : BlockPos.containing(s.middle());
            g.renderTooltip(
                    font, Component.translatable("mce.editor.spot.at", b.getX(), b.getY(), b.getZ()), mx, my);
        });
    }
}
