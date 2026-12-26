package dev.mce.editor;

import dev.mce.runtime.anim.Typing;
import java.util.List;

/** Words being written right on the page: the caret, what is marked, and the words themselves. */
final class TalkInk {
    private static final int MOST = 2000;

    String text;
    int caret;
    /** Where the marked part begins or ends, the other side is the caret. */
    int mark;

    TalkInk(String text, int caret) {
        this.text = text;
        put(caret, false);
    }

    void put(int at, boolean marks) {
        caret = Math.clamp(at, 0, text.length());
        if (!marks) mark = caret;
    }

    int from() {
        return Math.min(caret, mark);
    }

    int to() {
        return Math.max(caret, mark);
    }

    String marked() {
        return text.substring(from(), to());
    }

    /** Writes over what is marked. */
    void type(String s) {
        String clean = s.replaceAll("[\\r\\n\\t]+", " ").replaceAll("[\\p{Cntrl}]", "");
        int room = MOST - (text.length() - (to() - from()));
        if (clean.length() > room) clean = clean.substring(0, Math.max(0, room));
        int at = from();
        text = text.substring(0, at) + clean + text.substring(to());
        put(at + clean.length(), false);
    }

    /** Takes away what is marked, else the letter or the word before or after the caret. */
    void erase(int way, boolean word) {
        if (from() == to()) put(step(way, word), true);
        int at = from();
        text = text.substring(0, at) + text.substring(to());
        put(at, false);
    }

    void go(int way, boolean word, boolean marks) {
        if (!marks && from() != to() && !word) put(way < 0 ? from() : to(), false);
        else put(step(way, word), marks);
    }

    private int step(int way, boolean word) {
        int at = caret;
        if (!word) return at + way;
        if (way < 0) {
            while (at > 0 && text.charAt(at - 1) == ' ') at--;
            while (at > 0 && text.charAt(at - 1) != ' ') at--;
        } else {
            while (at < text.length() && text.charAt(at) != ' ') at++;
            while (at < text.length() && text.charAt(at) == ' ') at++;
        }
        return at;
    }

    /** Before which word the caret stands: something put in there happens before it. */
    int word() {
        return word(text, caret);
    }

    static int word(String text, int at) {
        return (int) Typing.words(text).stream().filter(w -> w < at).count();
    }

    /** What happened before a word still happens before it when something was written elsewhere in the line. */
    static int moved(String was, String now, int word) {
        List<Integer> words = Typing.words(was);
        int at = word < words.size() ? words.get(word) : was.length();
        int same = 0, less = Math.min(was.length(), now.length());
        while (same < less && was.charAt(same) == now.charAt(same)) same++;
        int end = 0;
        while (end < less - same && was.charAt(was.length() - 1 - end) == now.charAt(now.length() - 1 - end)) end++;
        if (at > same) at = at >= was.length() - end ? at + now.length() - was.length() : same;
        return word(now, at);
    }
}
