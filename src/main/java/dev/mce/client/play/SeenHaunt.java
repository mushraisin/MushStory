package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.data.model.Haunt;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** What is seen of a place that is not at rest (D284): pictures that hang askew or fall, things that fly. Doors and lids are of the game. */
final class SeenHaunt extends SeenMore {
    /** As on the server. */
    private static final double PACE = 0.55;

    private static final int LIES = 70;

    private static final class Picture {
        int how, age;
        /** How deep it has to fall. */
        double deep;
        final float side;

        Picture(int entity) {
            side = entity % 2 == 0 ? 1 : -1;
        }

        /** Ticks until it is on the floor. */
        double lands() {
            return Math.sqrt(2 * deep / 0.06);
        }
    }

    private static final class Thing {
        final ItemStack item;
        final Vec3 turns;
        Vec3 at, was, way;
        int age, lies;

        Thing(ItemStack item, Vec3 at, Vec3 to) {
            this.item = item;
            this.at = was = at;
            double ticks = Math.max(1, at.distanceTo(to) / PACE);
            way = to.subtract(at).scale(1 / ticks).add(0, 0.5 * 0.02 * ticks, 0); // a low arc
            var r = Minecraft.getInstance().level.random;
            turns = new Vec3(18 + r.nextInt(16), 9 + r.nextInt(14), r.nextInt(10));
        }
    }

    private final Haunt what;
    private final Map<Integer, Picture> pictures = new HashMap<>();
    private final List<Thing> things = new ArrayList<>();
    private int fell, flew;

    SeenHaunt(SeenPower of, Haunt what, JsonObject o) {
        super(of);
        this.what = what;
        if (!o.has("pictures")) return;
        JsonArray a = o.getAsJsonArray("pictures");
        for (int i = 0; i + 1 < a.size(); i += 2) {
            Picture p = picture(a.get(i).getAsInt(), a.get(i + 1).getAsInt());
            p.age = 400;
        }
    }

    private Picture picture(int entity, int how) {
        Picture p = pictures.computeIfAbsent(entity, Picture::new);
        p.how = how;
        p.age = 0;
        if (how >= 2 && Minecraft.getInstance().level.getEntity(entity) instanceof HangingEntity e) p.deep = deep(e);
        return p;
    }

    private static double deep(HangingEntity e) {
        AABB box = e.getBoundingBox();
        Vec3 from = new Vec3(box.getCenter().x, box.minY + 0.02, box.getCenter().z).add(Vec3.atLowerCornerOf(e.getDirection().getNormal()).scale(0.06));
        var hit = e.level().clip(new ClipContext(from, from.subtract(0, 12, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, e));
        return from.y - hit.getLocation().y;
    }

    /** This one is drawn here, not where it hangs. */
    boolean moves(Entity e) {
        return pictures.containsKey(e.getId()) && of.gone < 0;
    }

    @Override
    void news(JsonObject o) {
        if (o.has("picture")) {
            int id = o.get("picture").getAsInt();
            picture(id, o.get("how").getAsInt());
            Entity e = Minecraft.getInstance().level.getEntity(id);
            if (e != null) sound(e.position(), SoundEvents.ITEM_FRAME_ROTATE_ITEM, 1, 0.5f);
        }
        if (!o.has("fly")) return;
        ResourceLocation id = ResourceLocation.parse(o.get("fly").getAsString());
        ItemStack item = new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElse(Items.BOOK));
        things.add(new Thing(item, PlayView.vec(o.getAsJsonArray("at")), PlayView.vec(o.getAsJsonArray("to"))));
        flew++;
    }

    private static void sound(Vec3 at, SoundEvent s, float loud, float pitch) {
        Minecraft.getInstance().level.playLocalSound(at.x, at.y, at.z, s, SoundSource.AMBIENT, loud, pitch, false);
    }

    @Override
    void tick(LocalPlayer p) {
        if (shown) shows(p);
        var level = Minecraft.getInstance().level;
        pictures.forEach((id, x) -> {
            x.age++;
            if (x.how < 2 || x.deep <= 0 || x.age != (int) Math.ceil(x.lands())) return;
            Entity e = level.getEntity(id);
            if (e == null) return;
            fell++;
            Vec3 floor = e.position().subtract(0, x.deep, 0);
            sound(floor, SoundEvents.ITEM_FRAME_BREAK, 1.8f, 0.6f);
            sound(floor, SoundEvents.GLASS_BREAK, 0.5f, 0.7f);
        });
        things.removeIf(t -> {
            t.was = t.at;
            t.age++;
            if (t.lies > 0) return ++t.lies > LIES;
            t.way = t.way.subtract(0, 0.02, 0);
            Vec3 next = t.at.add(t.way);
            var hit = level.clip(new ClipContext(t.at, next, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, p));
            if (hit.getType() == HitResult.Type.MISS) {
                t.at = next;
                return t.age > 200;
            }
            Vec3 out = Vec3.atLowerCornerOf(hit.getDirection().getNormal());
            double hard = t.way.length();
            t.at = hit.getLocation().add(out.scale(0.09));
            if (hit.getDirection() == Direction.UP && hard < 0.3) {
                t.lies = 1;
                return false;
            }
            sound(t.at, SoundEvents.ITEM_FRAME_REMOVE_ITEM, (float) Math.min(1.6, hard * 3), 0.6f);
            for (int i = 0; i < 5 * hard; i++) level.addParticle(new ItemParticleOption(ParticleTypes.ITEM, t.item), t.at.x, t.at.y, t.at.z, out.x * 0.1, 0.1, out.z * 0.1);
            t.way = t.way.subtract(out.scale(1.35 * t.way.dot(out))).scale(0.45);
            return false;
        });
    }

