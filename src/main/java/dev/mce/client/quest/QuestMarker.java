package dev.mce.client.quest;

import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Where the quest goes on, in the world (D33): a badge over the place, seen through walls. Out of view
 * it waits at the edge with a pointer. It gets out of the way when one is close or looks right at it.
 */
final class QuestMarker {
    /** Over the heads of those who may stand there. */
    private static final double ABOVE = 2.6;

    private static final double NEAR = 3, SEEN = 7;

    private final Projection screen;

    QuestMarker(Projection screen) {
        this.screen = screen;
    }

    /** @param list the box of the task list on the screen: left, top, right, bottom */
    void render(GuiGraphics g, Minecraft mc, Vec3 target, Sign sign, int[] list, float partial) {
        double far = mc.player.getPosition(partial).distanceTo(target);
        float alpha = (float) Mth.clamp((far - NEAR) / (SEEN - NEAR), 0, 1);
        if (alpha <= 0.02f) return;
        Projection.Spot at = screen.of(g, target.add(0, ABOVE, 0));
        float halfW = g.guiWidth() / 2f, halfH = g.guiHeight() / 2f, x = at.x(), y = at.y();
        float edgeX = halfW - 30, edgeY = halfH * 0.7f;
        boolean aside = at.behind() || Math.abs(x) > edgeX, outside = aside || Math.abs(y) > edgeY;
        // what is behind the back is mirrored; it waits at the side one should turn to
        if (at.behind() && x == 0) x = 1;
        if (aside) {
            x = Math.copySign(edgeX, x);
            // clear of the list of tasks and the chat
            y = at.behind() ? 0 : Mth.clamp(y, -halfH * 0.08f, halfH * 0.35f);
        } else if (outside) {
            y = Math.copySign(edgeY, y);
        }
        float middle = Mth.sqrt(x * x + y * y);
        if (middle < 46) alpha *= 0.35f + 0.65f * middle / 46; // the aim stays clear
        int cx = Math.round(halfW + x), cy = Math.round(halfH + y);
        // it fades out where the list of tasks is: the same arrow is there
        float off = Math.max(Math.max(list[0] - cx, list[1] - cy - (outside ? 0 : 14)), cy - list[3]);
        alpha *= Mth.clamp((off - 6) / 16f, 0, 1);
        if (alpha <= 0.02f) return;
        sign.medal(g, cx, cy, alpha);
        if (outside) {
            float turn = aside ? x < 0 ? -90 : 90 : y < 0 ? 0 : 180;
            int aways = aside ? (int) Math.copySign(18, x) : 0;
            Dots.pointer(g, cx + aways, aside ? cy : cy + (int) Math.copySign(18, y), turn, alpha);
            return;
        }
        String text =
                Component.translatable("mce.quest.distance", Math.round(far)).getString();
        g.pose().pushPose();
        g.pose().translate(Projection.snap(cx - (mc.font.width(text) - 1) / 2f), cy + Sign.MEDAL + 3, 0);
        g.drawString(mc.font, text, 0, 0, Ui.text(Game.bright(), alpha));
        g.pose().popPose();
    }
}
