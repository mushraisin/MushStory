package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.shaders.FogShape;
import dev.mce.client.MceSounds;
import dev.mce.client.SkyEvent;
import dev.mce.client.sky.SkyPainter;
import dev.mce.client.sky.SkyStage;
import dev.mce.data.model.Enums;
import dev.mce.runtime.timeline.Heavens;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Storms, quakes, meteors and what else falls on a story (D90), seen by one player. */
final class DisasterView extends PlayView {
    /** @param far how far one sees at full power, 0 leaves it; @param color of the air */
    private record Air(double far, int color, Enums.Look look, float weight, String sound) {}

    private static Air air(String kind) {
        return switch (kind) {
            case "fog" -> new Air(9, 0xB9C2C8, null, 0, null);
            case "ash" -> new Air(26, 0x5C5148, Enums.Look.FADED, 0.6f, "quake");
            case "blizzard" -> new Air(18, 0xDCE6EE, Enums.Look.COLD, 0.6f, "storm_wind");
            case "sand" -> new Air(20, 0xA98A5C, Enums.Look.FADED, 0.35f, "storm_wind");
            case "eclipse" -> new Air(0, 0x120A14, Enums.Look.NIGHT, 0.85f, null);
            case "meteors" -> new Air(120, 0x6E3422, Enums.Look.WARM, 0.8f, null);
            case "quake" -> new Air(48, 0x9A9184, null, 0, "quake");
            default -> new Air(42, 0x343B45, Enums.Look.FADED, 0.45f, "storm_wind");
        };
    }

    private final PlayTools tools;
    private final RandomSource random = RandomSource.create();
    private final List<Meteors.One> meteors = new ArrayList<>();
    private String kind = "storm";
    private Air air = air("storm");
    private boolean on;
    private double power;
    private float open, openWas, jolt, joltWas;
    private float rain, thunder;
    private int age, bolt;
    /** Under a roof nothing flies past. */
    private float outside = 1, outsideWas = 1;

    /** What a shader pack is told about the air. */
    private Heavens.Air haze;

    private MceSounds.Loop loop;

