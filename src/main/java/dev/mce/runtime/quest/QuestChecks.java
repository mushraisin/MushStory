package dev.mce.runtime.quest;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.IdOrTag;
import dev.mce.data.model.QuestDef;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.story.Inventories;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/** Objective checks: polled ones (collect, reach, flag, failIf) and event ones (talk, kill, custom). */
final class QuestChecks {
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
            for (var e : active(p.getUUID())) {
                quests.def(e.getKey()).ifPresent(def -> checkNow(p, e.getKey(), def, e.getValue()));
            }
        }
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
                case QuestDef.Kill k when gone(BuiltInRegistries.ENTITY_TYPE, k.entity()) ->
                    quests.completeObjective(p, id, def, oid);
                case QuestDef.Collect c -> {
                    int have = Inventories.count(p, c.item());
                    quests.count(p, id, def, oid, Math.min(have, c.count()));
                    if (have >= c.count()) {
                        if (c.consume()) Inventories.take(p, c.item(), c.count());
                        quests.completeObjective(p, id, def, oid);
                    }
                }
                case QuestDef.Reach r -> {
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
                default -> {}
            }
            if (progress.status != QuestProgress.Status.ACTIVE) return;
        }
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

    void onDialogueCompleted(ServerPlayer p, ResourceLocation dialogue) {
        DialogueDef d = quests.registry().dialogues().get(dialogue);
        each(
                p,
                (def, o) -> o instanceof QuestDef.Talk t
                        && (t.dialogue().isPresent()
                                ? t.dialogue().get().equals(dialogue)
                                : d != null && d.participants().contains(t.npc())),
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
