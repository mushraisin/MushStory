package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.mce.data.model.Effort;
import dev.mce.data.model.Gun;
import dev.mce.data.model.Power;
import dev.mce.runtime.power.Guns;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** What a client knows about a weapon or about something heavy besides what all {@link SeenPower}s have (D283). */
final class SeenMachine {
    final Power what;
    final Vec3 at;
    final float turn;
    final List<Vec3> places;
    /** Who stands at the weapon; empty when nobody does. */
    String user = "";

    final Map<String, Integer> holds = new HashMap<>();
    int loads, need = 1;
    boolean finished;
    float done, doneWas, doneTo;
    private float yaw, yawWas, pitch, pitchWas, kick, kickWas;
    /** Where its ray has struck, and how long ago. */
    Vec3 struck, way;

    int rayAge = 99;
    private int clicks;

    SeenMachine(Power what, Vec3 at, JsonObject o) {
        this.what = what;
        this.at = at;
        turn = o.has("turn") ? o.get("turn").getAsFloat() : 0;
        places = o.has("places") ? PlayView.points(o, "places") : List.of(at);
        yaw = yawWas = turn;
        news(o);
        done = doneWas = doneTo;
    }

    Machine look() {
        return Machine.of(what instanceof Gun g ? g.look() : ((Effort) what).look());
    }

    boolean drawn() {
        return !(what instanceof Effort e) || !e.look().equals(Effort.NONE);
    }

    /** The server tells all of it again: where it looks stays. */
    void keeps(SeenMachine was) {
        yaw = was.yaw;
        yawWas = was.yawWas;
        pitch = was.pitch;
        pitchWas = was.pitchWas;
        kick = was.kick;
        done = was.done;
        doneWas = was.doneWas;
    }

    /** @return whether it has shot */
    boolean news(JsonObject o) {
        if (o.has("user")) user = o.get("user").getAsString();
        if (o.has("holds")) {
            holds.clear();
            o.getAsJsonObject("holds").entrySet().forEach(e -> holds.put(e.getKey(), e.getValue().getAsInt()));
        }
        if (o.has("done")) doneTo = o.get("done").getAsFloat();
        if (o.has("need")) need = o.get("need").getAsInt();
        if (o.has("finished")) finished = o.get("finished").getAsBoolean();
        if (o.has("loads")) loads = o.get("loads").getAsInt();
        if (!o.has("way")) return false;
        way = PlayView.vec(o.getAsJsonArray("way"));
        struck = o.has("to") ? PlayView.vec(o.getAsJsonArray("to")) : null;
        rayAge = 0;
        kick = kickWas = 1;
        return true;
    }

    void tick() {
        yawWas = yaw;
        pitchWas = pitch;
        kickWas = kick;
        doneWas = done;
        kick *= 0.72f;
        rayAge++;
        if (loads > 0 && --loads == 0) look().sound("ready", at.add(0, 1, 0), 0.8f);
        done += Mth.clamp(doneTo - done, -0.05f, 0.05f);
        if (doneTo > doneWas && ++clicks % 9 == 0) look().sound("goes", at.add(0, 1, 0), 0.7f);
        if (what instanceof Gun g && !user.isEmpty()) {
            Player p = Minecraft.getInstance().level.getPlayerByUUID(UUID.fromString(user));
            if (p != null) {
                aims(Guns.yaw(g, turn, p.getYRot()), Guns.pitch(p.getXRot()));
                p.yBodyRot = p.getYRot(); // the whole body goes round with it
                if (Math.abs(Mth.wrapDegrees(p.yBodyRotO - p.yBodyRot)) > 60) p.yBodyRotO = p.yBodyRot;
            }
        }
    }

    void aims(float yaw, float pitch) {
        this.yaw = yawWas + Mth.wrapDegrees(yaw - yawWas);
        this.pitch = pitch;
    }

    float yaw(float partial) {
        return Mth.lerp(partial, yawWas, yaw);
    }

    float pitch(float partial) {
        return Mth.lerp(partial, pitchWas, pitch);
    }

    int total() {
        return what instanceof Gun g ? (int) Math.max(2, Math.round(g.reload() * 20)) : 1;
    }

    /** 0 just after a shot, 1 when it can shoot. */
    float load(float partial) {
        if (loads <= 0) return 1;
        float all = total(), passed = all - loads + partial, lets = Math.min(3, all * 0.3f);
        if (passed < lets) return 1 - passed / lets;
        float k = Mth.clamp((passed - lets) / (all - lets) * 1.12f, 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** Where its barrel ends. */
    Vec3 muzzle(float partial) {
        return Guns.pivot(at).add(Vec3.directionFromRotation(pitch(partial), yaw(partial)).scale(Gun.MUZZLE));
    }

    /** @param own the player who looks holds it: it goes exactly with the eyes */
    void draw(PoseStack pose, VertexConsumer to, Vec3 eye, float partial, float come, float time, float[] own) {
        if (!drawn()) return;
        float y = own == null ? yaw(partial) : own[0], x = own == null ? pitch(partial) : own[1];
        var level = Minecraft.getInstance().level;
        boolean ready = loads <= 0 || load(partial) >= 0.999f;
        for (int i = 0; i < places.size(); i++) {
            Vec3 p = places.get(i);
            if (p.distanceToSqr(eye) > 160 * 160) continue;
            // a handle nobody has moves with the others: it is one thing they move
            var s = new Machine.State(Mth.wrapDegrees(y - turn), x, load(partial), ready, Mth.lerp(partial, kickWas, kick), Mth.lerp(partial, doneWas, done), time, come);
            pose.pushPose();
            pose.translate(p.x - eye.x, p.y - eye.y, p.z - eye.z);
            pose.mulPose(Axis.YP.rotationDegrees(-turn));
            look().draw(pose, to, LevelRenderer.getLightColor(level, BlockPos.containing(p.x, p.y + 1, p.z)), s);
            pose.popPose();
        }
    }
}
