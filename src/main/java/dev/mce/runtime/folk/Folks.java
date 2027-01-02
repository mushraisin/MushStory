package dev.mce.runtime.folk;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Expr;
import dev.mce.data.model.FolkDef;
import dev.mce.data.model.FolkDef.Deed;
import dev.mce.data.model.Handing;
import dev.mce.data.model.React;
import dev.mce.data.model.React.On;
import dev.mce.data.model.Standing;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.npc.NpcService;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.ReactSigns;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.StoryPart;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What characters who belong together think of each player, and what they have not told each other yet (D281). */
public final class Folks implements StoryPart {
    /** The opinion all players share. */
    private static final UUID ALL = new UUID(0, 0);
    /** Nobody farther away sees what the player does. */
    private static final double SIGHT = 24;
    /** The same deed once more so soon after it is still the same one, in ticks. */
    private static final int SAME = 60;

    private record Key(UUID who, ResourceLocation folk) {}

    private record Did(UUID who, ResourceLocation folk, int deed) {}

    private final Map<Key, Double> much = new HashMap<>();
    private final Map<Did, Long> did = new HashMap<>();
    private final List<Witness> news = new ArrayList<>();
    private final SmallTalks talks = new SmallTalks(this);
    private boolean dirty;
    /** Whose folks were looked for, and in which stories. */
    private StoryRegistry read;

    private Map<ResourceLocation, List<ResourceLocation>> belongs = Map.of();

    private static Map<ResourceLocation, FolkDef> all() {
        return MceServices.get().stories().current().folks();
    }

    public static Optional<FolkDef> def(ResourceLocation id) {
        return Optional.ofNullable(all().get(id));
    }

    /** The folks a character belongs to. */
    public List<ResourceLocation> of(ResourceLocation npc) {
        StoryRegistry now = MceServices.get().stories().current();
        if (now != read) {
            Map<ResourceLocation, List<ResourceLocation>> found = new HashMap<>();
            now.folks().keySet().stream().sorted().forEach(id -> now.folks()
                    .get(id)
                    .members()
                    .forEach(n -> found.computeIfAbsent(n, k -> new ArrayList<>()).add(id)));
            belongs = found;
            read = now;
        }
        return belongs.getOrDefault(npc, List.of());
    }

    // --- what they think ---

    private static Key key(UUID who, ResourceLocation folk) {
        return new Key(def(folk).filter(FolkDef::common).isPresent() ? ALL : who, folk);
    }

    public double much(UUID who, ResourceLocation folk) {
        Double now = much.get(key(who, folk));
        return now != null ? now : def(folk).map(FolkDef::start).orElse(0.0);
    }

    /** Whether somebody is on the way to tell about the player. */
    public boolean news(UUID who, ResourceLocation folk) {
        return news.stream().anyMatch(n -> n.about(who, folk) && !n.told());
    }

    public void run(ServerPlayer p, Standing s) {
        if (s.hush()) for (Witness w : news) if (w.about(p.getUUID(), s.folk())) w.hush();
        change(p, s.folk(), s.set().orElse(much(p.getUUID(), s.folk())) + s.add(), s.quiet(), true);
    }

    /** @param on whether those who are close to them, or their enemies, hear of it too */
    void change(ServerPlayer p, ResourceLocation id, double to, boolean quiet, boolean on) {
        FolkDef d = def(id).orElse(null);
        if (d == null) return;
        double was = much(p.getUUID(), id), now = Math.clamp(to, 0, FolkDef.MOST);
        if (was == now) return;
        much.put(key(p.getUUID(), id), now);
        dirty = true;
        boolean other = d.step(was) != d.step(now);
        List<ServerPlayer> hear = d.common() ? p.server.getPlayerList().getPlayers() : List.of(p);
        if (d.shown())
            for (ServerPlayer x : List.copyOf(hear)) {
                if (!quiet) tell(x, d, was, now, other);
                send(x);
            }
        if (on)
            for (FolkDef.Other o : d.others())
                change(p, o.folk(), much(p.getUUID(), o.folk()) + (now - was) * o.share(), quiet, false);
        if (other) Actions.run(p, d.step(now).then(), "folk " + id);
    }

    private static void tell(ServerPlayer p, FolkDef d, double was, double now, boolean other) {
        JsonObject o = new JsonObject();
        o.addProperty("was", was);
        o.addProperty("other", other && was != now);
        write(o, d, now);
        MceNetwork.send(p, new PlayPayloads.Told("standing", true, o.toString()));
    }

