package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** Somebody looks for the player (D110): it is heard and felt, there are no marks and no bars. */
final class HuntView extends PlayView {
    /** From so far the heart is heard. */
    private static final double FEELS = 14;

    private record One(int entity, String state) {}

    private final Map<String, One> all = new HashMap<>();
    private final HideView hide;
    private float near, goal, beat;

    HuntView(HideView hide) {
        this.hide = hide;
    }

    @Override
    void on(JsonObject o) {
        String name = o.has("name") ? o.get("name").getAsString() : o.get("npc").getAsString();
        One was = all.get(name),
                now = new One(o.get("entity").getAsInt(), o.get("state").getAsString());
        all.put(name, now);
        if (was == null || was.state.equals(now.state)) return;
        if (now.state.equals("sees")) MceSounds.play("fear_figure", 0.8f, 0.9f);
        else if (now.state.equals("hears")) MceSounds.play("fear_eyes", 0.8f, 0.5f);
    }

    @Override
    void off(JsonObject o) {
        all.remove(o.get("name").getAsString());
    }

    @Override
    void reset() {
        all.clear();
        near = goal = 0;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        goal = 0;
        for (One one : all.values()) {
            var e = p.level().getEntity(one.entity);
            if (e == null) continue;
            float close = (float) Mth.clamp(1 - e.distanceTo(p) / FEELS, 0, 1);
            goal = Math.max(goal, one.state.equals("sees") ? 0.45f + 0.55f * close : close * 0.8f);
        }
        near += (goal - near) * 0.12f;
        if (near < 0.08f || !free) return;
        beat -= 1;
        if (beat > 0) return;
        beat = Mth.lerp(near, 34, 11);
        MceSounds.play(SoundEvents.WARDEN_HEARTBEAT, 0.85f + 0.2f * near, 0.25f + 0.75f * near);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        if (near < 0.05f || hide.on()) return;
        float pulse = Mth.clamp((beat - 6) / 6, 0, 1);
        HideView.edges(g, near * (0.55f + 0.35f * pulse));
    }
}
