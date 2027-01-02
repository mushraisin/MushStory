package dev.mce.runtime.story;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.Action;
import dev.mce.data.model.Enums;
import dev.mce.data.model.StepDone;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/** Steps of a script that wait for the player (D215): what is begun tells by itself when it is over. */
public final class Steps {
    /** Where the kinds of play keep what comes after a good end. */
    private static final List<String> ENDS = List.of("then", "won", "solved");

    /** What each player still has to do in a step; a lost one is marked. */
    private static final Map<UUID, Map<String, Set<Integer>>> LEFT = new HashMap<>();

    /** What the player gets through; anything else goes on by itself or has an end only sometimes. */
    public static final Set<String> KINDS = Set.of(
            "quest", "move", "skip", "ride", "corridor", "duel", "boss", "chase", "summon", "defend", "board", "inquiry", "beams", "lock", "melody",
            "rune", "shadow", "unearth", "scatter", "dream", "disaster", "ask", "call", "errand", "chat", "credits", "previously", "mover", "build", "land_wave", "rift", "weightless", "ray", "dome", "gun", "effort", "haunt", "loose");

    private static final int LOST = -1;

    private Steps() {}

    /** The field with what comes after it, null when it never ends by itself. */
    public static String end(Action a) {
        if (!KINDS.contains(a.type()) || a instanceof Action.Move m && m.to().isEmpty()) return null;
        if (a instanceof dev.mce.data.model.Mover m && (m.whole() || !m.on())) return null; // it is only put there, or stopped
        for (String name : ENDS) if (with(a, name, new StepDone("?", false)) != null) return name;
        return null;
    }

    private static Action with(Action a, String field, Action more) {
        var o = Action.CODEC.encodeStart(JsonOps.INSTANCE, a).result().orElse(null);
        if (!(o instanceof JsonObject json)) return null;
        JsonObject copy = json.deepCopy();
        JsonArray all = copy.get(field) instanceof JsonArray had ? had : new JsonArray();
        all.add(Action.CODEC.encodeStart(JsonOps.INSTANCE, more).getOrThrow());
        copy.add(field, all);
        return Action.CODEC.parse(JsonOps.INSTANCE, copy).result().orElse(null);
    }

    /** The same actions, but each that has an end tells of it. */
    public static List<Action> begin(UUID who, String step, List<Action> all) {
        List<Action> out = new ArrayList<>();
        Set<Integer> left = new HashSet<>();
        for (int i = 0; i < all.size(); i++) {
            Action a = all.get(i);
            if (quest(a) != null) left.add(i);
            String end = end(a);
            if (end != null) {
                left.add(i);
                a = with(a, end, new StepDone(step + "#" + i, false));
                Action sad = with(a, "lost", new StepDone(step + "#" + i, true));
                if (sad != null) a = sad;
            }
            out.add(a);
        }
        LEFT.computeIfAbsent(who, k -> new HashMap<>()).put(step, left);
        return out;
    }

    static void done(ServerPlayer p, StepDone d) {
        int cut = d.step().lastIndexOf('#');
        Set<Integer> left = LEFT.getOrDefault(p.getUUID(), Map.of()).get(d.step().substring(0, Math.max(0, cut)));
        if (left == null) return;
        if (d.lost()) left.add(LOST);
        else left.remove(Integer.parseInt(d.step().substring(cut + 1)));
    }

    /** The quest that is begun by it, or null. */
    private static ResourceLocation quest(Action a) {
        return a instanceof Action.Quest q && q.action() == Enums.QuestOp.START ? q.quest() : null;
    }

    /** All of it is done; the state of a quest is looked at, it may have been done before. */
    public static boolean over(UUID who, String step, List<Action> all) {
        Set<Integer> left = LEFT.getOrDefault(who, Map.of()).get(step);
        if (left != null)
            left.removeIf(i -> i >= 0
                    && quest(all.get(i)) != null
                    && !MceServices.get().quests().state(who, quest(all.get(i))).equals("active"));
        return left == null || left.isEmpty();
    }

    /** The player has lost: it begins anew. */
    public static boolean lost(UUID who, String step) {
        Set<Integer> left = LEFT.getOrDefault(who, Map.of()).get(step);
        return left != null && left.contains(LOST);
    }
}