    private static void write(JsonObject o, FolkDef d, double now) {
        o.addProperty("name", d.name());
        o.addProperty("step", d.step(now).name());
        o.addProperty("much", now);
        d.item().ifPresent(i -> o.addProperty("item", i.toString()));
        d.color().ifPresent(c -> o.addProperty("color", c));
        JsonArray from = new JsonArray();
        d.names().forEach(s -> from.add(s.from()));
        o.add("from", from);
    }

    /** All the player has to do with, for the journal. */
    public void send(ServerPlayer p) {
        JsonArray list = new JsonArray();
        var npcs = MceServices.get().npcs();
        all().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            FolkDef d = e.getValue();
            if (!d.shown() || !much.containsKey(key(p.getUUID(), e.getKey()))) return;
            JsonObject o = new JsonObject();
            write(o, d, much(p.getUUID(), e.getKey()));
            d.about().ifPresent(a -> o.addProperty("about", a));
            JsonArray members = new JsonArray();
            for (ResourceLocation id : d.members())
                npcs.def(id).ifPresent(n -> {
                    JsonObject m = new JsonObject();
                    m.addProperty("name", npcs.nameKey(p.getUUID(), id, n));
                    NpcService.skin(n).ifPresent(s -> m.addProperty("skin", s));
                    members.add(m);
                });
            o.add("members", members);
            list.add(o);
        });
        JsonObject o = new JsonObject();
        o.add("all", list);
        MceNetwork.send(p, new PlayPayloads.Told("standing", true, o.toString()));
    }

    /** What the author sees when they try it: the opinion now, and two of them who talk. */
    public void show(ServerPlayer p, ResourceLocation id) {
        def(id).ifPresent(d -> {
            double now = much(p.getUUID(), id);
            JsonObject o = new JsonObject();
            o.addProperty("show", true);
            o.addProperty("other", false);
            write(o, d, now);
            MceNetwork.send(p, new PlayPayloads.Told("standing", true, o.toString()));
            talks.show(p, id, d);
        });
    }

    boolean fits(ServerPlayer p, ResourceLocation id, double from, double to, Optional<Expr> require) {
        double now = much(p.getUUID(), id);
        return now >= from
                && (now < to || to >= FolkDef.MOST)
                && (require.isEmpty()
                        || Evaluator.test(require.get(), MceServices.get().npcs().context(p)));
    }

    /** What they say to this player in passing. */
    public List<String> lines(ServerPlayer p, ResourceLocation npc) {
        List<String> out = new ArrayList<>();
        for (ResourceLocation id : of(npc))
            for (FolkDef.Line l : all().get(id).lines())
                if (fits(p, id, l.from(), l.to(), l.require())) out.add(l.text());
        return out;
    }

    /** One of those this character belongs to does not want to talk with the player. */
    public Optional<FolkDef.Step> shuns(ServerPlayer p, ResourceLocation npc) {
        return of(npc).stream()
                .map(id -> all().get(id).step(much(p.getUUID(), id)))
                .filter(s -> !s.talks())
                .findFirst();
    }

    /** The folk whose opinion changes the prices of this character the most, without one that changes nothing. */
    public Optional<ResourceLocation> prices(ServerPlayer p, ResourceLocation npc) {
        return of(npc).stream()
                .filter(id -> step(p, id).prices() != FolkDef.Step.USUAL)
                .max(java.util.Comparator.comparingInt(id -> Math.abs(step(p, id).prices() - FolkDef.Step.USUAL)));
    }

    public FolkDef.Step step(ServerPlayer p, ResourceLocation folk) {
        return all().get(folk).step(much(p.getUUID(), folk));
    }

    // --- what they see ---

    /** @param about whom it was done to, or null */
    public void seen(ServerPlayer p, On what, NpcEntity about, ItemStack with) {
        if (all().isEmpty() || p.isSpectator()) return;
        List<NpcEntity> near = null;
        for (ResourceLocation id : all().keySet().stream().sorted().toList()) {
            FolkDef d = all().get(id);
            int i = which(p, id, d, what, with);
            if (i < 0) continue;
            if (near == null)
                near = p.serverLevel()
                        .getEntitiesOfClass(NpcEntity.class, p.getBoundingBox().inflate(SIGHT), n -> !n.sceneActor() && n.isAlive());
            NpcEntity saw = witness(p, d, what, about, near);
            if (saw == null) continue;
            Did same = new Did(p.getUUID(), id, i);
            long now = p.serverLevel().getGameTime(), last = did.getOrDefault(same, Long.MIN_VALUE / 2);
            did.put(same, now);
            if (what != On.GIFT && what != On.HELPS && now >= last && now - last < SAME) continue;
            Deed deed = d.deeds().get(i);
            MceServices.get().progress().once().take(p, place(id, i), deed.usual());
            if (d.news() == FolkDef.News.AT_ONCE) change(p, id, much(p.getUUID(), id) + deed.much(), false, true);
            else news.add(new Witness(p.getUUID(), id, saw, deed.much(), deed.says().orElse(""), d.late() * 20));
            dirty = true;
        }
    }

    private static String place(ResourceLocation id, int deed) {
        return "folk " + id + "|" + deed;
    }

    /** The first deed of the list that is this one, or -1. */
    private int which(ServerPlayer p, ResourceLocation id, FolkDef d, On what, ItemStack with) {
        for (int i = 0; i < d.deeds().size(); i++) {
            Deed x = d.deeds().get(i);
            if (x.to() == what
                    && (x.item().isEmpty() || Handing.is(x.item().get(), with))
                    && MceServices.get().progress().once().open(p, place(id, i), x.usual())
                    && fits(p, id, 0, FolkDef.MOST, x.require())) return i;
        }
        return -1;
    }

    private static NpcEntity witness(ServerPlayer p, FolkDef d, On what, NpcEntity about, List<NpcEntity> near) {
        boolean own = about != null && about.npcId().filter(d.members()::contains).isPresent();
        if (what == On.HIT || what == On.GIFT) return own ? about : null;
        React as = new React(
                what, Optional.empty(), Optional.empty(), Optional.empty(), List.of(), Optional.empty(), Optional.empty(),
                Optional.empty(), 0, Optional.empty(), 0, Optional.empty(), List.of(), List.of());
        return near.stream()
                .filter(n -> n != about && n.npcId().filter(d.members()::contains).isPresent() && ReactSigns.met(n, p, as))
                .min(Comparator.comparingDouble(n -> n.distanceToSqr(p)))
                .orElse(null);
    }

    /** Things this character takes as a present for its folk, an item or #tag. */
    public List<String> presents(ServerPlayer p, ResourceLocation npc) {
        List<String> out = new ArrayList<>();
        for (ResourceLocation id : of(npc)) {
            FolkDef d = all().get(id);
            for (int i = 0; i < d.deeds().size(); i++) {
                Deed x = d.deeds().get(i);
                if (x.to() == On.GIFT
                        && x.item().isPresent()
                        && MceServices.get().progress().once().open(p, place(id, i), x.usual()))
                    out.add((x.item().get().tag() ? "#" : "") + x.item().get().id());
            }
        }
        return out;
    }

    public boolean present(ServerPlayer p, ResourceLocation npc, ItemStack held) {
        return of(npc).stream().anyMatch(id -> which(p, id, all().get(id), On.GIFT, held) >= 0);
    }

    /** The player speaks to somebody who is on the way to tell. @return whether the story says what happens then */
    public boolean caught(ServerPlayer p, NpcEntity n) {
        for (Witness w : news) if (w.caught(p, n)) return true;
        return false;
    }

    /** What they say now among themselves goes on without this one. */
    public boolean tells(NpcEntity n) {
        return news.stream().anyMatch(w -> w.has(n));
    }

    // --- it goes on ---

    @Override
    public void tick(MinecraftServer server) {
        for (Witness w : List.copyOf(news)) {
            if (w.tick(this, server)) continue;
            news.remove(w);
            dirty = true;
        }
        talks.tick(server);
    }

    @Override
    public void forget(ServerPlayer p, String story) {
        dirty |= much.keySet().removeIf(k -> (k.who.equals(p.getUUID()) || k.who.equals(ALL)) && k.folk.getNamespace().equals(story));
        did.keySet().removeIf(k -> k.who.equals(p.getUUID()));
        for (Witness w : List.copyOf(news)) {
            if (!w.of(p.getUUID(), story)) continue;
            w.free();
            news.remove(w);
            dirty = true;
        }
    }

    @Override
    public void clear() {
        news.forEach(Witness::free);
        news.clear();
        talks.clear();
        much.clear();
        did.clear();
        dirty = false;
    }

    @Override
    public boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    @Override
    public JsonArray save() {
        JsonArray out = new JsonArray();
        much.forEach((k, v) -> {
            JsonObject o = new JsonObject();
            o.addProperty("player", k.who.toString());
            o.addProperty("folk", k.folk.toString());
            o.addProperty("much", v);
            out.add(o);
        });
        for (Witness w : news) if (!w.told()) out.add(w.save());
        return out;
    }

    @Override
    public void load(JsonArray from) {
        for (JsonElement e : from) {
            JsonObject o = e.getAsJsonObject();
            if (o.has("witness")) news.add(new Witness(o));
            else
                much.put(
                        new Key(
                                UUID.fromString(o.get("player").getAsString()),
                                ResourceLocation.parse(o.get("folk").getAsString())),
                        o.get("much").getAsDouble());
        }
    }
}
