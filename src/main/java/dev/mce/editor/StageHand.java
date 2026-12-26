package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Cue;
import dev.mce.data.model.Errand.How;
import dev.mce.data.model.V3;
import dev.mce.editor.CutMenu.Line;
import dev.mce.editor.TalkFlow.Laid;
import dev.mce.runtime.npc.Uses;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The mouse in the picture beside a talk (D185): a click on somebody picks them, a click on a place or on another one
 * asks what they do there. What is picked on the page gets its place with one click, and its mark can be pulled.
 */
final class StageHand {
    private static final double FAR = 128;
    /** What has a place in the world. */
    private static final String PLACED = "go|come|leave|use|look";

    /** What the mouse is on: somebody, or a place. */
    private record Aim(String npc, BlockPos block, Vec3 at) {}

    private record Mark(int act, Vec3 at, JsonObject cue) {}

    private final TalkStage stage;
    final CutMenu menu = new CutMenu();
    /** Who was clicked, null: whoever does what is picked. */
    String chosen;

    private Mark held;
    private boolean moved;
    private double fromX, fromY;

    StageHand(TalkStage stage) {
        this.stage = stage;
    }

    // --- what is under it ---

    private Aim aim(double mx, double my, boolean bodies) {
        Projection screen = stage.session.screen;
        Vec3 eye = screen.eye(),
                ray = screen.ray(stage.port.x(mx) / stage.on.width, stage.port.y(my) / stage.on.height).scale(FAR);
        var mc = Minecraft.getInstance();
        BlockHitResult hit = mc.level.clip(new ClipContext(
                eye, eye.add(ray), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, mc.player));
        double near = hit.getType() == HitResult.Type.MISS ? FAR : hit.getLocation().distanceTo(eye);
        Aim out = hit.getType() == HitResult.Type.MISS ? null : new Aim(null, hit.getBlockPos(), place(hit, eye));
        if (bodies)
            for (TalkStage.Stands s : stage.all()) {
                Vec3 f = s.feet();
                Vec3 at = new AABB(f.x - 0.4, f.y, f.z - 0.4, f.x + 0.4, f.y + 1.95, f.z + 0.4)
                        .clip(eye, eye.add(ray))
                        .orElse(null);
                if (at == null || at.distanceTo(eye) >= near) continue;
                near = at.distanceTo(eye);
                out = new Aim(s.npc(), null, f);
            }
        return out;
    }

    /** Where feet would be: right there on the ground, before a wall. */
    private static Vec3 place(BlockHitResult hit, Vec3 eye) {
        var level = Minecraft.getInstance().level;
        if (hit.getDirection() == Direction.UP) return hit.getLocation();
        return Uses.before(level, hit.getBlockPos(), How.LOOK, eye);
    }

    private JsonObject picked() {
        Laid l = stage.hand.laid();
        List<JsonElement> acts = l == null ? List.of() : DialogueGraph.list(l.node(), "acts");
        int i = stage.hand.act;
        return i >= 0 && i < acts.size() ? acts.get(i).getAsJsonObject() : null;
    }

    /** The places of what happens in the picked row. */
    private List<Mark> marks() {
        List<Mark> out = new ArrayList<>();
        Laid l = stage.hand.laid();
        if (l == null) return out;
        List<JsonElement> acts = DialogueGraph.list(l.node(), "acts");
        AnchorFrame f = stage.world.frame();
        for (int i = 0; i < acts.size(); i++) {
            JsonObject c = acts.get(i).getAsJsonObject();
            if (!c.has("pos") && !c.has("anchor") || !CuePieces.act(c).matches(PLACED)) continue;
            V3 p = stage.world.place(
                    DialogueGraph.text(c, "anchor"), c.has("pos") ? StepShots.vec(c, "pos") : V3.ZERO);
            if (p == null) continue;
            V3 w = f.toWorld(p);
            out.add(new Mark(i, new Vec3(w.x(), w.y(), w.z()), c));
        }
        return out;
    }

    /** What a click would do now. */
    String hint() {
        JsonObject c = picked();
        String act = c == null ? "" : CuePieces.act(c);
        return "mce.editor.stage.hint." + (act.matches(PLACED) ? "place" : act.matches("give|take|follow") ? "body" : "what");
    }

