package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Action;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Inner;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/** What fear does to the eyes and ears of the player (D94). */
final class FearView extends PlayView {
    private record Later(int at, Runnable does) {}

    private final PlayTools tools;
    private final BeltView belt;
    private final Dread dread = new Dread();
    private final Murmur murmur = new Murmur();
    private final Ghosts ghosts;
    private final Frights frights;
    private final RandomSource random = RandomSource.create();
    private final List<Later> later = new ArrayList<>();
    private List<Inner.Vision> visions = List.of();
    private boolean on, meter;
    private float goal, now, was, held;
    private double beats, beatsWas;
    private int age;
    private MceSounds.Loop air;

    FearView(PlayTools tools, BeltView belt) {
        this.tools = tools;
        this.belt = belt;
        ghosts = new Ghosts(tools);
        frights = new Frights(tools);
    }

    @Override
    void on(JsonObject o) {
        if (o.has("vision")) {
            int i = o.get("vision").getAsInt();
            if (i < visions.size()) see(visions.get(i));
            return;
        }
        if (o.has("level")) goal = o.get("level").getAsFloat() / 100;
        if (!o.has("type")) return;
        o.remove("level");
        Action.CODEC.parse(JsonOps.INSTANCE, o).result().ifPresent(a -> {
            Inner.Fear f = (Inner.Fear) a;
            visions = f.seen();
            meter = f.meter();
        });
        on = true;
    }

    @Override
    void off(JsonObject o) {
        on = false;
        goal = 0;
        later.clear();
        ghosts.reset();
        frights.reset();
    }

    @Override
    void reset() {
        off(null);
        now = was = 0;
        murmur.reset();
        dread.gone();
        if (air != null) air.end();
        air = null;
        held = 0;
        tools.picture().hold("fear", null, 1, 10);
    }

    // --- what is seen and heard ---