    DisasterView(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    void on(JsonObject o) {
        if (o.has("meteor")) {
            meteors.add(new Meteors.One(vec(o.getAsJsonArray("meteor")), age, random.nextFloat() * 6.3f));
            Vec3 at = vec(o.getAsJsonArray("meteor"));
            Minecraft.getInstance()
                    .level
                    .playLocalSound(
                            at.x, at.y + 12, at.z, MceSounds.of("meteor_fall"), SoundSource.WEATHER, 3, 1, false);
            return;
        }
        if (on) quiet();
        var level = Minecraft.getInstance().level;
        if (open <= 0) {
            rain = level.getRainLevel(1);
            thunder = level.getThunderLevel(1);
        } else calm(level);
        kind = o.has("kind") ? o.get("kind").getAsString() : "storm";
        air = air(kind);
        power = o.has("power") ? o.get("power").getAsDouble() : 0.7;
        on = true;
        if (air.look != null) tools.picture().hold("disaster", air.look, air.weight * (float) power, 60);
        if (air.sound != null) {
            loop = new MceSounds.Loop(air.sound, kind.equals("ash") ? 0.7f : 1);
            Minecraft.getInstance().getSoundManager().play(loop);
            loop.level((float) power);
        }
    }

    /** The sky has again what it had before. */
    private void calm(ClientLevel level) {
        if (!kind.equals("storm")) return;
        level.setRainLevel(rain);
        level.setThunderLevel(thunder);
    }

    private void quiet() {
        tools.picture().hold("disaster", null, 1, 60);
        if (loop != null) loop.end();
        loop = null;
    }

    @Override
    void off(JsonObject o) {
        if (on) quiet();
        on = false;
    }

    @Override
    void reset() {
        off(null);
        if (open > 0 && Minecraft.getInstance().level != null) calm(Minecraft.getInstance().level);
        open = openWas = jolt = joltWas = 0;
        meteors.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        age++;
        openWas = open;
        joltWas = jolt;
        open = Mth.clamp(open + (on ? 0.02f : -0.025f), 0, 1);
        jolt *= 0.86f;
        outsideWas = outside;
        outside += ((p.level().canSeeSky(BlockPos.containing(p.getEyePosition())) ? 1 : 0) - outside) * 0.15f;
        meteors.removeIf(m -> m.tick(
                p,
                age,
                random,
                () -> jolt = Math.max(jolt, (float)
                        Mth.clamp(26 / Math.max(6, m.at().distanceTo(p.position())), 0.2, 2.6))));
        if (open <= 0) return;
        if (!on && open <= 0.03f) calm(p.clientLevel);
        var level = p.clientLevel;
        float now = (float) (open * power);
        switch (kind) {
            case "storm" -> {
                level.setRainLevel(Math.max(rain, open));
                level.setThunderLevel(Math.max(thunder, now));
                var leaf = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.SPRUCE_LEAVES.defaultBlockState());
                streaks(p, leaf, (int) (now * 5), 1, 0.05);
                streaks(p, ParticleTypes.RAIN, (int) (now * 30), 0.9, -0.3);
                if (on && --bolt < 0) bolt(p);
            }
            case "quake" -> quake(p, now);
            case "ash" -> {
                around(p, ParticleTypes.WHITE_ASH, (int) (now * 50), 0.02, -0.03);
                around(p, ParticleTypes.ASH, (int) (now * 60), 0.02, -0.03);
                if (random.nextFloat() < now * 0.4f) around(p, ParticleTypes.LAVA, 1, 0, 0);
            }
            case "blizzard" -> streaks(p, ParticleTypes.SNOWFLAKE, (int) (now * 30), 0.7, -0.12);
            case "sand" -> {
                if (random.nextFloat() < now) streaks(p, ParticleTypes.WHITE_ASH, 6, 0.9, 0.02);
            }
            case "meteors" -> {
                around(p, ParticleTypes.SMALL_FLAME, (int) (now * 2), 0.01, 0.01);
                if (on && random.nextFloat() < 0.02f + 0.05f * power) far(p);
            }
            default -> {}
        }
    }

    /** One that comes down behind the hills. */
    private void far(LocalPlayer p) {
        double a = random.nextDouble() * 6.28, far = 70 + random.nextDouble() * 60;
        Vec3 at = p.position().add(Math.cos(a) * far, -4, Math.sin(a) * far);
        meteors.add(new Meteors.One(at, age, random.nextFloat() * 6.3f));
    }

    private void bolt(LocalPlayer p) {
        bolt = (int) (130 - 95 * power) + random.nextInt(60);
        double a = random.nextDouble() * 6.28, far = 18 + random.nextDouble() * 50;
        BlockPos at = p.level()
                .getHeightmapPos(
                        Heightmap.Types.MOTION_BLOCKING,
                        BlockPos.containing(p.getX() + Math.cos(a) * far, 0, p.getZ() + Math.sin(a) * far));
        LightningBolt b = EntityType.LIGHTNING_BOLT.create(p.level());
        if (b == null) return;
        b.setVisualOnly(true);
        b.moveTo(Vec3.atBottomCenterOf(at));
        p.clientLevel.addEntity(b);
    }

