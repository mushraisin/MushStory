package dev.mce.editor;

import java.util.List;
import org.joml.Vector3f;

/** What the end of a limb can be tied to in a pose editor (D47). */
interface Ties {
    /** {@code value} is empty for a limb that is free. */
    record To(String value, String name) {}

    List<To> options(Part end);

    /** What it is tied to at the time mark, empty for nothing. */
    String now(Part end);

    /** Ties it from the time mark on, or lets it go there. */
    void tie(Part end, String to);

    /** A tied end was pulled to another point of the model; false when it is not tied. */
    boolean pull(Part end, Vector3f to);
}
