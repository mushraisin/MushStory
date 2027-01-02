package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.data.model.Tape;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.power.Tapes;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** A screen with what a camera elsewhere sees, and somebody in it who is not there (D285). */
final class SeenTape extends SeenMore {
    private static final double SEEN = 28, LOOKS = 9;
    /** Milliseconds between two pictures: as jerky as such a camera is. */
    private static final int FRAME = 66;
    /** Ticks of noise before a recording and after it. */
    private static final int SNOW = 14, END = 30;

    private final Tape what;
    private final PlayTools tools;
    private final float turn;
    private final Vec3 eye, aim;
    private final List<Vec3> way;
    private TapePicture picture = new TapePicture();
    private final TapeBodies bodies = new TapeBodies();
    private final List<JsonArray> frames = new ArrayList<>();
    private final NpcEntity guest;
    private GlassRoom room;
    private JsonArray now = new JsonArray(), was = new JsonArray();
    private int since, step, looked, away = 100, played = -1;
    private boolean noticed, looks, asked, told;
    private long taken;
    private double drawn;

    SeenTape(SeenPower of, Tape what, PlayTools tools, JsonObject o) {
        super(of);
        this.what = what;
        this.tools = tools;
        turn = o.has("turn") ? o.get("turn").getAsFloat() : 0;
        List<Vec3> places = o.has("places") ? PlayView.points(o, "places") : List.of(of.at, of.at.add(0, 3, 0), of.at.add(4, 1, 0));
        eye = places.get(1);
        aim = places.get(2);
        way = places.subList(3, places.size());
        guest = what.npc().isPresent() && !way.isEmpty() ? TapeBodies.character(what.npc().get()) : null;
        if (guest != null) {
            TapeBodies.put(guest, way.getFirst(), 0, 0, 0, false, 0);
            what.anim().ifPresent(a -> tools.anims().bind(guest, partial -> acts(a)));
        }
        news(o);
    }

    private BodyPose acts(net.minecraft.resources.ResourceLocation anim) {
        BodyPose out = new BodyPose();
        var def = tools.anims().def(anim);
        if (def != null) out.add(def, new Play(def, 0).time((of.age / 20.0) % Math.max(0.05, def.length())), 1);
        return out;
    }

    @Override
    void news(JsonObject o) {
        if (o.has("who")) bodies.who(o.getAsJsonArray("who"));
        if (o.has("room")) {
            if (room != null) room.close();
            room = GlassRoom.of(o.getAsJsonObject("room")).made();
        }
        if (o.has("frame")) {
            was = now;
            now = o.getAsJsonArray("frame");
            since = 0;
        }
        if (!o.has("record")) return;
        JsonObject r = o.getAsJsonObject("record");
        bodies.forget();
        bodies.who(r.getAsJsonArray("who"));
        frames.clear();
        r.getAsJsonArray("frames").forEach(f -> frames.add(f.getAsJsonArray()));
        played = 0;
        sound(0.9f);
    }

    @Override
    void keeps(SeenMore was) {
        if (!(was instanceof SeenTape t)) return;
        step = t.step;
        looked = t.looked;
        told = t.told;
        played = t.played;
        frames.addAll(t.frames);
        if (room != null || !t.eye.equals(eye) || !t.aim.equals(aim)) return;
        room = t.room; // while the author pulls at something else
        picture = t.picture;
        t.room = null;
        t.picture = new TapePicture();
    }

    private void sound(float pitch) {
        Minecraft.getInstance().level.playLocalSound(of.at.x, of.at.y + 0.5, of.at.z, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5f, pitch, false);
    }

    // --- time ---

    /** Ticks it lasts. */
    private int length() {
        return frames.size() > 5 ? frames.size() * Tapes.STEP : (int) (what.length() * 20);
    }

    @Override
    void tick(LocalPlayer p) {
        since++;
        if (shown && (room == null || of.age % 20 == 1)) here();
        if (shown && of.age % Tapes.STEP == 0 && what.live()) around();
        boolean before = looks;
        looks = looks(p);
        away = looks ? 0 : away + 1;
        if (looks && !before && !what.live() && !asked && played < 0) {
            asked = true;
            if (shown) played = 0;
            tell("watch");
        }
        if (what.live()) lives();
        else plays();
        if (looks && p.tickCount % 50 == 0) Minecraft.getInstance().level.playLocalSound(of.at.x, of.at.y + 0.5, of.at.z, SoundEvents.BEACON_AMBIENT, SoundSource.BLOCKS, 0.12f, 2, false);
    }

    /** They come nearer while nobody looks at the screen. */
    private void lives() {
        if (looks) noticed = true;
        else if (noticed && away > 12) {
            noticed = false;
            step = Math.min(step + 1, Math.max(0, way.size() - 1));
        }
        if (looks && ++looked > what.looks() * 20) done();
    }

