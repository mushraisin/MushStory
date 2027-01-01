package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Errand.How;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.Uses;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The author shows in the world where something is, and what is done with it (D118). The editor key takes it. */
final class PointOut {
    private static final double FAR = 96;

    /** What was shown: the block, the place in the world, what is done there; {@code n}: which one in the list. */
    record Mark(BlockPos block, Vec3 at, How how, int n) {}

    private final Projection screen = new Projection();
    /** What the list had before; it is seen, but not taken away here. */
    private List<Mark> had = List.of();

    private int count;

    private Screen back;
    private Consumer<List<Mark>> done;
    private final List<Mark> marks = new ArrayList<>();
    /** {@code many}: one after another; {@code acts}: what is done there is chosen too. */
    private boolean many, acts, fresh;

    private BlockPos aimed;
    private int choice;

    boolean running() {
        return done != null;
    }

    void start(Screen back, boolean many, boolean acts, JsonArray had, Consumer<List<Mark>> done) {
        this.back = back;
        this.many = many;
        this.acts = acts;
        this.done = done;
        marks.clear();
        this.had = new ArrayList<>();
        count = had.size();
        aimed = null;
        choice = 0;
        fresh = true;
        Minecraft.getInstance().setScreen(null);
    }

    /** Counted from {@code frame}, with halves of a block at the finest. */
    static JsonArray local(AnchorFrame frame, Vec3 at) {
        V3 v = frame.toLocal(new V3(at.x, at.y, at.z));
        return SceneKeys.vec(round(v.x()), round(v.y()), round(v.z()));
    }

