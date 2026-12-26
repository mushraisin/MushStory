package dev.mce.client.play;

import dev.mce.data.model.Bag;
import dev.mce.runtime.bag.Carried;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.entity.player.Player;

/** Where the slots at hand stand from left to right: only those the player has (D154), on a rail or in a case (D155). */
final class BeltRow {
    /** The first two are longer, for what is carried in both hands. */
    static final int LONG = Carried.LONG;
    /** A thing lies so far under the upper edge of the case. */
    static final int THING = 13;

    /** The upper edge of the rail is so far from the lower edge of the screen. */
    static final int HIGH = 38;

    private static final int STEP = 21, GAP = 8;
    /** The case: middles of the niches from its middle, the distance of the small ones; see make_case.py. */
    private static final int OTHER = -76, FIRST = -51, SECOND = -26, SMALL = 27, NEXT = 25, BODY = 20, BOX = 26, LAST = 18;

    /**
     * @param slot -1: the left hand
     * @param x from {@link #from}; the thing is two dots further
     * @param boxed it is one of the belt, in a box of its own
     */
    record Place(int slot, int x, Bag.Loop loop, boolean boxed) {}

    final boolean rail;
    final List<Place> all = new ArrayList<>();
    final Place hand;
    /** How far it goes to the left and to the right of what the places are counted from. */
    final int side, end;
    /** Small niches in the case, where the case ends, and places in the box beside it. */
    int small, body, boxed;

    /**
     * @param wanted pockets on a rail instead of the case
     * @param screen how wide it is: many niches do not fit on a narrow one, then there is a rail
     */
    static BeltRow of(Player p, boolean wanted, int screen) {
        BeltRow out = new BeltRow(p, wanted);
        return wanted || out.wide() + 80 <= screen ? out : new BeltRow(p, true);
    }

    private BeltRow(Player p, boolean rail) {
        this.rail = rail;
        Carried c = Carried.of(p);
        var of = p.getInventory();
        if (!rail) small = c.small();
        body = BODY + small * NEXT;
        hand = new Place(-1, rail ? -33 : OTHER - 10, null, false);
        int x = 0;
        Bag.Loop was = Bag.Loop.PLAIN;
        for (int i = 0; i < Carried.HAND; i++) {
            boolean own = !rail && i < LONG + small;
            if (!own && !c.there(of, i) && of.selected != i) continue;
            Bag.Loop k = c.open(i) ? c.loop(i) : Bag.Loop.PLAIN;
            if (rail) {
                if (i == LONG || was == Bag.Loop.PLAIN && k != was) x += GAP;
                all.add(new Place(i, x, k, false));
                x += STEP;
            } else if (i < LONG) all.add(new Place(i, (i == 0 ? FIRST : SECOND) - 10, k, false));
            else if (own) all.add(new Place(i, SMALL + (i - LONG) * NEXT - 10, k, false));
            else all.add(new Place(i, body + BOX + boxed++ * NEXT - 10, k, true));
            was = k;
        }
        side = rail ? 0 : CaseLook.SIDE;
        end = rail ? x - 1 : boxed > 0 ? body + BOX + (boxed - 1) * NEXT + LAST : body;
    }

    int wide() {
        return side + end;
    }

    /** What the places are counted from: the left end of the rail, or the middle of the case. */
    int from(int screen) {
        return screen / 2 - wide() / 2 + side;
    }

    int high() {
        return rail ? HIGH : CaseLook.HIGH;
    }

    /** The upper edge of the things. */
    int top(int height) {
        return height - high() + (rail ? 7 : THING);
    }
}
