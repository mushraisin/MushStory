package dev.mce.data.expr;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Map;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** Names and numbers inside the texts (D179). */
class SlotsTest {
    private static String fill(String text, Map<String, String> values) {
        return Slots.fill("mce.story.demo.talk.a", text, values::get);
    }

    @Test
    void namesAndNumbers() {
        var v = Map.of("player", "Olya", "demo:coins", "3", "other:coins", "7");
        assertEquals("Olya: 3, 7", fill("{player}: {coins}, {other:coins}", v));
        assertEquals("{nobody} {} {a b}", fill("{nobody} {} {a b}", v));
        assertEquals("$1 \\ Olya", fill("$1 \\ {player}", v));
    }

    @Test
    void wordsByNumber() {
        String t = "{n|фрагмент|фрагменти|фрагментів}";
        String[][] all = {
            {"1", "фрагмент"}, {"2", "фрагменти"}, {"5", "фрагментів"}, {"0", "фрагментів"}, {"11", "фрагментів"},
            {"12", "фрагментів"}, {"21", "фрагмент"}, {"24", "фрагменти"}, {"112", "фрагментів"}
        };
        for (String[] x : all) assertEquals(x[1], fill(t, Map.of("demo:n", x[0])), x[0]);
        assertEquals("coin coins", fill("{a|coin|coins} {b|coin|coins}", Map.of("demo:a", "1", "demo:b", "4")));
    }

    @Test
    void wordsByYesAndNo() {
        String t = "{met|Знову ти|Вітаю}!";
        assertEquals("Знову ти!", fill(t, Map.of("demo:met", "true")));
        assertEquals("Вітаю!", fill(t, Map.of("demo:met", "false")));
        assertEquals("ні", fill("{name|так|ні}", Map.of("demo:name", "")));
    }

    @Test
    void whatIsAskedFor() {
        var all = new TreeSet<String>();
        Slots.find("mce.story.demo.x", "{player} {coins|a|b} {x:y}", (n, c) -> all.add(n));
        assertEquals("[demo:coins, player, x:y]", all.toString());
    }
}
