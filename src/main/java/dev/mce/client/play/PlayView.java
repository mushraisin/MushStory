package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.CameraPlacedEvent;
import dev.mce.client.SkyEvent;
import dev.mce.data.model.Action;
import dev.mce.runtime.net.PlayPayloads;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** What the player sees and does in one kind of {@link dev.mce.data.model.Own} (D84). */
abstract class PlayView {
    /** It begins, or there is news about it. */
    abstract void on(JsonObject o);

    abstract void off(JsonObject o);

    abstract void reset();

    /** @param free no scene, no talk and no window has the player */
    void tick(LocalPlayer p, boolean free) {}

    void render(GuiGraphics g, float partial) {}

    void world(RenderLevelStageEvent e) {}

    /** Its own sky over the one of the world, when it is time for it. */
    void sky(RenderLevelStageEvent e) {}

    /** Whether the clouds of the game would hang before a sky of its own. */
    boolean cloudless() {
        return false;
    }

    /** Whether it is seen now instead of the world. */
    boolean instead() {
        return false;
    }

    void input(MovementInputUpdateEvent e) {}

    void use(InputEvent.InteractionKeyMappingTriggered e) {}

    void placed(CameraPlacedEvent e) {}

    void angles(ViewportEvent.ComputeCameraAngles e) {}

    void fov(ViewportEvent.ComputeFov e) {}

    void fog(ViewportEvent.RenderFog e) {}

    void fogColor(ViewportEvent.ComputeFogColor e) {}

    /** The same for a shader pack, which does not ask the game for its fog; not asked while a scene has its own air. */
    void haze(SkyEvent.Haze e) {}

    /** The action that is told of, without what was added for the client; null when it is not one. */
    static Action action(JsonObject o, String... added) {
        JsonObject own = o.deepCopy();
        for (String s : added) own.remove(s);
        return Action.CODEC.parse(JsonOps.INSTANCE, own).result().orElse(null);
    }

    static void send(String part, JsonObject o) {
        PacketDistributor.sendToServer(new PlayPayloads.Done(part, o.toString()));
    }

    static List<Vec3> points(JsonObject o, String field) {
        List<Vec3> out = new ArrayList<>();
        o.getAsJsonArray(field).forEach(x -> out.add(vec(x.getAsJsonArray())));
        return out;
    }

    static Vec3 vec(JsonArray a) {
        return new Vec3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    static JsonArray json(Vec3 v) {
        JsonArray a = new JsonArray();
        a.add(v.x);
        a.add(v.y);
        a.add(v.z);
        return a;
    }
}
