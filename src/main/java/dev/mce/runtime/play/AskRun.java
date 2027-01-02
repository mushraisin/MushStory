package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.Handing;
import dev.mce.data.model.Together;
import dev.mce.runtime.bag.Belongings;
import dev.mce.runtime.story.Actions;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Somebody asks for something and answers by what the player gives (D117). */
final class AskRun extends HandRun<Handing.Ask> {
    private static final int PASSES = 18, PARTS = 36, LOOKS = 34, SHAKES = 30;

    private final Set<Integer> got = new HashSet<>();
    private ItemStack given = ItemStack.EMPTY;
    /** Which of the wants it is, -1 for something else. */
    private int which = -1;

    AskRun(Handing.Ask what) {
        super(what);
    }

    @Override
    protected boolean again(Handing.Ask now) {
        return now.equals(what);
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        super.tell(p, o, first);
        o.addProperty(
                "given",
                given.isEmpty()
                        ? ""
                        : BuiltInRegistries.ITEM.getKey(given.getItem()).toString());
        o.addProperty("mood", mood().id);
        JsonArray done = new JsonArray();
        got.forEach(done::add);
        o.add("got", done);
        return true;
    }

    private Mood mood() {
        return which >= 0 ? what.wants().get(which).mood() : what.takes() ? Mood.NEUTRAL : Mood.TIRED;
    }

    private boolean takes() {
        return which >= 0 || what.takes();
    }

    private boolean keeps() {
        return which >= 0 && what.wants().get(which).keep();
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        if (!find(p, what.npc())) return true;
        age++;
        switch (phase) {
            case "waits" -> {
                if (lead != null || !stands(p)) return true;
                if (!npc.getMainHandItem().isEmpty()) holds(ItemStack.EMPTY);
                plays("offer_hand");
                if (tired(what.seconds())) return refuses();
            }
            case "gives" -> {
                if (age == PASSES && !keeps())
                    Belongings.take(
                            p, given, which >= 0 ? what.wants().get(which).count() : 1);
                if (age < PARTS) return true;
                holds(given.copyWithCount(1));
                plays("look_hands");
                phase("looks");
            }
            case "looks" -> {
                if (age == LOOKS / 2) plays(gesture(mood()));
                if (age < LOOKS) return true;
                if (keeps()) {
                    hands(p, Together.GIVE, given);
                    phase("back");
                    return true;
                }
                return answers(p);
            }
            case "back" -> {
                return age < PARTS || answers(p);
            }
            case "no" -> {
                if (age < SHAKES) return true;
                phase("waits");
            }
            default -> {
                return refuses();
            }
        }
        return true;
    }

    private boolean refuses() {
        outcome = what.refused();
        return false;
    }

    private static String gesture(Mood m) {
        return switch (m) {
            case SAD, TEARFUL, CRYING -> "cry";
            case ANGRY -> "angry";
            case AFRAID, NERVOUS, HORRIFIED -> "shiver";
            case SURPRISED -> "surprised";
            case SLY, ASKING -> "think";
            case LIVELY -> "cheer";
            case TIRED, EXHAUSTED -> "shake_head";
            default -> "nod";
        };
    }

    /** @return false when they do not ask for more */
    private boolean answers(ServerPlayer p) {
        if (which < 0) {
            Actions.run(p, what.other(), where);
        } else {
            got.add(which);
            Actions.run(p, what.wants().get(which).actions(), where);
        }
        boolean more = what.all() && got.size() < what.wants().size();
        given = ItemStack.EMPTY;
        which = -1;
        if (more) {
            free();
            phase("waits");
        } else outcome = what.then();
        return more;
    }

    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (!phase.equals("waits") || lead != null || !near(p) || npc.pair().isPresent()) return;
        if (o.has("refuse")) {
            phase("refused");
            return;
        }
        if (!o.has("give")) return;
        List<ItemStack> all = Belongings.of(p);
        int n = o.get("give").getAsInt();
        if (n < 0 || n >= all.size()) return;
        ItemStack s = all.get(n);
        if (!BuiltInRegistries.ITEM
                .getKey(s.getItem())
                .toString()
                .equals(o.get("item").getAsString())) return;
        int w = what.of(s, got);
        if (w >= 0 && s.getCount() < what.wants().get(w).count()) return;
        which = w;
        if (!takes()) {
            plays("shake_head");
            phase("no");
            Actions.run(p, what.other(), where);
            return;
        }
        if (hands(p, Together.TAKE, s)) {
            given = s.copy();
            phase("gives");
        }
    }

    @Override
    protected void save(JsonObject o) {
        JsonArray done = new JsonArray();
        got.forEach(done::add);
        o.add("got", done);
    }

    @Override
    protected void load(JsonObject o) {
        if (o.has("got")) o.getAsJsonArray("got").forEach(i -> got.add(i.getAsInt()));
    }
}
