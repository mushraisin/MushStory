package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.mojang.math.Axis;
import dev.mce.client.ui.Cuboids;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** What a player stands at, out of boxes with the textures of blocks (D283): {@code assets/<ns>/machines/<name>.json}. */
public final class Machine {
    private static final Map<String, Machine> ALL = new HashMap<>();
    private static final Machine NONE = new Machine(new JsonObject());

    /** How it stands now. Degrees, 0 to 1, seconds. */
    record State(float yaw, float pitch, float load, boolean ready, float kick, float done, float time, float come) {
        private float of(String name) {
            return switch (name) {
                case "yaw" -> yaw;
                case "pitch" -> pitch;
                case "load" -> load;
                case "kick" -> kick;
                case "done" -> done;
                case "time" -> time;
                default -> 0;
            };
        }
    }

    private record Move(String by, float[] turn, float[] from, float[] move, float[] grow) {}

    private record Box(String tex, float[] at) {}

    private record Group(String name, Group in, float[] pivot, float[] rot, List<Move> moves, String when, boolean glow, List<Box> boxes) {}

    private record Rope(Group a, float[] from, Group b, float[] to, String tex, float wide) {}

    private final List<Group> groups = new ArrayList<>();
    private final List<Rope> ropes = new ArrayList<>();
    private final JsonObject more;
    final int color;
    /** Where the picture of a screen is: its left lower corner, how wide and how high. */
    static final float[] SCREEN = {-12, 0, 0.3f, 24, 18};

    final float[] screen;

    private Machine(JsonObject o) {
        more = o;
        color = o.has("color") ? Integer.parseInt(o.get("color").getAsString().substring(1), 16) : 0xFFE0B0;
        float[] own = row(o, "screen");
        screen = own == null || own.length < 5 ? SCREEN : own;
        Map<String, Group> byName = new HashMap<>();
        if (o.has("groups"))
            for (var e : o.getAsJsonArray("groups")) {
                JsonObject g = e.getAsJsonObject();
                List<Move> moves = new ArrayList<>();
                if (g.has("moves"))
                    for (var m : g.getAsJsonArray("moves")) {
                        JsonObject x = m.getAsJsonObject();
                        moves.add(new Move(x.get("by").getAsString(), row(x, "turn"), row(x, "from"), row(x, "move"), row(x, "grow")));
                    }
                List<Box> boxes = new ArrayList<>();
                for (var b : g.getAsJsonArray("boxes")) {
                    JsonArray a = b.getAsJsonArray();
                    float[] at = new float[6];
                    for (int i = 0; i < 6; i++) at[i] = a.get(i + 1).getAsFloat();
                    boxes.add(new Box(a.get(0).getAsString(), at));
                }
                float[] pivot = row(g, "pivot");
                Group made = new Group(
                        g.get("name").getAsString(),
                        g.has("in") ? byName.get(g.get("in").getAsString()) : null,
                        pivot == null ? new float[3] : pivot,
                        row(g, "rot"),
                        moves,
                        g.has("when") ? g.get("when").getAsString() : "",
                        g.has("glow") && g.get("glow").getAsBoolean(),
                        boxes);
                byName.put(made.name, made);
                groups.add(made);
            }
        if (o.has("strings"))
            for (var e : o.getAsJsonArray("strings")) {
                JsonObject s = e.getAsJsonObject();
                JsonArray a = s.getAsJsonArray("a"), b = s.getAsJsonArray("b");
                ropes.add(new Rope(byName.get(a.get(0).getAsString()), end(a), byName.get(b.get(0).getAsString()), end(b), s.get("tex").getAsString(), s.get("wide").getAsFloat()));
            }
    }

    private static float[] end(JsonArray a) {
        return new float[] {a.get(1).getAsFloat(), a.get(2).getAsFloat(), a.get(3).getAsFloat()};
    }

