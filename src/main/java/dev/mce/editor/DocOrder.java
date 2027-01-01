package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** In which order the fields of a document are shown, and what stays folded when its lists change. */
final class DocOrder {
    private DocOrder() {}

    /** Reorders fields for reading: id and type first, plain values, then objects, then lists. */
    static void tidy(JsonElement e) {
        if (e.isJsonArray()) {
            e.getAsJsonArray().forEach(DocOrder::tidy);
            return;
        }
        if (!e.isJsonObject()) return;
        JsonObject o = e.getAsJsonObject();
        List<Map.Entry<String, JsonElement>> entries = new ArrayList<>(o.entrySet());
        entries.sort(java.util.Comparator.comparingInt(DocOrder::rank));
        entries.forEach(x -> o.remove(x.getKey()));
        entries.forEach(x -> {
            tidy(x.getValue());
            o.add(x.getKey(), x.getValue());
        });
    }

    private static int rank(Map.Entry<String, JsonElement> x) {
        String k = x.getKey();
        if (k.equals("id")) return 0;
        if (k.equals("type") || k.equals("kind")) return 1;
        if (k.equals("speaker")) return 2;
        if (Templates.TEXT_FIELDS.contains(k)) return 3;
        JsonElement v = x.getValue();
        if (v.isJsonArray()) return 6;
        if (v.isJsonObject()) return 5;
        return 4;
    }

    /** Keeps the unfolded state with the elements it belongs to when a list grows or shrinks in the middle. */
    static void shift(Set<String> collapsed, String list, int at, int by) {
        String prefix = list + "[";
        Set<String> moved = new HashSet<>();
        for (String p : collapsed) {
            if (!p.startsWith(prefix)) {
                moved.add(p);
                continue;
            }
            int close = p.indexOf(']', prefix.length());
            if (close < 0) {
                moved.add(p);
                continue;
            }
            try {
                int i = Integer.parseInt(p.substring(prefix.length(), close));
                moved.add(i >= at ? prefix + (i + by) + p.substring(close) : p);
            } catch (NumberFormatException e) {
                moved.add(p);
            }
        }
        collapsed.clear();
        collapsed.addAll(moved);
    }
}
