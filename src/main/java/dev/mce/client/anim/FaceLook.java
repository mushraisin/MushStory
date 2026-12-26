package dev.mce.client.anim;

import dev.mce.data.model.FaceDef;
import dev.mce.data.model.Mien;

/**
 * What of a face may move, from the settings of the player and of the character (D26), where it is (D57) and
 * in what colours (D58).
 */
public record FaceLook(boolean eyes, boolean brows, boolean mouth, FaceDef.Marks marks, FaceDef.Colors colors) {
    /** The face of a character on a computer with these settings. */
    public FaceLook and(FaceDef f) {
        return new FaceLook(eyes && f.eyes(), brows && f.brows(), mouth && f.mouth(), f.marks(), f.colors());
    }

    /** The face of a player. */
    public FaceLook and(Mien m) {
        return new FaceLook(eyes && m.eyes(), brows && m.brows(), mouth && m.mouth(), marks, colors);
    }
}
