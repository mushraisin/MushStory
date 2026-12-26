package dev.mce.data.expr;

import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Names and numbers inside the texts of a story (D179): {@code {player}}, {@code {coins}} for a variable of the same
 * story, {@code {other:coins}} for that of another. After it may stand words to choose from: {@code {coins|coin|coins}}
 * by the number, {@code {met|again|for the first time}} by yes and no.
 */
public final class Slots {
    private Slots() {}

    /** What is no variable. */
    public static final Set<String> OWN = Set.of("player", "day", "time", "fragments");

    private static final String TEXTS = "mce.story.";
    private static final Pattern SLOT = Pattern.compile("\\{([a-z0-9_:./]+)((?:\\|[^|{}]*)*)}");

    /** The full name: a variable without a story belongs to the one of the text. */
    private static String full(String key, String name) {
        if (OWN.contains(name) || name.indexOf(':') >= 0) return name;
        String own = key.startsWith(TEXTS) ? key.substring(TEXTS.length()) : key;
        int dot = own.indexOf('.');
        return (dot < 0 ? own : own.substring(0, dot)) + ":" + name;
    }

    /** All that is asked for in a text. */
    public static void find(String key, String text, BiConsumer<String, Boolean> out) {
        if (text.indexOf('{') < 0) return;
        Matcher m = SLOT.matcher(text);
        while (m.find()) out.accept(full(key, m.group(1)), !m.group(2).isEmpty());
    }

    /** @param value what is known by a full name, or null: then it stays as it is written */
    public static String fill(String key, String text, Function<String, String> value) {
        if (text.indexOf('{') < 0) return text;
        return SLOT.matcher(text).replaceAll(m -> {
            String v = value.apply(full(key, m.group(1)));
            String all = m.group(2);
            return Matcher.quoteReplacement(
                    v == null ? m.group() : all.isEmpty() ? v : choose(all.substring(1).split("\\|", -1), v));
        });
    }

    private static String choose(String[] of, String value) {
        int i;
        if (value.equals("true") || value.equals("false")) i = value.equals("true") ? 0 : 1;
        else {
            try {
                i = form(Math.abs((long) Double.parseDouble(value)), of.length);
            } catch (NumberFormatException e) {
                i = value.isBlank() ? 1 : 0; // a word is there or not
            }
        }
        return of[Math.min(i, of.length - 1)];
    }

    /** Two forms: one and more. Three: as in Ukrainian, 1, 2 to 4, 5 and more. */
    private static int form(long n, int forms) {
        if (forms < 3) return n == 1 ? 0 : 1;
        long ten = n % 10, hundred = n % 100;
        if (ten == 1 && hundred != 11) return 0;
        return ten >= 2 && ten <= 4 && (hundred < 12 || hundred > 14) ? 1 : 2;
    }
}