    private void plays() {
        if (played < 0) return;
        if (away > 60) { // nobody looks any more: the next time from its beginning
            played = -1;
            asked = false;
            return;
        }
        if (away > 10) return;
        played++;
        looked++;
        boolean over = played > SNOW + length();
        if (over && what.looks() == 0 || what.looks() > 0 && looked > what.looks() * 20) done();
        if (played <= SNOW + length() + END) return;
        played = 0;
        sound(0.7f);
    }

    private void done() {
        if (told) return;
        told = true;
        tell("looked");
    }

    private boolean looks(LocalPlayer p) {
        Vec3 from = p.getEyePosition(), at = middle(), to = at.subtract(from);
        if (to.length() > LOOKS || to.dot(front()) > 0 || to.normalize().dot(p.getLookAngle()) < 0.9) return false;
        var hit = p.level().clip(new ClipContext(from, at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, p));
        return hit.getLocation().distanceTo(at) < 0.9;
    }

    /** The screen looks at whoever stands as its place does. */
    private Vec3 front() {
        return Vec3.directionFromRotation(0, turn + 180);
    }

    private Vec3 middle() {
        float[] s = screen();
        return of.at.add(0, (s[1] + s[4] / 2) / 16, 0);
    }

    @Override
    Vec3 glows() {
        return of.gone >= 0 ? null : middle().add(front().scale(0.7));
    }

    @Override
    int glow() {
        return switch (what.tone()) {
            case GREY -> 0xA9C4E6;
            case GREEN -> 0x5CE07A;
            case COLOR -> 0xC9CFE0;
        };
    }

    private float[] screen() {
        return what.look().equals(Tape.NONE) ? Machine.SCREEN : Machine.of(what.look()).screen;
    }

    // --- the editor has no server that tells it ---

    private void here() {
        GlassRoom now = GlassRoom.here(Tapes.box(eye, aim));
        if (now.same(room)) return;
        if (room != null) room.close();
        room = now.made();
    }

    private void around() {
        JsonArray who = new JsonArray(), frame = new JsonArray();
        for (LivingEntity e : Minecraft.getInstance().level.getEntitiesOfClass(LivingEntity.class, Tapes.box(eye, aim), e -> !e.isInvisible() && !(e instanceof Player))) Tapes.frame(frame, who, e);
        bodies.forget();
        bodies.who(who);
        was = now = frame;
        since = 0;
    }

    // --- the picture ---

