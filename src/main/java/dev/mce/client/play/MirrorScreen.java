package dev.mce.client.play;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Hero;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.Vec3;

/** A mirror is covered with mist; the player wipes it away and sees who is far, as they are (D105). */
final class MirrorScreen extends FarScreen {
    private static final int CELL = 3, HAND = 13;
    /** So much of the glass has to be clear. */
    private static final double SEEN = 0.5;

    private static final ResourceLocation CANDLE =
            ResourceLocation.fromNamespaceAndPath("mce", "textures/item/candle_lit.png");
    private static final ResourceLocation WALL =
            ResourceLocation.withDefaultNamespace("textures/block/deepslate_tiles.png");

    private final int across, down;
    private final float[] mist;
    private FarContact who;
    private HeroFigure figure;
    private boolean wiping, begun;
    private double hx, hy;
    private float turn;
    private int rubbed;

    MirrorScreen(FarView view, String look, FarContact call) {
        super(view, "mirror", look, call);
        across = this.look.w / CELL + 1;
        down = this.look.h / CELL + 1;
        mist = new float[across * down];
        java.util.Arrays.fill(mist, 1);
        if (!people().isEmpty()) show(people().get(0));
        else { // like any mirror
            Optional<ResourceLocation> none = Optional.empty();
            figure = new HeroFigure(view.tools, new HeroCard(0, Hero.ME, "", "", none, none, none, null));
        }
    }

    private void show(FarContact c) {
        if (figure != null) figure.gone();
        who = c;
        begun = false;
        java.util.Arrays.fill(mist, 1);
        Optional<ResourceLocation> none = Optional.empty();
        figure = c.npc().isEmpty()
                ? null
                : new HeroFigure(view.tools, new HeroCard(0, c.npc(), c.called(), "", none, none, none, null));
    }

    private double clear() {
        int all = 0, free = 0;
        for (int i = 0; i < mist.length; i++)
            if (look.glass(i % across * CELL + 1, i / across * CELL + 1)) {
                all++;
                if (mist[i] < 0.5f) free++;
            }
        return all == 0 ? 0 : free / (double) all;
    }

