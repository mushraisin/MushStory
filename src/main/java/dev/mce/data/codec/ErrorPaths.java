package dev.mce.data.codec;

import java.util.ArrayList;
import java.util.List;

/**
 * Error messages from our codecs carry a field path so the validator can point at
 * {@code nodes[3].options[1].next}. DFU joins messages with "; " and knows nothing about paths,
 * so every line we produce is encoded as {@code @path|message}; wrappers prepend path segments
 * as the error bubbles up. Lines without the marker (raw DFU text) get an empty path.
 */
public final class ErrorPaths {
    private static final char MARK = '@';
    private static final char SEP = '|';

    private ErrorPaths() {}

    /** One error line for the given path (may be empty) and message. */
    public static String line(String path, String message) {
        return MARK + path + SEP + clean(message);
    }

    /** Prepends {@code segment} (a field name or "[i]") to every line of {@code message}. */
    public static String prefix(String segment, String message) {
        StringBuilder out = new StringBuilder();
        for (Entry e : parse(message)) {
            if (!out.isEmpty()) out.append("; ");
            out.append(line(join(segment, e.path()), e.message()));
        }
        return out.toString();
    }

    public static String join(String segment, String path) {
        if (path.isEmpty()) return segment;
        if (segment.isEmpty()) return path;
        return path.startsWith("[") ? segment + path : segment + "." + path;
    }

    /** Splits a (possibly joined) DFU error message back into path/message entries. */
    public static List<Entry> parse(String message) {
        List<Entry> out = new ArrayList<>();
        int i = 0;
        int n = message.length();
        // Text before the first marker is a raw DFU message without a path.
        int first = message.indexOf(MARK);
        if (first != 0) {
            String raw = trimJoin(first < 0 ? message : message.substring(0, first));
            if (!raw.isEmpty()) out.add(new Entry("", raw));
            if (first < 0) return out;
            i = first;
        }
        while (i < n) {
            int sep = message.indexOf(SEP, i);
            if (sep < 0) {
                out.add(new Entry("", trimJoin(message.substring(i + 1))));
                break;
            }
            int next = message.indexOf(MARK, sep);
            String path = message.substring(i + 1, sep);
            String text = trimJoin(next < 0 ? message.substring(sep + 1) : message.substring(sep + 1, next));
            out.add(new Entry(path, text));
            if (next < 0) break;
            i = next;
        }
        return out;
    }

    private static String trimJoin(String s) {
        String t = s.strip();
        while (t.endsWith(";")) t = t.substring(0, t.length() - 1).strip();
        return t;
    }

    // Our markers must stay unambiguous, so user text inside messages cannot contain them.
    private static String clean(String message) {
        return message.replace(MARK, '\'').replace(SEP, '/');
    }

    public record Entry(String path, String message) {}
}