    /** In the picture of the editor it all happens by itself, again and again. */
    private void shows(LocalPlayer p) {
        int beat = of.age % 160;
        var level = Minecraft.getInstance().level;
        if (beat == 0) pictures.clear();
        boolean frames = what.deeds().contains(Haunt.Deed.PICTURES), flying = what.deeds().contains(Haunt.Deed.THINGS);
        if (frames && (beat == 20 || beat == 60))
            for (HangingEntity e : level.getEntitiesOfClass(HangingEntity.class, AABB.ofSize(of.at, what.radius() * 2, what.radius() * 2, what.radius() * 2))) if (e.getDirection().getAxis().isHorizontal()) picture(e.getId(), beat == 20 ? 1 : 2);
        if (!flying || beat % 40 != 10) return;
        double a = level.random.nextDouble() * 6.28, r = Math.min(4, what.radius() * 0.6);
        ResourceLocation id = what.things().isEmpty() ? ResourceLocation.withDefaultNamespace("book") : what.things().get(level.random.nextInt(what.things().size()));
        Vec3 side = new Vec3(Math.cos(a) * r, 1.3, Math.sin(a) * r);
        things.add(new Thing(new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElse(Items.BOOK)), of.at.add(side), of.at.add(side.multiply(-1, 1, -1))));
    }

    @Override
    void draw(RenderLevelStageEvent e, Vec3 eye, float partial, MultiBufferSource.BufferSource to) {
        Minecraft mc = Minecraft.getInstance();
        var render = mc.getEntityRenderDispatcher();
        if (of.gone < 0)
            pictures.forEach((id, x) -> {
                if (!(mc.level.getEntity(id) instanceof HangingEntity h) || !e.getFrustum().isVisible(h.getBoundingBox().inflate(0.5).expandTowards(0, -x.deep, 0))) return;
                PoseStack pose = new PoseStack();
                Vec3 at = h.position().subtract(eye);
                pose.translate(at.x, at.y, at.z);
                hangs(pose, h, x, partial);
                render.render(h, 0, 0, 0, h.getYRot(), partial, pose, to, render.getPackedLightCoords(h, partial));
            });
        for (Thing t : things) {
            Vec3 at = t.was.lerp(t.at, partial);
            PoseStack pose = new PoseStack();
            pose.translate(at.x - eye.x, at.y - eye.y, at.z - eye.z);
            if (t.lies > 0) {
                pose.mulPose(Axis.YP.rotationDegrees((float) t.turns.y * 20));
                pose.mulPose(Axis.XP.rotationDegrees(90));
                float less = Mth.clamp((LIES - t.lies - partial) / 8, 0, 1);
                pose.scale(less, less, less);
            } else {
                float a = t.age + partial;
                pose.mulPose(Axis.YP.rotationDegrees((float) t.turns.y * a));
                pose.mulPose(Axis.XP.rotationDegrees((float) t.turns.x * a));
                pose.mulPose(Axis.ZP.rotationDegrees((float) t.turns.z * a));
            }
            pose.scale(1.15f, 1.15f, 1.15f);
            pose.translate(0, -0.12, 0);
            mc.getItemRenderer().renderStatic(t.item, ItemDisplayContext.GROUND, LevelRenderer.getLightColor(mc.level, BlockPos.containing(at)), OverlayTexture.NO_OVERLAY, pose, to, mc.level, 0);
        }
    }

    /** It swings on one nail; then that gives way too, and it leans against the wall where it has fallen. */
    private static void hangs(PoseStack pose, HangingEntity e, Picture x, float partial) {
        double wide = Math.max(e.getBoundingBox().getXsize(), e.getBoundingBox().getZsize()) / 2, high = e.getBoundingBox().getYsize() / 2;
        float t = x.age + partial, rest = 13 * x.side;
        Vec3 out = Vec3.atLowerCornerOf(e.getDirection().getNormal());
        Axis normal = Axis.of(out.toVector3f());
        Vec3 along = new Vec3(-out.z, 0, out.x);
        double lands = x.lands(), fall = x.how < 2 ? 0 : t >= lands ? x.deep : 0.03 * t * t;
        float tilt = rest;
        if (x.how < 2) tilt = rest * (1 - (float) (Math.exp(-t * 0.07) * Math.cos(t * 0.42)));
        else {
            float over = Mth.clamp((float) (t / Math.max(1, lands)), 0, 1);
            tilt = Mth.lerp(over, rest, 0);
            if (t > lands) tilt = (float) (5 * x.side * Math.exp(-(t - lands) * 0.3) * Math.cos((t - lands) * 1.1));
        }
        Vec3 nail = along.scale(wide * x.side * 0.8).add(0, high * 0.9, 0);
        pose.translate(0, -fall, 0);
        pose.translate(nail.x, nail.y, nail.z);
        pose.mulPose(normal.rotationDegrees(tilt));
        pose.translate(-nail.x, -nail.y, -nail.z);
        if (x.how < 2 || t < lands) return;
        float lean = 9 * Mth.clamp((float) (t - lands) / 5, 0, 1); // its foot has slid from the wall
        pose.translate(out.x * 0.16 * lean / 9, -high, out.z * 0.16 * lean / 9);
        pose.mulPose(Axis.of(along.toVector3f()).rotationDegrees(lean));
        pose.translate(0, high, 0);
    }

    @Override
    String describe() {
        return "\nhaunt " + fell + " " + flew;
    }
}
