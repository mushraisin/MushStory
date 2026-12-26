package dev.mce.runtime.vote;

import dev.mce.data.model.Vote;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.random.RandomGenerator;

/** One vote (D204): who may speak, who has said what, how long there is. Knows no world and no network. */
public final class Ballot {
    /** The answer that has won is looked at for so long before it happens. */
    public static final int SHOWN = 32;

    private final Vote rules;
    private final UUID asked;
    private final Set<UUID> voters = new LinkedHashSet<>();
    /** In the order they were said; who thinks again comes last. */
    private final Map<UUID, Integer> voices = new LinkedHashMap<>();

    private int left, won = -1, shown;

    /** @param limit ticks from now on, or -1: time begins with the first voice */
    public Ballot(Vote rules, UUID asked, int limit) {
        this.rules = rules;
        this.asked = asked;
        this.left = limit;
    }

    /** Who is here now; the voice of somebody who left does not count. {@code true} when that changed something. */
    public boolean here(Set<UUID> now) {
        if (won >= 0 || voters.equals(now)) return false;
        voters.clear();
        voters.addAll(now);
        voices.keySet().retainAll(voters);
        return true;
    }

    public Set<UUID> voters() {
        return Set.copyOf(voters);
    }

    public Map<UUID, Integer> voices() {
        return new LinkedHashMap<>(voices);
    }

    /** They say it, or think again; {@code false} when it changes nothing. */
    public boolean say(UUID who, int answer) {
        if (won >= 0 || !voters.contains(who) || Integer.valueOf(answer).equals(voices.get(who))) return false;
        voices.remove(who);
        voices.put(who, answer);
        if (left < 0 || left > rules.time()) left = rules.time();
        return true;
    }

    /** Ticks left, or -1 while nobody hurries. */
    public int left() {
        return left;
    }

    /** The answer that has won, or -1. */
    public int won() {
        return won;
    }

    /** @return {@code true} at the moment it is decided */
    public boolean tick(RandomGenerator random) {
        if (won >= 0) {
            shown++;
            return false;
        }
        if (left > 0) left--;
        if (voices.isEmpty() || left != 0 && voices.size() < voters.size()) return false;
        won = most(random);
        return true;
    }

    /** It is decided and everybody has seen it. */
    public boolean over() {
        return won >= 0 && shown >= SHOWN;
    }

    private int most(RandomGenerator random) {
        Map<Integer, Integer> count = new LinkedHashMap<>();
        voices.values().forEach(a -> count.merge(a, 1, Integer::sum));
        int top = count.values().stream().mapToInt(n -> n).max().orElse(0);
        List<Integer> best =
                count.keySet().stream().filter(a -> count.get(a) == top).toList();
        if (rules.tie() == Vote.Tie.RANDOM) return best.get(random.nextInt(best.size()));
        Integer own = voices.get(asked);
        return rules.tie() == Vote.Tie.ASKED && own != null && best.contains(own) ? own : best.getFirst();
    }
}