    // --- the mouse ---

    boolean click(double mx, double my, int button) {
        if (menu.click(mx, my)) return true;
        if (!stage.over(mx, my)) return false;
        if (stage.tile(mx, my)) return true;
        if (button == 1) {
            Aim a = aim(mx, my, true);
            if (a != null) ask(a, mx, my);
            return true;
        }
        fromX = mx;
        fromY = my;
        moved = false;
        for (Mark m : marks()) {
            float[] at = stage.spot(m.at);
            if (at == null || Math.hypot(at[0] - mx, at[1] - my) > 8) continue;
            held = m;
            stage.hand.pick(stage.hand.picked, m.act);
            return true;
        }
        return stage.eye.grab(stage.port.x(mx), stage.port.y(my));
    }

    boolean drag(double mx, double my) {
        if (held == null) {
            if (!stage.eye.held()) return false;
            stage.eye.drag(stage.on, stage.port.x(mx), stage.port.y(my));
            return true;
        }
        if (!moved && Math.hypot(mx - fromX, my - fromY) < 3) return true;
        Aim a = aim(mx, my, false);
        if (a == null) return true;
        if (!moved) stage.on.tree.history.remember(stage.on.tree);
        moved = true;
        write(held.cue, a);
        return true;
    }

    boolean release(double mx, double my) {
        if (held != null) {
            held = null;
            return true;
        }
        if (!stage.eye.held()) return false;
        if (stage.eye.release()) clicked(mx, my);
        return true;
    }

    private void clicked(double mx, double my) {
        Aim a = aim(mx, my, true);
        if (a == null) return;
        JsonObject c = picked();
        String act = c == null ? "" : CuePieces.act(c);
        boolean same = a.npc != null && a.npc.equals(stage.who());
        if (act.matches(PLACED) && !same && (a.npc == null || CuePieces.fits(c, "to"))
                || act.matches("give|take|follow") && a.npc != null && !same) {
            stage.hand.change(() -> write(c, a));
            stage.hand.pick(stage.hand.picked, stage.hand.act);
        } else if (a.npc != null) chosen = a.npc;
        else ask(a, mx, my);
    }

    /** The place or the person becomes what a remark is about. */
    private void write(JsonObject c, Aim a) {
        if (a.npc != null) {
            c.remove("pos");
            c.remove("anchor");
            c.addProperty("to", a.npc);
            return;
        }
        c.remove("to");
        Vec3 at = CuePieces.act(c).equals("use")
                ? a.block.getCenter()
                : CuePieces.act(c).equals("look") ? a.at.add(0, 0.5, 0) : a.at;
        c.add("pos", PointOut.local(FormEdit.frame(stage.session, stage.on.tree, c), at));
    }

    // --- what they can do there ---

    private Line line(String who, Icon icon, String words, String act, Aim a, Consumer<JsonObject> more) {
        return new Line(icon, words, "", () -> stage.hand.does(act, c -> {
            Laid l = stage.hand.laid();
            boolean speaks = l != null && l.said() && who.equals(speaker(l));
            if (speaks) c.remove("who");
            else c.addProperty("who", who);
            write(c, a);
            more.accept(c);
        }));
    }

    private String speaker(Laid l) {
        return DialogueGraph.text(new DialogueGraph(stage.on.tree).node(l.row().node()), "speaker");
    }

    private static String words(String what) {
        return I18n.get("mce.editor.stage.do." + what);
    }

    private void ask(Aim a, double mx, double my) {
        String who = stage.who();
        List<Line> out = new ArrayList<>();
        if (a.npc != null && a.npc.equals(who)) return;
        if (a.npc != null) body(out, who, a);
        else if (who.equals(Cue.PLAYER)) {
            out.add(new Line(Icon.START, words("start"), "", () -> {
                stage.world.starts(a.at);
                stage.redo();
            }));
        } else place(out, who, a);
        menu.open(stage.say.person(who), mx + 4, my + 4, out);
    }

