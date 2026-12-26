package dev.mce.client.scene;

import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.ClearAirEvent;
import dev.mce.client.SkyEvent;
import dev.mce.client.play.DuelField;
import dev.mce.client.play.DuelNight;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Enums.DuelLook;
import dev.mce.runtime.net.DuelPayloads;
import dev.mce.runtime.net.DuelPayloads.Side;
import dev.mce.runtime.net.DuelPayloads.Step;
import net.minecraft.client.CameraType;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** The duel as the player sees it (D83, D161): over the shoulder, slow and near when the blow comes. */
public final class DuelView {
    private static final int BARS = 26;

    private final StoryLocale locale;
    private final DuelField field = new DuelField();
    private DuelPayloads.State now;
    private CameraType saved;
    private int left;
    /** How near the picture is, 0..1; how much the last blow is still felt; how far the bars are in. */
    private float near, nearWas, flash, flashWas, bars, barsWas;

    /** How far it has become night around the two, and the way to the other one when it began. */
    private float night, nightWas, yaw;

    private boolean answered;
    private final boolean[] held = new boolean[3];

    public DuelView(StoryLocale locale) {
        this.locale = locale;
    }

    public boolean on() {
        return now != null;
    }

    public void on(DuelPayloads.State s) {
        Minecraft mc = Minecraft.getInstance();
        if (!s.on()) {
            reset();
            return;
        }
        if (now == null) {
            saved = mc.options.getCameraType();
            near = nearWas = bars = barsWas = 0;
            field.reset();
            Entity foe = mc.level == null ? null : mc.level.getEntity(s.entity());
            if (foe != null && mc.player != null) yaw = yaw(foe.position().subtract(mc.player.position()));
        }
        if (s.step() == Step.AFTER) flash = 1;
        if (s.step() == Step.WAIT || s.step() == Step.BLOW && (now == null || now.step() != Step.WAIT))
            answered = false;
        now = s;
        left = s.ticks();
        if (moon()) field.on(s);
    }

    /** For the self-test: the step and the key that answers. */
    public String describe() {
        if (now == null) return "";
        String key = key(now.side()).saveString();
        return " duel " + now.step() + " key=" + key.substring(key.lastIndexOf('.') + 1) + " " + now.mine() + ":"
                + now.foes();
    }

    private boolean moon() {
        return now != null && now.look() == DuelLook.MOON;
    }

    private static float yaw(Vec3 way) {
        return (float) Math.toDegrees(Mth.atan2(-way.x, way.z));
    }

    public void reset() {
        field.reset();
        if (now != null && saved != null) Minecraft.getInstance().options.setCameraType(saved);
        now = null;
        saved = null;
    }

    private static KeyMapping key(Side s) {
        var o = Minecraft.getInstance().options;
        return switch (s) {
            case LEFT -> o.keyLeft;
            case UP -> o.keyUp;
            case RIGHT -> o.keyRight;
        };
    }

