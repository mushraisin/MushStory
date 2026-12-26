package dev.mce.client.play;

import dev.mce.client.ui.Game;
import dev.mce.client.ui.GameButton;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.phys.Vec3;

/** What is written about the places of a map: their names on the land and the card of the picked one (D106). */
final class ChartCard {
    static final int WIDE = 176;
    private static final int PAD = 15;

    private final ChartScreen screen;
    private int top, low, buttonX, buttonY;

    ChartCard(ChartScreen screen) {
        this.screen = screen;
    }

    void name(GuiGraphics g, String s, Vec3 at, boolean on, float alpha, List<int[]> taken) {
        Font font = Minecraft.getInstance().font;
        Vec3 under = screen.stage.seen(at.add(0, -0.6, 0));
        int w = Ui.ink(font, s), x = (int) under.x - w / 2, y = (int) under.y + 5;
        if (screen.stage.rise < 60 || x < 4 || y < 4 || x + w > screen.width - 4 || y > screen.height - 34) return;
        if (screen.picked != null && x + w > screen.width - WIDE - 14 && y < low && y > top - 12) return;
        for (int[] b : taken) if (x - 4 < b[2] && x + w + 4 > b[0] && y - 4 < b[3] && y + 11 > b[1]) return;
        taken.add(new int[] {x - 5, y - 4, x + w + 5, y + 11});
        Ui.outlined(g, font, s, x, y, Ui.text(on ? 0xFFFFE6A8 : 0xFFF2F4FA, alpha), Ui.text(0xFF080B14, alpha));
    }

    /** Where the sides of the world are, on the frame of the table. */
    void sides(GuiGraphics g, float alpha) {
        ChartStage s = screen.stage;
        double m = s.land.cells, out = m * 0.035;
        String[] all = I18n.get("mce.play.map.sides").split(" ");
        Vec3[] at = {
            new Vec3(m / 2, 1, -out), new Vec3(m + out, 1, m / 2), new Vec3(m / 2, 1, m + out), new Vec3(-out, 1, m / 2)
        };
        boolean mist = !s.table();
        var font = Minecraft.getInstance().font;
        for (int i = 0; i < Math.min(4, all.length); i++) {
            boolean roams = mist && screen.chart.edges != null;
            Vec3 v = roams ? edge(i) : s.seen(mist ? over(s, at[i], m) : at[i]);
            if (v.z <= 0 || s.rise < 60) continue;
            int x = (int) Math.round(v.x) - Ui.ink(font, all[i]) / 2, y = (int) Math.round(v.y) - Ui.INK / 2;
            if (x < 4 || y < 4 || x > screen.width - 16 || y > screen.height - 34) continue;
            Vec3 moth = s.mothAt == null ? null : s.seen(s.mothAt);
            if (moth != null && Math.hypot(moth.x - v.x, moth.y - 14 - v.y) < 20) continue;
            Ui.outlined(g, font, all[i], x, y, Ui.text(i == 0 ? 0xFFFFB46A : 0xFFD8C8A8, alpha), Ui.text(0xFF080B14, alpha));
        }
    }

    /** A side of the world at the edge of the window: this land goes on, so it has no edge of its own (D139). */
    private Vec3 edge(int side) {
        ChartStage s = screen.stage;
        double a = side * Math.PI / 2, far = s.away * 0.1;
        Vec3 from = s.seen(s.focus), to = s.seen(s.focus.add(Math.sin(a) * far, 0, -Math.cos(a) * far));
        double dx = to.x - from.x,
                dy = to.y - from.y,
                x = screen.width / 2.0,
                y = (screen.height - 34) / 2.0; // over the row of keys
        double k = Math.min((x - 14) / Math.max(1e-3, Math.abs(dx)), (y - 12) / Math.max(1e-3, Math.abs(dy)));
        return new Vec3(x + dx * k, y + dy * k, 1);
    }

    /** As high as the land at its edge, so that the letter does not stand on it. */
    private static Vec3 over(ChartStage s, Vec3 at, double m) {
        double x = Math.clamp(at.x, 6, m - 7), z = Math.clamp(at.z, 6, m - 7);
        return at.with(net.minecraft.core.Direction.Axis.Y, s.ground(x, z).y + 1);
    }