    private void body(List<Line> out, String who, Aim a) {
        String name = stage.say.person(a.npc);
        Laid l = stage.hand.laid();
        out.add(new Line(Icon.NPC, I18n.get("mce.editor.stage.do.pick", name), "", () -> chosen = a.npc));
        if (who.equals(Cue.PLAYER)) return;
        out.add(Line.GAP);
        if (l != null && l.line() && who.equals(speaker(l)))
            out.add(new Line(Icon.TALK, I18n.get("mce.editor.stage.do.say", name), "", () ->
                    stage.hand.change(() -> l.node().addProperty("to", a.npc))));
        out.add(line(who, Icon.EYE, I18n.get("mce.editor.stage.do.look_at", name), "look", a, c -> {}));
        out.add(line(who, Icon.WALK, I18n.get("mce.editor.stage.do.go_to", name), "go", a, c -> {}));
        out.add(line(who, Icon.LEAD, I18n.get("mce.editor.stage.do.follow", name), "follow", a, c -> {}));
        out.add(line(who, Icon.GIVE, I18n.get("mce.editor.stage.do.give", name), "give", a, c -> {}));
        out.add(line(who, Icon.COLLECT, I18n.get("mce.editor.stage.do.take_from", name), "take", a, c -> {}));
    }

    private void place(List<Line> out, String who, Aim a) {
        var level = Minecraft.getInstance().level;
        BlockPos b = Uses.block(level, a.block.getCenter());
        How usual = Uses.usual(level, b);
        if (usual != How.GO) out.add(use(who, a, usual));
        out.add(line(who, Icon.WALK, words("go"), "go", a, c -> {}));
        out.add(line(who, Icon.EYE, words("look"), "look", a, c -> {}));
        out.add(line(who, Icon.SPAWN, words("come"), "come", a, c -> {}));
        out.add(line(who, Icon.LEAVE, words("leave"), "leave", a, c -> {}));
        List<How> more = Uses.all(level, b).stream()
                .filter(h -> h != usual && h != How.GO && h != How.LOOK)
                .toList();
        if (!more.isEmpty()) out.add(Line.GAP);
        for (How h : more) out.add(use(who, a, h));
    }

    private Line use(String who, Aim a, How how) {
        return line(who, Icon.THING, words(how.id), "use", a, c -> c.addProperty("how", how.id));
    }

    // --- what is seen of it ---

    void render(GuiGraphics g, Font font, double mx, double my) {
        String who = stage.who();
        JsonObject picked = picked();
        for (Mark m : marks()) {
            float[] at = stage.spot(m.at);
            if (at == null) continue;
            boolean on = m.cue == picked;
            Ui.disc(g, at[0], at[1], 7.5f, on ? 0xE0503E16 : 0xC0101420);
            Ui.ring(g, at[0], at[1], 7.5f, 1, 0, 360, on ? Ui.gold() : 0xFFB4BCD0);
            TalkWords.icon(m.cue).draw(g, at[0], at[1], 9, 0, on ? Ui.gold() : 0xFFE4E8F2, false);
        }
        boolean over = stage.over(mx, my) && !menu.visible();
        Aim under = over && held == null && !stage.eye.held() ? aim(mx, my, true) : null;
        List<int[]> names = new ArrayList<>(); // none lies over another; the one it is about is always there
        List<TalkStage.Stands> all = new ArrayList<>(stage.all());
        all.sort(java.util.Comparator.comparing(s -> !s.npc().equals(who)));
        for (TalkStage.Stands s : all) {
            boolean mine = s.npc().equals(who), hot = under != null && s.npc().equals(under.npc);
            if (!mine && !hot && !stage.large()) continue;
            float[] at = stage.spot(s.feet().add(0, 2.1, 0));
            if (at == null) continue;
            String name = stage.say.person(s.npc());
            int w = font.width(name), x = Math.round(at[0]) - w / 2, y = Math.round(at[1]) - 10;
            if (names.stream().anyMatch(n -> x < n[0] + n[2] + 3 && n[0] < x + w + 3 && Math.abs(y - n[1]) < 10)) continue;
            names.add(new int[] {x, y, w});
            Ui.outlined(g, font, name, x, y, mine ? Ui.gold() : hot ? 0xFFFFFFFF : 0xFFC4CBDA, 0xD0101420);
        }
        if (under == null || under.npc != null) return;
        float[] at = stage.spot(under.at);
        if (at != null) Ui.ring(g, at[0], at[1], 4, 1, 0, 360, 0xFFFFFFFF);
    }
}
