package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.effect.EffectSketch;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.EffectDef;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** The kinds of particles an effect is made of (D61): one is worked on, any may be hidden for a while. */
final class LayerList {
    static final int WIDTH = 118;
    private static final int ROW = 20, HEAD = 17;
    static final int MOST = 12;

    private final Set<JsonObject> hidden = Collections.newSetFromMap(new IdentityHashMap<>());
    int picked;

    enum Did {
        NOTHING,
        PICKED,
        ADD,
        COPY,
        REMOVE
    }

    static JsonArray of(DocTree tree) {
        if (!tree.doc.has("layers")) tree.doc.add("layers", new JsonArray());
        return tree.doc.getAsJsonArray("layers");
    }

    /** Only what is not hidden, for the picture. */
    JsonObject shown(JsonObject doc) {
        JsonArray left = new JsonArray();
        doc.getAsJsonArray("layers").forEach(l -> {
            if (!hidden.contains(l.getAsJsonObject())) left.add(l);
        });
        JsonObject out = new JsonObject();
        if (doc.has("ticks")) out.add("ticks", doc.get("ticks"));
        out.add("layers", left);
        return out;
    }

    JsonObject layer(DocTree tree) {
        JsonArray all = of(tree);
        picked = Math.clamp(picked, 0, Math.max(0, all.size() - 1));
        return all.isEmpty() ? null : all.get(picked).getAsJsonObject();
    }

    private static int rows(int count, int height) {
        return Math.min(count, (height - 90) / ROW);
    }

    boolean over(DocTree tree, int x, int y, double mx, double my, int height) {
        int h = HEAD + rows(of(tree).size(), height) * ROW + 20;
        return mx >= x && mx < x + WIDTH && my >= y && my < y + h;
    }

    Did click(DocTree tree, int x, int y, double mx, double my, int height) {
        if (!over(tree, x, y, mx, my, height)) return Did.NOTHING;
        JsonArray all = of(tree);
        int n = rows(all.size(), height), i = (int) Math.floor((my - y - HEAD) / ROW);
        if (i >= n) return Did.values()[Did.ADD.ordinal() + Math.clamp((int) ((mx - x) / (WIDTH / 3.0)), 0, 2)];
        if (i < 0) return Did.PICKED;
        JsonObject l = all.get(i).getAsJsonObject();
        if (mx >= x + WIDTH - 18) {
            if (!hidden.remove(l)) hidden.add(l);
        } else picked = i;
        return Did.PICKED;
    }

    void render(GuiGraphics g, Font font, DocTree tree, int x, int y, double mx, double my, int height) {
        JsonArray all = of(tree);
        int n = rows(all.size(), height), low = y + HEAD + n * ROW;
        Ui.panel(g, x, y, x + WIDTH, low + 20);
        g.drawString(font, I18n.get("mce.editor.effect.layers"), x + 6, y + 5, Ui.gold());
        for (int i = 0; i < n; i++) {
            JsonObject l = all.get(i).getAsJsonObject();
            int top = y + HEAD + i * ROW;
            boolean hot = mx >= x && mx < x + WIDTH && my >= top && my < top + ROW, off = hidden.contains(l);
            if (i == picked || hot)
                g.fill(x + 2, top, x + WIDTH - 2, top + ROW - 1, i == picked ? Ui.picked() : Ui.HOVER);
            g.fill(x + 5, top + 2, x + 20, top + 17, Ui.inset());
            look(l, g, x + 12.5f, top + 9.5f);
            String shape = l.has("picture")
                    ? "picture"
                    : l.has("shape") ? l.get("shape").getAsString() : "soft";
            String name = I18n.get("mce.editor.value.shape." + shape);
            int color = off ? Ui.off() : i == picked ? Ui.gold() : Ui.text();
            g.drawString(font, Ui.fit(font, name, WIDTH - 46), x + 25, top + 6, color, false);
            Icon.EYE.draw(g, x + WIDTH - 15, top + 5, off ? Ui.off() : hot ? Ui.text() : Ui.soft());
        }
        Icon[] icons = {Icon.PLUS, Icon.COPY, Icon.TRASH};
        for (int i = 0; i < 3; i++) {
            float mid = x + (i + 0.5f) * WIDTH / 3f;
            boolean hot = my >= low && my < low + 20 && Math.abs(mx - mid) < WIDTH / 6f && mx >= x;
            boolean can = i == 2 ? all.size() > 1 : all.size() < MOST;
            int color = !can ? Ui.off() : hot ? Ui.text() : i == 0 ? Ui.green() : i == 2 ? Ui.red() : Ui.soft();
            icons[i].draw(g, mid, low + 10, 9, 0, color, false);
        }
    }

    private static void look(JsonObject layer, GuiGraphics g, float cx, float cy) {
        JsonObject one = new JsonObject();
        JsonArray list = new JsonArray();
        list.add(layer);
        one.add("layers", list);
        EffectDef.CODEC.parse(JsonOps.INSTANCE, one).result().ifPresent(d -> {
            EffectDef.Look look = d.layers().get(0).look();
            EffectSketch.icon(g, look, cx, cy, 13, 0xFF000000 | look.color());
        });
    }
}
