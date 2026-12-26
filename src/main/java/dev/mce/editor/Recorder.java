package dev.mce.editor;

import dev.mce.client.ScenePreviewEvent;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.Track;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Records the author playing a role (D28): after a countdown every tick of their movement is kept,
 * while the rest of the scene plays around them.
 */
final class Recorder {
    private static final int COUNTDOWN = 60;
    private static final int LONGEST = 20 * 120;

    /** What to show around the author and where; the recording begins at the tick of the shot. */
    record Job(ScenePreviewEvent.Shot shot, String who, Consumer<List<MotionTrack.Sample>> done) {}

    private Job job;
    private int countdown;
    private boolean swung;
    private final List<MotionTrack.Sample> samples = new ArrayList<>();

    boolean running() {
        return job != null;
    }

    /** Lets the author play a role in the shown moment and puts what they did into the scene. */
    void take(Screen back, DocTree tree, ScenePreviewEvent.Shot shot, String who, Runnable then) {
        Minecraft mc = Minecraft.getInstance();
        mc.setScreen(null);
        start(new Job(shot, who, samples -> {
            mc.setScreen(back);
            if (samples.isEmpty()) return;
            tree.history.remember(tree);
            MotionTrack.put(tree.doc, who, shot.tick(), samples);
            then.run();
        }));
    }

    void start(Job j) {
        job = j;
        countdown = COUNTDOWN;
        samples.clear();
        swung = false;
        show(false);
    }

    /** The scene without the camera and without the role being recorded. */
    private void show(boolean playing) {
        SceneDef d = job.shot.scene();
        List<Track> tracks = d.tracks().stream()
                .filter(t -> t.type() != Track.Type.CAMERA
                        && t.target().filter(job.who::equals).isEmpty())
                .toList();
        SceneDef rest = new SceneDef(
                Math.max(d.duration(), job.shot.tick() + LONGEST),
                d.mode(),
                d.anchor(),
                false,
                d.restoreWorld(),
                0f,
                d.perspective(),
                d.others(),
                d.actors().stream().filter(a -> !a.id().equals(job.who)).toList(),
                Optional.empty(),
                tracks,
                d.props(),
                false,
                Optional.empty(),
                d.reach(),
                Optional.empty());
        NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.of(
                new ScenePreviewEvent.Shot(rest, job.shot.frame(), job.shot.places(), job.shot.tick(), playing)
                        .worded(job.shot.texts())
                        .named(job.shot.id()))));
    }

    void tick() {
        if (job == null) return;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) {
            job = null;
            return;
        }
        if (countdown > 0) {
            if (--countdown > 0) return;
            show(true);
        }
        boolean swing = p.swinging && !swung;
        swung = p.swinging;
        samples.add(new MotionTrack.Sample(
                job.shot.frame().toLocal(new V3(p.getX(), p.getY(), p.getZ())),
                Mth.wrapDegrees(p.getYRot() - job.shot.frame().yaw()),
                p.getXRot(),
                p.isCrouching(),
                swing,
                id(p.getMainHandItem()),
                id(p.getOffhandItem())));
        if (samples.size() >= LONGEST) stop();
    }

    private static String id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
    }

    /** Ends the recording and hands it over; during the countdown nothing was recorded. */
    void stop() {
        Job j = job;
        job = null;
        NeoForge.EVENT_BUS.post(new ScenePreviewEvent(Optional.empty()));
        if (j != null) j.done.accept(List.copyOf(samples));
    }

    void render(GuiGraphics g, DeltaTracker delta) {
        if (job == null) return;
        var font = Minecraft.getInstance().font;
        int cx = g.guiWidth() / 2;
        if (countdown > 0) {
            g.pose().pushPose();
            g.pose().translate(cx, g.guiHeight() / 3f, 0);
            g.pose().scale(4, 4, 1);
            Ui.centered(g, font, String.valueOf((countdown + 19) / 20), 0, 0, Ui.gold());
            g.pose().popPose();
        }
        String clock = String.format(java.util.Locale.ROOT, "%.1f", samples.size() / 20f);
        Component text = Component.translatable("mce.editor.record.running", EditorText.value(job.who), clock);
        int half = font.width(text) / 2 + 11;
        Ui.panel(g, cx - half, 8, cx + half, 25);
        if (countdown > 0 || samples.size() / 10 % 2 == 0) g.fill(cx - half + 6, 13, cx - half + 12, 20, Ui.red());
        g.drawString(font, text, cx - half + 16, 13, Ui.text());
    }
}
