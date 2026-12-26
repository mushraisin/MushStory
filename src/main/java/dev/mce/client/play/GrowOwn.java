package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

/**
 * Skills over a picture of the author (D197): no moth, no glass. Everything seen is a file of {@code textures/gui/grow/own},
 * the signs are items, and where a skill stands is told by the story.
 */
final class GrowOwn implements GrowPlace {
    /** How much of the width belongs to the skills; the words are beside. */
    static final double PART = 0.66;

    static final int TRAY = 44, SKILL = 26, HOLE = 12, TOKEN = 26;

    private final GrowLook all;
    private int width, height, first;
    private int[][] at = {};
    private GrowLook.Memory held;

    GrowOwn(GrowLook all) {
        this.all = all;
    }

    private static ResourceLocation picture(String name) {
        return ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/grow/own/" + name + ".png");
    }

    @Override
    public void fit(int width, int height) {
        this.width = width;
        this.height = height;
        at = new int[all.skills()][];
        for (int i = 0; i < at.length; i++) {
            double[] p = where(all.skill(i), i, at.length);
            at[i] = new int[] {(int) (p[0] * width * PART), (int) (p[1] * (height - TRAY))};
        }
    }

    /** Parts of the picture from 0 to 1; without a place of its own a skill stands in a ring with the others. */
    static double[] where(JsonObject skill, int i, int of) {
        if (skill.has("at")) {
            JsonArray a = skill.getAsJsonArray("at");
            return new double[] {a.get(0).getAsDouble(), a.get(1).getAsDouble()};
        }
        if (of < 4) return new double[] {(i + 1.0) / (of + 1), 0.48};
        double turn = Math.PI * 2 * i / of - Math.PI / 2;
        return new double[] {0.5 + 0.34 * Math.cos(turn), 0.47 + 0.33 * Math.sin(turn)};
    }

    static ItemStack sign(JsonObject skill) {
        var id = ResourceLocation.tryParse(GrowLook.string(skill, "item", "minecraft:nether_star"));
        return id == null ? ItemStack.EMPTY : new ItemStack(BuiltInRegistries.ITEM.get(id));
    }

    @Override
    public void fill(boolean once) {}

    // --- under the mouse ---

    private int holeX(int s, int i) {
        return at[s][0] - (all.holds(s) * (HOLE + 2) - 2) / 2 + i * (HOLE + 2);
    }

    private int holeY(int s) {
        return at[s][1] + SKILL / 2 + 3;
    }

    @Override
    public int cell(double x, double y) {
        for (int s = 0; s < at.length; s++)
            for (int i = 0; i < all.holds(s); i++)
                if (x >= holeX(s, i) && x < holeX(s, i) + HOLE && y >= holeY(s) && y < holeY(s) + HOLE) return s * 3 + i;
        return -1;
    }

    @Override
    public int skill(double x, double y) {
        for (int s = 0; s < at.length; s++)
            if (Math.abs(x - at[s][0]) <= SKILL / 2.0 + 9 && y >= at[s][1] - SKILL / 2.0 - 2 && y < holeY(s) + HOLE + 14)
                return s;
        return -1;
    }

    private int room() {
        return Math.max(1, (int) ((width - 40) / (double) TOKEN));
    }

    private int trayX(int many) {
        return (width - Math.min(many, room()) * TOKEN) / 2;
    }

    private List<GrowLook.Memory> lying() {
        List<GrowLook.Memory> free = all.free();
        free.remove(held);
        return free;
    }

    @Override
    public GrowLook.Memory at(double x, double y) {
        List<GrowLook.Memory> free = lying();
        int i = (int) Math.floor((x - trayX(free.size())) / TOKEN);
        if (y < height - TRAY + 6 || i < 0 || i >= room() || i + first >= free.size()) return null;
        return free.get(i + first);
    }

    // --- seen ---

