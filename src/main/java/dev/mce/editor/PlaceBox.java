package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.story.Builds;
import dev.mce.runtime.terrain.WaveLand;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.debug.DebugRenderer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/** The author marks a piece of the world with two corners (D90). The editor key takes it. */
final class PlaceBox {
    private static final double FAR = 96;

    private final EditorSession session;
    private Screen back;
    private String id, anchor;
    private Consumer<String> done;
    /** Only the corners are wanted, no file. */
    private Consumer<AABB> corners;

    private BlockPos one, two;
    private boolean fresh;

    PlaceBox(EditorSession session) {
        this.session = session;
    }

    boolean running() {
        return done != null;
    }

    /** Two corners of a place where something happens; as large as the author likes (D142). */
    void mark(Screen back, Consumer<AABB> then) {
        this.back = back;
        corners = then;
        done = id -> {};
        one = two = null;
        fresh = true;
        Minecraft.getInstance().setScreen(null);
    }

    /** Before what is there already: a new one from the world. */
    static void offer(DocTree tree, DocTree.Row r, List<Suggest.Option> all) {
        if (Suggest.source(tree, r).equals("build"))
            all.add(0, new Suggest.Option(FormEdit.NEW, I18n.get("mce.editor.new_place")));
        if (Suggest.source(tree, r).equals("anchor")) here(tree, all);
    }

    /** Beside the places of this world: one where the author stands. */
    private static void here(DocTree tree, List<Suggest.Option> all) {
        String name = name(tree, all);
        all.add(0, new Suggest.Option(FormEdit.NEW + name, I18n.get("mce.editor.new_anchor", name)));
    }

    /** What the place of a document is called. */
    static String own(DocTree tree) {
        return tree.id.substring(tree.id.indexOf(':') + 1).replaceAll("[^a-z0-9_]", "_");
    }

    /** A name for a new place that nothing has yet. */
    static String name(DocTree tree, List<Suggest.Option> all) {
        String base = own(tree), name = base;
        for (int n = 2; has(all, name); n++) name = base + "_" + n;
        return name;
    }

    /** The place of a document when it is not far from here, or the name for a new one: not every point needs its own. */
    static String near(EditorKnown known, DocTree tree) {
        var mc = Minecraft.getInstance();
        String own = own(tree);
        boolean here = known.place(own, mc.level)
                .filter(f -> mc.player.distanceToSqr(f.x(), f.y(), f.z()) < FAR * FAR)
                .isPresent();
        return here ? own : name(tree, known.of("anchor"));
    }

    private static boolean has(List<Suggest.Option> all, String name) {
        return all.stream().anyMatch(o -> o.value().equals(name));
    }

    /** @param of the action it is for; its file is called like the document */
    void start(Screen back, DocTree tree, JsonObject of, Consumer<String> done) {
        this.back = back;
        this.done = done;
        corners = null;
        String base = tree.ns + ":" + Builds.DIR
                + tree.id.substring(tree.id.indexOf(':') + 1).replace('/', '_');
        id = base + Builds.END;
        for (int n = 2; session.known.has("build", id); n++) id = base + "_" + n + Builds.END;
        anchor = of.has("anchor") ? of.get("anchor").getAsString() : "-";
        one = two = null;
        fresh = true;
        Minecraft.getInstance().setScreen(null);
    }

    /** The left button puts one corner, the right one the other. */
    void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        if (!running()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (e.isPickBlock()) return;
        BlockPos at = aimed();
        if (e.isAttack()) one = at;
        else two = at;
        Minecraft.getInstance().player.playSound(SoundEvents.STONE_BUTTON_CLICK_ON, 0.4f, e.isAttack() ? 1.2f : 1);
    }

    /** The wheel lifts the top of the box, with Shift its floor: a roof is rarely in sight from below (D280). */
    void onWheel(InputEvent.MouseScrollingEvent e) {
        if (!running() || one == null || two == null || Minecraft.getInstance().screen != null) return;
        e.setCanceled(true);
        boolean high = one.getY() > two.getY(), by = high != Screen.hasShiftDown();
        int up = (int) Math.signum(e.getScrollDeltaY());
        if (by) one = one.above(up);
        else two = two.above(up);
        if (high != one.getY() > two.getY() && one.getY() != two.getY()) { // never turned inside out
            if (by) one = one.below(up);
            else two = two.below(up);
        }
    }

    /** Before the game looks at its keys: it picks only blocks at hand. */
    void before() {
        if (running() && Minecraft.getInstance().screen == null && Minecraft.getInstance().player != null)
            while (Minecraft.getInstance().options.keyPickItem.consumeClick()) whole();
    }

