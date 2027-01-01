package dev.mce.runtime.quest;

import dev.mce.MceServices;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.Target;
import dev.mce.runtime.net.QuestPayloads;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.scene.AnchorStore;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** Builds the journal a player sees: their quests and the world's, newest first. */
final class QuestJournal {
    private static final double ACTOR_RANGE = 256;

    private QuestJournal() {}

    static QuestPayloads.Journal build(QuestService service, ServerPlayer player) {
        List<QuestPayloads.Quest> out = new ArrayList<>();
        for (UUID owner : new UUID[] {player.getUUID(), QuestService.WORLD}) {
            Map<net.minecraft.resources.ResourceLocation, QuestProgress> m = service.progress.get(owner);
            if (m == null) continue;
            m.forEach((id, p) -> {
                if (p.status == QuestProgress.Status.NOT_STARTED) return;
                Optional<QuestDef> def = service.def(id);
                if (def.isEmpty()) return;
                List<QuestPayloads.Objective> objectives = new ArrayList<>();
                for (QuestDef.Objective o : def.get().objectives()) {
                    boolean think = o instanceof QuestDef.Think;
                    // a quest that is over has closed all its thoughts
                    boolean done = p.done(o.info().id())
                            || think && p.status == QuestProgress.Status.COMPLETED && p.count(o.info().id()) > 0;
                    boolean open = QuestLogic.isOpen(def.get(), p, o.info().id());
                    if (think && !done && p.count(o.info().id()) == 0) continue;
                    if (!think && o.info().hidden() && !done
                            || !done && !open && def.get().sequential()) continue;
                    int need = QuestLogic.needed(o);
                    objectives.add(new QuestPayloads.Objective(
                            o.kind(),
                            o.info().text(),
                            done,
                            o.info().optional(),
                            done ? need : p.count(o.info().id()),
                            need,
                            o instanceof QuestDef.Think t && done ? t.answer() : Optional.empty()));
                }
                Optional<Vec3> marker = p.status == QuestProgress.Status.ACTIVE
                        ? QuestLogic.open(def.get(), p).stream()
                                .map(o -> marker(player, o, p))
                                .flatMap(Optional::stream)
                                .findFirst()
                        : Optional.empty();
                long order = service.order.getOrDefault(owner, Map.of()).getOrDefault(id, 0L);
                out.add(new QuestPayloads.Quest(
                        id.toString(),
                        def.get().title(),
                        def.get().description(),
                        p.status.ordinal(),
                        objectives,
                        marker,
                        order));
            });
        }
        out.sort(Comparator.comparingLong(QuestPayloads.Quest::order).reversed());
        return new QuestPayloads.Journal(out, MceServices.get().progress().plays(player.getUUID()).map(ProjectDef::tasks).orElse(ProjectDef.Tasks.SHORT));
    }

    /** Where an objective's marker points (reach objectives point at their target without one). */
    private static Optional<Vec3> marker(ServerPlayer player, QuestDef.Objective o, QuestProgress p) {
        if (o.info().marker().isEmpty()) {
            return o instanceof QuestDef.Reach r ? QuestChecks.reachTarget(player, r, p) : Optional.empty();
        }
        return switch (o.info().marker().get().target()) {
            case Target.Player me -> Optional.empty();
            case Target.Pos pos ->
                Optional.of(new Vec3(p.ox, p.oy, p.oz)
                        .add(pos.pos().x(), pos.pos().y(), pos.pos().z()));
            case Target.Anchor a ->
                AnchorStore.get(player.server)
                        .find(a.name())
                        .filter(an -> an.dimension().equals(player.level().dimension()))
                        .map(an -> new Vec3(an.x(), an.y() + 1, an.z()));
            case Target.Actor a ->
                player
                        .serverLevel()
                        .getEntitiesOfClass(
                                NpcEntity.class,
                                player.getBoundingBox().inflate(ACTOR_RANGE),
                                n -> n.npcId()
                                        .filter(id -> id.getPath().equals(a.name()))
                                        .isPresent())
                        .stream()
                        .min(Comparator.comparingDouble(n -> n.distanceToSqr(player)))
                        .map(n -> n.position().add(0, n.getBbHeight() + 0.5, 0));
        };
    }
}
