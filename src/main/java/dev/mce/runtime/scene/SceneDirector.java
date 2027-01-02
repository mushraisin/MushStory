package dev.mce.runtime.scene;

import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Control;
import dev.mce.data.model.Enums;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.npc.NpcService;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.PlayerContext;
import dev.mce.runtime.story.StoryOpen;
import dev.mce.runtime.timeline.SceneClock;
import dev.mce.runtime.timeline.ScenePlaces;
import dev.mce.runtime.timeline.SceneTimeline;
import dev.mce.runtime.variables.VariableStore;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Runs scenes on the server (ARCHITECTURE §3, §5). Owns the scene clock and the authoritative
 * side effects (variables, dialogues, particles, world keys); clients get the definition once
 * and draw camera, subtitles, fades and sounds from the same timeline.
 */
public final class SceneDirector {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Scene");

    /** What the director needs from dialogues, without depending on DialogueService directly. */
    public interface DialoguePort {
        boolean startDialogue(ServerPlayer player, ResourceLocation dialogue);

        boolean inDialogue(UUID player);

        /** A dialogue that waited for this scene may continue. */
        void sceneFinished(UUID player);
    }

    /** What became of a wish to start a scene. */
    public enum StartResult { STARTED, UNKNOWN_SCENE, BUSY }

    private final Supplier<StoryRegistry> registry;
    private final VariableStore variables;
    private final Acquaintances acquaintances;
    private final Map<Integer, SceneInstance> active = new LinkedHashMap<>();
    final Once once = new Once(LOGGER);
    private DialoguePort dialogues;
    private NpcService npcs;
    private MinecraftServer server;
    private int nextInstance = 1;
    private final SceneKeys keys;
    private final LiveScenes around = new LiveScenes(this, this::send);
    final Trips trips = new Trips();
    /** Authors go back in time with it. */
    public final Rewind rewind = new Rewind(this);

    public SceneDirector(Supplier<StoryRegistry> registry, VariableStore variables, Acquaintances acquaintances) {
        this.registry = registry;
        this.variables = variables;
        this.acquaintances = acquaintances;
        keys = new SceneKeys(this, variables);
    }

    public void connect(DialoguePort dialogues) { this.dialogues = dialogues; }

    public void connectNpcs(NpcService npcs) { this.npcs = npcs; }

    /** Starts a scene for {@code viewers}; anchored at the scene's anchor or, if unset, at {@code origin}. */
    public StartResult start(ResourceLocation id, ServerPlayer origin, Collection<ServerPlayer> viewers) {
        return start(id, origin, viewers, 0);
    }

    /** @param from the moment to begin with, for an author who tries a piece (D125) */
    public StartResult start(ResourceLocation id, ServerPlayer origin, Collection<ServerPlayer> viewers, int from) {
        return start(id, origin, viewers, from, false);
    }

    /** What the player was in the middle of when they left (D258). */
    public void goOn(ServerPlayer p, ResourceLocation id, int at) {
        start(id, p, List.of(p), at, true);
    }

    /** The scene a player sees now, and its moment. */
    public Optional<com.google.gson.JsonObject> open(UUID player) {
        return watching(player).map(s -> {
            var o = new com.google.gson.JsonObject();
            o.addProperty("id", s.sceneId.toString());
            o.addProperty("at", s.coming ? 0 : s.clock.tick());
            return o;
        });
    }

    private StartResult start(ResourceLocation id, ServerPlayer origin, Collection<ServerPlayer> viewers, int from, boolean goesOn) {
        server = origin.server;
        return start(id, registry.get().scenes().get(id), origin, viewers, from, goesOn, null);
    }

    /** A live scene that is no document of a story, at a place of its own (D279). */
    boolean start(ResourceLocation id, SceneDef def, ServerPlayer origin, SceneStart.Ground at) {
        server = origin.server;
        return start(id, def, origin, List.of(), 0, false, at) == StartResult.STARTED;
    }

