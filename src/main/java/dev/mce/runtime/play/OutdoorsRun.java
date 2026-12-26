package dev.mce.runtime.play;

import dev.mce.data.model.Show;

/** Goes on until the story says something else; the client does the rest. */
final class OutdoorsRun extends OwnRun<Show.Outdoors> {
    OutdoorsRun(Show.Outdoors what) {
        super(what);
    }
}
