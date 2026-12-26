package dev.mce.editor;

import com.google.gson.JsonArray;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.neoforged.neoforge.common.NeoForge;

/** The author walks a way themselves instead of writing its points (D80). The editor key ends it. */
final class WayWalk {
    private static final double STEP = 2.5;
    private static final int MOST = 200;

    private Screen back;
    private AnchorFrame frame;
    private Consumer<JsonArray> done;
    private JsonArray points;
    private V3 last;
    private boolean fresh;

    boolean running() {
        return done != null;
    }

    /** @param frame what the points are counted from; null is the place where the walk begins */
    void start(Screen back, AnchorFrame frame, Consumer<JsonArray> done) {
        Minecraft mc = Minecraft.getInstance();
        this.back = back;
        this.frame = frame != null ? frame : new AnchorFrame(mc.player.getX(), mc.player.getY(), mc.player.getZ(), 0);
        this.done = done;
        points = new JsonArray();
        last = null;
        fresh = true;
        mc.setScreen(null);
    }

    void tick() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (done == null) return;
        if (p == null) {
            done = null;
            return;
        }
        if (fresh) { // the picture of the scene would hold the camera
            NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.empty()));
            fresh = false;
        }
        if (points.size() < MOST && (p.onGround() || p.getAbilities().flying) && (last == null || far(p) >= STEP))
            add(p);
    }

    private double far(LocalPlayer p) {
        return p.position().distanceTo(new net.minecraft.world.phys.Vec3(last.x(), last.y(), last.z()));
    }

    private void add(LocalPlayer p) {
        last = new V3(p.getX(), p.getY(), p.getZ());
        V3 at = frame.toLocal(new V3(last.x(), ground(p), last.z()));
        points.add(SceneKeys.vec(round(at.x()), round(at.y()), round(at.z())));
    }

    /** Who flies over the way means the ground below. */
    private static double ground(LocalPlayer p) {
        if (p.onGround()) return p.getY();
        BlockPos pos = p.blockPosition();
        for (int i = 0; i < 24; i++, pos = pos.below()) {
            double top = p.level()
                    .getBlockState(pos)
                    .getCollisionShape(p.level(), pos)
                    .max(Direction.Axis.Y);
            if (top > 0) return pos.getY() + top;
        }
        return p.getY();
    }

    private static double round(double v) {
        return Math.round(v * 10) / 10.0;
    }

    void stop() {
        Minecraft mc = Minecraft.getInstance();
        Consumer<JsonArray> then = done;
        done = null;
        if (last != null && far(mc.player) > 0.5) add(mc.player);
        mc.setScreen(back);
        if (points.size() > 1) then.accept(points);
    }

    void render(GuiGraphics g, DeltaTracker delta) {
        if (done == null) return;
        var font = Minecraft.getInstance().font;
        String text = I18n.get("mce.editor.way.running", points.size());
        int cx = g.guiWidth() / 2, half = font.width(text) / 2 + 9;
        Ui.panel(g, cx - half, 8, cx + half, 25);
        Ui.centered(g, font, text, cx, 13, Ui.text());
    }
}
