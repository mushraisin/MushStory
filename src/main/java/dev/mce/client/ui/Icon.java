package dev.mce.client.ui;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

/**
 * Small smooth pictures in one style (D34), white and tinted when drawn. Made by {@code
 * tools/make_icons.py} in this very order; run it after adding one here.
 */
public enum Icon {
    TALK,
    KILL,
    COLLECT,
    REACH,
    GOAL,
    STAR,
    CHECK,
    CROSS,
    PLUS,
    UP,
    NEXT,
    OPEN,
    CLOSED,
    LINK,
    FIELD,
    PLAY,
    PAUSE,
    RECORD,
    LOOP,
    HOLD,
    SAVE,
    BACK,
    PENCIL,
    TRASH,
    FOLDER,
    COPY,
    MIRROR,
    CAMERA,
    EYE,
    NPC,
    QUEST,
    SCENE,
    ANIMATION,
    TRIGGER,
    VARIABLES,
    CHOICE,
    BRANCH,
    END,
    START,
    SET,
    GIVE,
    WAIT,
    LEAD,
    TELEPORT,
    SPAWN,
    DESPAWN,
    REVEAL,
    CHECKPOINT,
    SOUND,
    TEXT,
    WORLD,
    SPARK,
    MOUSE_LEFT,
    MOUSE_RIGHT,
    WARNING,
    ARROW,
    POINTER,
    ALERT,
    NOTE,
    LOCK,
    TURN,
    MOVE,
    AXES,
    BONE,
    BIND,
    EASE,
    THING,
    EFFECT,
    SEARCH,
    RIDDLE,
    PEAK,
    WALK,
    WAVE,
    SHAKE,
    HUG,
    PAT,
    PUSH,
    SIT,
    PUT,
    LEAVE,
    FACE,
    UNDO,
    REDO,
    MAGNET,
    FIRST,
    LAST,
    SCISSORS,
    MARK,
    FIT,
    GROW,
    SHRINK,
    SKY,
    PLANET,
    BREAK;

    /** Width and height of an icon. */
    public static final int SIZE = 9;
    /** How far a badge reaches from its middle. */
    public static final int BADGE = 11;

    private static final int CELL = 13, COLUMNS = 12, ROWS = 8;
    /** The same pictures for every GUI scale, so they are never squeezed. */
    private static final ResourceLocation[] SHEETS = new ResourceLocation[6];

    static {
        for (int i = 0; i < SHEETS.length; i++) {
            SHEETS[i] = ResourceLocation.fromNamespaceAndPath("mce", "textures/gui/icons_" + (i + 1) + ".png");
        }
    }

    /** The icon with this name, or another one when there is none. */
    public static Icon of(String name, Icon other) {
        for (Icon i : values()) if (i.name().equalsIgnoreCase(name)) return i;
        return other;
    }

    /** On a panel, the upper left corner at {@code x, y}. */
    public void draw(GuiGraphics g, int x, int y, int color) {
        draw(g, x + SIZE / 2f, y + SIZE / 2f, SIZE, 0, color, false);
    }

    /** Over the world: with a soft dark edge. */
    public void edged(GuiGraphics g, int x, int y, int color) {
        draw(g, x + SIZE / 2f, y + SIZE / 2f, SIZE, 0, color, true);
    }

    /**
     * @param cx,cy the middle
     * @param size how wide the icon is
     * @param turn degrees clockwise
     */
    public void draw(GuiGraphics g, float cx, float cy, float size, float turn, int color, boolean edged) {
        var pose = g.pose();
        pose.pushPose();
        pose.translate(cx, cy, 0);
        if (turn != 0) pose.mulPose(Axis.ZP.rotationDegrees(turn));
        pose.scale(size / SIZE, size / SIZE, 1);
        // the sheet whose dots are the size of the dots of the screen; turned ones need finer dots
        int s = Mth.clamp(Mth.ceil(dots(g) * (turn == 0 ? 1 : 1.5f) - 0.05f), 1, SHEETS.length);
        pose.translate(-CELL / 2f, -CELL / 2f, 0);
        int cell = CELL * s, u = ordinal() % COLUMNS * cell, v = (ordinal() / COLUMNS + (edged ? ROWS : 0)) * cell;
        RenderSystem.enableBlend();
        g.setColor(
                (color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f, (color >>> 24) / 255f);
        g.blit(SHEETS[s - 1], 0, 0, CELL, CELL, u, v, cell, cell, COLUMNS * cell, 2 * ROWS * cell);
        g.setColor(1, 1, 1, 1);
        pose.popPose();
    }

    /** How many dots of the screen one unit takes here. */
    static float dots(GuiGraphics g) {
        var at = g.pose().last().pose();
        return (float) (Minecraft.getInstance().getWindow().getGuiScale() * Math.hypot(at.m00(), at.m01()));
    }

    /** The icon on a dark disc with a thin ring. */
    public void badge(GuiGraphics g, float cx, float cy, int color, float alpha) {
        Ui.disc(g, cx, cy, BADGE + 0.6f, Ui.fade(0x50000000, alpha));
        Ui.disc(g, cx, cy, BADGE, Ui.fade(Ui.deep(0xE6), alpha));
        Ui.ring(g, cx, cy, BADGE - 1, 1, 0, 360, Ui.fade(color, alpha));
        draw(g, cx, cy, 11, 0, Ui.fade(color, alpha), false);
    }
}
