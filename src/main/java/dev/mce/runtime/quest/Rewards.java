package dev.mce.runtime.quest;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.QuestDef;
import dev.mce.runtime.story.Inventories;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Quest rewards: items, experience, variable sets. */
final class Rewards {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Quest");

    private Rewards() {}

    static void give(ServerPlayer player, List<QuestDef.Reward> rewards, String quest) {
        for (QuestDef.Reward r : rewards) {
            switch (r) {
                case QuestDef.ItemReward i -> {
                    if (!Inventories.give(player, i.item(), i.count(), false)) {
                        LOGGER.warn("Unknown reward item {} in {}", i.item(), quest);
                    }
                }
                case QuestDef.XpReward x -> player.giveExperiencePoints(x.xp());
                case QuestDef.SetReward s ->
                    MceServices.get()
                            .variables()
                            .set(
                                    s.var(),
                                    player.getUUID(),
                                    Evaluator.eval(
                                            s.value(), MceServices.get().npcs().context(player)));
            }
        }
    }
}
