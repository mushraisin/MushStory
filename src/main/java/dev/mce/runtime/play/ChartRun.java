package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Atlas;
import dev.mce.data.model.V3;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Travel;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.phys.Vec3;

/** The map of one player: what of the land and of its places they know, and their ways by it (D106). */
public final class ChartRun extends OwnRun<Atlas.Chart> {
    /** In chunks: the land is seen as far as the player sees it, but not further. */
    private static final int SIGHT = 16;
    /** How many chunks may be looked at at once, and how many are asked for at the same time. */
    private static final int LOOK = 24, ASKED = 16;
    /** How much of the known land may be on the map at once, in blocks, and in how many pieces it is told. */
    private static final int WIDEST = 8192, CELLS = 256, TABLE = 128;

    private static final int LEAST = 256, MOST = 4096, MARGIN = 40;

    private final Set<String> found = new HashSet<>();
    private SeenLand seen = new SeenLand();
    private final Map<String, Travel.Spot> spots = new LinkedHashMap<>();
    /** What is still to be looked at of a map that is open from the beginning. */
    private LandLook unseen;

    private ResourceKey<net.minecraft.world.level.Level> world;
    private int x0, z0, size;
    /** What the player has seen of other worlds. */
    private final Map<String, SeenLand> elsewhere = new HashMap<>();

    private String known = "", news = "", show;
    private String to;
    private int left, age;

    ChartRun(Atlas.Chart what) {
        super(what);
        for (Atlas.Place p : what.places()) if (p.known()) found.add(p.id());
        if (what.show()) show = "";
    }

    @Override
    protected void after(OwnRun<Atlas.Chart> was) {
        found.addAll(((ChartRun) was).found);
        seen = ((ChartRun) was).seen;
        elsewhere.putAll(((ChartRun) was).elsewhere);
        world = ((ChartRun) was).world;
    }

    void mark(String place, boolean knows, boolean opens) {
        if (knows ? found.add(place) : found.remove(place)) news = knows && !opens ? place : "";
        if (opens) show = place;
        told = null;
    }

    // --- where all is ---

    private boolean there(ServerPlayer p, Atlas.Place at) {
        return at.require().isEmpty()
                || Evaluator.test(at.require().get(), MceServices.get().npcs().context(p));
    }

    private void measure(ServerPlayer p) {
        spots.clear();
        if (what.roams()) {
            follow(p);
            return;
        }
        if (world == null) world = p.serverLevel().dimension();
        boolean first = true;
        double ax = 0, az = 0, bx = 0, bz = 0;
        for (Atlas.Place at : what.places()) {
            V3 v = at.pos().orElse(V3.ZERO);
            var s = Travel.spot(p, v, at.anchor());
            if (s.isEmpty()) continue;
            Travel.Spot spot = at.anchor().isPresent() || from == null
                    ? s.get()
                    : new Travel.Spot(p.server.getLevel(world), from.add(v.x(), v.y(), v.z()), Rotation.NONE);
            if (first) world = spot.level().dimension();
            if (spot.level().dimension() != world) continue; // another world has a map of its own
            spots.put(at.id(), spot);
            Vec3 o = spot.pos();
            ax = first ? o.x : Math.min(ax, o.x);
            az = first ? o.z : Math.min(az, o.z);
            bx = first ? o.x : Math.max(bx, o.x);
            bz = first ? o.z : Math.max(bz, o.z);
            first = false;
        }
        if (first && from != null) {
            ax = bx = from.x;
            az = bz = from.z;
        }
        double wide = what.size() > 0 ? what.size() : Math.max(bx - ax, bz - az) + 2 * MARGIN;
        size = Math.min(MOST, Mth.smallestEncompassingPowerOfTwo(Math.max(LEAST / 2, Mth.ceil(wide))));
        if (what.size() == 0) size = Math.max(LEAST, size);
        x0 = Math.floorDiv((int) ((ax + bx) / 2 - size / 2.0) + 8, 16) * 16;
        z0 = Math.floorDiv((int) ((az + bz) / 2 - size / 2.0) + 8, 16) * 16;
    }

    /** What was seen of the land would be lost. */
    @Override
    protected boolean goesOn() {
        return true;
    }

    /** The player stays about in the middle; under a roof of rock there is no land to see. */
    private void follow(ServerPlayer p) {
        ServerLevel level = p.serverLevel();
        if (world == null || !level.dimensionType().hasCeiling() && world != level.dimension()) {
            if (world != null) {
                elsewhere.put(world.location().toString(), seen);
                var was = elsewhere.remove(level.dimension().location().toString());
                seen = was == null ? new SeenLand() : was;
            }
            world = level.dimension();
            size = 0;
        }
        if (world != level.dimension() && size > 0) return;
        // it opens as large as what is known around the player; from there on they go where they want
        int[] e = seen.edges();
        int far = Math.max(
                Math.max(p.getBlockX() - e[0], e[2] - p.getBlockX()),
                Math.max(p.getBlockZ() - e[1], e[3] - p.getBlockZ()));
        far = Math.clamp(far, 0, what.size() / 2);
        size = Math.clamp(Mth.smallestEncompassingPowerOfTwo(far * 2 + 32), Math.min(256, what.size()), what.size());
        int step = size / 8;
        x0 = Math.floorDiv(p.getBlockX() + step / 2, step) * step - size / 2;
        z0 = Math.floorDiv(p.getBlockZ() + step / 2, step) * step - size / 2;
    }