    private void see(Inner.Vision v) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return;
        Optional<ResourceLocation> own = v.sound();
        v.text().ifPresent(t -> murmur.say(tools.text().apply(t)));
        switch (v.kind()) {
            case WHISPER -> {
                double side = random.nextBoolean() ? 90 : -90;
                sound(own, MceSounds.of("fear_whisper_" + (1 + random.nextInt(3))), beside(p, side, 1.2), 1);
            }
            case EYES -> {
                ghosts.eyes(p, now);
                sound(own, MceSounds.of("fear_eyes"), beside(p, 0, 5), 0.8f);
            }
            case STEPS -> {
                if (own.isPresent()) sound(own, null, beside(p, 180, 3), 1);
                else steps(p);
            }
            case KNOCK -> knock(p, own);
            case FIGURE -> {
                ghosts.figure(p, v);
                sound(own, MceSounds.of("fear_figure"), beside(p, 0, 3), 1);
            }
            case BEHIND -> {
                ghosts.behind(p, v);
                sound(own, SoundEvents.PLAYER_BREATH, beside(p, 180, 1), 0.7f);
            }
            case SHADOW -> {
                frights.shadow(p, v);
                sound(own, null, beside(p, 0, 6), 1);
            }
            case HANDS -> {
                frights.hands();
                sound(own, MceSounds.of("fear_eyes"), beside(p, 0, 1), 0.9f);
            }
            case FLICKER -> {
                frights.flicker();
                sound(own, null, p.getEyePosition(), 1);
            }
            case NAME -> {
                if (v.text().isEmpty()) murmur.say(p.getName().getString());
                sound(own, MceSounds.of("fear_whisper_" + (1 + random.nextInt(3))), beside(p, 180, 0.9), 1);
            }
            case BREATH -> breath(p, own);
            case OWN -> sound(own, null, beside(p, random.nextFloat() * 360, 4), 1);
        }
    }

    private static Vec3 beside(LocalPlayer p, double turn, double far) {
        return p.getEyePosition()
                .add(Vec3.directionFromRotation(0, p.getYRot() + (float) turn).scale(far));
    }

    private static void sound(Optional<ResourceLocation> own, SoundEvent usual, Vec3 at, float loud) {
        SoundEvent s = own.map(SoundEvent::createVariableRangeEvent).orElse(usual);
        if (s != null)
            Minecraft.getInstance().level.playLocalSound(at.x, at.y, at.z, s, SoundSource.AMBIENT, loud, 1, false);
    }

    /** Somebody walks behind and stops a moment after the player would have heard enough. */
    private void steps(LocalPlayer p) {
        int n = 4 + random.nextInt(3);
        for (int i = 0; i < n; i++) {
            double far = 5.5 - i * 0.7;
            later.add(new Later(age + i * 8, () -> {
                Vec3 at = beside(p, 180, far).subtract(0, p.getEyeHeight(), 0);
                var under = p.level().getBlockState(BlockPos.containing(at.x, at.y - 0.4, at.z));
                var kind = (under.isAir() ? p.getBlockStateOn() : under).getSoundType(p.level(), p.blockPosition(), p);
                p.level()
                        .playLocalSound(
                                at.x, at.y, at.z, kind.getStepSound(), SoundSource.AMBIENT, 0.55f, 0.82f, false);
            }));
        }
    }

    /** Somebody breathes at the neck. */
    private void breath(LocalPlayer p, Optional<ResourceLocation> own) {
        for (int i = 0; i < 3; i++)
            later.add(new Later(age + i * 26, () -> {
                Vec3 at = beside(p, 172, 0.6);
                var s = own.map(SoundEvent::createVariableRangeEvent).orElse(SoundEvents.PLAYER_BREATH);
                p.level().playLocalSound(at.x, at.y, at.z, s, SoundSource.AMBIENT, 0.7f, 0.55f, false);
            }));
    }

    /** Three knocks at a door nearby, or behind the player. */
    private void knock(LocalPlayer p, Optional<ResourceLocation> own) {
        Vec3 at = BlockPos.findClosestMatch(
                        p.blockPosition(),
                        12,
                        5,
                        b -> p.level().getBlockState(b).getBlock() instanceof DoorBlock)
                .map(Vec3::atCenterOf)
                .orElse(beside(p, 180, 6));
        for (int i = 0; i < 3; i++)
            later.add(new Later(
                    age + i * 10,
                    () -> sound(own, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, at, own.isPresent() ? 1 : 0.4f)));
    }

    // --- the picture ---

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        was = now;
        now += Mth.clamp((goal - now) * 0.08f, -0.012f, 0.012f);
        if (Math.abs(goal - now) < 0.002f) now = goal;
        murmur.tick();
        ghosts.tick(p);
        frights.tick(p);
        for (Later l : List.copyOf(later)) if (l.at <= age) l.does.run();
        later.removeIf(l -> l.at <= age);
        float want = Math.round(Mth.clamp((now - 0.3f) / 0.7f, 0, 1) * 8) / 8f * 0.5f;
        if (want != held) tools.picture().hold("fear", want == 0 ? null : Enums.Look.HORROR, held = want, 30);
        if (now > 0.02f && air == null) {
            air = new MceSounds.Loop("fear_air", 1);
            Minecraft.getInstance().getSoundManager().play(air);
        }
        if (air != null) {
            air.level(Mth.clamp((now - 0.15f) / 0.7f, 0, 1) * 0.75f);
            if (now <= 0.02f) {
                air.end();
                air = null;
            }
        }
        beatsWas = beats;
        if (now > 0.3f) beats += (68 + 74 * now) / 1200;
        if (Math.floor(beats) > Math.floor(beatsWas))
            MceSounds.play(SoundEvents.WARDEN_HEARTBEAT, 0.9f + 0.15f * now, (now - 0.25f) * 0.9f);
    }

    /** A short push with every beat of the heart. */
    private float beat(float partial) {
        double x = Mth.frac(Mth.lerp(partial, beatsWas, beats)) / 0.09;
        return now <= 0.3f ? 0 : (float) (x * Math.exp(1 - x)) * now;
    }

    @Override
    void fov(ViewportEvent.ComputeFov e) {
        if (now > 0.3f) e.setFOV(e.getFOV() * (1 - 0.07f * (now - 0.3f) - 0.014f * beat((float) e.getPartialTick())));
    }

    @Override
    void angles(ViewportEvent.ComputeCameraAngles e) {
        float shakes = Mth.clamp((now - 0.6f) / 0.4f, 0, 1), t = age + (float) e.getPartialTick();
        if (shakes <= 0) return;
        e.setPitch(e.getPitch() + shakes * 0.16f * (Mth.sin(t * 1.7f) + Mth.sin(t * 2.9f + 1)));
        e.setRoll(e.getRoll() + shakes * 0.35f * Mth.sin(t * 0.21f));
    }

    @Override
    void world(RenderLevelStageEvent e) {
        ghosts.world(e);
        frights.world(e);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float much = Mth.lerp(partial, was, now);
        if (much > 0.05f) {
            dread.paint(g, Math.min(1, much + 0.05f * beat(partial)), age);
            dread.draw(g);
        }
        frights.draw(g, partial);
        murmur.draw(g, partial);
        if (on && meter && much > 0.01f && !belt.away.getAsBoolean()) meter(g, much);
    }

    /** Its sign stands beside the hotbar. */
    boolean metered() {
        return on && meter && now > 0.01f;
    }

    private void meter(GuiGraphics g, float much) {
        int x = g.guiWidth() / 2 + belt.beside(g, 19), y = g.guiHeight() - 17 - belt.over(g);
        int c = Ui.mix(0xFFB9C6DC, 0xFFFF5548, Mth.clamp((much - 0.4f) / 0.5f, 0, 1));
        float alpha = Math.min(1, much * 10);
        Sign.SKULL.medal(g, x, y, alpha);
        Dots.ring(g, x + 0.5f, y + 0.5f, 12.5f, 4, 0, 360, Ui.fade(0xFF140A18, alpha * 0.8f));
        Dots.ring(g, x + 0.5f, y + 0.5f, 12.5f, 2, 0, 360 * much, Ui.fade(c, alpha));
    }
}
