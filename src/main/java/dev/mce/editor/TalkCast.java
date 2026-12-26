package dev.mce.editor;

import dev.mce.client.NpcLookEvent;
import dev.mce.client.dialogue.Faces;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Cue;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;

/** Everybody of a talk above its page: a face, a name and a colour that is theirs on the whole page (D150). */
final class TalkCast {
    private static final int[] COLORS = {
        0xFFF0B27C, 0xFF9BD98B, 0xFF8FC6FF, 0xFFE9A3CF, 0xFFC3B0F6, 0xFFF0D67E, 0xFF7FD6CF, 0xFFF09A94
    };
    private static final int PLAYER = 0xFFE6E8EE, HIGH = 14, HEAD = 10;

    /** One of them in the strip; "+" is for one more. */
    private record Place(String id, String name, int x, int w) {}

    private final Font font;
    private final UnaryOperator<String> called;
    private final Map<String, ResourceLocation> skins = new HashMap<>();
    private List<String> cast = List.of();
    private List<Place> places = List.of();
    private int y;

    TalkCast(Font font, UnaryOperator<String> called) {
        this.font = font;
        this.called = called;
    }

    static boolean player(String id) {
        return id.equals(Cue.PLAYER);
    }

    /** @param stranger a name in a line that nobody has yet: it can become a character */
    void layout(DocTree tree, String stranger, int x, int y, int right) {
        this.y = y;
        cast = Cast.of(tree.doc);
        List<Place> out = new ArrayList<>();
        List<String> all = new ArrayList<>(List.of(Cue.PLAYER));
        all.addAll(cast);
        int more = 16 + font.width(I18n.get("mce.editor.talk.more")), fresh = stranger == null ? 0 : 20 + font.width(stranger);
        right -= fresh;
        boolean names = all.stream().mapToInt(id -> HEAD + 13 + font.width(called.apply(id))).sum() + more <= right - x;
        for (String id : all) {
            String name = names ? called.apply(id) : "";
            int w = HEAD + 5 + (name.isEmpty() ? 0 : font.width(name) + 4);
            if (x + w + 16 > right) break;
            out.add(new Place(id, name, x, w));
            x += w + 4;
        }
        int w = Math.min(more, right - x);
        out.add(new Place("+", w == more ? I18n.get("mce.editor.talk.more") : "", x, w));
        if (fresh > 0) out.add(new Place("+" + stranger, stranger, x + w + 4, fresh - 4));
        places = out;
    }

    int color(String id) {
        if (player(id)) return PLAYER;
        int i = cast.indexOf(id);
        return i < 0 ? Ui.soft() : COLORS[i % COLORS.length];
    }

    void head(GuiGraphics g, String id, int x, int y, int size) {
        if (id.isEmpty()) return; // a voice nobody has
        ResourceLocation skin = skin(id);
        if (skin != null) Faces.draw(g, skin, x, y, size, 1);
        else Icon.NPC.draw(g, x + size / 2f, y + size / 2f, size - 1, 0, color(id), false);
    }

    private ResourceLocation skin(String id) {
        if (player(id)) return Minecraft.getInstance().player.getSkin().texture();
        ResourceLocation known = skins.get(id);
        if (known != null) return known;
        NpcLookEvent look = NeoForge.EVENT_BUS.post(new NpcLookEvent(id));
        if (look.model() || look.look() == null) return null;
        skins.put(id, look.look().skin());
        return look.look().skin();
    }

    /** Skins may have come, or been changed. */
    void forget() {
        skins.clear();
    }

    /** Who is under the mouse, "+" for the place of one more, else null. */
    String at(double mx, double my) {
        if (my < y || my >= y + HIGH) return null;
        for (Place p : places) if (mx >= p.x && mx < p.x + p.w) return p.id;
        return null;
    }

    /**
     * @param speaks who says or does what is picked, null when nothing is
     */
    void render(GuiGraphics g, int mx, int my, String speaks) {
        String hot = at(mx, my);
        for (Place p : places) {
            boolean fresh = p.id.length() > 1 && p.id.startsWith("+"), more = p.id.startsWith("+"), on = !more && speaks != null && same(p.id, speaks), lit = p.id.equals(hot);
            int color = fresh ? Ui.gold() : more ? Ui.green() : color(p.id);
            if (fresh) Ui.frame(g, p.x, y, p.x + p.w, y + HIGH, Ui.fade(color, 0.6f + 0.4f * (float) Math.sin(Util.getMillis() / 260.0)));
            if (on || lit) g.fill(p.x, y, p.x + p.w, y + HIGH, Ui.fade(color, on ? 0.24f : 0.12f));
            if (on) g.fill(p.x, y + HIGH - 1, p.x + p.w, y + HIGH, color);
            if (more) Icon.PLUS.draw(g, p.x + 2, y + 3, color);
            else head(g, p.id, p.x + 3, y + 2, HEAD);
            int words = more ? lit ? Ui.text() : Ui.soft() : color;
            g.drawString(font, p.name, p.x + (more ? 14 : HEAD + 7), y + 3, words, false);
        }
    }

    static boolean same(String a, String b) {
        return a.equals(b);
    }
}