    private void quake(LocalPlayer p, float now) {
        if (random.nextFloat() < 0.03f) {
            jolt = Math.max(jolt, 1.6f * now);
            p.playSound(SoundEvents.GENERIC_EXPLODE.value(), 0.5f * now, 0.4f);
        }
        jolt = Math.max(jolt, now * (0.35f + 0.25f * Mth.sin(age * 0.09f)));
        around(p, ParticleTypes.WHITE_ASH, (int) (now * 25), 0.03, -0.02);
        for (int i = 0; i < now * 40; i++) {
            BlockPos at =
                    p.blockPosition().offset(random.nextInt(21) - 10, random.nextInt(9) - 2, random.nextInt(21) - 10);
            var s = p.level().getBlockState(at);
            boolean over = s.isAir() && !p.level().getBlockState(at.above()).isAir();
            boolean under = !s.isAir() && p.level().getBlockState(at.above()).isAir();
            if (!over && !under) continue;
            var of = over ? p.level().getBlockState(at.above()) : s;
            if (of.is(Blocks.GRASS_BLOCK)) of = Blocks.DIRT.defaultBlockState();
            p.level()
                    .addParticle(
                            new BlockParticleOption(over ? ParticleTypes.FALLING_DUST : ParticleTypes.BLOCK, of),
                            at.getX() + random.nextDouble(),
                            at.getY() + (over ? 0.95 : 1.05),
                            at.getZ() + random.nextDouble(),
                            0,
                            under ? 0.25 : 0,
                            0);
        }
    }

    private void around(LocalPlayer p, ParticleOptions what, int n, double side, double down) {
        for (int i = 0; i < n; i++)
            p.level()
                    .addParticle(
                            what,
                            p.getX() + random.triangle(0, 16),
                            p.getEyeY() + random.triangle(2, 9),
                            p.getZ() + random.triangle(0, 16),
                            random.triangle(0, side),
                            down,
                            random.triangle(0, side));
    }

    private static double wind(double age) {
        return 0.7 + 0.25 * Math.sin(age * 0.01);
    }

    private void gusts(RenderLevelStageEvent e, float partial) {
        String of = switch (kind) {
            case "sand" -> "sand";
            case "blizzard" -> "snow";
            case "ash" -> "ash";
            default -> "";
        };
        if (of.isEmpty()) return;
        float gust = 0.8f + 0.2f * Mth.sin((age + partial) * 0.045f) * Mth.sin((age + partial) * 0.017f + 1);
        float now = (float) Math.min(1, 0.35 + power) * gust * Mth.lerp(partial, openWas, open);
        Vec3 eye = e.getCamera().getPosition();
        var stack = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity().mul(e.getModelViewMatrix());
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        Gusts.draw(
                of,
                eye,
                0.7, // the sheets do not turn with it, or they would slide
                of.equals("ash") ? 0.16 : of.equals("snow") ? 0.62 : 0.95,
                age + partial,
                now * Mth.lerp(partial, outsideWas, outside),
                day());
        stack.popMatrix();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
    }

    /** The air is dark at night, whatever is in it. */
    private static float day() {
        float sun = Mth.cos(Minecraft.getInstance().level.getTimeOfDay(1) * Mth.TWO_PI) * 2 + 0.5f;
        return 0.12f + 0.88f * Mth.clamp(sun, 0, 1);
    }

    /** What the wind carries: all of it one way. */
    private void streaks(LocalPlayer p, ParticleOptions what, int n, double speed, double down) {
        double a = wind(age), x = Math.cos(a) * speed, z = Math.sin(a) * speed;
        for (int i = 0; i < n; i++) {
            double ax = p.getX() - x * 9 + random.triangle(0, 14), az = p.getZ() - z * 9 + random.triangle(0, 14);
            double y = p.getEyeY() + random.triangle(1, 6);
            if (!p.level().canSeeSky(BlockPos.containing(ax, y, az))) continue;
            p.level().addParticle(what, ax, y, az, x, down, z);
        }
    }

