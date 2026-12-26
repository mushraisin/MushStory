package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.anim.ClientAnims;
import dev.mce.data.model.Enums.Mood;

/** What is on the face of a character because a remark of a talk says so (D147): everybody around sees it. */
final class ActView extends PlayView {
    private final ClientAnims anims;

    ActView(ClientAnims anims) {
        this.anims = anims;
    }

    @Override
    void on(JsonObject o) {
        anims.speakers.mood(
                o.get("entity").getAsInt(),
                Mood.named(o.get("mood").getAsString()).orElse(Mood.NEUTRAL));
    }

    @Override
    void off(JsonObject o) {
        anims.speakers.mood(o.get("entity").getAsInt(), null);
    }

    @Override
    void reset() {}
}
