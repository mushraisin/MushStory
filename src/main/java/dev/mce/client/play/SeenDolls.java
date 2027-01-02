package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.MceServices;
import dev.mce.data.model.Dolls;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Figures that move only while this player does not look at them (D286). */
final class SeenDolls extends SeenMore {
    private static final double FAR = 64, WIDE = 66, HIGH = 52;
    /** Ticks out of sight until one dares to move, and how far it goes each time. */
    private static final int AWAY = 6;

    private static final double STEP = 0.9, NEAREST = 1.3;
    private static final List<ResourceLocation> STANDS = List.of(mce("statue_stand")), ALL = List.of(mce("statue_stand"), mce("statue_point"), mce("statue_cover"), mce("statue_reach"));

    private final class One {
        final NpcEntity body;
        final Vec3 home;
        int away, pose;
        boolean moved;

        One(Dolls d, Vec3 at, int number) {
            body = new NpcEntity(MceServices.get().npcs().types().npc(), Minecraft.getInstance().level);
            d.npc().ifPresent(body::setNpcId);
            home = at;
            pose = number % poses.size();
            // no row of soldiers: each stands a little as it likes
            turn(body, turn + (Mth.frac(number * 0.618f) - 0.5f) * 14, turn);
            put(at);
            tools.statues().put(body.getId(), d.material().map(Object::toString).orElse(""));
            tools.anims().bind(body, partial -> held());
        }

        void put(Vec3 at) {
            body.setPos(at);
            body.setOldPosAndRot();
        }

        private BodyPose held() {
            BodyPose out = new BodyPose();
            var def = tools.anims().def(poses.get(pose));
            if (def != null) out.add(def, new Play(def, 0).time(def.length() / 2.0), 1);
            return out;
        }

        /** Nobody looks now. */
        void goes(LocalPlayer p) {
            moved = true;
            Vec3 to = p.position().subtract(body.position());
            float yaw = yaw(to);
            switch (what.turns()) {
                case HEAD -> turn(body, yaw - Mth.clamp(Mth.wrapDegrees(yaw - body.yBodyRot), -80, 80), yaw);
                case BODY -> turn(body, yaw, yaw);
                case NOT -> {}
            }
            // only the head: what is behind its back it cannot see, so it turns as far as it must
            body.setXRot((float) Mth.clamp(-Math.toDegrees(Math.atan2(p.getEyeY() - body.getEyeY(), to.horizontalDistance())), -40, 40));
            body.xRotO = body.getXRot();
            if (what.shifts()) pose = (pose + 1 + p.getRandom().nextInt(Math.max(1, poses.size() - 1))) % poses.size();
            if (what.near() <= 0 || to.horizontalDistance() < NEAREST + STEP || body.position().distanceTo(home) + STEP > what.near()) return;
            Vec3 next = body.position().add(to.multiply(1, 0, 1).normalize().scale(STEP));
            if (others(next) || !p.level().noCollision(body.getType().getDimensions().makeBoundingBox(next).deflate(0.05))) return;
            put(next);
        }

        private boolean others(Vec3 at) {
            return all.stream().anyMatch(o -> o != this && o.body.position().distanceTo(at) < 0.8);
        }
    }

    private final Dolls what;
    private final PlayTools tools;
    private final List<ResourceLocation> poses;
    private final List<One> all = new ArrayList<>();
    private final float turn;
    private int noticed, rest;
    private boolean told;

    SeenDolls(SeenPower of, Dolls what, PlayTools tools, JsonObject o) {
        super(of);
        this.what = what;
        this.tools = tools;
        poses = !what.poses().isEmpty() ? what.poses() : what.shifts() ? ALL : STANDS;
        turn = o.has("turn") ? o.get("turn").getAsFloat() : 0;
        if (what.npc().isEmpty()) return;
        List<Vec3> places = o.has("places") ? PlayView.points(o, "places") : List.of(of.at);
        for (Vec3 v : places) all.add(new One(what, v, all.size()));
    }

    private static ResourceLocation mce(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", name);
    }

    private static void turn(NpcEntity who, float body, float head) {
        who.setYRot(body);
        who.yRotO = who.yBodyRot = who.yBodyRotO = body;
        who.yHeadRot = who.yHeadRotO = head;
    }

    @Override
    void keeps(SeenMore was) {
        if (!(was instanceof SeenDolls d) || d.all.size() != all.size()) return;
        noticed = d.noticed;
        told = d.told;
        for (int i = 0; i < all.size(); i++) {
            One a = all.get(i), b = d.all.get(i);
            a.put(b.body.position());
            turn(a.body, b.body.yBodyRot, b.body.yHeadRot);
            a.body.setXRot(b.body.getXRot());
            a.pose = b.pose;
        }
    }

    @Override
    void tick(LocalPlayer p) {
        if (rest > 0) rest--;
        boolean saw = false;
        for (One one : all) {
            if (one.body.position().distanceToSqr(p.position()) > FAR * FAR) continue;
            if (seen(p, one.body)) {
                saw |= one.moved;
                one.moved = false;
                one.away = 0;
            } else if (++one.away == AWAY || one.away % 60 == 0) one.goes(p);
        }
        if (!saw || rest > 0) return;
        rest = 20;
        noticed++;
        if (told || what.count() == 0 || noticed < what.count()) return;
        told = true;
        tell("looked");
    }

    /** A little wider than the screen: nothing is caught moving. */
    private static boolean seen(LocalPlayer p, NpcEntity who) {
        var camera = Minecraft.getInstance().gameRenderer.getMainCamera();
        Vec3 eye = camera.getPosition();
        for (double up : new double[] {1.6, 0.9, 0.2}) {
            Vec3 at = who.position().add(0, up, 0), way = at.subtract(eye);
            double off = Mth.wrapDegrees(yaw(way) - camera.getYRot()), lift = -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())) - camera.getXRot();
            double wide = WIDE / Math.max(0.35, Math.cos(Math.toRadians(camera.getXRot())));
            if (Math.abs(off) > wide || Math.abs(lift) > HIGH) continue;
            if (p.level().clip(new ClipContext(eye, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p)).getLocation().distanceToSqr(at) < 0.01) return true;
        }
        return false;
    }

    @Override
    void draw(RenderLevelStageEvent e, Vec3 eye, float partial, MultiBufferSource.BufferSource to) {
        if (of.gone >= 0) return;
        var render = Minecraft.getInstance().getEntityRenderDispatcher();
        for (One one : all) {
            Vec3 at = one.body.position();
            if (at.distanceToSqr(eye) > FAR * FAR || !e.getFrustum().isVisible(one.body.getBoundingBox().inflate(0.6))) continue;
            render.render(one.body, at.x - eye.x, at.y - eye.y, at.z - eye.z, one.body.yBodyRot, 1, new PoseStack(), to, render.getPackedLightCoords(one.body, 1));
        }
    }

    @Override
    void close() {
        for (One one : all) {
            tools.statues().remove(one.body.getId());
            tools.anims().unbind(one.body);
        }
        all.clear();
    }

    @Override
    String describe() {
        return "\ndolls " + noticed;
    }
}
