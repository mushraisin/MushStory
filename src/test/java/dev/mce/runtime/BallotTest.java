package dev.mce.runtime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.model.Vote;
import dev.mce.runtime.vote.Ballot;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class BallotTest {
    private static final List<UUID> P =
            Stream.of("a", "b", "c", "d").map(s -> UUID.nameUUIDFromBytes(s.getBytes())).toList();

    private static Ballot of(Vote.Tie tie, int limit) {
        Ballot b = new Ballot(new Vote(40, tie, 48), P.get(0), limit);
        b.here(Set.copyOf(P));
        return b;
    }

    private static int run(Ballot b) {
        int n = 0;
        while (!b.tick(new Random(1)) && n < 1000) n++;
        return n;
    }

    @Test
    void theMajorityWinsAsSoonAsAllHaveSpoken() {
        Ballot b = of(Vote.Tie.FIRST, -1);
        assertFalse(b.tick(new Random(1)));
        assertEquals(-1, b.left(), "nobody hurries before the first voice");
        b.say(P.get(0), 0);
        b.say(P.get(1), 1);
        b.say(P.get(2), 0);
        assertFalse(b.tick(new Random(1)));
        assertTrue(b.say(P.get(3), 1));
        assertTrue(b.say(P.get(0), 1), "thinks again");
        assertTrue(b.tick(new Random(1)));
        assertEquals(1, b.won());
        assertFalse(b.say(P.get(0), 0), "it is decided");
        assertFalse(b.over());
        for (int i = 0; i < Ballot.SHOWN; i++) b.tick(new Random(1));
        assertTrue(b.over());
    }

    @Test
    void timeDecidesWithTheVoicesThereAre() {
        Ballot b = of(Vote.Tie.RANDOM, -1);
        b.say(P.get(2), 2);
        assertEquals(39, run(b));
        assertEquals(2, b.won());
    }

    @Test
    void equalVoices() {
        Ballot first = of(Vote.Tie.FIRST, -1), asked = of(Vote.Tie.ASKED, -1);
        for (Ballot b : List.of(first, asked)) {
            b.say(P.get(1), 1);
            b.say(P.get(0), 0);
            run(b);
        }
        assertEquals(1, first.won());
        assertEquals(0, asked.won());
    }

    @Test
    void whoLeavesHasNoVoice() {
        Ballot b = of(Vote.Tie.FIRST, -1);
        b.say(P.get(1), 1);
        b.say(P.get(2), 1);
        b.say(P.get(0), 0);
        b.here(Set.of(P.get(0), P.get(3)));
        run(b);
        assertEquals(0, b.won());
    }

    @Test
    void silenceDecidesNothing() {
        Ballot b = of(Vote.Tie.FIRST, 10);
        for (int i = 0; i < 50; i++) assertFalse(b.tick(new Random(1)));
        b.say(P.get(1), 1);
        assertTrue(b.tick(new Random(1)), "the time was over already");
    }
}
