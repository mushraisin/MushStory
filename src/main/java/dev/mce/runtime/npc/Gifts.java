package dev.mce.runtime.npc;

import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Action;
import dev.mce.data.model.Camp;
import dev.mce.data.model.Handing;
import dev.mce.data.model.IdOrTag;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.Often;
import dev.mce.data.model.React;
import dev.mce.data.model.React.On;
import dev.mce.data.model.Together;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** What deeds of the player do to the feelings of a character: presents, help, blows (D176). */
final class Gifts {
    private Gifts() {}

    private static String key(ResourceLocation id, React r) {
        String item = r.item().map(i -> (i.tag() ? "#" : "") + i.id()).orElse("");
        return id + "|" + r.to().id + "|" + item;
    }

    private static boolean open(ServerPlayer p, ResourceLocation id, React r) {
        return MceServices.get().progress().once().open(p, key(id, r), r.usual())
                && (r.require().isEmpty()
                        || Evaluator.test(
                                r.require().get(), MceServices.get().npcs().context(p)));
    }

    /** What this character would take from the player now; what a quest needs begins with "!". */
    static List<String> wanted(ServerPlayer p, ResourceLocation id, NpcDef d) {
        List<String> out = new ArrayList<>();
        MceServices.get().quests().wants(p, id).forEach(i -> out.add("!" + i));
        out.addAll(presents(p, id, d));
        out.addAll(MceServices.get().progress().folks().presents(p, id));
        return out;
    }

    private static List<String> presents(ServerPlayer p, ResourceLocation id, NpcDef d) {
        return d.reacts().stream()
                .filter(r -> r.to() == On.GIFT && r.item().isPresent() && open(p, id, r))
                .map(r -> r.item().get())
                .map(i -> (i.tag() ? "#" : "") + i.id())
                .toList();
    }

    /** What it does after a thing was held out to it. */
    enum Taken {
        NO,
        SOME,
        ALL
    }

    /** A quest waits for this from the player: it goes from hand to hand, not out of the bag from afar (D211). */
    static Taken quest(NpcEntity npc, ServerPlayer p) {
        ItemStack held = p.getMainHandItem();
        ResourceLocation id = npc.npcId().orElse(null);
        if (id == null || held.isEmpty() || p.isSecondaryUseActive()) return Taken.NO;
        Taken[] out = {Taken.NO};
        MceServices.get().quests().give(p, id, held, (what, all) -> {
            out[0] = all ? Taken.ALL : Taken.SOME;
            // the things are gone from the bag already, the hands only show it
            MceServices.get()
                    .npcs()
                    .pairs()
                    .start(p, new Action.Pair(Optional.of(id), Together.TAKE, Optional.of(what), 0, true));
        });
        return out[0];
    }

    /** The player gives what they hold; false when it is no present for this character. */
    static boolean given(NpcEntity npc, NpcDef d, ServerPlayer p) {
        ItemStack held = p.getMainHandItem();
        ResourceLocation id = npc.npcId().orElse(null);
        if (id == null || held.isEmpty() || p.isSecondaryUseActive()) return false;
        var folk = MceServices.get().progress().folks();
        for (int i = 0; i < d.reacts().size(); i++) {
            React r = d.reacts().get(i);
            Optional<IdOrTag> item = r.item();
            if (r.to() != On.GIFT || item.isEmpty() || !Handing.is(item.get(), held) || !open(p, id, r)) continue;
            MceServices.get().progress().once().take(p, key(id, r), r.usual());
            folk.seen(p, On.GIFT, npc, held);
            over(id, p, held);
            npc.reacts.given(i, p);
            MceServices.get().npcs().sendTable(p); // it is not asked for any more today
            return true;
        }
        if (!folk.present(p, id, held)) return false;
        folk.seen(p, On.GIFT, npc, held);
        over(id, p, held);
        MceServices.get().npcs().sendTable(p);
        return true;
    }

    /** The hands of both show it; when there is no room for that, the thing only changes its owner. */
    private static void over(ResourceLocation id, ServerPlayer p, ItemStack held) {
        ResourceLocation what = BuiltInRegistries.ITEM.getKey(held.getItem());
        var pair = new Action.Pair(Optional.of(id), Together.TAKE, Optional.of(what), 1, true);
        if (!MceServices.get().npcs().pairs().start(p, pair)) held.shrink(1);
    }

    /** The feelings change as the author has said; presents were counted when they were given. */
    static void felt(ServerPlayer p, ResourceLocation id, React r) {
        if (r.bond() == 0) return;
        var progress = MceServices.get().progress();
        Often often = r.to() == On.GIFT ? Often.ALWAYS : r.usual();
        if (progress.once().take(p, key(id, r), often))
            progress.own(p, new Camp.Bond(id, r.bond(), Optional.empty(), false, Optional.empty()), id.toString());
    }
}
