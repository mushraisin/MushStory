package dev.mce.client.play;

import com.google.gson.JsonObject;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** What only one kind of {@link SeenPower} has: a screen, figures, a place that is not at rest (D284 to D286). */
abstract class SeenMore {
    final SeenPower of;

    SeenMore(SeenPower of) {
        this.of = of;
    }

    void news(JsonObject o) {}

    /** The server has told all of it again: what this one has seen goes on. */
    void keeps(SeenMore was) {}

    void tick(LocalPlayer p) {}

    void draw(RenderLevelStageEvent e, Vec3 eye, float partial, MultiBufferSource.BufferSource to) {}

    /** What of it lights the room, in the world; null: nothing. */
    Vec3 glows() {
        return null;
    }

    int glow() {
        return 0xFFFFFF;
    }

    /** That light as it is. */
    dev.mce.data.model.Lamp lamp() {
        return new dev.mce.data.model.Lamp(glow(), 0.6, 6, java.util.Optional.empty(), 0.35, 0, true, 0.5);
    }

    /** @return whether the click is for it */
    boolean use(net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered e) {
        return false;
    }

    /** What its keys do now, and how much of that is seen. */
    java.util.List<dev.mce.client.ui.Keys.Does> keys() {
        return java.util.List.of();
    }

    float keysShown() {
        return 0;
    }

    void close() {}

    /** For tests. */
    String describe() {
        return "";
    }

    /** One in the picture of the editor, without a server. */
    boolean shown;
    /** Its number for the server. */
    int id = -1;

    final void tell(String what) {
        if (shown) return;
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty(what, true);
        PlayView.send("power", o);
    }

    static float yaw(Vec3 way) {
        return (float) Math.toDegrees(Math.atan2(-way.x, way.z));
    }
}
