package dev.mce.runtime.quest;

import com.google.gson.JsonObject;
import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Enums;
import dev.mce.data.model.QuestDef;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.QuestPayloads;
import dev.mce.runtime.play.MomentRun;
import dev.mce.runtime.story.Actions;
import dev.mce.runtime.variables.VariableStore;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Quests (M6, D13): progress per player (or per world for shared quests), objective checks,
 * rewards, actions and chains. Saved with the world through {@link dev.mce.runtime.save.StorySave}.
 */
public final class QuestService {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Quest");
    /** Owner of {@code scope: world} quests. */
    public static final UUID WORLD = new UUID(0, 0);

    private final Supplier<StoryRegistry> registry;
    private final VariableStore variables;
    final Map<UUID, Map<ResourceLocation, QuestProgress>> progress = new HashMap<>();
    /** Start order, so the newest quest is tracked first. */
    final Map<UUID, Map<ResourceLocation, Long>> order = new HashMap<>();

    private final Set<UUID> journalDirty = new HashSet<>();
    private final Set<String> warned = new HashSet<>();
    final QuestChecks checks = new QuestChecks(this);
    private MinecraftServer server;
    private long counter;
    private boolean dirty;

    public QuestService(Supplier<StoryRegistry> registry, VariableStore variables) {
        this.registry = registry;
        this.variables = variables;
    }

    Optional<QuestDef> def(ResourceLocation id) {
        return Optional.ofNullable(registry.get().quests().get(id));
    }

    StoryRegistry registry() {
        return registry.get();
    }

    MinecraftServer server() {
        return server;
    }

    UUID owner(UUID player, QuestDef def) {
        return def.scope() == Enums.QuestScope.WORLD ? WORLD : player;
    }

    public QuestProgress progress(UUID player, ResourceLocation quest) {
        Optional<QuestDef> def = def(quest);
        UUID owner = def.map(d -> owner(player, d)).orElse(player);
        return progress.getOrDefault(owner, Map.of()).getOrDefault(quest, new QuestProgress());
    }

    private QuestProgress mutable(UUID player, ResourceLocation quest, QuestDef def) {
        return progress.computeIfAbsent(owner(player, def), k -> new LinkedHashMap<>())
                .computeIfAbsent(quest, k -> new QuestProgress());
    }

    public String state(UUID player, ResourceLocation quest) {
        return progress(player, quest).status().id;
    }

    public boolean objectiveDone(UUID player, ResourceLocation quest, String objective) {
        return progress(player, quest).done(objective);
    }

    // --- operations (dialogue quest node, actions, commands) ---

    public void apply(ServerPlayer player, ResourceLocation quest, Enums.QuestOp op, Optional<String> objective) {
        server = player.server;
        switch (op) {
            case START -> start(player, quest);
            case ADVANCE -> advance(player, quest, objective);
            case COMPLETE -> complete(player, quest);
            case FAIL -> fail(player, quest);
        }
    }

    public boolean start(ServerPlayer player, ResourceLocation quest) {
        server = player.server;
        Optional<QuestDef> def = def(quest);
        if (def.isEmpty()) {
            warnOnce("unknown_quest", quest.toString());
            return false;
        }
        QuestProgress p = mutable(player.getUUID(), quest, def.get());
        if (p.status == QuestProgress.Status.ACTIVE) return false;
        p.status = QuestProgress.Status.ACTIVE;
        p.done.clear();
        p.counts.clear();
        p.ox = player.getX();
        p.oy = player.getY();
        p.oz = player.getZ();
        order.computeIfAbsent(owner(player.getUUID(), def.get()), k -> new HashMap<>())
                .put(quest, ++counter);
        variables.resetQuest(quest);
        changed(player, def.get());
        notify(player, def.get(), 0, Optional.empty());
        checks.checkNow(player, quest, def.get(), p);
        return true;
    }

    public void advance(ServerPlayer player, ResourceLocation quest, Optional<String> objective) {
        Optional<QuestDef> def = def(quest);
        if (def.isEmpty()) return;
        QuestProgress p = progress(player.getUUID(), quest);
        if (p.status != QuestProgress.Status.ACTIVE) return;
        String id = objective.orElseGet(() -> QuestLogic.open(def.get(), p).stream()
                .filter(o -> !o.info().optional())
                .findFirst()
                .map(o -> o.info().id())
                .orElse(null));
        if (id != null) completeObjective(player, quest, def.get(), id);
    }

    /** Marks an objective done (even when not open yet: explicit advances win). */
    void completeObjective(ServerPlayer player, ResourceLocation quest, QuestDef def, String objective) {
        QuestProgress p = mutable(player.getUUID(), quest, def);
        if (p.status != QuestProgress.Status.ACTIVE || !p.done.add(objective)) return;
        def.objectives().stream()
                .filter(o -> o.info().id().equals(objective))
                .findFirst()
                .ifPresent(o -> {
                    if (!o.info().hidden())
                        notify(player, def, 1, Optional.of(o.info().text()));
                });
        changed(player, def);
        if (QuestLogic.complete(def, p)) complete(player, quest);
    }

    void count(ServerPlayer player, ResourceLocation quest, QuestDef def, String objective, int value) {
        QuestProgress p = mutable(player.getUUID(), quest, def);
        if (p.counts.getOrDefault(objective, 0) == value) return;
        p.counts.put(objective, value);
        changed(player, def);
    }

