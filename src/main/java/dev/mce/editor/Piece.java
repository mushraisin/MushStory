package dev.mce.editor;

import java.util.List;
import java.util.stream.Stream;

/**
 * A ready piece of a document the editor offers (M7). {@code label} names the translated explanation,
 * {@code json} is written with single quotes; words with @ are filled in when it is made.
 */
record Piece(String name, String label, String json) {
    static Piece p(String name, String json) {
        return p(name, name, json);
    }

    /** For a field whose name means something else in another place. */
    static Piece p(String name, String label, String json) {
        return new Piece(name, label, json.replace('\'', '"'));
    }

    /** Here and not in {@link Pieces}, which waits for all the lists that are made with it. */
    static List<Piece> join(List<Piece> a, List<Piece> b) {
        return Stream.concat(a.stream(), b.stream()).toList();
    }
}
