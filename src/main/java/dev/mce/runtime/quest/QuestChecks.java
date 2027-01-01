package dev.mce.runtime.quest;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Handing;
import dev.mce.data.model.IdOrTag;
import dev.mce.data.model.Party;
import dev.mce.data.model.QuestDef;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Inventories;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/** Objective checks: polled ones (collect, reach, flag, failIf) and event ones (talk, kill, custom). */
final class QuestChecks {
    /** What was handed over, and whether it was all that was asked for. */
    record Handed(ResourceLocation item, boolean all) {}

    private final QuestService quests;

    QuestChecks(QuestService quests) {
        this.quests = quests;
    }

    /** Active quests that concern this player: their own and the world's. */
    private List<Map.Entry<ResourceLocation, QuestProgress>> active(UUID player) {
        List<Map.Entry<ResourceLocation, QuestProgress>> out = new ArrayList<>();
        for (UUID owner : new UUID[] {player, QuestService.WORLD}) {
            Map<ResourceLocation, QuestProgress> m = quests.progress.get(owner);
            if (m == null) continue;
            for (var e : m.entrySet()) {
                if (e.getValue().status == QuestProgress.Status.ACTIVE) out.add(Map.entry(e.getKey(), e.getValue()));
            }
        }
        return out;
    }

    void tick(MinecraftServer server) {
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isSpectator()) continue;
            look(p);
        }
    }

    void look(ServerPlayer p) {
        for (var e : active(p.getUUID()))
            quests.def(e.getKey()).ifPresent(def -> checkNow(p, e.getKey(), def, e.getValue()));
    }

    void checkNow(ServerPlayer p, ResourceLocation id, QuestDef def, QuestProgress progress) {
        if (progress.status != QuestProgress.Status.ACTIVE) return;
        if (quests.failIf(p, def)) {
            quests.fail(p, id);
            return;
        }
        for (QuestDef.Objective o : QuestLogic.open(def, progress)) {
            String oid = o.info().id();
            switch (o) {
                case QuestDef.Collect c when gone(BuiltInRegistries.ITEM, c.item()) ->
                    quests.completeObjective(p, id, def, oid);
                case QuestDef.Give g when gone(BuiltInRegistries.ITEM, g.item()) ->
                    quests.completeObjective(p, id, def, oid);
                case QuestDef.Kill k when gone(BuiltInRegistries.ENTITY_TYPE, k.entity()) ->
                    quests.completeObjective(p, id, def, oid);
                case QuestDef.Collect c -> {
                    int have = Inventories.count(p, c.item());
                    quests.count(p, id, def, oid, Math.min(most(p, def, c, have), c.count()));
                    if (have >= c.count()) {
                        if (c.consume()) Inventories.take(p, c.item(), c.count());
                        quests.completeObjective(p, id, def, oid);
                    }
                }
                case QuestDef.Reach r -> {
                    if (MceServices.get().scenes().watching(p.getUUID()).isPresent()) continue; // the scene put them there
                    Optional<Vec3> target = reachTarget(p, r, progress);
                    if (target.isPresent() && p.position().distanceToSqr(target.get()) <= r.radius() * r.radius()) {
                        quests.completeObjective(p, id, def, oid);
                    }
                }
                case QuestDef.FlagObjective f -> {
                    if (Evaluator.eval(f.when(), MceServices.get().npcs().context(p)) instanceof Value.Bool(boolean b)
                            && b) {
                        quests.completeObjective(p, id, def, oid);
                    }
                }
                case QuestDef.Think t -> {
                    if (progress.count(oid) == 0) {
                        if (so(p, t.when(), true)) quests.comes(p, id, def, t);
                    } else if (so(p, t.until(), false)) quests.completeObjective(p, id, def, oid);
                }
                default -> {}
            }
            if (progress.status != QuestProgress.Status.ACTIVE) return;
        }
    }

    /** Those that are there from the beginning. */
    void thoughts(ServerPlayer p, QuestDef def, QuestProgress progress, java.util.function.Consumer<QuestDef.Think> then) {
        for (QuestDef.Objective o : def.objectives())
            if (o instanceof QuestDef.Think t && !progress.done(t.info().id()) && so(p, t.when(), true)) then.accept(t);
    }

    private static boolean so(ServerPlayer p, Optional<dev.mce.data.expr.Expr> when, boolean without) {
        if (when.isEmpty()) return without;
        return Evaluator.eval(when.get(), MceServices.get().npcs().context(p)) instanceof Value.Bool(boolean b) && b;
    }

    /** A quest of the world shows what the one with the most of it has, not each player in turn. */
    private int most(ServerPlayer p, QuestDef def, QuestDef.Collect c, int have) {
        if (def.scope() != Enums.QuestScope.WORLD) return have;
        return p.server.getPlayerList().getPlayers().stream()
                .mapToInt(o -> Inventories.count(o, c.item()))
                .max()
                .orElse(have);
    }

    /** World point of a reach objective: anchor space, or relative to where the quest started. */
    static Optional<Vec3> reachTarget(ServerPlayer p, QuestDef.Reach r, QuestProgress progress) {
        if (r.anchor().isEmpty())
            return Optional.of(new Vec3(progress.ox, progress.oy, progress.oz)
                    .add(r.pos().x(), r.pos().y(), r.pos().z()));
        return AnchorStore.get(p.server)
                .find(r.anchor().get())
                .filter(a -> a.dimension().equals(p.level().dimension()))
                .map(a -> {
                    var w = a.frame().toWorld(r.pos());
                    return new Vec3(w.x(), w.y(), w.z());
                });
    }

    // --- handing over (D211) ---

    /** What this character waits for from the player: ids and #tags. */
    List<String> wants(ServerPlayer p, ResourceLocation npc) {
        List<String> out = new ArrayList<>();
        for (var e : active(p.getUUID()))
            quests.def(e.getKey()).ifPresent(def -> QuestLogic.open(def, e.getValue()).forEach(o -> {
                if (o instanceof QuestDef.Give g && g.npc().equals(npc))
                    out.add((g.item().tag() ? "#" : "") + g.item().id());
            }));
        return out;
    }

    /** All that is waited for from this player, by anybody; the marks over the characters follow it. */
    Set<String> wants(ServerPlayer p) {
        Set<String> out = new HashSet<>();
        for (var e : active(p.getUUID()))
            quests.def(e.getKey()).ifPresent(def -> QuestLogic.open(def, e.getValue()).forEach(o -> {
                if (o instanceof QuestDef.Give g) out.add(g.npc() + " " + g.item());
            }));
        return out;
    }

    /** The player holds something out to a character; nothing when no quest waits for it from them. */
    Optional<Handed> give(ServerPlayer p, ResourceLocation npc, ItemStack held) {
        for (var e : active(p.getUUID())) {
            QuestDef def = quests.def(e.getKey()).orElse(null);
            if (def == null) continue;
            for (QuestDef.Objective o : QuestLogic.open(def, e.getValue())) {
                if (!(o instanceof QuestDef.Give g) || !g.npc().equals(npc) || !Handing.is(g.item(), held)) continue;
                ResourceLocation what = BuiltInRegistries.ITEM.getKey(held.getItem());
                int before = e.getValue().count(o.info().id());
                int now = Math.min(g.count() - before, Inventories.count(p, g.item()));
                if (now <= 0) continue;
                Inventories.take(p, g.item(), now);
                quests.count(p, e.getKey(), def, o.info().id(), before + now);
                boolean all = before + now >= g.count();
                if (all) quests.completeObjective(p, e.getKey(), def, o.info().id());
                return Optional.of(new Handed(what, all));
            }
        }
        return Optional.empty();
    }

    // --- events ---

    private void each(ServerPlayer p, BiPredicate<QuestDef, QuestDef.Objective> matches, boolean counted) {
        for (var e : active(p.getUUID())) {
            Optional<QuestDef> def = quests.def(e.getKey());
            if (def.isEmpty()) continue;
            for (QuestDef.Objective o : QuestLogic.open(def.get(), e.getValue())) {
                if (!matches.test(def.get(), o)) continue;
                if (counted) {
                    int n = e.getValue().count(o.info().id()) + 1;
                    quests.count(p, e.getKey(), def.get(), o.info().id(), n);
                    if (n < QuestLogic.needed(o)) continue;
                }
                quests.completeObjective(p, e.getKey(), def.get(), o.info().id());
            }
        }
    }

    /** A goal "talk to somebody" that comes up in the middle of a talk is not done by the end of that same talk. */
    private final Map<String, Set<String>> talks = new HashMap<>();

    void onDialogueStarted(ServerPlayer p, ResourceLocation dialogue) {
        Set<String> open = new HashSet<>();
        for (var e : active(p.getUUID()))
            quests.def(e.getKey())
                    .ifPresent(def -> QuestLogic.open(def, e.getValue()).forEach(o -> open.add(o.info().text())));
        talks.put(p.getUUID() + " " + dialogue, open);
    }

    void onDialogueCompleted(ServerPlayer p, ResourceLocation dialogue) {
        DialogueDef d = quests.registry().dialogues().get(dialogue);
        Set<String> before = talks.remove(p.getUUID() + " " + dialogue);
        each(
                p,
                (def, o) -> o instanceof QuestDef.Talk t
                        && (t.dialogue().isPresent()
                                ? t.dialogue().get().equals(dialogue)
                                : d != null
                                        && Party.around(d).contains(t.npc())
                                        && (before == null || before.contains(o.info().text()))),
                false);
    }

    /** Its mod is not there any more: a story must not wait for ever for what nobody can have (D202). */
    private static boolean gone(net.minecraft.core.Registry<?> all, dev.mce.data.model.IdOrTag what) {
        return !what.tag() && !all.containsKey(what.id());
    }

    void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer p)) return;
        Entity dead = event.getEntity();
        each(p, (def, o) -> o instanceof QuestDef.Kill k && matches(dead, k.entity()), true);
    }

    void event(ServerPlayer p, ResourceLocation id) {
        each(p, (def, o) -> o instanceof QuestDef.Custom c && c.event().equals(id), false);
    }

    private static boolean matches(Entity e, IdOrTag what) {
        if (what.tag()) return e.getType().is(TagKey.create(Registries.ENTITY_TYPE, what.id()));
        return BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).equals(what.id());
    }
}