    @Override
    public void tick() {
        super.tick();
        boolean talks = talks();
        for (int i = 0; i < mist.length; i++)
            mist[i] = talks || begun ? mist[i] * 0.93f : Math.min(1, mist[i] + 0.0035f); // the glass clouds over again
        if (rubbed > 0) rubbed--;
        if (begun || talks || clear() < SEEN) return;
        begun = true;
        MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.8f, 0.8f);
        if (who != null && who.talk() && (who.calls() || !who.talked())) connect(who);
    }

    @Override
    protected void over() {
        super.over();
        begun = true; // they are still seen until the player goes or takes another one
    }

    @Override
    public void removed() {
        if (figure != null) figure.gone();
        figure = null;
    }

    // --- the panel ---

    @Override
    protected String idle() {
        if (begun && who == null) return I18n.get("mce.play.far.nobody");
        if (begun) return asked > 0 ? "..." : who.called();
        return I18n.get("mce.play.far.wipe");
    }

    @Override
    protected String label(FarContact c) {
        return begun && chosen(c) && c.talk() ? I18n.get("mce.play.far.talk") : null;
    }

    @Override
    protected boolean chosen(FarContact c) {
        return who != null && c.key().equals(who.key());
    }

    @Override
    protected void choose(FarContact c) {
        if (!chosen(c)) show(c);
        else if (begun && c.talk()) connect(c);
    }

    @Override
    protected List<String> keys() {
        return List.of();
    }

    // --- the hand ---

    @Override
    protected boolean handled(double mx, double my) {
        int m = talks() ? -1 : medalAt(mx, my);
        if (m >= 0) {
            MceSounds.play(SoundEvents.CHAIN_HIT, 1.4f, 0.4f);
            choose(people().get(m));
            return true;
        }
        hx = across(mx);
        hy = down(my);
        wiping = !talks() && hx >= 0 && hy >= 0 && hx < look.w && hy < look.h; // may begin at the frame
        if (wiping) wipe(hx, hy);
        return wiping;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (!wiping) return true;
        double x = across(mx), y = down(my);
        int steps = 1 + (int) (Math.hypot(x - hx, y - hy) / 4);
        for (int i = 1; i <= steps; i++) wipe(hx + (x - hx) * i / steps, hy + (y - hy) * i / steps);
        hx = x;
        hy = y;
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        wiping = false;
        return true;
    }

    private void wipe(double x, double y) {
        for (int i = 0; i < mist.length; i++) {
            double d = Math.hypot(i % across * CELL + 1.5 - x, i / across * CELL + 1.5 - y);
            if (d < HAND) mist[i] = Math.min(mist[i], (float) Math.max(0, (d - HAND * 0.6) / HAND));
        }
        if (rubbed > 0) return;
        rubbed = 5;
        MceSounds.play(SoundEvents.BRUSH_GENERIC, 1.5f, 0.35f);
    }

    // --- the picture ---

    @Override
    protected int accent() {
        return 0xFFF0B45A;
    }

    @Override
    protected int left() {
        return Math.round(width * 0.15f);
    }

    @Override
    protected int top() {
        return (height - high()) / 2;
    }

    @Override
    protected void room(GuiGraphics g, float alpha, float partial) {
        double time = net.minecraft.Util.getMillis() % 1_000_000 / 1000.0;
        double flick = 0.92 + 0.05 * Math.sin(time * 11) + 0.04 * Math.sin(time * 23);
        float dot = dot(), size = 32 * dot;
        int table = height - Math.round(26 * dot), cx = Math.round(left() * 0.5f - size / 2), cy = table + 8;
        var candle = new FarRoom.Light(cx + size / 2, cy - size * 0.78, width * 1.05, 1.25f, 0.68f, 0.3f).dim(flick);
        FarRoom.blocks(g, "deepslate_bricks", 0, 0, width, table, dot, List.of(candle), 1.25);
        FarRoom.table(g, "dark_oak_planks", width, height, table, dot, List.of(candle));
        g.fillGradient(0, height / 2, width, height, 0x00000000, 0x90000000);
        FarLook.glow(g, (int) candle.x(), (int) candle.y(), Math.round(size * 1.5f), 0xFFFFA040, (float) (0.5 * flick));
        g.pose().pushPose();
        g.pose().translate(cx, cy - size, 0);
        g.pose().scale(2 * dot, 2 * dot, 1);
        g.blit(CANDLE, 0, 0, 0, 0, 16, 16, 16, 16);
        g.pose().popPose();
        FarRoom.dust(g, width, height, candle, alpha);
        medals(g, alpha);
    }

    private static final int MEDAL = 26;

    @Override
    protected boolean centred() {
        return true;
    }

    private int[] medal(int i) {
        return new int[] {Math.round(left() * 0.5f / dot()) - MEDAL / 2, 14 + i * (MEDAL + 12)};
    }

    /** Everybody who can be seen in it hangs on a chain beside it. */
    private void medals(GuiGraphics g, float alpha) {
        List<FarContact> all = people();
        if (call != null || all.size() < 2) return;
        g.pose().pushPose();
        g.pose().scale(dot(), dot(), 1);
        for (int i = 0; i < Math.min(5, all.size()); i++) {
            FarContact c = all.get(i);
            int[] at = medal(i);
            boolean on = chosen(c), over = i == medalAt(mouse[0], mouse[1]);
            int x = at[0], y = at[1], m = MEDAL, mid = x + m / 2;
            for (int k = i == 0 ? 0 : y - 12; k < y; k += 4) g.fill(mid - 1, k, mid + 1, k + 2, 0xFF8A5A18);
            int rim = on ? 0xFFFFE08A : over ? 0xFFF0B45A : 0xFF9A6A20;
            g.fill(x + 2, y, x + m - 2, y + m, rim);
            g.fill(x, y + 2, x + m, y + m - 2, rim);
            g.fill(x + 2, y + m - 1, x + m - 2, y + m, 0xFF5A3610);
            g.fill(x + 3, y + 2, x + m - 3, y + m - 2, 0xFF0A0E1C);
            g.fill(x + 2, y + 3, x + m - 2, y + m - 3, 0xFF0A0E1C);
            float light = on || over ? 1 : 0.55f;
            if (!c.skin().isEmpty())
                dev.mce.client.dialogue.Faces.draw(
                        g, client.faces().texture(c.skin()), x + 5, y + 5, 16, light * alpha);
            else {
                String first = c.called().isEmpty() ? "?" : c.called().substring(0, 1);
                dev.mce.client.ui.Game.words(g, font, first, x + m / 2 - 2, y + m / 2 - 3, 0xFFFFE2A0);
            }
            if (c.talk() && !c.talked()) g.fill(x + m - 5, y + 1, x + m, y + 6, 0xFFFFC45A);
        }
        g.flush();
        g.pose().popPose();
    }

    private int medalAt(double mx, double my) {
        if (call != null || people().size() < 2) return -1;
        mx /= dot();
        my /= dot();
        for (int i = 0; i < Math.min(5, people().size()); i++) {
            int[] at = medal(i);
            if (mx >= at[0] && mx < at[0] + MEDAL && my >= at[1] && my < at[1] + MEDAL) return i;
        }
        return -1;
    }

    private final double[] mouse = new double[2];

    @Override
    public void mouseMoved(double mx, double my) {
        mouse[0] = mx;
        mouse[1] = my;
    }

    @Override
    protected void device(GuiGraphics g, int x, int y, int mx, int my, float partial) {
        double time = net.minecraft.Util.getMillis() % 1_000_000 / 1000.0;
        clip(g, 0, 0, look.w, look.h);
        mask(g, x, y);
        room(g, x, y, time);
        if (figure != null) figure(g, x, y, mx, my);
        var pose = g.pose();
        pose.pushPose();
        pose.translate(0, 0, 180);
        dim(g, x, y);
        mist(g, x, y, time);
        g.flush();
        g.disableScissor();
        pose.translate(0, 0, 80); // before all that is only in the glass
        look.shine(g, x, y);
        look.draw(g, x, y);
        g.flush();
        pose.popPose();
    }

    /** Nothing that comes next is drawn beside the glass: the place there is taken already. */
    private void mask(GuiGraphics g, int x, int y) {
        g.flush();
        RenderSystem.colorMask(false, false, false, false);
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        for (int i = 0; i < look.h; i++) {
            int a = look.from[i], b = look.to[i];
            if (b <= a) g.fill(x, y + i, x + look.w, y + i + 1, 0xFFFFFFFF);
            else {
                g.fill(x, y + i, x + a, y + i + 1, 0xFFFFFFFF);
                g.fill(x + b, y + i, x + look.w, y + i + 1, 0xFFFFFFFF);
            }
        }
        g.flush();
        g.pose().popPose();
        RenderSystem.colorMask(true, true, true, true);
    }

    private int[] middle() {
        return look.part("glass");
    }

    /** A dark wall and a candle somewhere behind them. */
    private void room(GuiGraphics g, int x, int y, double time) {
        g.setColor(0.72f, 0.76f, 0.95f, 1);
        g.blit(WALL, x, y, 0, 0, look.w, look.h, 32, 32);
        g.setColor(1, 1, 1, 1);
        g.pose().pushPose();
        g.pose().translate(0, 0, 1);
        int[] m = middle();
        g.fillGradient(x, y, x + look.w, y + look.h, 0x300A1024, 0xC0060912);
        float flick = (float) (0.55 + 0.05 * Math.sin(time * 11) + 0.04 * Math.sin(time * 23));
        FarLook.glow(g, x + m[0] - 34, y + m[1] - 26, 62, 0xFFFFA04A, flick);
        g.pose().popPose();
    }

    private void figure(GuiGraphics g, int x, int y, int mx, int my) {
        int[] m = middle();
        float to = (float) Math.toDegrees(Math.atan2(mx - x - m[0], 260));
        turn += (Math.clamp(to, -28, 28) - turn) * 0.08f;
        float size = 98;
        figure.put(Vec3.ZERO, 180 + turn * 0.3f, 180 + turn, 0);
        g.flush();
        var pose = g.pose();
        pose.pushPose();
        pose.translate(x + m[0] + 0.5, y + m[1] + 118, 70);
        pose.scale(size, size, -size * 0.5f);
        pose.mulPose(Axis.ZP.rotationDegrees(180));
        Lighting.setupForEntityInInventory();
        var all = minecraft.getEntityRenderDispatcher();
        all.setRenderShadow(false);
        RenderSystem.runAsFancy(() -> figure.draw(Vec3.ZERO, pose, g.bufferSource(), 0xF000F0));
        g.flush();
        all.setRenderShadow(true);
        pose.popPose();
        Lighting.setupFor3DItems();
    }

    /** The glass is darker to its edge. */
    private void dim(GuiGraphics g, int x, int y) {
        g.drawManaged(() -> darker(g, x, y));
    }

    private void darker(GuiGraphics g, int x, int y) {
        for (int i = 0; i < look.h; i++) {
            if (look.to[i] <= look.from[i]) continue;
            g.fill(x + look.from[i], y + i, x + look.to[i], y + i + 1, Ui.fade(0xFF10204A, 0.16f + 0.3f * i / look.h));
            for (int k = 0; k < 7; k++) {
                int c = Ui.fade(0xFF02040A, 0.08f);
                g.fill(x + look.from[i], y + i, x + look.from[i] + 2 * k, y + i + 1, c);
                g.fill(x + look.to[i] - 2 * k, y + i, x + look.to[i], y + i + 1, c);
            }
        }
    }

    private void mist(GuiGraphics g, int x, int y, double time) {
        for (int i = 0; i < mist.length; i++) {
            if (mist[i] < 0.02f) continue;
            int cx = i % across * CELL, cy = i / across * CELL;
            int far = CELL - 1;
            if (!look.glass(cx, cy)
                    && !look.glass(cx + far, cy + far)
                    && !look.glass(cx + far, cy)
                    && !look.glass(cx, cy + far)) continue;
            double soft = 0.5
                    + 0.25 * Math.sin(cx * 0.045 + time * 0.35) * Math.sin(cy * 0.06 - time * 0.22)
                    + 0.14 * Math.sin(cx * 0.13 - cy * 0.11 + time * 0.3);
            int c = Ui.mix(0xFF7E9CC0, 0xFFD6E6F6, (float) soft);
            g.fill(x + cx, y + cy, x + cx + CELL, y + cy + CELL, Ui.fade(c, mist[i] * (float) (0.72 + 0.24 * soft)));
        }
    }
}
