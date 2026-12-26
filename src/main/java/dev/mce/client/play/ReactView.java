package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.anim.ClientAnims;
import dev.mce.data.model.Enums.Mood;
import net.minecraft.resources.ResourceLocation;

/** Characters answer to what players do (D119): everybody around sees it. */
final class ReactView extends PlayView {
    private final ClientAnims anims;

    ReactView(ClientAnims anims) {
        this.anims = anims;
    }

    @Override
    void on(JsonObject o) {
        anims.speakers.react(
                o.get("entity").getAsInt(),
                anims,
                ResourceLocation.parse(o.get("anim").getAsString()),
                o.get("upper").getAsBoolean(),
                o.get("lasts").getAsBoolean(),
                o.has("once"),
                Mood.named(o.get("mood").getAsString()).orElse(Mood.NEUTRAL));
    }

    @Override
    void off(JsonObject o) {
        anims.speakers.calmed(o.get("entity").getAsInt());
    }

    @Override
    void reset() {}
}