    static JsonObject step(AnchorFrame frame, Mark m) {
        JsonObject o = new JsonObject();
        o.addProperty("how", m.how.id);
        o.add("pos", local(frame, m.at));
        return o;
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    /** Shows a step that is there already. */
    void had(AnchorFrame frame, JsonObject step, int n) {
        if (!step.has("pos")) return;
        JsonArray p = step.getAsJsonArray("pos");
        V3 w = frame.toWorld(
                new V3(p.get(0).getAsDouble(), p.get(1).getAsDouble(), p.get(2).getAsDouble()));
        String is = step.has("how") ? step.get("how").getAsString() : How.AUTO.id;
        How how = How.AUTO;
        for (How h : How.values()) if (h.id.equals(is)) how = h;
        Vec3 at = new Vec3(w.x(), w.y(), w.z());
        had.add(new Mark(BlockPos.containing(at.subtract(0, how == How.GO ? 0.01 : 0, 0)), at, how, n));
    }

    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!running()) return;
        if (mc.player == null) {
            done = null;
            return;
        }
        if (fresh) NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.empty())); // it would hold the camera
        fresh = false;
        BlockPos now =
                mc.player.pick(FAR, 1, false) instanceof BlockHitResult hit && hit.getType() != HitResult.Type.MISS
                        ? hit.getBlockPos()
                        : null;
        if (now == null ? aimed != null : !now.equals(aimed)) choice = 0;
        aimed = now;
    }

    private List<How> ways() {
        return Uses.all(Minecraft.getInstance().level, aimed);
    }

    private Mark mark() {
        var level = Minecraft.getInstance().level;
        How how = acts ? ways().get(choice) : How.GO;
        Vec3 at = how == How.GO ? Uses.surface(level, aimed) : aimed.getCenter();
        return new Mark(aimed, at, how, count + marks.size() + 1);
    }

    void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        if (!running()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (e.isPickBlock()) return;
        if (e.isAttack() && !marks.isEmpty()) marks.remove(marks.size() - 1);
        else if ((e.isUseItem() || !many) && aimed != null) {
            marks.add(mark());
            if (!many) {
                stop();
                return;
            }
        } else return;
        Minecraft.getInstance().player.playSound(SoundEvents.STONE_BUTTON_CLICK_ON, 0.4f, e.isAttack() ? 0.8f : 1.1f);
    }

    void onWheel(InputEvent.MouseScrollingEvent e) {
        if (!running() || !acts || aimed == null || Minecraft.getInstance().screen != null) return;
        e.setCanceled(true);
        choice = Math.floorMod(choice - (int) Math.signum(e.getScrollDeltaY()), ways().size());
    }

    void stop() {
        Consumer<List<Mark>> then = done;
        done = null;
        Minecraft.getInstance().setScreen(back);
        if (!marks.isEmpty()) then.accept(List.copyOf(marks));
    }

    private static String word(How how) {
        return EditorText.value("how", how.id);
    }

    // --- what is seen of it ---

    void world(RenderLevelStageEvent e) {
        if (!running()) return;
        screen.onRenderLevel(e);
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var eye = e.getCamera().getPosition();
        var pose = e.getPoseStack();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-eye.x, -eye.y, -eye.z);
        if (aimed != null) box(pose, buffers, aimed, 1, 0.85f, 0.4f);
        for (Mark m : had) box(pose, buffers, m.block, 0.6f, 0.65f, 0.7f);
        for (Mark m : marks) box(pose, buffers, m.block, 0.35f, 0.8f, 1);
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    private static void box(
            com.mojang.blaze3d.vertex.PoseStack pose,
            net.minecraft.client.renderer.MultiBufferSource buffers,
            BlockPos b,
            float red,
            float green,
            float blue) {
        LevelRenderer.renderLineBox(
                pose, buffers.getBuffer(RenderType.lines()), new AABB(b).inflate(0.01), red, green, blue, 1);
    }

    void render(GuiGraphics g, DeltaTracker delta) {
        if (!running()) return;
        Font font = Minecraft.getInstance().font;
        List<Mark> all = new ArrayList<>(had);
        all.addAll(marks);
        for (int i = 0; i < all.size(); i++) label(g, font, all, i);
        String text =
                I18n.get("mce.editor.point." + (!many ? "one" : marks.isEmpty() ? "first" : "more"), marks.size());
        int cx = g.guiWidth() / 2, half = font.width(text) / 2 + 9;
        Ui.panel(g, cx - half, 8, cx + half, 25);
        Ui.centered(g, font, text, cx, 13, Ui.text());
        if (aimed == null || !acts) return;
        // the one in the middle is taken, the ones beside it come with the wheel
        List<How> ways = ways();
        int y = g.guiHeight() / 2 + 16;
        String now = word(ways.get(choice));
        int w = font.width(now) / 2 + 9;
        Ui.panel(g, cx - w, y, cx + w, y + 17);
        Ui.centered(g, font, now, cx, y + 5, Ui.text());
        for (int side = -1; side <= 1; side += 2) {
            String s = word(ways.get(Math.floorMod(choice + side, ways.size())));
            int x = side < 0 ? cx - w - 8 - font.width(s) : cx + w + 8;
            g.drawString(font, s, x, y + 5, 0x90FFFFFF, true);
        }
    }

    /** The number and the word over a block; two at the same block stand one over the other. */
    private void label(GuiGraphics g, Font font, List<Mark> all, int i) {
        Mark m = all.get(i);
        Projection.Spot s = screen.of(g, Vec3.atBottomCenterOf(m.block).add(0, 1.3, 0));
        if (Projection.outside(g, s) >= 1) return;
        int above = 0;
        for (int k = 0; k < i; k++) if (all.get(k).block.equals(m.block)) above++;
        String text = (many ? m.n + (acts ? ". " : "") : "") + (acts ? word(m.how) : "");
        if (text.isEmpty()) return;
        int x = g.guiWidth() / 2 + Math.round(s.x()), y = g.guiHeight() / 2 + Math.round(s.y()) - 14 - above * 14;
        int half = font.width(text) / 2 + 4;
        g.fill(x - half, y, x - half + 2 * half, y + 13, i < had.size() ? 0x90101820 : 0xD0101820);
        g.fill(x - half, y + 12, x - half + 2 * half, y + 13, i < had.size() ? 0xFF98A4B0 : 0xFF59CCFF);
        g.drawString(font, text, x - half + 4, y + 2, i < had.size() ? 0xFFC0C8D0 : 0xFFFFFFFF, false);
    }
}
