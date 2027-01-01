package dev.mce.editor;

import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Out in the world: the author sees where a thing of the story is, through walls too, and clicks another block if
 * it should be there (D142). The editor key comes back.
 */
final class SpotPick {
    /** What a click does: nothing, takes a block, takes a place with so many blocks around it. */
    enum Mode {
        SHOW,
        BLOCK,
        PLACE,
        /** Somebody is put there. */
        STAND
    }

    record Pick(BlockPos block, double radius) {}

    private static final double FAR = 96;
    private static final long TURN = 450;
    private static final double[] WIDE = {1, 2, 3, 4, 5, 6, 8, 10, 12, 16, 20, 24, 32, 48, 64};

    private final KeyMapping key;
    private final Projection screen = new Projection();
    private Screen back;
    private Mode mode;
    private Consumer<Optional<Pick>> done;
    private Spots.Spot now;
    private BlockPos aimed;
    private double radius;
    private boolean fresh;
    /** The look turns to the thing by itself. */
    private long turning;

    private float yaw, pitch;

    SpotPick(KeyMapping key) {
        this.key = key;
    }

    boolean running() {
        return done != null;
    }

    /**
     * @param now where it is at present, or null
     * @param turn looks there at once
     * @param done gets what was clicked, or nothing when the author only came back
     */
    void start(Screen back, Mode mode, Spots.Spot now, double radius, boolean turn, Consumer<Optional<Pick>> done) {
        Minecraft mc = Minecraft.getInstance();
        this.back = back;
        this.mode = mode;
        this.now = now != null && now.seen() ? now : null;
        this.radius = radius;
        this.done = done;
        aimed = null;
        fresh = true;
        turning = turn && this.now != null ? Util.getMillis() : 0;
        yaw = mc.player.getYRot();
        pitch = mc.player.getXRot();
        mc.setScreen(null);
    }

    void stop() {
        end(Optional.empty());
    }

    private void end(Optional<Pick> pick) {
        Consumer<Optional<Pick>> then = done;
        done = null;
        Minecraft.getInstance().setScreen(back);
        then.accept(pick);
    }

    void tick() {
        if (!running()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            done = null;
            return;
        }
        if (fresh) NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.empty())); // it would hold the camera
        fresh = false;
        aimed = mode != Mode.SHOW
                        && mc.player.pick(FAR, 1, false) instanceof BlockHitResult hit
                        && hit.getType() != HitResult.Type.MISS
                ? hit.getBlockPos()
                : null;
    }

    void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        if (!running()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (e.isPickBlock() || aimed == null) return;
        Minecraft.getInstance().player.playSound(SoundEvents.STONE_BUTTON_CLICK_ON, 0.4f, 1.1f);
        end(Optional.of(new Pick(aimed, radius)));
    }

    void onWheel(InputEvent.MouseScrollingEvent e) {
        if (!running() || mode != Mode.PLACE || Minecraft.getInstance().screen != null) return;
        e.setCanceled(true);
        int at = 0;
        while (at < WIDE.length - 1 && WIDE[at] < radius) at++;
        radius = WIDE[Mth.clamp(at + (int) Math.signum(e.getScrollDeltaY()), 0, WIDE.length - 1)];
    }

    // --- what is seen of it ---

    /** The feet of whoever comes to the place that is aimed at. */
    private Vec3 middle() {
        return dev.mce.runtime.npc.Uses.surface(Minecraft.getInstance().level, aimed);
    }

    void world(RenderLevelStageEvent e) {
        if (!running()) return;
        screen.onRenderLevel(e);
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        SpotLines lines = new SpotLines(e);
        if (now != null) {
            if (now.radius() > 0) lines.ring(now.middle(), now.radius(), 0xFF59CCFF);
            else lines.box(now.area(), 0xFF59CCFF);
        }
        if (aimed != null) {
            lines.box(mode == Mode.BLOCK ? Spots.whole(aimed) : new AABB(aimed), 0xFFFFD966);
            if (mode == Mode.PLACE) lines.ring(middle(), radius, 0xFFFFD966);
            Vec3 feet = middle();
            if (mode == Mode.STAND)
                lines.box(
                        new AABB(feet.x - 0.35, feet.y, feet.z - 0.35, feet.x + 0.35, feet.y + 1.9, feet.z + 0.35),
                        0xFFFFD966);
        }
        lines.end();
    }

    void render(GuiGraphics g, DeltaTracker delta) {
        if (!running()) return;
        turn();
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        String text = mode == Mode.PLACE
                ? I18n.get("mce.editor.spot.in_place", FormValues.number(radius), Keys.label(key))
                : I18n.get("mce.editor.spot.in_" + mode.name().toLowerCase(java.util.Locale.ROOT), Keys.label(key));
        int cx = g.guiWidth() / 2, half = font.width(text) / 2 + 9;
        Ui.panel(g, cx - half, 8, cx + half, 25);
        Ui.centered(g, font, text, cx, 13, Ui.text());
        if (now != null) sign(g, font);
        if (aimed == null || mode != Mode.BLOCK) return;
        // the name of what would be taken, under the cross
        String name = Spots.name(aimed);
        ItemStack thing = Spots.thing(aimed);
        int wide = font.width(name) + (thing.isEmpty() ? 0 : 19), x = cx - wide / 2, y = g.guiHeight() / 2 + 14;
        Ui.panel(g, x - 7, y, x + wide + 7, y + 20);
        if (!thing.isEmpty()) g.renderItem(thing, x - 1, y + 2);
        g.drawString(font, name, x + wide - font.width(name), y + 6, Ui.text(), false);
    }

    private void turn() {
        if (turning == 0) return;
        var p = Minecraft.getInstance().player;
        float t = Mth.clamp((Util.getMillis() - turning) / (float) TURN, 0, 1), s = Ui.settle(t);
        Vec3 way = now.middle().subtract(p.getEyePosition());
        float to = (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
                down = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        p.setYRot(yaw + Mth.wrapDegrees(to - yaw) * s);
        p.setXRot(pitch + (down - pitch) * s);
        p.yRotO = p.getYRot();
        p.xRotO = p.getXRot();
        if (t >= 1) turning = 0;
    }

    /** What it is and how far, over the thing; at the edge of the screen when it is out of sight. */
    private void sign(GuiGraphics g, Font font) {
        String text = now.name() + ", " + Spots.far(now.middle());
        double up = now.radius() > 0 ? 0.6 : now.area().getYsize() / 2 + 0.35;
        Projection.Spot s = screen.of(g, now.middle().add(0, up, 0));
        int half = font.width(text) / 2 + 6, w = g.guiWidth() / 2, h = g.guiHeight() / 2;
        float sx = s.behind() ? -s.x() : s.x(), sy = s.behind() ? h : s.y();
        boolean out = s.behind() || Math.abs(sx) > w - half || Math.abs(sy) > h - 30;
        if (s.behind()) sx = Math.signum(sx == 0 ? 1 : sx) * w;
        int x = w + Math.round(Mth.clamp(sx, half + 4 - w, w - half - 4));
        int y = h + Math.round(Mth.clamp(sy - 16, 32 - h, h - 60));
        Ui.panel(g, x - half, y, x + half, y + 16);
        Ui.centered(g, font, text, x, y + 4.5f, out ? Ui.gold() : Ui.text());
        if (!out) g.fill(x, y + 16, x + 1, y + 21, 0xFF59CCFF);
    }
}