    @Override
    void world(RenderLevelStageEvent e) {
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES && !meteors.isEmpty())
            Meteors.draw(meteors, e, age + partial);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS && !meteors.isEmpty())
            Meteors.tails(meteors, e, age + partial);
        if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES && open > 0) gusts(e, partial);
    }

    @Override
    void sky(RenderLevelStageEvent e) {
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        if (open <= 0) return;
        if (SkyStage.packed()) dome(e);
        if (kind.equals("eclipse")) Meteors.blackSun(e, Mth.lerp(partial, openWas, open));
    }

    @Override
    void angles(ViewportEvent.ComputeCameraAngles e) {
        float partial = (float) e.getPartialTick(), j = Mth.lerp(partial, joltWas, jolt), t = age + partial;
        if (j < 0.01f) return;
        e.setPitch(e.getPitch() + j * (Mth.sin(t * 1.9f) + 0.6f * Mth.sin(t * 3.7f + 1)));
        e.setYaw(e.getYaw() + j * 0.7f * Mth.sin(t * 2.3f + 2));
        e.setRoll(e.getRoll() + j * 0.8f * Mth.sin(t * 1.4f + 4));
    }

    @Override
    void fog(ViewportEvent.RenderFog e) {
        float o = Mth.lerp((float) e.getPartialTick(), openWas, open);
        if (o <= 0) return;
        if (e.getMode() == FogRenderer.FogMode.FOG_SKY && air.color != 0) { // the dome above is near: it needs more
            float full = kind.equals("eclipse") ? 0.8f : 1;
            e.setNearPlaneDistance(Mth.lerp(o * full, e.getNearPlaneDistance(), -90));
            e.setFarPlaneDistance(Mth.lerp(o * full, e.getFarPlaneDistance(), 40));
            e.setCanceled(true);
            return;
        }
        if (air.far == 0) return;
        float usual = e.getFarPlaneDistance(), far = (float) (air.far / Math.max(0.25, power));
        float now = (float) Math.exp(Mth.lerp(o, Math.log(usual), Math.log(Math.min(usual, far))));
        e.setNearPlaneDistance(Math.min(e.getNearPlaneDistance(), Mth.lerp(o, e.getNearPlaneDistance(), now * 0.1f)));
        e.setFarPlaneDistance(now);
        e.setFogShape(FogShape.SPHERE);
        e.setCanceled(true);
    }

    /** A shader pack has its own sky: the air of the disaster is laid over it. */
    private void dome(RenderLevelStageEvent e) {
        SkyEvent.Haze h = NeoForge.EVENT_BUS.post(new SkyEvent.Haze());
        if (h.air == null || h.air != haze) return; // a scene has its own
        Vec3 eye = e.getCamera().getPosition();
        var from = new SkyPainter.Eye(e.getModelViewMatrix(), e.getProjectionMatrix(), eye.toVector3f(), 0, age % 72000);
        SkyPainter.draw(from, h.air, List.of(), h.much, -1);
    }

    @Override
    void haze(SkyEvent.Haze e) {
        if (open <= 0 || air.color == 0) return;
        float partial = Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false);
        boolean eclipse = kind.equals("eclipse");
        float day = eclipse ? 1 : day();
        int c = 0;
        for (int i = 0; i < 24; i += 8) c |= (int) ((air.color >> i & 255) * day) << i;
        double far = air.far == 0 ? Heavens.CLEAR : air.far / Math.max(0.25, power);
        if (haze == null || haze.low() != c || haze.haze() != far)
            haze = new Heavens.Air(1, c, c, c, 0, 0xFFFFFF, c, 0, far, 0, 0);
        e.air = haze;
        e.much = Mth.lerp(partial, openWas, open) * (eclipse ? 0.8f : (float) Math.min(1, 0.4 + power));
    }

    @Override
    void fogColor(ViewportEvent.ComputeFogColor e) {
        float o = Mth.lerp((float) e.getPartialTick(), openWas, open) * (float) Math.min(1, 0.4 + power);
        if (air.color == 0 || o <= 0) return;
        float day = kind.equals("eclipse") ? 1 : day();
        e.setRed(Mth.lerp(o, e.getRed(), (air.color >> 16 & 255) / 255f * day));
        e.setGreen(Mth.lerp(o, e.getGreen(), (air.color >> 8 & 255) / 255f * day));
        e.setBlue(Mth.lerp(o, e.getBlue(), (air.color & 255) / 255f * day));
    }
}
