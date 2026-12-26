package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Keeps what the player sees as a small picture, when the story asks for it (D107). */
final class MomentView extends PlayView {
    static final int WIDE = 192, TALL = 108;
    private static final int PART = 15000;

    private static final class Due {
        final String name;
        int left;

        Due(String name, int left) {
            this.name = name;
            this.left = left;
        }
    }

    private final List<Due> due = new ArrayList<>();

    private final GrowView grow;

    MomentView(GrowView grow) {
        this.grow = grow;
    }

    @Override
    void on(JsonObject o) {
        if (o.has("kind") && o.get("fresh").getAsBoolean())
            grow.memory(o.get("kind").getAsString());
        if (o.has("take") && o.get("take").getAsBoolean())
            due.add(new Due(
                    o.get("text").getAsString(), o.has("after") ? o.get("after").getAsInt() : 10));
    }

    @Override
    void off(JsonObject o) {
        String name = o.get("name").getAsString();
        due.removeIf(d -> d.name.equals(name));
    }

    @Override
    void reset() {
        due.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        due.forEach(d -> d.left--);
    }

    @Override
    void world(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        for (Due d : List.copyOf(due)) {
            if (d.left > 0) continue;
            due.remove(d);
            try (NativeImage image = Snapshot.take(Minecraft.getInstance().getMainRenderTarget(), WIDE, TALL, false)) {
                send(d.name, image.asByteArray());
            } catch (IOException x) {
                // the memory stays without a picture
            }
        }
    }

    private static void send(String name, byte[] data) {
        String all = Base64.getEncoder().encodeToString(data);
        for (int i = 0; i < all.length(); i += PART) {
            JsonObject o = new JsonObject();
            o.addProperty("name", name);
            o.addProperty("part", all.substring(i, Math.min(all.length(), i + PART)));
            if (i + PART >= all.length()) o.addProperty("last", true);
            send("moment", o);
        }
    }
}