    @Override
    public float draw(GuiGraphics g, Hand hand, float dt, float age) {
        float alpha = Ui.settle(Math.min(1, age / 0.5f));
        held = hand.held;
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        cover(g, alpha);
        skills(g, hand.skill, alpha);
        List<GrowLook.Memory> free = lying();
        first = Mth.clamp(first, 0, Math.max(0, free.size() - room()));
        if (free.isEmpty()) return alpha;
        int n = Math.min(free.size(), room()), x = trayX(free.size()), y = height - TRAY + 10;
        Game.inset(g, x - 5, y - 5, x + n * TOKEN + 3, y + 27);
        GrowLook.Memory over = held == null ? at(hand.x, hand.y) : null;
        for (int i = 0; i < n; i++) {
            GrowLook.Memory m = free.get(first + i);
            token(g, m, x + i * TOKEN + 4, y + (m == over ? 0 : 2), alpha);
        }
        return alpha;
    }

    /** The picture fills the window whatever shape it has; it is cut, not pressed. */
    private void cover(GuiGraphics g, float alpha) {
        double k = Math.max(width / 16.0, height / 9.0);
        int w = (int) Math.ceil(k * 16), h = (int) Math.ceil(k * 9);
        g.setColor(1, 1, 1, alpha);
        g.blit(picture("back"), (width - w) / 2, (height - h) / 2, w, h, 0, 0, 1, 1, 1, 1);
        g.setColor(1, 1, 1, 1);
    }

    private void skills(GuiGraphics g, int over, float alpha) {
        Font font = Minecraft.getInstance().font;
        for (int s = 0; s < at.length; s++) {
            int x = at[s][0], y = at[s][1], y0 = y - SKILL / 2;
            RenderSystem.enableBlend();
            g.setColor(1, 1, 1, alpha);
            g.blit(picture(s == over ? "skill_on" : "skill"), x - SKILL / 2, y0, SKILL, SKILL, 0, 0, 1, 1, 1, 1);
            for (int i = 0; i < all.holds(s); i++)
                g.blit(picture("hole"), holeX(s, i), holeY(s), HOLE, HOLE, 0, 0, 1, 1, 1, 1);
            g.setColor(1, 1, 1, 1);
            if (alpha < 0.5f) continue;
            g.renderItem(sign(all.skill(s)), x - 8, y - 8);
            for (int i = 0; i < all.holds(s); i++) {
                var m = all.in(s, i);
                if (m != null && m != held) GrowCard.sign(g, all.kind(m.kind), holeX(s, i) + 2, holeY(s) + 2);
            }
            String name = Ui.fit(font, all.text(all.skill(s).get("name").getAsString()), 110);
            int w = Ui.ink(font, name) + 22, px = Mth.clamp(x - w / 2, 4, Math.max(4, (int) (width * PART) - w));
            Game.plate(g, font, name, px, holeY(s) + HOLE + 2, s == over ? Game.gold() : Game.soft(), alpha);
        }
    }

    /** What goes into a skill: the sign of its kind, and how much of it is left. */
    private void token(GuiGraphics g, GrowLook.Memory m, int x, int y, float alpha) {
        if (alpha < 0.5f) return;
        g.renderItem(GrowCard.item(all.kind(m.kind)), x, y);
        int c = 0xFF000000 | all.color(m.kind);
        g.fill(x, y + 18, x + 16, y + 20, 0xFF14161F);
        g.fill(x, y + 18, x + (int) Math.ceil(16 * m.left), y + 20, c);
    }

    @Override
    public void held(GuiGraphics g, GrowLook.Memory m, float x, float y, float alpha) {
        token(g, m, Math.round(x) - 8, Math.round(y) - 8, alpha);
    }

    @Override
    public boolean holds() {
        return true;
    }

    @Override
    public boolean covers() {
        return true;
    }

    @Override
    public int cardX() {
        return (int) (width * PART) + 10;
    }

    @Override
    public int cardY() {
        return (height - TRAY) / 2;
    }

    @Override
    public void scroll(int by) {
        first += by;
    }

    @Override
    public void close() {
        all.close();
    }
}
