package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.mce.client.light.WorldLamps;
import dev.mce.client.ui.Keys;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.Loose;
import dev.mce.runtime.physics.Bodies;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A thing that came loose (D289): the other mod draws its blocks; its chain and what hands do with it are here. */
final class SeenLoose extends SeenMore {
    private static final double REACH = 5;

    private final Loose what;
    private UUID body;
    private Vec3 own, hook, goal;
    private final Set<String> grabs = new HashSet<>();
    private boolean mine, finished;
    /** One of them was pushed while the key was down: the same press must take hold of none. */
    private static boolean pushed;
    /** The place of it the player looks at, as one of its own, or null. */
    private Vec3 looked;

    private Vec3 lamp;
    private int lamps;
    private BlockState shines;
    private int asked;
    private float hint;

    SeenLoose(SeenPower of, Loose what, JsonObject o) {
        super(of);
        this.what = what;
        if (o.has("places")) {
            List<Vec3> places = PlayView.points(o, "places");
            goal = what.goal().isPresent() ? places.get(4) : null;
        }
        if (o.has("body")) {
            body = UUID.fromString(o.get("body").getAsString());
            own = PlayView.vec(o.getAsJsonArray("own"));
            hook = PlayView.vec(o.getAsJsonArray("hook"));
        }
        if (o.has("lamp")) {
            lamp = PlayView.vec(o.getAsJsonArray("lamp"));
            lamps = o.get("lamps").getAsInt();
            shines = Block.stateById(o.get("of").getAsInt());
        }
        news(o);
    }

    /** Its lamps light the room wherever it swings. */
    @Override
    Vec3 glows() {
        return lamp != null && there() ? Bodies.get().out(Minecraft.getInstance().level, body, lamp, Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) : null;
    }

    @Override
    Lamp lamp() {
        return WorldLamps.carried(shines, lamps);
    }

    @Override
    void news(JsonObject o) {
        if (o.has("finished")) finished = o.get("finished").getAsBoolean();
        if (!o.has("grabs")) return;
        grabs.clear();
        o.getAsJsonArray("grabs").forEach(g -> grabs.add(g.getAsString()));
    }

    @Override
    void keeps(SeenMore was) {
        if (!(was instanceof SeenLoose l)) return;
        mine = l.mine;
        hint = l.hint;
        asked = l.asked;
    }

    private boolean there() {
        return body != null && Bodies.there() && of.gone < 0 && Bodies.get().has(Minecraft.getInstance().level, body);
    }

    @Override
    void tick(LocalPlayer p) {
        Minecraft mc = Minecraft.getInstance();
        if (asked > 0) asked--;
        pushed &= mc.options.keyUse.isDown();
        looked = null;
        boolean free = mc.screen == null && !p.isSpectator() && what.drag() && there();
        if (free && p.getMainHandItem().isEmpty() && mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
                && body.equals(Bodies.get().of(mc.level, hit.getBlockPos()))) {
            Vec3 at = hit.getLocation();
            looked = at.distanceToSqr(hit.getBlockPos().getCenter()) < 4 ? at : Bodies.get().in(mc.level, body, at);
            if (Bodies.get().out(mc.level, body, looked, 1).distanceTo(p.getEyePosition()) > REACH) looked = null;
        }
        boolean held = grabs.contains(p.getStringUUID());
        if (mine && (!free || !mc.options.keyUse.isDown() || !held && asked == 0)) lets(false);
        hint = Math.clamp(hint + ((looked != null || mine) && !mc.options.hideGui ? 0.2f : -0.2f), 0, 1);
        if (goal != null && !finished && !grabs.isEmpty() && p.tickCount % 3 == 0) {
            var r = p.getRandom();
            mc.level.addParticle(ParticleTypes.END_ROD, goal.x + r.nextGaussian() * 0.35, goal.y + r.nextDouble() * 0.3, goal.z + r.nextGaussian() * 0.35, 0, 0.03, 0);
        }
    }

    private void lets(boolean blow) {
        mine = false;
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("grab", false);
        if (blow) o.addProperty("throws", true);
        PlayView.send("power", o);
    }

    @Override
    boolean use(InputEvent.InteractionKeyMappingTriggered e) {
        if (mine) {
            if (e.isAttack()) {
                lets(true);
                pushed = true;
            }
        } else {
            LocalPlayer p = Minecraft.getInstance().player;
            if (!e.isUseItem() || looked == null || p == null || p.isShiftKeyDown()) return false;
            if (pushed) { // nor may it do anything else with what is behind
                e.setSwingHand(false);
                e.setCanceled(true);
                return true;
            }
            mine = true;
            asked = 20;
            JsonObject o = new JsonObject();
            o.addProperty("id", id);
            JsonArray a = new JsonArray();
            for (double v : new double[] {looked.x, looked.y, looked.z}) a.add(v);
            o.add("grab", a);
            PlayView.send("power", o);
        }
        e.setSwingHand(false);
        e.setCanceled(true);
        return true;
    }

    @Override
    List<Keys.Does> keys() {
        if (hint < 0.05f) return List.of();
        var o = Minecraft.getInstance().options;
        return mine
                ? List.of(new Keys.Does(o.keyUse, I18n.get("mce.play.loose.holds")), new Keys.Does(o.keyAttack, I18n.get("mce.play.loose.throws")))
                : List.of(new Keys.Does(o.keyUse, I18n.get("mce.play.loose.take")));
    }

    @Override
    float keysShown() {
        return hint;
    }

    /** The chain it hangs on. */
    @Override
    void draw(RenderLevelStageEvent e, Vec3 eye, float partial, MultiBufferSource.BufferSource to) {
        if (what.holds() != Loose.Holds.ROPE || !there()) return;
        var level = Minecraft.getInstance().level;
        AABB room = Bodies.get().room(level, body);
        // its middle turns around the hook: the chain ends where the thing begins
        Vec3 low = Bodies.get().out(level, body, own.add(0, -1, 0), partial).subtract(hook).normalize();
        double far = hook.distanceTo(room.getCenter()) - top;
        if (top < 0) {
            top = room.getYsize() / 2;
            return;
        }
        if (far < 0.1 || far > 48) return;
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(hook.x - eye.x, hook.y - eye.y, hook.z - eye.z);
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, -1, 0), low.toVector3f()));
        for (double y = 0; y < far; y++) {
            float part = (float) Math.min(1, far - y);
            pose.pushPose();
            pose.translate(-0.5, -y - part, -0.5);
            pose.scale(1, part, 1);
            BlockPos at = BlockPos.containing(hook.add(low.scale(y + 0.5)));
            Minecraft.getInstance().getBlockRenderer().renderSingleBlock(
                    Blocks.CHAIN.defaultBlockState(), pose, to, LevelRenderer.getLightColor(level, at), OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.popPose();
    }

    /** From its middle to its upper side, when it came loose. */
    private double top = -1;

    @Override
    String describe() {
        return "\nloose " + (there() ? "there" : "none") + (mine ? " held" : "") + (pushed ? " pushed" : "") + (finished ? " done" : "") + (looked != null ? " looked" : "");
    }
}