    private boolean inside(int cx, int cz) {
        return cx * 16 >= x0 && cz * 16 >= z0 && cx * 16 < x0 + size && cz * 16 < z0 + size;
    }

    private String known(ServerPlayer p) {
        StringBuilder s = new StringBuilder();
        for (Atlas.Place at : what.places()) s.append(found.contains(at.id()) && there(p, at) ? '1' : '0');
        return s.toString();
    }

    // --- what the client is told ---

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        if (!what.on()) return true;
        measure(p);
        if (Always.known(p, where)) o.addProperty("quiet", true);
        known = known(p);
        JsonArray all = new JsonArray();
        for (int i = 0; i < what.places().size(); i++) {
            Atlas.Place at = what.places().get(i);
            Travel.Spot s = spots.get(at.id());
            if (known.charAt(i) == '0' || s == null) continue;
            JsonObject one = new JsonObject();
            one.addProperty("id", at.id());
            one.addProperty("name", at.name());
            at.about().ifPresent(a -> one.addProperty("about", a));
            at.icon().ifPresent(a -> one.addProperty("icon", a.toString()));
            one.addProperty("travel", at.travel() && what.from() != Atlas.From.NEVER);
            one.add("at", json(List.of(s.pos())).get(0));
            all.add(one);
        }
        o.add("places", all);
        o.addProperty("name", what.map());
        o.addProperty("world", world.location().toString());
        o.addProperty("x", x0);
        o.addProperty("z", z0);
        o.addProperty("size", size);
        if (!news.isEmpty()) o.addProperty("news", news);
        if (show != null) o.addProperty("open", show);
        else o.remove("show");
        news = "";
        show = null;
        return true;
    }

    private void answer(ServerPlayer p, JsonObject o) {
        o.addProperty("name", what.map());
        o.addProperty("only", true);
        MceNetwork.send(p, new PlayPayloads.Told("map", true, o.toString()));
    }

    /**
     * @param ask the corner, the size and the number of what the client has, or nothing when it has none. Of its own map
     *     a player may look at any part (D139).
     */
    private void land(ServerPlayer p, String ask) {
        Land land = Land.of(p.server.getLevel(world));
        int x = x0, z = z0, wide = size, has = -1;
        if (!ask.isEmpty()) {
            String[] t = ask.split(" ");
            has = Integer.parseInt(t[3]);
            if (what.whole()) {
                wide = Mth.smallestEncompassingPowerOfTwo(Math.clamp(Integer.parseInt(t[2]), LEAST, WIDEST));
                x = Math.floorDiv(Integer.parseInt(t[0]), wide / 16) * (wide / 16);
                z = Math.floorDiv(Integer.parseInt(t[1]), wide / 16) * (wide / 16);
            }
        }
        int now = land.news + seen.count(),
                step = Math.max(Land.STEP, wide / (what.look() == Atlas.Look.MIST ? CELLS : TABLE));
        if (now == has) return;
        JsonObject o = new JsonObject();
        o.addProperty("land", land.packed(x, z, wide / step, step, k -> what.open() || seen.has(k)));
        o.addProperty("x", x);
        o.addProperty("z", z);
        o.addProperty("size", wide);
        o.addProperty("step", step);
        o.addProperty("number", now);
        if (what.whole()) {
            JsonArray edges = new JsonArray();
            for (int e : what.roams() ? seen.edges() : seen.edges(x0, z0, size)) edges.add(e);
            o.add("edges", edges);
        }
        answer(p, o);
    }

    private void others(ServerPlayer p) {
        JsonArray who = new JsonArray();
        for (ServerPlayer other : p.server.getPlayerList().getPlayers()) {
            if (other == p || other.level().dimension() != world || other.isSpectator()) continue;
            JsonObject one = new JsonObject();
            one.addProperty("id", other.getUUID().toString());
            one.addProperty("name", other.getGameProfile().getName());
            one.add("at", json(List.of(other.position())).get(0));
            who.add(one);
        }
        JsonObject o = new JsonObject();
        o.add("who", who);
        answer(p, o);
    }

    // --- the way ---

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (o.has("land")) land(p, o.get("land").getAsString());
        if (o.has("who")) others(p);
        if (!o.has("go") || to != null) return;
        String id = o.get("go").getAsString(), no = refuses(p, id);
        JsonObject back = new JsonObject();
        if (no != null) back.addProperty("no", no);
        else {
            to = id;
            double far = spots.get(id).pos().distanceTo(p.position());
            left = Mth.clamp((int) (30 + 90 * far / size), 44, 110);
            back.addProperty("trip", id);
            back.addProperty("ticks", left);
            back.addProperty("time", time(p, far));
        }
        answer(p, back);
    }

    /** Why the player cannot go now, or null. */
    private String refuses(ServerPlayer p, String id) {
        Atlas.Place at = what.places().stream()
                .filter(x -> x.id().equals(id))
                .findFirst()
                .orElse(null);
        if (at == null || !at.travel() || !found.contains(id) || !spots.containsKey(id) || !there(p, at)) return "way";
        if (what.from() == Atlas.From.NEVER) return "way";
        if (inTalk(p)) return "busy";
        if (MceServices.get().progress().fights().fights(p.getUUID())) return "fight";
        if (p.getLastHurtByMob() != null && p.tickCount - p.getLastHurtByMobTimestamp() < 120) return "fight";
        if (p.fallDistance > 2) return "busy";
        if (what.from() == Atlas.From.PLACES
                && what.places().stream().noneMatch(x -> found.contains(x.id()) && close(p, x))) return "places";
        return null;
    }

    private boolean close(ServerPlayer p, Atlas.Place at) {
        Travel.Spot s = spots.get(at.id());
        return s != null && p.level().dimension() == world && s.pos().distanceTo(p.position()) <= at.near();
    }

    /** How long it takes on foot, in ticks of the day. The clock is not turned for others who play. */
    private long time(ServerPlayer p, double far) {
        return what.time()
                        && p.server.getPlayerList().getPlayerCount() == 1
                        && p.level().dimension() == world
                ? Math.round(far / 4.3 * 20)
                : 0;
    }

    private void arrive(ServerPlayer p) {
        String id = to;
        to = null;
        Travel.Spot s = spots.get(id);
        long time = time(p, s.pos().distanceTo(p.position()));
        p.stopRiding();
        p.fallDistance = 0;
        Vec3 on = Footing.of(p, s.level(), s.pos());
        p.teleportTo(s.level(), on.x, on.y, on.z, Set.of(), p.getYRot(), 0);
        if (time > 0) {
            Sky.set(s.level(), s.level().getDayTime() + time);
            Sky.settle(s.level());
        }
        JsonObject o = new JsonObject();
        o.addProperty("came", id);
        answer(p, o);
        for (Atlas.Place at : what.places()) if (at.id().equals(id)) Actions.run(p, at.then(), where);
    }

    // --- from tick to tick ---

    @Override
    protected boolean tick(ServerPlayer p) {
        age++;
        if (!what.on()) return true;
        if (what.roams() && age % 20 == 0) {
            var w = world;
            follow(p);
            if (w != world) told = null;
        }
        if (world == null || size == 0) return true;
        if (to != null && --left <= 0) arrive(p);
        ServerLevel level = p.server.getLevel(world);
        if (what.open()) {
            if (unseen == null) unseen = new LandLook(level, x0, z0, size);
            unseen.go(ASKED);
        }
        if (p.serverLevel() == level && age % 5 == 0) around(p, level);
        if (age % 10 != 0) return true;
        for (Atlas.Place at : what.places()) {
            if (found.contains(at.id()) || !close(p, at) || !there(p, at)) continue;
            found.add(at.id());
            news = at.id();
            told = null;
            Actions.run(p, at.found(), where);
        }
        if (told != null && !known.equals(known(p))) told = null;
        return true;
    }

    private void around(ServerPlayer p, ServerLevel level) {
        Land land = Land.of(level);
        int looked = 0, px = p.chunkPosition().x, pz = p.chunkPosition().z;
        int sight =
                Math.min(p.server.getPlayerList().getViewDistance(), Math.clamp(p.requestedViewDistance(), 2, SIGHT));
        boolean more = false;
        for (int d = 0; d <= sight && looked < LOOK; d++)
            for (int x = -d; x <= d; x++)
                for (int z = -d; z <= d; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != d || x * x + z * z > sight * sight + 1) continue;
                    if (looked >= LOOK || !what.whole() && !inside(px + x, pz + z)) continue;
                    var chunk = level.getChunkSource().getChunkNow(px + x, pz + z);
                    if (chunk == null) continue;
                    if (land.look(level, chunk)) looked++;
                    more |= seen.add(px + x, pz + z);
                }
        if (more) MceServices.get().progress().own("map").changed(); // it is kept, whatever happens next
    }

    @Override
    protected void save(JsonObject o) {
        JsonArray all = new JsonArray();
        found.forEach(all::add);
        o.add("found", all);
        o.add("seen", seen.save());
        if (!elsewhere.isEmpty()) {
            JsonObject worlds = new JsonObject();
            elsewhere.forEach((w, land) -> worlds.add(w, land.save()));
            o.add("elsewhere", worlds);
        }
        if (world != null) o.addProperty("world", world.location().toString());
    }

    @Override
    protected void load(JsonObject o) {
        show = null;
        found.clear();
        o.getAsJsonArray("found").forEach(x -> found.add(x.getAsString()));
        seen = SeenLand.of(o.get("seen"));
        if (o.has("elsewhere"))
            o.getAsJsonObject("elsewhere")
                    .entrySet()
                    .forEach(w -> elsewhere.put(w.getKey(), SeenLand.of(w.getValue())));
        if (o.has("world"))
            world = ResourceKey.create(
                    Registries.DIMENSION, ResourceLocation.parse(o.get("world").getAsString()));
    }
}
