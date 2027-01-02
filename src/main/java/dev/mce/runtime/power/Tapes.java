package dev.mce.runtime.power;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.mce.data.model.Tape;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.play.RoomCut;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** What the camera of a {@link Tape} sees and keeps (D285). The picture itself is made by whoever looks at the screen. */
public final class Tapes {
    /** Ticks between two moments that are kept. */
    public static final int STEP = 4;

    private static final int ROOM = 40, MOST = 12;
    /** So near the screen the picture is sent to somebody. */
    private static final double NEAR = 28;
    /** How far the camera sees, and how wide. */
    private static final double DEEP = 16, WIDE = 0.95, HIGH = 0.72;

    /** One camera now. */
    static final class Now {
        /** Who has been seen: a player, a character or a being, by the number of the entity. */
        final Map<Integer, Integer> numbers = new HashMap<>();

        JsonArray who = new JsonArray();
        final ArrayDeque<JsonArray> frames = new ArrayDeque<>();
        JsonObject room;
    }

    private Tapes() {}

    static Now now(OpenPower o) {
        if (o.state instanceof Now n) return n;
        Now n = new Now();
        o.state = n;
        if (o.kept.isEmpty()) return n;
        JsonObject k = JsonParser.parseString(o.kept).getAsJsonObject();
        n.who = k.getAsJsonArray("who");
        k.getAsJsonArray("frames").forEach(f -> n.frames.add(f.getAsJsonArray()));
        if (k.has("room")) n.room = k.getAsJsonObject("room");
        return n;
    }

    static String kept(OpenPower o) {
        return o.state instanceof Now n && !n.frames.isEmpty() ? record(n, true).toString() : o.kept;
    }

    private static JsonObject record(Now n, boolean room) {
        JsonObject r = new JsonObject();
        r.add("who", n.who);
        JsonArray all = new JsonArray();
        n.frames.forEach(all::add);
        r.add("frames", all);
        if (room && n.room != null) r.add("room", n.room);
        return r;
    }

    /** All that may be in the picture: the four corners of it, as far as the camera sees. */
    public static AABB box(Vec3 eye, Vec3 aim) {
        Vec3 way = aim.subtract(eye).normalize();
        Vec3 side = Math.abs(way.y) > 0.98 ? new Vec3(1, 0, 0) : way.cross(new Vec3(0, 1, 0)).normalize(), up = side.cross(way);
        AABB box = new AABB(eye, eye).inflate(1);
        for (int i = 0; i < 4; i++) {
            Vec3 to = way.add(side.scale((i & 1) == 0 ? WIDE : -WIDE)).add(up.scale((i & 2) == 0 ? HIGH : -HIGH));
            box = box.minmax(new AABB(eye, eye.add(to.scale(DEEP))));
        }
        return new AABB(box.minX, Math.max(box.minY, eye.y - 9), box.minZ, box.maxX, Math.min(box.maxY, eye.y + 6), box.maxZ);
    }

    static void tick(ServerLevel level, OpenPower o, Tape t) {
        if (o.gone >= 0) return;
        Now n = now(o);
        Vec3 eye = o.places.get(1), aim = o.places.get(2);
        boolean there = level.isLoaded(BlockPos.containing(eye)) && level.isLoaded(BlockPos.containing(aim));
        List<ServerPlayer> watch = level.players().stream().filter(p -> o.told.containsKey(p.getUUID()) && p.position().distanceTo(o.at) < NEAR).toList();
        if (there && o.age % ROOM == 1 && (n.room == null || !watch.isEmpty())) {
            JsonObject room = RoomCut.cut(level, box(eye, aim));
            boolean other = !room.equals(n.room);
            n.room = room;
            if (other && o.age > 1) {
                JsonObject news = o.news();
                news.add("room", room);
                Powers.send(o, news);
            }
        }
        if (!there || o.age % STEP != 0) return;
        if (t.live() && watch.isEmpty()) return;
        int knew = n.who.size();
        List<Integer> seen = new ArrayList<>();
        JsonArray frame = frame(level, n, box(eye, aim), seen);
        if (!t.live()) {
            if (seen.stream().noneMatch(i -> n.who.get(i).getAsString().startsWith("p:"))) return; // nothing worth it
            n.frames.add(frame);
            while (n.frames.size() > t.length() * 20 / STEP) n.frames.removeFirst();
            return;
        }
        JsonObject news = o.news();
        if (n.who.size() != knew || o.age % 20 == 0) news.add("who", n.who);
        news.add("frame", frame);
        Powers.send(o, news);
    }

    /** Eight numbers for everybody: who, where, how turned, whether they crouch. */
    private static JsonArray frame(ServerLevel level, Now n, AABB box, List<Integer> seen) {
        JsonArray frame = new JsonArray();
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box, e -> e.isAlive() && !e.isInvisible() && !(e instanceof Player p && p.isSpectator()))) {
            if (seen.size() >= MOST) break;
            int i = n.numbers.computeIfAbsent(e.getId(), k -> {
                n.who.add(name(e));
                return n.who.size() - 1;
            });
            seen.add(i);
            frame.add(i);
            put(frame, e);
        }
        return frame;
    }

    private static void put(JsonArray frame, LivingEntity e) {
        for (double d : new double[] {e.getX(), e.getY(), e.getZ(), e.yBodyRot, e.getYHeadRot(), e.getXRot()}) frame.add(Math.round(d * 100) / 100.0);
        frame.add(e.isCrouching() ? 1 : 0);
    }

    /** For the editor, which has no server that tells it. */
    public static void frame(JsonArray frame, JsonArray who, LivingEntity e) {
        frame.add(who.size());
        who.add(name(e));
        put(frame, e);
    }

    private static String name(LivingEntity e) {
        if (e instanceof Player p) return "p:" + p.getUUID() + ":" + p.getGameProfile().getName();
        if (e instanceof NpcEntity npc && npc.npcId().isPresent()) return "n:" + npc.npcId().get();
        return "e:" + BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
    }

    /** Somebody has sat down before the screen: they get all that is kept. */
    static void told(ServerPlayer p, OpenPower o, Tape t) {
        if (p.position().distanceTo(o.at) > NEAR || t.live()) return;
        JsonObject news = o.news();
        news.add("record", record(now(o), false));
        Powers.send(p, news);
    }

    static void state(OpenPower o, JsonObject to) {
        Now n = now(o);
        to.add("who", n.who);
        if (n.room != null) to.add("room", n.room);
    }
}
