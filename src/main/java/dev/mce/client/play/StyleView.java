package dev.mce.client.play;

import com.google.gson.JsonObject;
import java.util.function.Consumer;

/** The story puts another style on the windows (D92). */
final class StyleView extends PlayView {
    private final Consumer<String> wear;

    StyleView(Consumer<String> wear) {
        this.wear = wear;
    }

    @Override
    void on(JsonObject o) {
        wear.accept(o.get("style").getAsString());
    }

    @Override
    void off(JsonObject o) {
        reset();
    }

    @Override
    void reset() {
        wear.accept(null);
    }
}
