package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.npc.Statues;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.npc.NpcEntity;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/** Characters that stand like statues, and the blinks of the player (D112). */
final class StatueView extends PlayView {
    /** Nothing was heard of one for so long: it is far away or gone. In ticks. */
    private static final int GONE = 100;
    /** Of a blink, in ticks: shut, still shut, open. */
    private static final float SHUT = 3, OPENS = 8, OPEN = 12;

    private static final class One {
        int body, age;
        ResourceLocation pose;
        NpcEntity bound;
    }

    private final PlayTools tools;
    private final Statues statues;
    private final Map<String, One> all = new HashMap<>();
    private int blink = 100;

    StatueView(PlayTools tools) {
        this.tools = tools;
        statues = tools.statues();
    }

    @Override
    void on(JsonObject o) {
        if (o.has("blink")) {
            blink = 0;
            return;
        }
        if (!o.has("body")) return; // the rule itself
        One one = all.computeIfAbsent(o.get("name").getAsString() + o.get("entity"), k -> new One());
        one.body = o.get("body").getAsInt();
        one.pose = ResourceLocation.parse(o.get("pose").getAsString());
        one.age = 0;
        statues.put(one.body, o.get("material").getAsString());
    }

    @Override
    void off(JsonObject o) {
        if (!o.has("entity")) return;
        One one = all.remove(o.get("name").getAsString() + o.get("entity"));
        if (one != null) free(one);
    }

    private void free(One one) {
        statues.remove(one.body);
        if (one.bound != null) tools.anims().unbind(one.bound);
    }

    @Override
    void reset() {
        all.values().forEach(this::free);
        all.clear();
        blink = 100;
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (blink < 100) blink++;
        all.values().removeIf(one -> {
            if (++one.age > GONE) {
                free(one);
                return true;
            }
            if (p.level().getEntity(one.body) instanceof NpcEntity npc && npc != one.bound) {
                one.bound = npc;
                tools.anims().bind(npc, partial -> pose(one));
            }
            // the body stands as the head looks, it does not come after it
            if (one.bound != null) one.bound.yBodyRot = one.bound.yBodyRotO = one.bound.yHeadRot;
            return false;
        });
    }

    String describe() {
        return all.isEmpty() ? "" : "\nstatue " + (blink >= SHUT && blink < OPENS ? "lids" : "eyes");
    }

    /** The middle of the animation, for ever. */
    private BodyPose pose(One one) {
        BodyPose out = new BodyPose();
        var def = tools.anims().def(one.pose);
        if (def != null) out.add(def, new Play(def, 0).time(def.length() / 2.0), 1);
        return out;
    }

    @Override
    void render(GuiGraphics g, float partial) {
        float t = blink + partial;
        if (t >= OPEN || Minecraft.getInstance().screen != null) return;
        float shut = t < SHUT ? t / SHUT : t < OPENS ? 1 : 1 - (t - OPENS) / (OPEN - OPENS);
        DreamView.lids(g, Mth.clamp(shut, 0, 1));
    }
}