    private StartResult start(
            ResourceLocation id, SceneDef def, ServerPlayer origin, Collection<ServerPlayer> viewers, int from, boolean goesOn, SceneStart.Ground at) {
        if (def == null) return StartResult.UNKNOWN_SCENE;
        boolean live = def.mode() == Enums.SceneMode.LIVE;
        if (live && running().anyMatch(s -> s.sceneId.equals(id))) return StartResult.BUSY;
        for (ServerPlayer v : viewers) if (!live && watching(v.getUUID()).isPresent()) return StartResult.BUSY;

        if (!live) rewind.point(origin, "scene", id);
        SceneInstance inst = SceneStart.make(this, nextInstance++, id, def, origin, viewers, at,
                goesOn ? p -> free(p) && StoryOpen.leftScene(p.getUUID(), id) : this::free); // others have seen it
        inst.from = Math.max(0, from);
        inst.goesOn = goesOn;
        active.put(inst.id, inst);
        inst.brought = inst.coming = !live && trips.leave(inst, online(inst).toList());
        if (!inst.coming) begin(inst, origin);
        return StartResult.STARTED;
    }

    /** Everybody is there. */
    private void begin(SceneInstance inst, ServerPlayer origin) {
        StoryRegistry r = registry.get();
        int from = inst.from;
        List<ServerPlayer> viewers = online(inst).toList();
        if (inst.live()) {
            Set<UUID> ids = inst.viewers;
            ids.clear();
            for (ServerPlayer p : server.getPlayerList().getPlayers()) if (around.sees(inst, p, 0)) ids.add(p.getUUID());
            viewers = online(inst).filter(p -> inst.apart() || watching(p.getUUID()).isEmpty()).toList();
        } else rewind.begins(inst, origin);
        if (npcs != null) inst.actors.spawn(npcs, inst.level);
        List<SceneTimeline.Fired> begins = SceneActions.begin(inst, from);
        byte[] json = SceneSender.definition(inst.timeline, SceneSender.curves(r, inst.sceneId), inst.brought);
        inst.land.take();
        inst.targets = new Targets(inst, p -> broadcast(inst, p));
        for (ServerPlayer v : viewers) SceneSender.start(inst, v, json, r, acquaintances);
        inst.land.lift();
        // the first keys fire on start; tick() then fires (prev, cur]
        fire(inst, begins, from - 1);
        if (inst.clock.active().isPresent()) sync(inst, false, ScenePayloads.Clock.GOING);
        LOGGER.debug("Scene {} #{} started for {} viewer(s)", inst.sceneId, inst.id, inst.viewers.size());
    }

    private boolean free(ServerPlayer p) {
        return watching(p.getUUID()).isEmpty() && !dialogues.inDialogue(p.getUUID());
    }