    private static float[] row(JsonObject o, String name) {
        if (!o.has(name)) return null;
        JsonArray a = o.getAsJsonArray(name);
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) out[i] = a.get(i).getAsFloat();
        return out;
    }

    static Machine of(String look) {
        return ALL.computeIfAbsent(look, n -> {
            ResourceLocation id = n.contains(":") ? ResourceLocation.parse(n) : ResourceLocation.fromNamespaceAndPath("mce", n);
            ResourceLocation at = id.withPath(p -> "machines/" + p + ".json");
            try (Reader r = Minecraft.getInstance().getResourceManager().openAsReader(at)) {
                return new Machine(JsonParser.parseReader(r).getAsJsonObject());
            } catch (IOException | RuntimeException e) {
                LogUtils.getLogger().warn("The machine {} cannot be read", at, e);
                return NONE;
            }
        });
    }

    /** All names there are, those of the mod without what stands before. */
    public static List<String> names() {
        return Minecraft.getInstance().getResourceManager().listResources("machines", r -> r.getPath().endsWith(".json")).keySet().stream()
                .map(r -> r.getPath().substring(9, r.getPath().length() - 5))
                .sorted()
                .toList();
    }

    static void forget() {
        ALL.clear();
    }

    boolean smokes(String when) {
        return more.has(when) && more.getAsJsonObject(when).has("smoke");
    }

    /** What is heard at something that happens to it. */
    void sound(String when, Vec3 at, float loud) {
        if (!more.has(when)) return;
        JsonObject s = more.getAsJsonObject(when);
        play(s.get("sound").getAsString(), at, loud, s.has("pitch") ? s.get("pitch").getAsFloat() : 1);
        if (s.has("more")) play(s.get("more").getAsString(), at, loud * 0.5f, 0.7f);
    }

    private static void play(String id, Vec3 at, float loud, float pitch) {
        SoundEvent s = SoundEvent.createVariableRangeEvent(ResourceLocation.parse(id));
        Minecraft.getInstance().level.playLocalSound(at.x, at.y, at.z, s, SoundSource.BLOCKS, loud, pitch, false);
    }

    // --- the picture ---

    /** @param pose at its place, in blocks, turned to where it looks */
    void draw(PoseStack pose, VertexConsumer to, int light, State s) {
        pose.pushPose();
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        Cuboids c = new Cuboids(to, pose);
        int n = groups.size();
        for (int i = 0; i < n; i++) {
            Group g = groups.get(i);
            if (g.boxes.isEmpty() || g.when.equals("never") || g.when.equals("load") && !s.ready) continue;
            float there = s.come >= 1 ? 1 : Mth.clamp((s.come * (n + 5) - i) / 5, 0, 1); // piece by piece
            if (there <= 0) continue;
            pose.pushPose();
            if (there < 1) pose.translate(0, (1 - there) * (1 - there) * 26, 0);
            enter(pose, g, s);
            c.light(g.glow ? LightTexture.FULL_BRIGHT : light);
            for (Box b : g.boxes) c.box(b.tex, b.at[0], b.at[1], b.at[2], b.at[3], b.at[4], b.at[5]);
            pose.popPose();
        }
        if (s.come >= 1) for (Rope r : ropes) rope(pose, c.light(light), r, s);
        pose.popPose();
    }

    private static void enter(PoseStack pose, Group g, State s) {
        if (g.in != null) enter(pose, g.in, s);
        float[] p = g.pivot;
        for (Move m : g.moves) if (m.move != null) pose.translate(m.move[0] * s.of(m.by), m.move[1] * s.of(m.by), m.move[2] * s.of(m.by));
        pose.translate(p[0], p[1], p[2]);
        if (g.rot != null) turn(pose, g.rot, 1);
        for (Move m : g.moves) {
            if (m.turn != null || m.from != null && m.move == null) {
                float[] all = new float[3];
                for (int i = 0; i < 3; i++) all[i] = (m.from == null ? 0 : m.from[i]) + (m.turn == null ? 0 : m.turn[i] * s.of(m.by));
                turn(pose, all, 1);
            }
            if (m.grow != null) {
                float k = m.grow[0] + m.grow[1] * s.of(m.by);
                pose.scale(k, k, k);
            }
        }
        pose.translate(-p[0], -p[1], -p[2]);
    }

    private static void turn(PoseStack pose, float[] by, float much) {
        if (by[1] != 0) pose.mulPose(Axis.YP.rotationDegrees(by[1] * much));
        if (by[0] != 0) pose.mulPose(Axis.XP.rotationDegrees(by[0] * much));
        if (by[2] != 0) pose.mulPose(Axis.ZP.rotationDegrees(by[2] * much));
    }

    private static void rope(PoseStack pose, Cuboids c, Rope r, State s) {
        Vector3f a = place(r.a, r.from, s), b = place(r.b, r.to, s), way = new Vector3f(b).sub(a);
        float long_ = way.length();
        if (long_ < 0.01f) return;
        pose.pushPose();
        pose.translate(a.x, a.y, a.z);
        pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), way.normalize()));
        c.box(r.tex, -r.wide / 2, -r.wide / 2, 0, r.wide, r.wide, long_);
        pose.popPose();
    }

    private static Vector3f place(Group g, float[] at, State s) {
        PoseStack own = new PoseStack();
        enter(own, g, s);
        return own.last().pose().transformPosition(new Vector3f(at[0], at[1], at[2]));
    }

    /** What it shoots, its point a little before the place; the pose looks where it flies. */
    void shot(PoseStack pose, VertexConsumer to, int light) {
        for (Group g : groups) {
            if (!g.name.equals("shot")) continue;
            float end = -99, cx = g.pivot[0], cy = g.pivot[1];
            for (Box b : g.boxes) end = Math.max(end, b.at[2] + b.at[5]);
            pose.pushPose();
            pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
            pose.translate(-cx, -cy, 6 - end);
            Cuboids c = new Cuboids(to, pose).light(light);
            for (Box b : g.boxes) c.box(b.tex, b.at[0], b.at[1], b.at[2], b.at[3], b.at[4], b.at[5]);
            pose.popPose();
        }
    }
}