    private Entity foe() {
        var level = Minecraft.getInstance().level;
        return level == null || now == null ? null : level.getEntity(now.entity());
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (mc.isPaused()) return;
        nightWas = night;
        night = p == null ? 0 : Mth.clamp(night + (moon() ? 0.06f : -0.08f), 0, 1);
        if (now == null || p == null) return;
        if (moon()) field.tick();
        if (mc.options.getCameraType() != CameraType.THIRD_PERSON_BACK)
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (left > 0) left--;
        nearWas = near;
        flashWas = flash;
        barsWas = bars;
        // farther off at the end: somebody falls
        float to = now.step() == Step.WON || now.step() == Step.LOST
                ? -1.6f
                : now.step() == Step.BLOW ? 1 : now.step() == Step.WAIT ? 0.35f : 0;
        near += (to - near) * (now.step() == Step.BLOW ? 0.22f : 0.08f);
        flash *= 0.86f;
        bars += (1 - bars) * 0.15f;
        for (Side s : Side.values()) {
            boolean down = mc.screen == null && key(s).isDown();
            if (down && !held[s.ordinal()] && !answered && (now.step() == Step.WAIT || now.step() == Step.BLOW)) {
                answered = true;
                PacketDistributor.sendToServer(new DuelPayloads.Answer(s));
            }
            held[s.ordinal()] = down;
        }
        // the heart is heard while nothing happens, sooner and sooner
        if (now.step() == Step.WAIT && left % Math.max(7, 16 - (now.ticks() - left) / 6) == 0)
            mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.9f, 0.9f));
        Entity foe = foe();
        if (foe == null) return;
        Vec3 way = foe.getEyePosition().subtract(p.getEyePosition());
        p.setYRot(yaw(way));
        p.setXRot(0);
    }

    public void onPlaced(CameraPlacedEvent e) {
        LocalPlayer p = Minecraft.getInstance().player;
        Entity foe = foe();
        if (p == null || foe == null || e.camera().getEntity() != p) return;
        float n = Mth.lerp(e.partial(), nearWas, near), f = Mth.lerp(e.partial(), flashWas, flash);
        Vec3 me = p.getPosition(e.partial()), it = foe.getPosition(e.partial());
        Vec3 ahead = it.subtract(me).multiply(1, 0, 1).normalize(), side = new Vec3(-ahead.z, 0, ahead.x);
        Vec3 pos = me.add(ahead.scale(-2.7 + 0.5 * n))
                .add(side.scale(1.6 - 0.25 * n))
                .add(0, 1.8 - 0.12 * n, 0);
        double t = p.tickCount + e.partial();
        pos = pos.add(side.scale(Math.sin(t * 0.03) * 0.05))
                .add(0, Math.sin(t * 2.6) * 0.06 * f * (now.right() ? 0.6 : 1.4), 0);
        Vec3 at = it.lerp(me, n < 0 ? -n * 0.28 : 0)
                .add(0, 1.3 + Math.min(0, n) * 0.3, 0)
                .add(side.scale(0.25))
                .subtract(pos);
        float pitch = (float) -Math.toDegrees(Mth.atan2(at.y, at.horizontalDistance()));
        e.put(pos, yaw(at), pitch);
    }

    public void onFov(ViewportEvent.ComputeFov e) {
        if (now != null) e.setFOV(58 - 10 * Mth.lerp(e.getPartialTick(), nearWas, near));
    }

    public void onStage(RenderLevelStageEvent e) {
        DuelNight.ground(e, night(e.getPartialTick().getGameTimeDeltaPartialTick(false)));
    }

    public void onSky(SkyEvent.Paint e) {
        DuelNight.sky(e.view, yaw, night(e.view.getPartialTick().getGameTimeDeltaPartialTick(false)));
    }

    public void onFog(ViewportEvent.ComputeFogColor e) {
        DuelNight.fog(e, night((float) e.getPartialTick()));
    }

    public void onClouds(ClearAirEvent e) {
        if (night > 0) e.setCanceled(true);
    }

    private float night(float partial) {
        float t = Mth.lerp(partial, nightWas, night);
        return t * t * (3 - 2 * t);
    }

    public void onInput(MovementInputUpdateEvent e) {
        if (now == null) return;
        e.getInput().forwardImpulse = e.getInput().leftImpulse = 0;
        e.getInput().jumping = e.getInput().shiftKeyDown = false;
    }

    public void onUse(InputEvent.InteractionKeyMappingTriggered e) {
        if (now == null) return;
        e.setCanceled(true);
        e.setSwingHand(false);
    }

    public void onHand(RenderHandEvent e) {
        if (now != null) e.setCanceled(true);
    }

    // --- what is drawn over it ---

    public void render(GuiGraphics g, DeltaTracker delta) {
        if (now == null) return;
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        if (moon()) {
            Step step = now.step();
            boolean asks = step == Step.BLOW && !answered;
            String words = step == Step.READY ? I18n.get("mce.duel.how") : step == Step.WAIT ? I18n.get("mce.duel.wait") : "";
            String[] names = {
                Ui.fit(font, mc.player.getName().getString(), 200),
                Ui.fit(font, now.name().map(locale::text).orElse(""), 200)
            };
            field.draw(
                    g,
                    font,
                    names,
                    words,
                    Mth.lerp(partial, barsWas, bars),
                    asks ? Mth.clamp((left - partial) / now.ticks(), 0, 1) : 0,
                    asks ? Keys.label(key(now.side())).toUpperCase(java.util.Locale.ROOT) : null,
                    Mth.lerp(partial, flashWas, flash),
                    partial);
            return;
        }
        int w = g.guiWidth(), h = g.guiHeight(), bar = Math.round(BARS * Mth.lerp(partial, barsWas, bars));
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        float f = Mth.lerp(partial, flashWas, flash);
        if (f > 0.02f) {
            int c = Ui.fade(now.right() ? 0xFFFFE9B0 : Game.bad(), f * 0.3f);
            g.fill(0, bar, w, h - bar, c);
        }
        int y = h - bar / 2 - 4;
        lives(g, font, mc.player.getName().getString(), 14, y, now.mine(), now.mineOf(), false);
        lives(g, font, now.name().map(locale::text).orElse(""), w - 14, y, now.foes(), now.foesOf(), true);
        if (now.step() == Step.BLOW && !answered) blow(g, font, w / 2, h / 2, (left - partial) / now.ticks());
        else if (now.step() == Step.READY)
            Ui.centered(
                    g,
                    font,
                    I18n.get("mce.duel.how"),
                    w / 2f,
                    bar / 2f - 4,
                    Ui.text(Game.bright(), Mth.lerp(partial, barsWas, bars)));
        else if (now.step() == Step.WAIT)
            Ui.centered(g, font, I18n.get("mce.duel.wait"), w / 2f, bar / 2f - 4, Game.calm());
    }

    private static void lives(GuiGraphics g, Font font, String name, int x, int y, int n, int of, boolean right) {
        name = Ui.fit(font, name, 130);
        int nw = font.width(name);
        g.drawString(font, name, right ? x - nw : x, y, Game.bright(), false);
        Game.hearts(g, right ? x - nw - 6 : x + nw + 6, y - 1, n, of, right ? -1 : 1);
    }

    private void blow(GuiGraphics g, Font font, int cx, int cy, float part) {
        int far = Math.round(g.guiHeight() * 0.27f);
        int x = cx + (now.side() == Side.LEFT ? -far : now.side() == Side.RIGHT ? far : 0);
        int y = cy + (now.side() == Side.UP ? -far * 5 / 6 : 0);
        part = Mth.clamp(part, 0, 1);
        Dots.ring(g, x + 0.5f, y + 0.5f, 17, 5, 0, 360, 0xE0140A18);
        Dots.ring(g, x + 0.5f, y + 0.5f, 17, 3, 0, 360 * part, Ui.mix(Game.bad(), Game.shine(), part));
        Game.medal(g, x, y, 1);
        String cap = Keys.label(key(now.side())).toUpperCase(java.util.Locale.ROOT);
        Game.chip(g, font, cap, x - Ui.capWidth(font, cap) / 2, y - 3, 1);
        // the arrow points where the blow comes from
        int ax = x + (now.side() == Side.LEFT ? -29 : now.side() == Side.RIGHT ? 29 : 0);
        float turn = now.side() == Side.LEFT ? -90 : now.side() == Side.RIGHT ? 90 : 0;
        Dots.pointer(g, ax, now.side() == Side.UP ? y - 29 : y, turn, 1);
    }
}