    /**
     * Late join (M8): a player who logs in near a running global scene watches it from the
     * current tick. World changes are already in place; the client fast-forwards the rest.
     */
    public void onLogin(net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p && !join(p)) Trips.now(p);
    }

    public boolean join(ServerPlayer p) {
        if (!free(p)) return false;
        for (SceneInstance s : active.values()) {
            if (s.coming || s.timeline.definition().mode() != Enums.SceneMode.GLOBAL) continue;
            if (!Audience.near(p, s.level, s.frame)) continue;
            s.viewers.add(p.getUUID());
            send(s, p);
            return true;
        }
        return false;
    }

    public Optional<SceneInstance> watching(UUID player) {
        return running().filter(s -> !s.live() && s.viewers.contains(player)).findFirst();
    }

    StoryRegistry stories() { return registry.get(); }

    /** They see it now; {@link #watching} is true on the way there too. */
    public boolean plays(UUID player) {
        return watching(player).filter(s -> !s.coming).isPresent();
    }

    public Stream<SceneInstance> running() {
        return active.values().stream();
    }

    public int activeCount() {
        return active.size();
    }

    /** Server tick: advance clocks, fire keys, finish scenes. */
    public void tick(MinecraftServer server) {
        this.server = server;
        rewind.tick(server);
        trips.tick(server);
        if (active.isEmpty()) return;
        for (SceneInstance s : new ArrayList<>(active.values())) {
            s.viewers.removeIf(u -> server.getPlayerList().getPlayer(u) == null);
            if (s.live()) around.tick(s, server);
            if (!s.land.none()) {
                online(s).forEach(Afloat::hold);
                s.land.tick();
            }
            if (!s.live() && s.viewers.isEmpty()) {
                finish(s);
                continue;
            }
            if (s.coming) {
                s.coming = !trips.arrived(s, online(s).toList());
                if (!s.coming) begin(s, online(s).toList().getFirst());
                continue;
            }
            if (s.paused) {
                if (s.viewers.stream().noneMatch(dialogues::inDialogue)) {
                    s.paused = false;
                    rewind.changed(s, s.clock.tick());
                    sync(s, false, ScenePayloads.Clock.GOING);
                }
                continue;
            }
            if (!s.held) advance(s);
        }
    }

    private void advance(SceneInstance s) {
        votes.tick(s, Audience.acting(online(s)));
        double rate = s.clock.rate();
        int control = s.clock.active().orElse(-1), was = s.clock.tick();
        SceneClock.Step step = s.clock.advance();
        boolean jumped = fire(s, step.fired(), was);
        s.actors.tick(s.clock.tick(), t -> Audience.eye(online(s), s));
        s.targets.tick();
        if (step.ended().isPresent()) {
            SceneClock.Ended e = step.ended().get();
            sync(s, false, e.success() ? Math.max(0, e.input()) : ScenePayloads.Clock.MISSED);
            if (!jumped && settle(s, e)) return;
            if (!jumped && !e.outcomes().isEmpty()) rewind.changed(s, was);
        } else if (s.clock.driven()) {
            s.still = s.clock.rate() == 0 ? s.still + 1 : 0;
            if (s.still < 10) sync(s, false, ScenePayloads.Clock.GOING);
        } else if (control >= 0 || s.clock.active().isPresent() || Math.abs(rate - s.clock.rate()) > 1e-4) {
            sync(s, false, ScenePayloads.Clock.GOING);
        }
        if (!s.paused && s.clock.finished()) finish(s);
    }

    private final SceneVotes votes = new SceneVotes(this::broadcast);

    /** What a control leads to; {@code true} when this scene is over. */
    private boolean settle(SceneInstance s, SceneClock.Ended ended) {
        String where = "scene " + s.sceneId + " control " + ended.control();
        for (Control.Outcome o : ended.outcomes()) {
            Audience.players(online(s)).forEach(p -> Actions.run(p, SceneActions.here(o.actions(), s), where));
        }
        for (Control.Outcome o : ended.outcomes()) {
            if (o.scene().isPresent()) {
                List<ServerPlayer> viewers = online(s).toList();
                finish(s, End.GOES_ON);
                if (!viewers.isEmpty() && start(o.scene().get(), viewers.get(0), viewers) != StartResult.STARTED)
                    viewers.forEach(p -> trips.home(p, () -> {}));
                return true;
            }
            if (o.go().isPresent() && jump(s, o.go().get())) return false;
        }
        return false;
    }

    private boolean jump(SceneInstance s, String checkpoint) {
        var to = s.timeline.extras().checkpoint(checkpoint);
        if (to.isEmpty()) {
            once.warn("no_checkpoint", "scene " + s.sceneId + " has no checkpoint '" + checkpoint + "'");
            return false;
        }
        List<SceneTimeline.Fired> keys = s.clock.jump(to.getAsInt());
        sync(s, true, ScenePayloads.Clock.GOING);
        // a jump right at the landing place would go round for ever; it waits for the next tick
        for (SceneTimeline.Fired f : keys) if (!(f.key() instanceof TrackKey.Jump)) this.keys.fire(s, f, dialogues);
        return true;
    }

    /** An author puts the clock at a moment before which nothing has to happen any more; -1 is its beginning. */
    void place(SceneInstance s, int to) {
        if (to < s.from) {
            s.clock.restart();
            fire(s, SceneActions.begin(s, s.from), s.from - 1);
        } else s.clock.jump(s.timeline.extras().outside(to));
        show(s);
    }

    /** What an author passes over still counts; a control stops them. */
    void forward(SceneInstance s, int ticks) {
        if (s.paused || s.clock.active().isPresent()) return;
        int was = s.clock.tick();
        fire(s, s.clock.forward(was + ticks).stream().filter(f -> SceneActions.counts(f.key())).toList(), was);
        show(s);
    }

    private void show(SceneInstance s) {
        s.actors.tick(s.clock.tick(), t -> Audience.eye(online(s), s));
        online(s).forEach(p -> send(s, p));
    }

    private void send(SceneInstance s, ServerPlayer p) {
        StoryRegistry r = registry.get();
        byte[] json = SceneSender.definition(s.timeline, SceneSender.curves(r, s.sceneId), s.brought);
        SceneSender.start(s, p, json, r, acquaintances);
        if (s.targets != null) s.targets.send(x -> MceNetwork.send(p, x));
    }

    void sync(SceneInstance s, boolean jump, int result) {
        broadcast(s, SceneSender.clock(s, jump, result));
    }

    /** Somebody has stepped on a piece that flies, or left it: those around draw them there (D276). */
    public void aboard(ServerPlayer p, dev.mce.runtime.net.CarryPayloads.Aboard a) {
        SceneInstance s = active.get(a.scene());
        if (s == null || !s.viewers.contains(p.getUUID())) return;
        var told = new dev.mce.runtime.net.CarryPayloads.Aboard(p.getId(), a.scene(), a.prop(), a.x(), a.y(), a.z());
        online(s).filter(x -> x != p).forEach(x -> MceNetwork.send(x, told));
    }

    /** A player says that they have struck a thing of a live scene (D278). */
    public void strikes(ServerPlayer p, dev.mce.runtime.net.CarryPayloads.Struck a) {
        SceneInstance s = active.get(a.scene());
        if (s != null && s.targets != null && s.viewers.contains(p.getUUID())) s.targets.strikes(p, a.prop());
    }

    /** The ray of a weapon through all live scenes (D283). @return how far it comes */
    public double beam(ServerPlayer p, net.minecraft.world.phys.Vec3 from, net.minecraft.world.phys.Vec3 to, int blows) {
        double best = from.distanceTo(to);
        for (SceneInstance s : running().filter(s -> s.targets != null && s.level == p.level()).toList())
            best = s.targets.beam(p, from, from.add(to.subtract(from).normalize().scale(best)), blows);
        return best;
    }

    /** Something bursts among the things of live scenes. */
    public void blast(net.minecraft.server.level.ServerLevel level, ServerPlayer p, net.minecraft.world.phys.Vec3 at, double wide, int blows) {
        running().filter(s -> s.targets != null && s.level == level).forEach(s -> s.targets.blast(p, at, wide, blows));
    }

    /** A key of the running control went down or up at a player. */
    public void press(ServerPlayer player, ScenePayloads.Press p) {
        SceneInstance s = active.get(p.instance());
        if (s != null && !s.paused && Audience.acting(online(s)).contains(player)) {
            boolean open = (SceneSender.closed(s) >> p.key() & 1) == 0;
            if (open && !votes.takes(s, player.getUUID(), p)) s.clock.input(p.control(), p.key(), p.down());
        }
    }

    /** Runs the keys since {@code was}; {@code true} when the scene jumped and the rest no longer counts. */
    private boolean fire(SceneInstance s, List<SceneTimeline.Fired> keys, int was) {
        boolean stays = false;
        for (SceneTimeline.Fired f : keys) {
            if (f.key() instanceof TrackKey.Jump j) {
                if (s.viewers.isEmpty()) continue;
                UUID first = s.viewers.iterator().next();
                boolean go = j.when().map(e -> Evaluator.test(e, context(first))).orElse(true);
                if (go && jump(s, j.to())) {
                    rewind.changed(s, was);
                    return true;
                }
            } else {
                this.keys.fire(s, f, dialogues);
                stays |= SceneActions.counts(f.key()) || f.key() instanceof TrackKey.Dialogue;
            }
        }
        if (stays) rewind.changed(s, was);
        return false;
    }

    /**
     * Skipping leaves nothing out of the story: variables still change, and a scene stops at the
     * next control, since only the player can answer it.
     */
    public boolean skip(ServerPlayer player, int instance) {
        SceneInstance s = active.get(instance);
        if (s == null || !s.viewers.contains(player.getUUID())) return false;
        if (!s.timeline.definition().skippable()) return false;
        if (s.viewers.size() == 1) {
            if (s.clock.active().isPresent()) return false;
            int was = s.clock.tick();
            fire(s, s.clock.fastForward().stream().filter(f -> SceneActions.counts(f.key())).toList(), was);
            if (s.clock.active().isEmpty()) finish(s);
            else sync(s, true, ScenePayloads.Clock.GOING);
        } else {
            // in a shared scene one player leaves; the others keep watching
            s.viewers.remove(player.getUUID());
            MceNetwork.send(player, new ScenePayloads.Stop(s.id));
            keys.skipped(s, player);
            trips.home(player, () -> dialogues.sceneFinished(player.getUUID()));
        }
        return true;
    }

    public boolean stop(ServerPlayer player) {
        Optional<SceneInstance> s = watching(player.getUUID());
        if (s.isEmpty()) s = running().filter(i -> i.viewers.contains(player.getUUID())).findFirst();
        s.ifPresent(i -> finish(i, End.CUT));
        return s.isPresent();
    }

    /** Somebody plays it now. */
    public boolean runs(ResourceLocation id) {
        return running().anyMatch(s -> s.sceneId.equals(id));
    }

    /** How many blows its things still bear (D278). */
    public Map<String, Integer> struck(ResourceLocation id) {
        return running().filter(s -> s.sceneId.equals(id) && s.targets != null).findFirst().map(s -> s.targets.left()).orElse(Map.of());
    }

    /** What comes when its time is over, in the same tick: so nothing of it is gone for a moment. */
    public void then(ResourceLocation id, java.util.function.Consumer<Map<String, Integer>> does) {
        running().filter(s -> s.sceneId.equals(id)).forEach(s -> s.then = does);
    }

    /** The same when the scene has begun once more. */
    public void struck(ResourceLocation id, Map<String, Integer> had) {
        running().filter(s -> s.sceneId.equals(id) && s.targets != null).forEach(s -> s.targets.goesOn(had));
    }

    /** It is over as if its time were, without the one that comes after it (D277). */
    public void over(ResourceLocation id) {
        List.copyOf(active.values()).stream().filter(s -> s.sceneId.equals(id)).forEach(s -> finish(s, End.GOES_ON));
    }

    /** Somebody else has its clock: it is at this part of it, 0 to 1, until the next word. */
    void drive(ResourceLocation id, double part) {
        running().filter(s -> s.sceneId.equals(id)).forEach(s -> s.clock.drive(part * s.timeline.duration()));
    }

    public void stopAll(java.util.function.Predicate<ResourceLocation> which) {
        List.copyOf(active.values()).stream().filter(s -> which.test(s.sceneId)).forEach(s -> finish(s, End.CUT));
    }

    /** Another scene comes at once, or somebody has stopped it. */
    private enum End { OVER, GOES_ON, CUT }

    private void finish(SceneInstance s) { finish(s, End.OVER); }

    private void finish(SceneInstance s, End how) {
        if (active.remove(s.id) == null) return;
        Optional<ResourceLocation> next = s.timeline.definition().next().filter(n -> how == End.OVER);
        if (next.filter(n -> !registry.get().scenes().containsKey(n)).isPresent()) {
            once.warn("unknown_scene", "next scene " + next.get() + " of " + s.sceneId);
            next = Optional.empty();
        }
        if (!s.viewers.isEmpty()) rewind.over(s);
        s.actors.finish("scene " + s.sceneId);
        s.land.end(how == End.CUT);
        boolean stays = s.timeline.definition().site().stays();
        if (!s.live() && !s.coming)
            s.actors.placePlayers(Audience.acting(online(s)).stream().filter(p -> stays || !Trips.away(p)));
        if (s.timeline.definition().restoreWorld()) s.world.restore();
        broadcast(s, new ScenePayloads.Stop(s.id));
        if (!s.live()) {
            boolean on = next.isPresent() || how == End.GOES_ON;
            trips.over(online(s).toList(), stays && !s.coming, how == End.CUT, on, dialogues::sceneFinished);
            online(s).forEach(around::again);
        }
        if (next.isEmpty() && how == End.OVER && s.then != null) s.then.accept(s.targets == null ? Map.of() : s.targets.left());
        List<ServerPlayer> viewers = online(s).toList();
        if (next.isEmpty() || viewers.isEmpty()) return;
        start(next.get(), viewers.get(0), viewers);
        watching(viewers.get(0).getUUID()).ifPresent(n -> n.earlier = s.over);
    }

    private void broadcast(SceneInstance s, CustomPacketPayload p) {
        online(s).filter(x -> !s.live() || s.apart() || watching(x.getUUID()).isEmpty()).forEach(x -> MceNetwork.send(x, p));
    }

    Stream<ServerPlayer> online(SceneInstance s) {
        return s.viewers.stream().map(server.getPlayerList()::getPlayer).filter(java.util.Objects::nonNull);
    }

    PlayerContext context(UUID player) {
        return new PlayerContext(
                player,
                () -> Optional.ofNullable(server.getPlayerList().getPlayer(player)),
                variables,
                acquaintances,
                once::warn);
    }

    public void onServerStopping() { stopAll(id -> true); rewind.clear(); trips.clear(); once.clear(); }
}