    @Override
    void draw(RenderLevelStageEvent e, Vec3 from, float partial, MultiBufferSource.BufferSource to) {
        if (of.gone >= 0) return;
        camera(e, from, to);
        if (of.at.distanceToSqr(from) > 96 * 96) return;
        PoseStack pose = new PoseStack();
        pose.translate(of.at.x - from.x, of.at.y - from.y, of.at.z - from.z);
        pose.mulPose(Axis.YP.rotationDegrees(-turn - 180));
        int light = LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(of.at.add(front().scale(0.6)).add(0, 0.5, 0)));
        float time = (of.age + partial) / 20;
        if (!what.look().equals(Tape.NONE)) Machine.of(what.look()).draw(pose, to.getBuffer(dev.mce.client.ui.Cuboids.world()), light, new Machine.State(0, 0, 1, true, 0, 0, time, 1));
        to.endBatch();
        if (from.subtract(of.at).dot(front()) < 0 || !e.getFrustum().isVisible(AABB.ofSize(middle(), 4, 4, 4))) return;
        boolean near = of.at.distanceToSqr(from) < SEEN * SEEN, still = !what.live() && played < 0;
        float snow = room == null || still ? 1 : what.live() ? Mth.clamp(1 - (of.age + partial) / 12, 0, 1) : Math.max(Mth.clamp(1 - (played - SNOW / 2f) / 8, 0, 1), played > SNOW + length() ? 1 : 0);
        long millis = net.minecraft.Util.getMillis();
        if (near && room != null && snow < 1 && millis - taken >= FRAME) {
            taken = millis;
            picture.take(room, eye, aim, who(partial), to);
        }
        float[] s = screen();
        pose.pushPose();
        pose.translate(s[0] / 16, s[1] / 16, s[2] / 16);
        picture.show(pose, s[3] / 16, s[4] / 16, what.tone().ordinal(), snow, 0.95f);
        if (near) words(pose, s, still, to);
        pose.popPose();
    }

    private void words(PoseStack pose, float[] s, boolean still, MultiBufferSource.BufferSource to) {
        Font font = Minecraft.getInstance().font;
        float dot = s[3] / 16 / TapePicture.WIDE * 1.5f;
        int color = what.tone() == Tape.Tone.GREEN ? 0xFF9CFFB0 : 0xFFE6EEF2, all = still ? 0 : what.live() ? of.age : Math.max(0, played - SNOW);
        pose.translate(0, s[4] / 16, 0.002f);
        pose.scale(dot, -dot, dot);
        String name = I18n.get(still ? "mce.play.tape.still" : what.live() ? "mce.play.tape.live" : "mce.play.tape.record");
        float right = TapePicture.WIDE / 1.5f, low = TapePicture.TALL / 1.5f;
        String time = String.format("%02d:%02d", all / 1200, all / 20 % 60);
        line(font, name, 16, 7, color, pose, to);
        if (!still) line(font, time, right - font.width(time) - 7, low - 15, color, pose, to);
        if (what.live() ? of.age / 12 % 2 == 0 : !still) line(font, what.live() ? "●" : "▶", 7, 7, what.live() ? 0xFFFF4A3A : color, pose, to);
        to.endBatch();
    }

    private static void line(Font font, String s, float x, float y, int color, PoseStack pose, MultiBufferSource to) {
        font.drawInBatch(s, x, y, color, false, pose.last().pose(), to, Font.DisplayMode.POLYGON_OFFSET, 0, LightTexture.FULL_BRIGHT);
    }

    /** Whoever is in the picture at this moment. */
    private List<LivingEntity> who(float partial) {
        double time = of.age + partial;
        float went = (float) Mth.clamp(time - drawn, 0, 4);
        drawn = time;
        List<LivingEntity> out = new ArrayList<>();
        if (what.live()) out.addAll(bodies.at(was, now, Mth.clamp((since + partial) / Tapes.STEP, 0, 1), went));
        else if (!frames.isEmpty()) {
            double at = Math.max(0, played - SNOW + partial) / Tapes.STEP;
            int i = Math.min(frames.size() - 1, (int) at);
            out.addAll(bodies.at(frames.get(i), frames.get(Math.min(frames.size() - 1, i + 1)), (float) Mth.clamp(at - i, 0, 1), went));
        }
        if (guest == null) return out;
        if (what.live()) stands(way.get(Math.min(step, way.size() - 1)), went);
        else walks(Mth.clamp((played - SNOW + partial) / length(), 0, 1), went);
        out.add(guest);
        return out;
    }

    /** They look into the camera. */
    private void stands(Vec3 at, float went) {
        Vec3 to = eye.subtract(at);
        float yaw = yaw(to);
        TapeBodies.put(guest, at, yaw, yaw, look(at), false, went);
        guest.walkAnimation.setSpeed(0);
    }

    private float look(Vec3 at) {
        Vec3 to = eye.subtract(at.add(0, 1.62, 0));
        return (float) -Math.toDegrees(Math.atan2(to.y, to.horizontalDistance()));
    }

    /** From place to place; in the last part of the recording they stand still and turn their head to the camera. */
    private void walks(float part, float went) {
        float goes = Mth.clamp(part / 0.8f, 0, 1) * (way.size() - 1);
        int i = Math.min(way.size() - 1, (int) goes);
        Vec3 a = way.get(i), b = way.get(Math.min(way.size() - 1, i + 1)), at = a.lerp(b, goes - i), to = b.subtract(a);
        if (part >= 0.8f || to.horizontalDistance() < 0.05) {
            Vec3 last = way.size() > 1 ? way.getLast().subtract(way.get(way.size() - 2)) : aim.subtract(eye);
            float body = yaw(last), there = yaw(eye.subtract(way.getLast())), much = way.size() > 1 ? Mth.clamp((part - 0.84f) / 0.06f, 0, 1) : 1;
            float off = Mth.wrapDegrees(there - body) * much, head = Mth.clamp(off, -75, 75);
            TapeBodies.put(guest, way.getLast(), body + off - head, body + off, look(at) * much, false, went);
            return;
        }
        float yaw = yaw(to);
        TapeBodies.put(guest, at, yaw, yaw, 0, false, went);
    }

    /** What takes the picture: seen in the world, so that a player can find it. */
    private void camera(RenderLevelStageEvent e, Vec3 from, MultiBufferSource.BufferSource to) {
        if (what.look().equals(Tape.NONE) || eye.distanceToSqr(from) > 64 * 64) return;
        Vec3 w = aim.subtract(eye);
        PoseStack pose = new PoseStack();
        pose.translate(eye.x - from.x, eye.y - from.y, eye.z - from.z);
        pose.mulPose(Axis.YP.rotationDegrees(-yaw(w)));
        int light = LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(eye));
        float pitch = (float) -Math.toDegrees(Math.atan2(w.y, w.horizontalDistance()));
        Machine.of("camera").draw(pose, to.getBuffer(dev.mce.client.ui.Cuboids.world()), light, new Machine.State(0, pitch, 1, of.age / 12 % 2 == 0, 0, 0, of.age / 20f, 1));
    }

    @Override
    void close() {
        picture.close();
        if (room != null) room.close();
        room = null;
        if (guest != null) tools.anims().unbind(guest);
    }

    @Override
    String describe() {
        return "\ntape " + (what.live() ? "live " + step : played < 0 ? "waits" : "plays " + frames.size()) + (told ? " seen" : "");
    }
}
