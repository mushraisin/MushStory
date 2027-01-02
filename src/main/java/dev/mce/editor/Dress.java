package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What a skin is put together of (D260). It never changes: every step of the author is a new one, so undoing is easy.
 *
 * @param base a skin everything is put on, empty for a body of its own
 * @param slim the arms
 * @param skin, hair, eyes colours, rrggbb
 */
record Dress(String base, boolean slim, int skin, int hair, int eyes, List<Worn> worn) {
    /** @param piece "kind/name" as in the catalogue @param colours up to three, rrggbb */
    record Worn(String piece, List<Integer> colours) {
        String kind() {
            return piece.substring(0, piece.indexOf('/'));
        }
    }

    Dress {
        worn = List.copyOf(worn);
    }

    Dress with(String base, boolean slim) {
        return new Dress(base, slim, skin, hair, eyes, worn);
    }

    Dress with(List<Worn> worn) {
        return new Dress(base, slim, skin, hair, eyes, worn);
    }

    /** @param which 0 the skin, 1 the hair, 2 the eyes */
    Dress with(int which, int rgb) {
        return new Dress(base, slim, which == 0 ? rgb : skin, which == 1 ? rgb : hair, which == 2 ? rgb : eyes, worn);
    }

    boolean has(String piece) {
        return worn.stream().anyMatch(w -> w.piece.equals(piece));
    }

    Optional<Worn> of(String piece) {
        return worn.stream().filter(w -> w.piece.equals(piece)).findFirst();
    }

    /** Puts it on, in place of what is worn there unless there may be several; what is on already comes off. */
    Dress turn(Worn w, boolean several) {
        List<Worn> now = new ArrayList<>(worn);
        if (now.removeIf(o -> o.piece.equals(w.piece))) return with(now);
        if (!several) now.removeIf(o -> o.kind().equals(w.kind()));
        now.add(w);
        return with(now);
    }

    /** As {@link #turn}, but it is always on afterwards. */
    Dress on(Worn w, boolean several) {
        return has(w.piece) ? this : turn(w, several);
    }

    Dress paint(String piece, int slot, int rgb) {
        List<Worn> now = new ArrayList<>();
        for (Worn w : worn) {
            List<Integer> c = new ArrayList<>(w.colours);
            if (w.piece.equals(piece) && slot < c.size()) c.set(slot, rgb);
            now.add(new Worn(w.piece, List.copyOf(c)));
        }
        return with(now);
    }

    // --- as text, kept inside the picture ---

    String text() {
        JsonObject o = new JsonObject();
        if (!base.isEmpty()) o.addProperty("base", base);
        o.addProperty("slim", slim);
        o.addProperty("skin", skin);
        o.addProperty("hair", hair);
        o.addProperty("eyes", eyes);
        JsonArray all = new JsonArray();
        for (Worn w : worn) {
            JsonArray one = new JsonArray();
            one.add(w.piece);
            w.colours.forEach(one::add);
            all.add(one);
        }
        o.add("worn", all);
        return o.toString();
    }

    static Optional<Dress> read(String text) {
        try {
            JsonObject o = JsonParser.parseString(text).getAsJsonObject();
            List<Worn> worn = new ArrayList<>();
            for (JsonElement e : o.getAsJsonArray("worn")) {
                JsonArray one = e.getAsJsonArray();
                List<Integer> c = new ArrayList<>();
                for (int i = 1; i < one.size(); i++) c.add(one.get(i).getAsInt() & 0xFFFFFF);
                String piece = one.get(0).getAsString();
                if (piece.indexOf('/') > 0) worn.add(new Worn(piece, List.copyOf(c)));
            }
            return Optional.of(new Dress(
                    o.has("base") ? o.get("base").getAsString() : "",
                    o.get("slim").getAsBoolean(),
                    o.get("skin").getAsInt() & 0xFFFFFF,
                    o.get("hair").getAsInt() & 0xFFFFFF,
                    o.get("eyes").getAsInt() & 0xFFFFFF,
                    worn));
        } catch (JsonParseException | IllegalStateException | NullPointerException | NumberFormatException | UnsupportedOperationException e) {
            return Optional.empty(); // a picture from elsewhere
        }
    }
}
