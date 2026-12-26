package dev.mce.runtime.play;

import dev.mce.data.model.Show;

/** Goes on until the story says something else; the client does the rest. */
final class BeltRun extends OwnRun<Show.Belt> {
    BeltRun(Show.Belt what) {
        super(what);
    }
}
