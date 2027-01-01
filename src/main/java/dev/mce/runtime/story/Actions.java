package dev.mce.runtime.story;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Action;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs inline actions (quest onComplete/onFail, triggers) for one player. */
public final class Actions {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Actions");

    private Actions() {}

    public static void run(ServerPlayer player, List<Action> actions, String where) {
        MceServices s = MceServices.get();
        PlayerContext ctx = s.npcs().context(player);
        for (Action a : actions) {
            switch (a) {
                case Action.SetVar v ->
                    s.variables().apply(v.var(), player.getUUID(), v.op(), Evaluator.eval(v.value(), ctx));
                case Action.Give g -> {
                    if (!Inventories.give(player, g.item(), g.count(), g.take())) {
                        LOGGER.warn("Unknown item {} in {}", g.item(), where);
                    }
                }
                case Action.Quest q -> s.quests().apply(player, q.quest(), q.action(), q.objective());
                case Action.PlayScene p -> {
                    // one after the other
                    if (s.scenes().watching(player.getUUID()).isPresent()) s.progress().after(player, List.of(a), where);
                    else s.scenes().start(p.scene(), player, List.of(player));
                }
                case Action.OpenDialogue d -> s.dialogues().startOrQueue(player, d.dialogue());
                case Action.Reveal r -> s.npcs().acquaintances().reveal(player.getUUID(), r.npc());
                case Action.Pair t -> s.npcs().pairs().start(player, t);
                case Action.Teleport t -> {
                    if (!Travel.go(player, t.pos(), t.rot(), t.anchor()))
                        LOGGER.warn(
                                "Teleport to unset anchor {} in {}", t.anchor().orElse(""), where);
                }
                case Action.Kit k -> KitActions.run(player, k, where);
                case Action.Message m ->
                    dev.mce.runtime.net.MceNetwork.send(
                            player,
                            new dev.mce.runtime.net.QuestPayloads.Notify(4, m.text(), java.util.Optional.empty()));
            }
        }
    }
}
