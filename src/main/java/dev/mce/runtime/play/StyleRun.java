package dev.mce.runtime.play;

import dev.mce.data.model.Show;

/** Goes on until the story takes another style; the client does the rest. */
final class StyleRun extends OwnRun<Show.Style> {
    StyleRun(Show.Style what) {
        super(what);
    }
}