    /** The whole building at once: everything that touches the block in sight and was built by somebody. */
    private void whole() {
        var level = Minecraft.getInstance().level;
        BlockPos at = aimed();
        if (!built(level.getBlockState(at))) return;
        ArrayDeque<BlockPos> next = new ArrayDeque<>(List.of(at));
        LongOpenHashSet seen = new LongOpenHashSet(new long[] {at.asLong()});
        BoundingBox b = new BoundingBox(at);
        while (!next.isEmpty() && seen.size() < Builds.MOST) {
            BlockPos p = next.poll();
            b.encapsulate(p);
            for (BlockPos n : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1)))
                if (!seen.contains(n.asLong()) && built(level.getBlockState(n))) {
                    seen.add(n.asLong());
                    next.add(n.immutable());
                }
        }
        one = new BlockPos(b.minX(), b.minY(), b.minZ());
        two = new BlockPos(b.maxX(), b.maxY(), b.maxZ());
        Minecraft.getInstance().player.playSound(SoundEvents.STONE_BUTTON_CLICK_ON, 0.4f, 1.4f);
    }

    private static boolean built(BlockState s) {
        return !s.isAir() && !s.liquid() && !s.is(BlockTags.LEAVES) && !WaveLand.natural(s) && !WaveLand.plant(s);
    }

    /** The block in sight, or the one the author stands or flies in when they look at the sky. */
    private static BlockPos aimed() {
        var p = Minecraft.getInstance().player;
        return p.pick(FAR, 1, false) instanceof BlockHitResult hit && hit.getType() != HitResult.Type.MISS
                ? hit.getBlockPos()
                : p.blockPosition();
    }

    private AABB box() {
        BlockPos a = one != null ? one : two, b = two != null ? two : one;
        return a == null ? null : AABB.encapsulatingFullBlocks(a, b);
    }

    private boolean large(AABB b) {
        return corners == null && b.getXsize() * b.getYsize() * b.getZsize() > Builds.MOST;
    }

    void stop() {
        Minecraft mc = Minecraft.getInstance();
        AABB b = box();
        if (b != null && large(b)) return;
        Consumer<String> then = done;
        done = null;
        mc.setScreen(back);
        if (one == null || two == null) return;
        if (corners != null) {
            corners.accept(b);
            return;
        }
        session.request(
                "place",
                "",
                id + " " + one.getX() + " " + one.getY() + " " + one.getZ() + " " + two.getX() + " " + two.getY() + " "
                        + two.getZ() + " " + anchor);
        session.request("list", "", "");
        then.accept(id);
    }

    void tick() {
        if (running() && Minecraft.getInstance().player == null) done = null;
        if (running() && fresh) // the picture of the scene would hold the camera
        NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.empty()));
        fresh = false;
    }

    void world(RenderLevelStageEvent e) {
        if (!running() || e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var eye = e.getCamera().getPosition();
        var pose = e.getPoseStack();
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        AABB b = box();
        BlockPos at = aimed();
        pose.pushPose();
        pose.translate(-eye.x, -eye.y, -eye.z);
        if (b != null) {
            boolean no = large(b);
            float r = no ? 1 : 0.35f, g = no ? 0.3f : 0.8f;
            AABB drawn = b.inflate(0.02);
            LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), drawn, r, g, 1, 1);
            buffers.endBatch(RenderType.lines());
            pose.popPose();
            DebugRenderer.renderFilledBox(pose, buffers, drawn.move(eye.reverse()), r, g, 1, 0.13f);
            buffers.endBatch(RenderType.debugFilledBox());
            pose.pushPose();
            pose.translate(-eye.x, -eye.y, -eye.z);
        }
        LevelRenderer.renderLineBox(
                pose, buffers.getBuffer(RenderType.lines()), new AABB(at).inflate(0.01), 1, 0.85f, 0.4f, 1);
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    void render(GuiGraphics g, DeltaTracker delta) {
        if (!running()) return;
        var font = Minecraft.getInstance().font;
        AABB b = box();
        String text = b == null
                ? I18n.get("mce.editor.box.first")
                : large(b)
                        ? I18n.get("mce.editor.box.large")
                        : I18n.get(
                                one == null || two == null
                                        ? "mce.editor.box.second"
                                        : corners != null ? "mce.editor.box.marked" : "mce.editor.box.ready",
                                (int) b.getXsize(),
                                (int) b.getYsize(),
                                (int) b.getZsize());
        int cx = g.guiWidth() / 2, half = font.width(text) / 2 + 9;
        Ui.panel(g, cx - half, 8, cx + half, 25);
        Ui.centered(g, font, text, cx, 13, Ui.text());
    }
}
