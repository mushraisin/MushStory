package dev.mce.client;

import java.util.Optional;
import net.neoforged.bus.api.Event;

/** Asks what a skin was put together of in the wardrobe of the editor (D260). */
public final class DressEvent extends Event {
    private final String skin;
    private String text;

    public DressEvent(String skin) {
        this.skin = skin;
    }

    public String skin() {
        return skin;
    }

    public void answer(String text) {
        this.text = text;
    }

    /** Empty for any other skin. */
    public Optional<String> text() {
        return Optional.ofNullable(text);
    }
}
