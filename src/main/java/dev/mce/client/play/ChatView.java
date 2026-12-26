package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.anim.ClientAnims;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Chat.Trace;
import dev.mce.data.model.Enums.Mood;
import dev.mce.runtime.play.Overhear;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/** What characters say to each other, over their heads, as much as is heard from here (D122). */
final class ChatView extends PlayView {
    /** Ticks a line stays after its end, and goes away in. */
    private static final int STAYS = 14, LEAVES = 10;

    private static final class Line {
        int entity, ticks, age;
        /** Below 0: it goes on. */
        int leaves = -1;

        double hear;
        boolean quiet;
        float hears, near;
        ChatWords words;
    }

    private final PlayTools tools;
    private final List<Line> lines = new ArrayList<>();

    ChatView(PlayTools tools) {
        this.tools = tools;
    }

    @Override
    void on(JsonObject o) {
        if (!o.has("entity")) return; // only that it begins
        int who = o.get("entity").getAsInt();
        for (Line l : lines) if (l.leaves < 0) l.leaves = 0;
        lines.removeIf(l -> l.entity == who);
        ClientAnims anims = tools.anims();
        anims.speakers.react(
                who,
                anims,
                ResourceLocation.parse(o.get("anim").getAsString()),
                true,
                false,
                false,
                Mood.named(o.get("mood").getAsString()).orElse(Mood.NEUTRAL));
        if (!o.has("say")) return;
        String text = tools.text().apply(o.get("say").getAsString());
        Line l = new Line();
        l.entity = who;
        l.ticks = o.get("ticks").getAsInt();
        l.hear = o.get("hear").getAsDouble();
        l.quiet = o.get("quiet").getAsBoolean();
        String look = o.get("trace").getAsString();
        l.words = new ChatWords(
                Minecraft.getInstance().font,
                text,
                l.ticks,
                Arrays.stream(Trace.values())
                        .filter(x -> x.id.equals(look))
                        .findFirst()
                        .orElse(Trace.DUST));
        anims.speakers.bark(who, text, l.ticks);
        lines.add(l);
    }

    /** They fall silent. */
    @Override
    void off(JsonObject o) {
        for (Line l : lines) {
            if (l.leaves < 0) l.leaves = 0;
            tools.anims().speakers.calm(l.entity);
        }
    }

    @Override
    void reset() {
        lines.clear();
    }

    @Override
    void tick(LocalPlayer p, boolean free) {
        for (Line l : lines) {
            Entity who = p.level().getEntity(l.entity);
            if (who == null) {
                l.leaves = LEAVES;
                continue;
            }
            l.age++;
            double far = Overhear.far(who, p, l.quiet);
            float hears = Overhear.words(far, l.hear);
            l.hears = l.age == 1 ? hears : Mth.approach(l.hears, hears, 0.08f);
            l.near = (float) Mth.clamp((l.hear * 1.35 - far) / (l.hear * 0.3), 0, 1);
            if (l.leaves < 0) l.words.tick(l.age, l.hears);
            if (l.leaves < 0 && l.age > l.ticks + STAYS) l.leaves = 0;
            else if (l.leaves >= 0) l.leaves++;
        }
        lines.removeIf(l -> l.leaves >= LEAVES);
    }

    @Override
    void render(GuiGraphics g, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.options.hideGui) return;
        for (Line l : lines) {
            if (!(mc.level.getEntity(l.entity) instanceof LivingEntity who)) continue;
            float alpha = l.near * (l.leaves < 0 ? 1 : 1 - (l.leaves + partial) / LEAVES);
            if (alpha > 0.03f) line(g, l, who, partial, alpha);
        }
    }

    private void line(GuiGraphics g, Line l, LivingEntity who, float partial, float alpha) {
        boolean named = Minecraft.getInstance().player.distanceToSqr(who) < 9 * 9; // above the name
        Vec3 over = who.getPosition(partial).add(0, who.getBbHeight() + (named ? 0.75 : 0.35), 0);
        Projection.Spot at = tools.screen().of(g, over);
        int w = g.guiWidth(), h = g.guiHeight(), half = l.words.width() / 2 + 22, high = l.words.height();
        float x = w / 2f + at.x(), y = h / 2f + at.y() - high - 4;
        boolean aside = at.behind() || x < 0 || x > w;
        if (at.behind()) {
            x = at.x() > 0 ? 0 : w; // what is behind is mirrored
            y = h * 0.42f;
        }
        float cx = Mth.clamp(x, half + 8, Math.max(half + 8, w - half - 8));
        float cy = Mth.clamp(y, 10, h - 84 - high);
        l.words.render(g, Projection.snap(cx), Projection.snap(cy), l.age + partial, alpha);
        if (aside) arrow(g, x < w / 2f ? 6 : w - 7, Math.round(cy) + high / 2, x < w / 2f ? 1 : -1, alpha);
    }

    /** From where it is heard when who speaks is out of view. */
    private static void arrow(GuiGraphics g, int x, int y, int way, float alpha) {
        int color = Ui.fade(Game.gold(), alpha), dark = Ui.fade(0xFF060A16, alpha * 0.8f);
        for (int c : new int[] {dark, color}) {
            int by = c == dark ? 1 : 0;
            for (int i = 0; i < 4; i++) {
                g.fill(x + way * i - by, y - i - by, x + way * i + 1 + by, y - i + 1 + by, c);
                g.fill(x + way * i - by, y + i - by, x + way * i + 1 + by, y + i + 1 + by, c);
            }
        }
    }
}
