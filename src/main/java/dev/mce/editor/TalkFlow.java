package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.editor.TalkPage.Kind;
import dev.mce.runtime.anim.Typing;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.Font;

/** Where everything on the page of a talk stands, counted from its upper left corner (D150). */
final class TalkFlow {
    static final int LINE = 12, NAME = 84, STEP = 11, PAD = 3;

    /**
     * A piece of a line: letters, or something that happens between them.
     *
     * @param act which of what happens, -1 for letters
     * @param from,to the letters
     */
    record Bit(int act, int from, int to, String text, int x, int y, int w) {}

    /**
     * @param x where the row begins, {@code words} where its words begin
     * @param key the text that is written here, null when nothing can be
     * @param node the part, or the other words of a line with what happens in them
     */
    record Laid(TalkPage.Row row, JsonObject node, int x, int words, int y, int h, String key, List<Bit> bits) {
        boolean line() {
            return row.kind() == Kind.PART && DialogueGraph.text(node, "type").equals("line");
        }

        boolean mime() {
            return row.kind() == Kind.PART && DialogueGraph.text(node, "type").equals("act");
        }

        boolean other() {
            return row.kind() == Kind.OTHER;
        }

        /** Something happens at its words. */
        boolean said() {
            return line() || other();
        }

        /** Things can happen in it. */
        boolean acts() {
            return said() || mime();
        }
    }

    private final Font font;
    private final DocTree tree;
    private final DialogueGraph graph;
    final TalkWords say;
    private final TalkWrite write;
    List<Laid> rows = List.of();
    int height;

    TalkFlow(Font font, DocTree tree, DialogueGraph graph, TalkWords say, TalkWrite write) {
        this.font = font;
        this.tree = tree;
        this.graph = graph;
        this.say = say;
        this.write = write;
    }

    static boolean same(TalkPage.Row a, TalkPage.Row b) {
        return a != null
                && b != null
                && a.kind() == b.kind()
                && a.node() == b.node()
                && a.item() == b.item()
                && a.depth() == b.depth()
                && (a.way() == null || b.way() != null && a.way().holder() == b.way().holder() && a.way().key().equals(b.way().key()));
    }

    void layout(int width) {
        List<Laid> out = new ArrayList<>();
        int y = 2;
        for (TalkPage.Row r : TalkPage.of(graph)) {
            Laid l = row(r, y, width - 6);
            out.add(l);
            y += l.h;
        }
        rows = out;
        height = y + 4;
    }

    Laid of(TalkPage.Row r) {
        for (Laid l : rows) if (same(l.row, r)) return l;
        return null;
    }

    private Laid row(TalkPage.Row r, int y, int right) {
        JsonObject n = graph.node(r.node());
        String speaker = DialogueGraph.text(n, "speaker");
        boolean other = r.kind() == Kind.OTHER;
        if (other) n = n.getAsJsonArray("instead").get(r.item()).getAsJsonObject();
        int x = r.depth() * STEP;
        String key = key(r, n);
        boolean line = r.kind() == Kind.PART && DialogueGraph.text(n, "type").equals("line");
        int words = x + (line || other ? NAME : 19) + (r.kind() == Kind.REMINDER ? 10 : 0);
        List<Bit> bits = new ArrayList<>();
        int bottom = y + PAD + (other ? LINE : 0); // above the words stands when they are said
        if (key != null) bottom = letters(bits, write.words(key), line || other ? n : null, speaker, words, bottom, right);
        else if (r.kind() == Kind.PART && n.has("acts")) bottom = acts(bits, n, "nodes[" + r.node() + "]", words, bottom, right);
        else bottom = plain(bits, told(r, n), words, bottom, right);
        return new Laid(r, n, x, words, y, bottom + LINE + PAD - 1 - y, key, bits);
    }

    /** Who says the line a row belongs to. */
    String speaker(TalkPage.Row r) {
        return DialogueGraph.text(graph.node(r.node()), "speaker");
    }

    /** What can be written in this row. */
    private String key(TalkPage.Row r, JsonObject n) {
        String key = switch (r.kind()) {
            case PART -> DialogueGraph.text(n, n.has("prompt") ? "prompt" : DialogueGraph.text(n, "type").equals("line") ? "text" : "-");
            case REMINDER -> n.getAsJsonArray("says").get(r.item()).getAsString();
            case OTHER -> DialogueGraph.text(n, "text");
            case WAY -> r.way().kind() == DialogueGraph.Port.Kind.OPTION ? DialogueGraph.text(r.way().holder(), "text") : "";
            default -> "";
        };
        return key.isEmpty() ? null : key;
    }

    private String told(TalkPage.Row r, JsonObject n) {
        return switch (r.kind()) {
            case WAY -> say.nodes.way(r.way());
            case GOTO -> net.minecraft.client.resources.language.I18n.get("mce.editor.talk.goto", gist(n));
            case LOST -> net.minecraft.client.resources.language.I18n.get("mce.editor.talk.lost");
            default -> say.part(n);
        };
    }

    private String gist(JsonObject n) {
        String s = say.nodes.about(n);
        return s.isEmpty() ? NodeWords.type(n) : "\"" + s + "\"";
    }

    // --- lines of a row ---

