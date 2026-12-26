package dev.mce.client.play;

import dev.mce.client.ui.Keys;
import dev.mce.runtime.play.HideBlocks;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/** The keys for a place to hide the player looks at (D110). */
final class HideHint {
    /** Blocks besides wardrobes; null while hiding is not a part of the story, then only wardrobes are named. */
    private List<String> blocks;

    private int how;
    private float alpha;

    void allow(List<String> blocks) {
        this.blocks = blocks;
    }

    void tick(LocalPlayer p, boolean free) {
        int now = 0;
        if (free
                && !p.isSpectator()
                && Minecraft.getInstance().hitResult instanceof BlockHitResult hit
                && hit.getType() == HitResult.Type.BLOCK) {
            now = HideBlocks.how(p.level().getBlockState(hit.getBlockPos()), blocks == null ? List.of() : blocks);
            if (now == 2 && blocks == null || now == 1 && p.isShiftKeyDown()) now = 0;
        }
        if (now > 0) how = now;
        alpha = Math.clamp(alpha + (now > 0 ? 0.2f : -0.25f), 0, 1);
    }

    void render(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (alpha <= 0.05f || mc.screen != null) return;
        Keys.Does in = new Keys.Does(mc.options.keyUse, I18n.get("mce.play.hide.in"));
        List<Keys.Does> does = how == 1 ? List.of(in) : List.of(new Keys.Does(mc.options.keyShift, "+"), in);
        Keys.row(g, mc.font, g.guiWidth() / 2, g.guiHeight() - Keys.LOW, alpha, does);
    }
}
