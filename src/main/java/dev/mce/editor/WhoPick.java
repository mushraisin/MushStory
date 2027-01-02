package dev.mce.editor;

import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** The author clicks a character in the world instead of looking for the name in a list (D275). */
final class WhoPick {
    private static final double FAR = 64;

    private final Projection screen = new Projection();
    /** Those who may be taken, and what they are called. */
    private final Map<String, String> names = new LinkedHashMap<>();

    private Screen back;
    private Consumer<String> done;
    private NpcEntity aimed;

    boolean running() {
        return done != null;
    }

    /** Somebody of these stands near enough to be clicked. */
    static boolean near(List<Suggest.Option> of) {
        return !around(of.stream().map(Suggest.Option::value).toList()).isEmpty();
    }

    private static List<NpcEntity> around(java.util.Collection<String> ids) {
        Minecraft mc = Minecraft.getInstance();
        List<NpcEntity> out = new ArrayList<>();
        if (mc.level == null || mc.player == null) return out;
        for (var e : mc.level.entitiesForRendering())
            if (e instanceof NpcEntity n && !n.isInvisible() && ids.contains(id(n)) && n.distanceTo(mc.player) < FAR) out.add(n);
        return out;
    }

    private static String id(NpcEntity n) {
        return n.npcId().map(ResourceLocation::toString).orElse("");
    }

    void start(List<Suggest.Option> of, Consumer<String> done) {
        Minecraft mc = Minecraft.getInstance();
        back = mc.screen;
        this.done = done;
        names.clear();
        of.forEach(o -> names.put(o.value(), o.label().isBlank() ? o.value() : o.label()));
        aimed = null;
        mc.setScreen(null);
    }

    void tick() {
        if (!running()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            done = null;
            return;
        }
        Vec3 from = mc.player.getEyePosition(), to = from.add(mc.player.getViewVector(1).scale(FAR));
        var wall = mc.level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, mc.player));
        double best = wall.getType() == HitResult.Type.MISS ? FAR : wall.getLocation().distanceTo(from);
        aimed = null;
        for (NpcEntity n : around(names.keySet())) {
            var hit = n.getBoundingBox().inflate(0.15).clip(from, to);
            if (hit.isEmpty() || hit.get().distanceTo(from) > best) continue;
            best = hit.get().distanceTo(from);
            aimed = n;
        }
    }

    void onClick(InputEvent.InteractionKeyMappingTriggered e) {
        if (!running()) return;
        e.setCanceled(true);
        e.setSwingHand(false);
        if (e.isPickBlock() || aimed == null) return;
        Consumer<String> then = done;
        String who = id(aimed);
        Minecraft.getInstance().player.playSound(SoundEvents.STONE_BUTTON_CLICK_ON, 0.4f, 1.1f);
        stop();
        then.accept(who);
    }

    void stop() {
        done = null;
        Minecraft.getInstance().setScreen(back);
    }

    void world(RenderLevelStageEvent e) {
        if (running()) screen.onRenderLevel(e);
    }

    void render(GuiGraphics g, DeltaTracker delta) {
        if (!running()) return;
        Font font = Minecraft.getInstance().font;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        for (NpcEntity n : around(names.keySet())) if (n != aimed) label(g, font, n, partial);
        if (aimed != null) label(g, font, aimed, partial);
        String text = I18n.get("mce.editor.point.who");
        int cx = g.guiWidth() / 2, half = font.width(text) / 2 + 9;
        Ui.panel(g, cx - half, 8, cx + half, 25);
        Ui.centered(g, font, text, cx, 13, Ui.text());
    }

    private void label(GuiGraphics g, Font font, NpcEntity n, float partial) {
        Projection.Spot s = screen.of(g, n.getPosition(partial).add(0, n.getBbHeight() + 0.35, 0));
        if (Projection.outside(g, s) >= 1) return;
        boolean now = n == aimed;
        String text = names.getOrDefault(id(n), id(n));
        int x = g.guiWidth() / 2 + Math.round(s.x()), y = g.guiHeight() / 2 + Math.round(s.y()) - 14, half = font.width(text) / 2 + 6;
        g.fill(x - half, y, x - half + 2 * half, y + 14, now ? 0xF0182236 : 0xA0101820);
        g.fill(x - half, y + 13, x - half + 2 * half, y + 14, now ? 0xFFFFD27A : 0xFF59CCFF);
        g.drawString(font, text, x - half + 6, y + 3, now ? 0xFFFFE9BE : 0xFFD8E0E8, false);
    }
}
