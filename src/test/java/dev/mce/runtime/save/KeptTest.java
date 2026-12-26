package dev.mce.runtime.save;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;

/** An author goes back in time: what other players have done since stays (D189). */
class KeptTest {
    private static final UUID ME = new UUID(0, 1), OTHER = new UUID(0, 2);

    private static void check(String was, String now, String then) {
        var out = Kept.mix(JsonParser.parseString(fill(was)), JsonParser.parseString(fill(now)), Set.of(OTHER));
        assertEquals(JsonParser.parseString(fill(then)), out);
    }

    private static String fill(String s) {
        return s.replace("ME", ME.toString()).replace("OTHER", OTHER.toString()).replace('\'', '"');
    }

    @Test
    void mineGoesBackTheirsStays() {
        check(
                "{'player':{'ME':{'x':1},'OTHER':{'x':1}},'world':{'n':1}}",
                "{'player':{'ME':{'x':5},'OTHER':{'x':7}},'world':{'n':2}}",
                "{'player':{'ME':{'x':1},'OTHER':{'x':7}},'world':{'n':1}}");
    }

    @Test
    void whatBeganSinceIsGoneButNotTheirs() {
        check("{'a':{}}", "{'a':{'ME':[1],'OTHER':[2]},'b':{'ME':1},'c':{'OTHER':3,'ME':1}}", "{'a':{'OTHER':[2]},'c':{'OTHER':3}}");
    }

    @Test
    void inAListEveryoneHasTheirOwn() {
        check(
                "[{'player':'ME','left':9},{'player':'OTHER','left':9},{'story':'s'}]",
                "[{'player':'ME','left':2},{'player':'OTHER','left':1},{'story':'new'}]",
                "[{'player':'ME','left':9},{'story':'s'},{'player':'OTHER','left':1}]");
    }
}