    public void complete(ServerPlayer player, ResourceLocation quest) {
        Optional<QuestDef> def = def(quest);
        if (def.isEmpty()) return;
        QuestProgress p = mutable(player.getUUID(), quest, def.get());
        if (p.status == QuestProgress.Status.COMPLETED) return;
        p.status = QuestProgress.Status.COMPLETED;
        changed(player, def.get());
        notify(player, def.get(), 2, Optional.empty());
        MomentRun.keep(player, def.get().title(), 10, quest.toString());
        Rewards.give(player, def.get().rewards(), quest.toString());
        Actions.run(player, def.get().onComplete(), "quest " + quest);
        def.get().next().ifPresent(next -> start(player, next));
    }

    public void fail(ServerPlayer player, ResourceLocation quest) {
        Optional<QuestDef> def = def(quest);
        if (def.isEmpty()) return;
        QuestProgress p = mutable(player.getUUID(), quest, def.get());
        if (p.status != QuestProgress.Status.ACTIVE) return;
        p.status = QuestProgress.Status.FAILED;
        changed(player, def.get());
        notify(player, def.get(), 3, Optional.empty());
        Actions.run(player, def.get().onFail(), "quest " + quest);
    }

    /** Clears a quest back to not started (command, editor). */
    public void reset(ServerPlayer player, ResourceLocation quest) {
        def(quest).ifPresent(d -> {
            Map<ResourceLocation, QuestProgress> m = progress.get(owner(player.getUUID(), d));
            if (m != null && m.remove(quest) != null) changed(player, d);
        });
    }

    public void onDialogueCompleted(ServerPlayer player, ResourceLocation dialogue) {
        checks.onDialogueCompleted(player, dialogue);
    }

    public void onKill(net.neoforged.neoforge.event.entity.living.LivingDeathEvent event) {
        checks.onKill(event);
    }

    /** Completes open {@code custom} objectives listening for {@code event}. */
    public void event(ServerPlayer player, ResourceLocation event) {
        checks.event(player, event);
    }

    boolean failIf(ServerPlayer player, QuestDef def) {
        return def.failIf().isPresent()
                && Evaluator.eval(
                                def.failIf().get(),
                                dev.mce.MceServices.get().npcs().context(player))
                        instanceof Value.Bool(boolean b)
                && b;
    }

    // --- notifications and journal ---

    private void notify(ServerPlayer player, QuestDef def, int kind, Optional<String> text) {
        for (ServerPlayer p : audience(player, def)) {
            MceNetwork.send(p, new QuestPayloads.Notify(kind, def.title(), text));
            var sound = switch (kind) {
                case 2 -> SoundEvents.PLAYER_LEVELUP;
                case 3 -> SoundEvents.VILLAGER_NO;
                default -> SoundEvents.EXPERIENCE_ORB_PICKUP;
            };
            p.playNotifySound(sound, SoundSource.PLAYERS, 0.6f, kind == 1 ? 1.4f : 1f);
        }
    }

    private Iterable<ServerPlayer> audience(ServerPlayer player, QuestDef def) {
        return def.scope() == Enums.QuestScope.WORLD
                ? player.server.getPlayerList().getPlayers()
                : java.util.List.of(player);
    }

    private void changed(ServerPlayer player, QuestDef def) {
        dirty = true;
        if (def.scope() == Enums.QuestScope.WORLD) {
            player.server.getPlayerList().getPlayers().forEach(p -> journalDirty.add(p.getUUID()));
        } else {
            journalDirty.add(player.getUUID());
        }
    }

    /** Server tick: objective checks every 10 ticks, journals of changed players. */
    public void tick(MinecraftServer server) {
        this.server = server;
        if (server.getTickCount() % 10 == 0) checks.tick(server);
        if (journalDirty.isEmpty()) return;
        for (UUID u : journalDirty) {
            ServerPlayer p = server.getPlayerList().getPlayer(u);
            if (p != null) MceNetwork.send(p, QuestJournal.build(this, p));
        }
        journalDirty.clear();
    }

    public void sendJournal(ServerPlayer player) {
        server = player.server;
        journalDirty.add(player.getUUID());
    }

    // --- save ---

    public boolean takeDirty() {
        boolean d = dirty;
        dirty = false;
        return d;
    }

    public JsonObject save() {
        JsonObject root = new JsonObject();
        progress.forEach((owner, quests) -> {
            JsonObject o = new JsonObject();
            quests.forEach((id, p) -> {
                JsonObject q = p.toJson();
                q.addProperty("order", order.getOrDefault(owner, Map.of()).getOrDefault(id, 0L));
                o.add(id.toString(), q);
            });
            root.add(owner.toString(), o);
        });
        root.addProperty("counter", counter);
        return root;
    }

    public void load(JsonObject root) {
        clear();
        for (var e : root.entrySet()) {
            if (e.getKey().equals("counter")) {
                counter = e.getValue().getAsLong();
                continue;
            }
            UUID owner;
            try {
                owner = UUID.fromString(e.getKey());
            } catch (IllegalArgumentException ex) {
                continue;
            }
            for (var q : e.getValue().getAsJsonObject().entrySet()) {
                ResourceLocation id = ResourceLocation.tryParse(q.getKey());
                if (id == null) continue;
                JsonObject qo = q.getValue().getAsJsonObject();
                progress.computeIfAbsent(owner, k -> new LinkedHashMap<>()).put(id, QuestProgress.fromJson(qo));
                if (qo.has("order"))
                    order.computeIfAbsent(owner, k -> new HashMap<>())
                            .put(id, qo.get("order").getAsLong());
            }
        }
    }

    public void clear() {
        progress.clear();
        order.clear();
        journalDirty.clear();
        counter = 0;
    }

    void warnOnce(String code, String detail) {
        if (warned.add(code + "|" + detail)) LOGGER.warn("[{}] {}", code, detail);
    }
}
