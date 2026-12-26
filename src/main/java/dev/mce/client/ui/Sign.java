package dev.mce.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.MceServices;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

/**
 * Small pictures of the game part (D92), in the size and the manner of the hearts: one dot is one unit of the GUI, they
 * have their own colours and are never turned or stretched. The editor has {@link Icon}. Made by {@code
 * tools/make_signs.py}, each is a sprite a resource pack can replace.
 */
public enum Sign {
    CHECK,
    CROSS,
    STAR,
    EYE,
    ALERT,
    TALK,
    KILL,
    COLLECT,
    REACH,
    GOAL,
    NOTE,
    QUEST,
    CLOCK,
    LEAD,
    NEXT,
    UP,
    SCENE,
    MOUSE_LEFT,
    MOUSE_RIGHT,
    BACK,
    HAND,
    SKULL,
    NPC,
    HOURGLASS;

    /** Width and height of a sign. */
    public static final int SIZE = 9;
    /** How far a medal reaches from its middle. */
    public static final float MEDAL = 11.5f;

    private static final int PLACE = 13;
    private final Map<String, ResourceLocation> sprites = new HashMap<>();

    /** A style may have small pictures of its own in a folder. */
    private ResourceLocation sprite() {
        return sprites.computeIfAbsent(
                MceServices.look().style().signs(),
                of -> ResourceLocation.fromNamespaceAndPath(
                        "mce", "sign/" + (of.isEmpty() ? "" : of + "/") + name().toLowerCase(Locale.ROOT)));
    }

    /** Drawn larger by whole dots, around {@code x, y}. */
    public void large(GuiGraphics g, float x, float y, int times, float alpha) {
        g.pose().pushPose();
        g.pose().translate(x - SIZE * times / 2f, y - SIZE * times / 2f, 0);
        g.pose().scale(times, times, 1);
        draw(g, 0, 0, alpha, false);
        g.pose().popPose();
    }

    /** @param x,y the upper left corner of the 9 x 9 place */
    public void draw(GuiGraphics g, int x, int y, float alpha) {
        draw(g, x, y, alpha, false);
    }

    /** @param dim not reached, not known, not needed */
    public void draw(GuiGraphics g, int x, int y, float alpha, boolean dim) {
        float light = dim ? 0.42f : 1;
        RenderSystem.enableBlend();
        g.setColor(light, light, light, alpha);
        int off = (PLACE - SIZE) / 2;
        g.blitSprite(sprite(), x - off, y - off, PLACE, PLACE);
        g.setColor(1, 1, 1, 1);
    }

    /** The middle dot of the sign lies on the dot {@code x, y}. */
    public void at(GuiGraphics g, int x, int y, float alpha) {
        draw(g, x - SIZE / 2, y - SIZE / 2, alpha, false);
    }

    /** In a small round frame; its middle dot is {@code x, y}. */
    public void medal(GuiGraphics g, int x, int y, float alpha) {
        Game.part(g, "medal_small", x - 11, y - 11, x + 12, y + 12, alpha);
        at(g, x, y, alpha);
    }
}
