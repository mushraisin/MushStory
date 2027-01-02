package dev.mce.runtime.trigger;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Action;
import dev.mce.data.model.Deed;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Hour;
import dev.mce.data.model.IdOrTag;
import dev.mce.data.model.Journey;
import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.play.HappeningRun;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.story.Inventories;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Triggers (M6, D13, D132): checked every {@value #PERIOD} ticks per player. Shapes are in anchor
 * space; a trigger whose anchor is not set in this world stays off (one warning).
 */
public final class TriggerService {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Trigger");
    static final int PERIOD = 5;
    /** So many ticks after the player came the world is there for them; how far a look goes, in blocks. */
    private static final int ARRIVE = 40, SIGHT = 48;

    private final Supplier<StoryRegistry> registry;
    private final Fired fired = new Fired();
    private final Map<ResourceLocation, Set<UUID>> inside = new HashMap<>(), seen = new HashMap<>();
    /** Who gave the word or the signal a trigger waits for; it happens as soon as they are free. */
    private final Map<ResourceLocation, Set<UUID>> called = new HashMap<>();
    /** Whose hour has come while they could not take part (D258). */
    private final Map<ResourceLocation, Set<UUID>> owed = new HashMap<>();

    /** Where a player stands, and since when. */
    private record Stood(Vec3 at, long since) {}

    private final Map<UUID, Stood> stood = new HashMap<>();

    private final OnFoot ways = new OnFoot();

    private long lastDay = -1;
    private final Set<String> warned = new HashSet<>();

    private final Predicate<ServerPlayer> inScene;
    private final Predicate<ServerPlayer> inDialogue;

    public TriggerService(
            Supplier<StoryRegistry> registry, Predicate<ServerPlayer> inScene, Predicate<ServerPlayer> inDialogue) {
        this.inScene = inScene;
        this.inDialogue = inDialogue;
        this.registry = registry;
    }

    public void tick(MinecraftServer server) {
        if (server.getTickCount() % PERIOD == 0) check(server);
        ways.tick(server, this);
    }

    /** One pass over all triggers and players. */
    public void check(MinecraftServer server) {
        long now = server.overworld().getGameTime(), day = server.overworld().getDayTime();
        AnchorStore anchors = AnchorStore.get(server);
        stood.keySet().removeIf(u -> server.getPlayerList().getPlayer(u) == null);
        for (ServerPlayer p : server.getPlayerList().getPlayers())
            stood.compute(
                    p.getUUID(),
                    (u, was) -> was != null && was.at.distanceToSqr(p.position()) < 0.04 ? was : new Stood(p.position(), now));
        for (var e : registry.get().triggers().entrySet()) {
            ResourceLocation id = e.getKey();
            TriggerDef def = e.getValue();
            Optional<AnchorStore.Anchor> anchor = Optional.empty();
            if (def.shape().isPresent()) {
                anchor = place(anchors, id, def);
                if (anchor.isEmpty()) continue;
            }
            Set<UUID> in = inside.computeIfAbsent(id, k -> new HashSet<>());
            for (ServerPlayer p : server.getPlayerList().getPlayers()) {
                if (def.when() == Enums.TriggerWhen.HOUR && comes(def.hour(), day)) owed.computeIfAbsent(id, k -> new HashSet<>()).add(p.getUUID());
                if (mustWait(p, def)) continue; // not marked as entered: checked again when free
                if (def.when() == Enums.TriggerWhen.HOUR) {
                    if (owed.getOrDefault(id, Set.of()).remove(p.getUUID()) && here(p, def, anchor)) tryFire(p, id, def, now);
                    continue;
                }
                if (def.when() == Enums.TriggerWhen.SAYS || def.when() == Enums.TriggerWhen.SIGNAL) {
                    if (called.getOrDefault(id, Set.of()).contains(p.getUUID())) {
                        called.get(id).remove(p.getUUID());
                        if (here(p, def, anchor)) tryFire(p, id, def, now);
                    }
                    continue;
                }
                boolean first = seen.computeIfAbsent(id, k -> new HashSet<>()).add(p.getUUID());
                boolean now_in = !p.isSpectator() && is(p, id, def, anchor, in.contains(p.getUUID()));
                boolean was = now_in ? !in.add(p.getUUID()) : in.remove(p.getUUID());
                boolean fire = switch (def.when()) {
                    case ENTER, LOOK -> now_in && !was;
                    case JOIN -> now_in && !was && !first; // one made while the player is here waits for the next time
                    case EXIT -> !now_in && was;
                    case INSIDE, DOES -> now_in;
                    // what was so before the player came is no news, unless the story waits for it once
                    case HAS, FACT -> now_in && !was && (!first || once(def));
                    case USE, HOUR, SAYS, SIGNAL, KEY -> false; // a click, see BlockUse
                };
                if (fire && tryFire(p, id, def, now)) fired.uncount(p.getUUID(), id);
            }
            in.removeIf(u -> server.getPlayerList().getPlayer(u) == null);
            if (seen.containsKey(id))
                seen.get(id).removeIf(u -> server.getPlayerList().getPlayer(u) == null);
        }
        lastDay = day;
    }

    private static boolean once(TriggerDef def) {
        return def.repeat() == Enums.TriggerRepeat.ONCE || def.repeat() == Enums.TriggerRepeat.ONCE_PER_PLAYER;
    }

    private Optional<AnchorStore.Anchor> place(AnchorStore anchors, ResourceLocation id, TriggerDef def) {
        if (def.anchor().isEmpty()) {
            warnOnce("trigger_no_anchor", id + " has no anchor; triggers with a place need one (D1)");
            return Optional.empty();
        }
        Optional<AnchorStore.Anchor> anchor = anchors.find(def.anchor().get());
        if (anchor.isEmpty())
            warnOnce(
                    "anchor_missing",
                    id + " uses anchor '" + def.anchor().get() + "' which is not set (/mce anchor set)");
        return anchor;
    }

    /** In the shape; anywhere when there is none. */
    private static boolean here(ServerPlayer p, TriggerDef def, Optional<AnchorStore.Anchor> anchor) {
        return def.shape().isEmpty()
                || p.level().dimension().equals(anchor.get().dimension())
                        && contains(def.shape().get(), anchor.get(), p.position());
    }

    /** What the trigger waits for is so now. */
    private boolean is(
            ServerPlayer p, ResourceLocation id, TriggerDef def, Optional<AnchorStore.Anchor> anchor, boolean was) {
        if (def.when() == Enums.TriggerWhen.LOOK) return def.shape().isPresent() && looks(p, def, anchor.get());
        if (!here(p, def, anchor)) return false;
        return switch (def.when()) {
            case JOIN -> was || p.tickCount > ARRIVE; // the world has been loaded
            case DOES -> fired.count(p.getUUID(), id) >= def.count();
            case HAS ->
                def.of()
                        .map(o -> Inventories.count(p, IdOrTag.of(o)) >= def.count())
                        .orElse(false);
            case FACT -> def.require().isPresent() && holds(p, def);
            default -> true;
        };
    }

    /** The hour has come since the last look at the clock, also in a night that was slept through. */
    private boolean comes(double hour, long day) {
        long at = Hour.ticks(hour);
        return lastDay >= 0 && Math.floorDiv(day - at, 24000L) > Math.floorDiv(lastDay - at, 24000L);
    }

    private static boolean looks(ServerPlayer p, TriggerDef def, AnchorStore.Anchor anchor) {
        if (!p.level().dimension().equals(anchor.dimension())) return false;
        double far = p.pick(SIGHT, 1, false).getLocation().distanceTo(p.getEyePosition()) + 0.6;
        Vec3 from = p.getEyePosition(), way = p.getViewVector(1);
        for (double at = 0.5; at <= far; at += 0.5)
            if (contains(def.shape().get(), anchor, from.add(way.scale(at)))) return true;
        return false;
    }

    /**
     * A player has done something (D132).
     *
     * @param of what it was done to, or null
     * @param named counts only for triggers that say what they are about
     */
    public void did(ServerPlayer p, Deed.Does does, Holder<?> of, double much, boolean named) {
        if (p.isSpectator()) return;
        HappeningRun.did(p, does, of, "", much, named);
        did(p, does, much, def -> !(named && def.of().isEmpty()) && (def.of().isEmpty() || of != null && Deed.fits(of, def.of().get())));
    }

    /** The same with something that has only the name its author gave it. */
    public void did(ServerPlayer p, Deed.Does does, String name) {
        if (p.isSpectator()) return;
        HappeningRun.did(p, does, null, name, 1, false);
        did(p, does, 1, def -> does.fits(name, def.of()));
    }

    private void did(ServerPlayer p, Deed.Does does, double much, Predicate<TriggerDef> wanted) {
        for (var e : registry.get().triggers().entrySet()) {
            TriggerDef def = e.getValue();
            if (def.when() != Enums.TriggerWhen.DOES || def.does().orElse(null) != does) continue;
            if (!wanted.test(def)) continue;
            if (!ready(p, e.getKey(), def, p.server.overworld().getGameTime())) continue;
            if (def.shape().isPresent()) {
                var at = place(AnchorStore.get(p.server), e.getKey(), def);
                if (at.isEmpty() || !here(p, def, at)) continue;
            }
            fired.count(p.getUUID(), e.getKey(), much);
        }
    }

    /** A player has written something in the chat; a part of it is enough, large and small letters are the same. */
    public void says(ServerPlayer p, String words) {
        String said = words.toLowerCase(Locale.ROOT);
        call(Enums.TriggerWhen.SAYS, List.of(p), of -> Arrays.stream(of.toLowerCase(Locale.ROOT).split(","))
                .map(String::strip)
                .anyMatch(w -> !w.isEmpty() && said.contains(w)));
    }

    public void signal(ServerPlayer p, Journey.Signal s) {
        did(p, Deed.Does.SIGNAL, s.name());
        call(
                Enums.TriggerWhen.SIGNAL,
                s.all() ? p.server.getPlayerList().getPlayers() : List.of(p),
                s.name()::equals);
    }

    private void call(Enums.TriggerWhen when, List<ServerPlayer> all, Predicate<String> wanted) {
        registry.get().triggers().forEach((id, def) -> {
            if (def.when() != when || def.of().filter(wanted).isEmpty()) return;
            for (ServerPlayer p : all)
                called.computeIfAbsent(id, k -> new HashSet<>()).add(p.getUUID());
        });
    }

    /** A key that a story waits for; it happens at once or not at all. */
    public void key(ServerPlayer p, String key) {
        long now = p.server.overworld().getGameTime();
        for (var e : registry.get().triggers().entrySet()) {
            TriggerDef def = e.getValue();
            if (def.when() != Enums.TriggerWhen.KEY || !def.of().orElse("").equals(key) || mustWait(p, def)) continue;
            if (def.shape().isPresent()) {
                var at = place(AnchorStore.get(p.server), e.getKey(), def);
                if (at.isEmpty() || !here(p, def, at)) continue;
            }
            tryFire(p, e.getKey(), def, now);
        }
    }

    /** For how many seconds a player has not left the spot. */
    public int still(ServerPlayer p) {
        Stood s = stood.get(p.getUUID());
        return s == null ? 0 : (int) (p.server.overworld().getGameTime() - s.since) / 20;
    }

    /** What it still waits for. */
    public com.google.gson.JsonObject why(ServerPlayer p, ResourceLocation id) {
        TriggerDef def = registry.get().triggers().get(id);
        return TriggerWhy.of(p, def, fired.open(p.getUUID(), id, def, p.server.overworld().getGameTime()), mustWait(p, def), fired.count(p.getUUID(), id));
    }

    public boolean happened(ServerPlayer p, ResourceLocation id) {
        return fired.was(p.getUUID(), id);
    }

    /** How many minutes ago it happened; very many when it never did. */
    public int since(ServerPlayer p, ResourceLocation id) {
        Long at = fired.when(p.getUUID(), id);
        return at == null ? NEVER : (int) ((p.server.overworld().getGameTime() - at) / 1200);
    }

    private static final int NEVER = 9999;

    /** A trigger must not cut off a scene, and one that starts talk or a scene must not cut off a talk. */
    private boolean mustWait(ServerPlayer p, TriggerDef def) {
        if (inScene.test(p) || dev.mce.runtime.story.StoryPause.on(p.getUUID())) return true;
        return def.actions().stream()
                        .anyMatch(a -> a instanceof Action.OpenDialogue
                                || a instanceof Action.PlayScene
                                || a instanceof Action.Code
                                || a instanceof Action.Note n && n.open())
                && inDialogue.test(p);
    }

    /** True if the shape (anchor space) contains the world point. */
    static boolean contains(TriggerDef.Shape shape, AnchorStore.Anchor anchor, Vec3 pos) {
        V3 local = anchor.frame().toLocal(new V3(pos.x, pos.y, pos.z));
        return switch (shape) {
            case TriggerDef.Box b ->
                between(local.x(), b.min().x(), b.max().x())
                        && between(local.y(), b.min().y(), b.max().y())
                        && between(local.z(), b.min().z(), b.max().z());
            case TriggerDef.Sphere s -> {
                double dx = local.x() - s.center().x(),
                        dy = local.y() - s.center().y(),
                        dz = local.z() - s.center().z();
                yield dx * dx + dy * dy + dz * dz <= s.radius() * s.radius();
            }
        };
    }

    private static boolean between(double v, double a, double b) {
        return v >= Math.min(a, b) && v <= Math.max(a, b);
    }

    /** The trigger a click on this block fires now, if there is one (D42). */
    Optional<Map.Entry<ResourceLocation, TriggerDef>> usable(ServerPlayer p, Vec3 middle) {
        AnchorStore anchors = AnchorStore.get(p.server);
        for (var e : registry.get().triggers().entrySet()) {
            TriggerDef def = e.getValue();
            if (def.when() != Enums.TriggerWhen.USE
                    || def.anchor().isEmpty()
                    || def.shape().isEmpty()) continue;
            var anchor = anchors.find(def.anchor().get());
            if (anchor.isEmpty() || !p.level().dimension().equals(anchor.get().dimension())) continue;
            if (!contains(def.shape().get(), anchor.get(), middle) || mustWait(p, def)) continue;
            if (ready(p, e.getKey(), def, p.server.overworld().getGameTime())) return Optional.of(e);
        }
        return Optional.empty();
    }

    /** Repeat rules and the requirement. */
    private boolean ready(ServerPlayer p, ResourceLocation id, TriggerDef def, long now) {
        return fired.open(p.getUUID(), id, def, now) && (def.require().isEmpty() || holds(p, def));
    }

    private static boolean holds(ServerPlayer p, TriggerDef def) {
        return Evaluator.eval(def.require().get(), MceServices.get().npcs().context(p)) instanceof Value.Bool(boolean b)
                && b;
    }

    /** Runs the actions when the trigger may fire now. */
    boolean tryFire(ServerPlayer p, ResourceLocation id, TriggerDef def, long now) {
        if (!ready(p, id, def, now)) return false;
        MceServices.get().scenes().rewind.point(p, "trigger", id);
        fired.add(p.getUUID(), id, def, now);
        LOGGER.debug("Trigger {} fired for {}", id, p.getGameProfile().getName());
        Actions.run(p, def.actions(), "trigger " + id);
        return true;
    }

    /** Fires a trigger for a player as if they entered it (commands, tests). */
    public boolean fire(ServerPlayer p, ResourceLocation id) {
        TriggerDef def = registry.get().triggers().get(id);
        return def != null && tryFire(p, id, def, p.server.overworld().getGameTime());
    }

    /** The author tries it: it runs whatever it waits for and stays unused. */
    public void trial(ServerPlayer p, ResourceLocation id) {
        TriggerDef def = registry.get().triggers().get(id);
        if (def != null) Actions.run(p, def.actions(), "trigger " + id);
    }

    /** The author has written it: it may happen again, but not at once where the author stands. */
    public void written(ServerPlayer author, ResourceLocation id) {
        reset(id);
        inside.computeIfAbsent(id, k -> new HashSet<>()).add(author.getUUID());
        seen.computeIfAbsent(id, k -> new HashSet<>()).add(author.getUUID());
    }

    /** For one who tries the story: it counts as happened, or as not, and nothing begins by that. */
    public void mark(ServerPlayer p, ResourceLocation id, boolean happened) {
        TriggerDef def = registry.get().triggers().get(id);
        if (def == null) return;
        if (happened) fired.add(p.getUUID(), id, def, p.server.overworld().getGameTime());
        else reset(id);
    }

    public void reset(ResourceLocation id) {
        fired.reset(id);
        inside.remove(id);
        called.remove(id);
    }

    // --- save ---

    public boolean takeDirty() {
        return fired.takeDirty();
    }

    public JsonObject save() {
        return fired.save();
    }

    /** Another moment of the story (D189): who stands where is not forgotten. */
    public void back(JsonObject o) {
        fired.clear();
        fired.load(o);
    }

    public void load(JsonObject o) {
        clear();
        fired.load(o);
    }

    public void clear() {
        fired.clear();
        inside.clear();
        seen.clear();
        called.clear();
        owed.clear();
        stood.clear();
        lastDay = -1;
    }

    private void warnOnce(String code, String detail) {
        if (warned.add(code + "|" + detail)) LOGGER.warn("[{}] {}", code, detail);
    }
}