    void draw(GuiGraphics g, float alpha, int mx, int my) {
        Font font = Minecraft.getInstance().font;
        ChartView.Place picked = screen.picked;
        int room = WIDE - 2 * PAD, x = screen.width - WIDE - 12;
        List<FormattedCharSequence> name = font.split(Component.literal(picked.name()), room);
        List<FormattedCharSequence> about =
                picked.about().isEmpty() ? List.of() : font.split(Component.literal(picked.about()), room);
        if (about.size() > 8) about = about.subList(0, 8);
        boolean goes = screen.goes(picked), here = screen.here(picked);
        int h = PAD * 2 + name.size() * 11 + (about.isEmpty() ? 0 : about.size() * 10 + 6) + 20 + 24;
        int y = Math.max(16, (screen.height - h) / 2 - 10);
        top = y;
        low = y + h;
        for (int i = 0, from = x - 50; from + i < screen.width; i++) // the words stand in the dark
        g.fill(from + i, 0, from + i + 1, screen.height, Ui.fade(0xFF030407, Math.min(0.9f, i / 60f) * alpha));
        int ty = y + PAD;
        for (var s : name) {
            Game.words(g, font, s, x + PAD, ty, Ui.text(Game.shine(), alpha));
            ty += 11;
        }
        int line = name.stream().mapToInt(font::width).max().orElse(0);
        g.fill(x + PAD, ty, x + PAD + line, ty + 1, Ui.fade(0xFFE8A850, alpha));
        ty += 4;
        for (var s : about) {
            Game.words(g, font, s, x + PAD, ty + 3, Ui.text(Game.text(), alpha));
            ty += 10;
        }
        ty += about.isEmpty() ? 3 : 9;
        String way = here
                ? I18n.get("mce.play.map.here")
                : screen.inWorld() ? I18n.get("mce.play.map.far", Math.round(screen.far(picked))) : "";
        Game.words(g, font, way, x + PAD, ty, Ui.text(Game.soft(), alpha));
        buttonX = x + PAD;
        buttonY = y + h - PAD - 18;
        boolean lit = goes && button(mx, my);
        String does =
                screen.noAge > 0 ? screen.no : I18n.get(picked.travel() ? "mce.play.map.go" : "mce.play.map.no.way");
        if (screen.noAge > 0 || !picked.travel()) {
            Game.words(
                    g, font, does, buttonX, buttonY + 5, Ui.text(screen.noAge > 0 ? Game.red() : Game.muted(), alpha));
            return;
        }
        GameButton.face(g, buttonX, buttonY, buttonX + room, buttonY + 18, goes, lit, false);
        int color = GameButton.words(goes, lit);
        Game.words(g, font, does, buttonX + (room - Ui.ink(font, does)) / 2, buttonY + 5, color);
    }

    boolean button(double mx, double my) {
        return screen.picked != null
                && screen.noAge == 0
                && mx >= buttonX
                && my >= buttonY
                && mx < buttonX + WIDE - 2 * PAD
                && my < buttonY + 18;
    }

    static net.minecraft.world.item.ItemStack head(ChartView.Other o) {
        var s = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PLAYER_HEAD);
        var info = net.minecraft.client.Minecraft.getInstance()
                .getConnection()
                .getPlayerInfo(java.util.UUID.fromString(o.id()));
        if (info != null)
            s.set(
                    net.minecraft.core.component.DataComponents.PROFILE,
                    new net.minecraft.world.item.component.ResolvableProfile(info.getProfile()));
        return s;
    }

    /** At the lower edge: what the mouse does. */
    void keys(GuiGraphics g, float alpha) {
        List<Keys.Does> all = new ArrayList<>();
        var options = Minecraft.getInstance().options;
        all.add(new Keys.Does(options.keyAttack, I18n.get("mce.play.map.move")));
        all.add(new Keys.Does(options.keyUse, I18n.get("mce.play.map.turn")));
        if (screen.chart.edges != null && !screen.goes(screen.picked))
            all.add(new Keys.Does(options.keyJump, I18n.get("mce.play.map.home")));
        if (screen.goes(screen.picked)) all.add(new Keys.Does(options.keyJump, I18n.get("mce.play.map.go")));
        if (screen.view.next(screen.chart) != null)
            all.add(new Keys.Does(options.keyPlayerList, I18n.get("mce.play.map.next")));
        Keys.row(g, Minecraft.getInstance().font, screen.width / 2, screen.height - 22, alpha, all);
    }
}