    /** Letters with what happens between them; the top of the last line. */
    private int letters(List<Bit> out, String text, JsonObject node, String speaker, int left, int y, int right) {
        List<Integer> words = Typing.words(text);
        List<JsonElement> acts = node == null ? List.of() : DialogueGraph.list(node, "acts");
        int x = left;
        if (words.isEmpty() || words.get(0) > 0) out.add(new Bit(-1, 0, words.isEmpty() ? text.length() : words.get(0), "", x, y, 0));
        for (int k = 0; k <= words.size(); k++) {
            for (int a = 0; a < acts.size(); a++) {
                JsonObject cue = acts.get(a).getAsJsonObject();
                int at = cue.has("at") ? cue.get("at").getAsInt() : 0;
                if (k < words.size() ? at != k : at < k) continue;
                int w = chip(cue, speaker);
                if (x + w > right && x > left) {
                    x = left;
                    y += LINE;
                }
                out.add(new Bit(a, 0, 0, "", x, y, w));
                x += w + 3;
            }
            if (k == words.size()) break;
            int from = words.get(k), to = k + 1 < words.size() ? words.get(k + 1) : text.length();
            while (from < to) { // a word longer than the line goes on in the next one
                String all = text.substring(from, to), seen = all.stripTrailing();
                if (x + font.width(seen) > right && x > left) {
                    x = left;
                    y += LINE;
                }
                String part = font.width(seen) > right - left ? font.plainSubstrByWidth(seen, right - left) : all;
                if (part.isEmpty()) part = all;
                int w = font.width(part);
                out.add(new Bit(-1, from, from + part.length(), part, x, y, w));
                x += w;
                from += part.length();
            }
        }
        boolean open = text.endsWith(" ") && !out.isEmpty() && out.get(out.size() - 1).act >= 0;
        if (open) out.add(new Bit(-1, text.length(), text.length(), "", x, y, 0)); // written on behind the last pause
        return y;
    }

    /** How wide something that happens between words is. */
    private int chip(JsonObject cue, String speaker) {
        if (CuePieces.act(cue).equals("wait")) return 15 + font.width(TalkWords.seconds(cue));
        return 13 + (other(cue, speaker) ? 10 : 0);
    }

    /** Somebody else than who speaks does it. */
    static boolean other(JsonObject cue, String speaker) {
        return TalkWords.body(cue) && cue.has("who") && !TalkCast.same(DialogueGraph.text(cue, "who"), speaker);
    }

    private int acts(List<Bit> out, JsonObject n, String path, int left, int y, int right) {
        int x = left;
        List<JsonElement> all = DialogueGraph.list(n, "acts");
        for (int a = 0; a < all.size(); a++) {
            JsonObject cue = all.get(a).getAsJsonObject();
            String text = say.cue(cue, path + ".acts[" + a + "]");
            int lead = 14 + (TalkWords.body(cue) ? 14 + font.width(say.person(DialogueGraph.text(cue, "who"))) : 0);
            text = dev.mce.client.ui.Ui.fit(font, text, right - left - lead - 5);
            int w = lead + font.width(text) + 4;
            if (x + w > right && x > left) {
                x = left;
                y += LINE + 1;
            }
            out.add(new Bit(a, 0, 0, text, x, y, w));
            x += w + 4;
        }
        return y;
    }

    private int plain(List<Bit> out, String text, int left, int y, int right) {
        for (var s : font.getSplitter().splitLines(text, right - left, net.minecraft.network.chat.Style.EMPTY)) {
            if (!out.isEmpty()) y += LINE;
            out.add(new Bit(-1, 0, 0, s.getString(), left, y, font.width(s)));
        }
        return y;
    }

    // --- under the mouse ---

    Laid at(double y) {
        for (Laid l : rows) if (y >= l.y && y < l.y + l.h) return l;
        return null;
    }

    static Bit act(Laid l, double x, double y) {
        for (Bit b : l.bits) if (b.act >= 0 && x >= b.x && x < b.x + b.w && y >= b.y - 1 && y < b.y + LINE - 1) return b;
        return null;
    }

    /** The letter nearest to a point. */
    int letter(Laid l, double x, double y) {
        Bit best = null;
        double least = Double.MAX_VALUE;
        for (Bit b : l.bits) {
            if (b.act >= 0) continue;
            double dy = Math.max(0, Math.max(b.y - 1 - y, y - (b.y + LINE - 1))), dx = Math.max(0, Math.max(b.x - x, x - b.x - b.w));
            double far = dy * 1000 + dx;
            if (far < least) {
                least = far;
                best = b;
            }
        }
        if (best == null) return 0;
        for (int i = 0; i < best.text.length(); i++)
            if (x < best.x + font.width(best.text.substring(0, i + 1)) - 2.5) return best.from + i;
        return best.to;
    }

    /** Where the caret stands before a letter: x and y. */
    int[] caret(Laid l, int letter) {
        Bit in = null;
        for (Bit b : l.bits) if (b.act < 0 && letter >= b.from && letter <= b.to) in = b;
        if (in == null) return new int[] {l.words, l.y + PAD};
        int n = Math.min(letter - in.from, in.text.length());
        return new int[] {in.x + font.width(in.text.substring(0, n)), in.y};
    }
}
