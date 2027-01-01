package dev.mce.runtime.dialogue;

import dev.mce.data.model.Cue;
import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.IdOrTag;
import dev.mce.runtime.story.Inventories;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Things that go from hand to hand in a talk (D147, D220). */
final class ActGifts {
    /** Ticks until the hands meet. */
    static final int HANDS = 9;

    private record Later(ActBody who, int[] left, Runnable what) {}

    private final Acting talk;
    private final List<Later> later = new ArrayList<>();

    ActGifts(Acting talk) {
        this.talk = talk;
    }

    private static ResourceLocation move(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", name);
    }

    private static ResourceLocation id(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem());
    }

    /** The character of that name, or null for the player and for whoever is not near. */
    private ActBody other(Cue c) {
        return c.to()
                .filter(n -> !n.equals(Cue.PLAYER))
                .map(ResourceLocation::tryParse)
                .map(talk::body)
                .orElse(null);
    }

    private static boolean player(Cue c) {
        return c.to().orElse(Cue.PLAYER).equals(Cue.PLAYER);
    }

    // --- the player does it ---

    void mine(ServerPlayer p, Cue c) {
        if (c.act() == Cue.Act.TAKE) {
            ActBody b = other(c);
            if (b == null) return;
            ItemStack s = c.item().isPresent() ? ActBody.stack(c.item()) : b.npc.getMainHandItem();
            if (!s.isEmpty()) Inventories.hand(p, s.copyWithCount(1));
            b.keep(ItemStack.EMPTY);
        } else if (c.act() == Cue.Act.GIVE) {
            c.item().ifPresent(i -> Inventories.give(p, i, 1, true));
            hands(c, ActBody.stack(c.item()));
        }
    }

    // --- a character does it ---

    void give(ActBody b, Cue c) {
        if (c.item().isPresent()) b.hold(c.item());
        ItemStack what = b.npc.getMainHandItem().copyWithCount(1);
        b.move(move("give"), Mood.NEUTRAL);
        later(b, () -> {
            b.keep(ItemStack.EMPTY);
            hands(c, what);
        });
    }

    void take(ActBody b, Cue c) {
        b.move(move("take"), Mood.NEUTRAL);
        later(b, () -> taken(b, c));
    }

    /** The movement goes on a little after the hands have met. */
    private void later(ActBody b, Runnable what) {
        later.add(new Later(b, new int[] {HANDS}, what));
        later.add(new Later(b, new int[] {HANDS * 2}, () -> {}));
    }

    boolean busy(ActBody b) {
        return later.stream().anyMatch(l -> l.who == b);
    }

    /** What nobody has cannot be taken. */
    private void taken(ActBody b, Cue c) {
        ItemStack s = ActBody.stack(c.item());
        if (player(c)) {
            ServerPlayer p = talk.player().orElse(null);
            if (p == null || s.isEmpty()) return;
            IdOrTag what = new IdOrTag(c.item().get(), false);
            if (Inventories.count(p, what) == 0) return;
            Inventories.take(p, what, 1);
        } else {
            ActBody from = other(c);
            if (from == null) return;
            if (s.isEmpty()) s = from.npc.getMainHandItem().copyWithCount(1);
            from.keep(ItemStack.EMPTY);
        }
        b.keep(s);
    }

    /** It is in the hands of the other one now. */
    private void hands(Cue c, ItemStack s) {
        if (player(c)) {
            if (!s.isEmpty()) talk.player().ifPresent(p -> Inventories.hand(p, s));
            return;
        }
        ActBody b = other(c);
        if (b != null) b.keep(s);
    }

    // --- time ---

    void tick() {
        for (int i = 0; i < later.size(); i++)
            if (--later.get(i).left[0] <= 0) later.remove(i--).what.run();
    }

    void end() {
        List<Later> rest = List.copyOf(later);
        later.clear();
        rest.forEach(l -> l.what.run());
    }
}
