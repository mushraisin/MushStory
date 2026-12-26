package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;

/** The name of a chapter or an ending on a wall in the dark (D107): the moth flies along it and its letters light up. */
final class TitleView extends PlayView {
    private static final int LINE = 13, LEAST = 84, COMES = 14, OUT = 18;

    private final PlayTools tools;
    private WallStage stage;
    private LightTitle light;
    private String text, sub;
    private int ticks, age;
    private long last;
    private int low;
    private double wide, middleX, middleY, flown;
    /** Where the moth goes, in blocks of the wall, and how long the whole way is. */
    private final List<Vec3> path = new ArrayList<>();

    private double way;
    private int rung;
    private final List<Integer> bells = new ArrayList<>();
    private JsonObject waiting;

    TitleView(PlayTools tools) {
        this.tools = tools;
    }

    boolean on() {
        return waiting != null || stage != null || light != null;
    }

    @Override
    void on(JsonObject o) {
        reset();
        waiting = o;
    }

    @Override
    void off(JsonObject o) {}

    @Override
    void reset() {
        if (stage != null) stage.gone();
        if (light != null) light.gone();
        stage = null;
        light = null;
        waiting = null;
        path.clear();
        bells.clear();
        age = rung = 0;
        flown = 0;
        last = 0;
    }

    // --- the wall ---

    private void make(int width, int height) {
        JsonObject o = waiting;
        waiting = null;
        text = tools.text().apply(o.get("text").getAsString());
        sub = o.has("sub") ? tools.text().apply(o.get("sub").getAsString()) : "";
        ticks = o.get("ticks").getAsInt();
        if (o.get("as").getAsString().equals("light")) {
            light = new LightTitle(o, lines(text, LightTitle.WHOLE), sub);
            bare = false;
            MceSounds.play("night_in", 1.1f, 0.5f);
            return;
        }
        boolean deep = WallLook.carved(o);
        WallLook look = WallLook.of(o);
        List<boolean[][]> words = lines(text);
        int inked = Relief.widest(words), rows = words.size();
        wide = Math.max(LEAST, inked * 1.36);
        int w = (int) (wide * 1.5) + 8, h = (int) (wide * height / width * 1.6) + 8;
        bare = o.get("as").getAsString().equals("world");
        Relief r = new Relief(w, h);
        if (bare) r.none();
        int top = h / 2 + rows * LINE / 2 + 1;
        low = top - rows * LINE - 6;
        if (!bare) r.ledge(top + 7, 1);
        if (!bare) r.ledge(low, 2);
        int side = (int) (Math.max(LEAST * 0.86, inked + 14) / 2);
        if (!bare) for (int x : new int[] {w / 2 - side - 3, w / 2 + side}) r.pillar(x, 4, low, top + 7);
        middleX = w / 2.0;
        middleY = h / 2.0;
        path.add(new Vec3(middleX - wide * 0.62, middleY + 12, 16));
        double fly = Math.max(26, ticks * 0.42 - COMES);
        for (int i = 0; i < rows; i++) {
            int left = (w - words.get(i)[0].length) / 2, y = top - i * LINE;
            r.put(words.get(i), left, y, deep ? -0.75f : 1);
        }
        // over the first line, never in front of letters; the lines under it light up together with it
        int rise = rows == 1 ? 4 : 6;
        middleY += (rows - 1) * 4; // the eye keeps the moth over several lines in the picture
        path.add(new Vec3(middleX - inked / 2.0 - 6, top + rise, 8));
        path.add(new Vec3(middleX + inked / 2.0 + 1, top + rise + 1, 8));
        way = length(path.size() - 1);
        for (int i = 0; i < rows; i++) { // a letter lights up when the moth is before it
            double from = length(1), to = length(2);
            Vec3 a = path.get(1), b = path.get(2);
            for (int x = 0; x < w; x++) {
                double k = Mth.clamp((x - a.x) / (b.x - a.x), 0, 1);
                int t = (int) (COMES + time((from + (to - from) * k) / way) * fly) + i * 5;
                boolean any = false;
                for (int y = top - i * LINE - 12; y <= top - i * LINE; y++)
                    if (r.in(x, y) && r.kind[r.at(x, y)] == Relief.LETTER) {
                        r.when[r.at(x, y)] = t;
                        any = true;
                    }
                if (any && (bells.isEmpty() || t - bells.get(bells.size() - 1) >= 5)) bells.add(t);
            }
        }
        flight = fly;
        stage = new WallStage(tools, r, look.wall(), look.letters(), look.frame(), path.get(0));
        stage.bare = bare;
        stage.air = bare ? 5 : 1;
        stage.moth.size = 0.85f;
        stage.dust.grain = 0.5f;
        MceSounds.play("night_in", 1.1f, 0.5f);
    }

    private double flight;
    /** Letters stand in the world; there is no wall and the player goes on. */
    private boolean bare;

    /** The moth is slow at both ends: which part of the time belongs to a part of the way. */
    private static double time(double part) {
        double a = 0, b = 1;
        for (int i = 0; i < 20; i++) {
            double m = (a + b) / 2;
            if (ease(m) < part) a = m;
            else b = m;
        }
        return a;
    }

    private static double ease(double t) {
        return t * 0.55 + (t * t * (3 - 2 * t)) * 0.45;
    }

    private double length(int until) {
        double d = 0;
        for (int i = 1; i <= until; i++) d += path.get(i).distanceTo(path.get(i - 1));
        return d;
    }

    private Vec3 along(double part) {
        double d = part * way;
        for (int i = 1; i < path.size(); i++) {
            double one = path.get(i).distanceTo(path.get(i - 1));
            if (d <= one || i == path.size() - 1) return path.get(i - 1).lerp(path.get(i), Math.min(1, d / one));
            d -= one;
        }
        return path.get(0);
    }

    /** In lines that are not too long, so that letters stay large. */
    static List<boolean[][]> lines(String s) {
        return lines(s, 96);
    }

    /** @param whole up to this width it stays one line */
    static List<boolean[][]> lines(String s, int whole) {
        var font = Minecraft.getInstance().font;
        int all = font.width(s), most = all <= whole ? whole : Math.max(80, all / 2 + 24);
        List<boolean[][]> out = new ArrayList<>();
        for (var part : font.getSplitter().splitLines(s, most, net.minecraft.network.chat.Style.EMPTY))
            out.add(Relief.word(part.getString().strip()));
        return out;
    }

    // --- time ---

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (stage == null && light == null) return;
        age++;
        if (light != null && age == 26) MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.6f, 0.5f);
        if (rung < bells.size() && age >= bells.get(rung)) {
            MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 0.7f + 0.06f * Math.min(16, rung), 0.35f);
            rung++;
        }
        if (age > ticks) reset();
    }

    @Override
    void input(MovementInputUpdateEvent e) {
        if (stage == null && light == null || bare) return;
        var i = e.getInput();
        i.forwardImpulse = i.leftImpulse = 0;
        i.jumping = i.shiftKeyDown = false;
    }

    void draw(GuiGraphics g, float partial) {
        int width = g.guiWidth(), height = g.guiHeight();
        if (waiting != null) make(width, height);
        if (light != null) {
            float t = age + partial, fly = Math.min(64, ticks * 0.55f), left = Mth.clamp((ticks - t) / OUT, 0, 1);
            light.draw(
                    g,
                    (float) ReelScreen.ease((t - 4) / fly),
                    Mth.clamp((t - 4) / 12, 0, 1) * left,
                    Math.min(Mth.clamp(t / 8, 0, 1), Mth.clamp(left * 2, 0, 1)),
                    Mth.clamp((t - fly * 0.85f) / 14, 0, 1) * left);
            return;
        }
        if (stage == null) return;
        long now = net.minecraft.Util.getMillis();
        float dt = last == 0 ? 0.02f : Math.min(0.1f, (now - last) / 1000f), t = age + partial;
        last = now;
        double part = Mth.clamp((t - COMES * 0.4) / (flight + COMES * 0.6), 0, 1), f = ease(part);
        Vec3 at = along(f).add(0, Math.sin(t * 0.21) * 1.2, Math.sin(t * 0.13) * 0.8);
        if (part >= 1) at = at.add(0, Math.sin(t * 0.08) * 0.6, 0);
        stage.moth.step(dt, WallStage.real(at), Vec3.ZERO, -84, 26);
        double k = Ui.settle(t / ticks), away = WallStage.away(wide, width, height);
        Vec3 look = new Vec3(middleX, middleY - 2, 0);
        Vec3 from = new Vec3(middleX - 10 + 14 * k, middleY - 7 + 3 * k, away * (1.1 - 0.12 * k));
        stage.aim(from, look.add((k - 0.5) * 3, 0, 0), width, height);
        float out = Mth.clamp((ticks - t) / OUT, 0, 1);
        stage.moth.power = Math.max(0.05f, out);
        stage.letters = out;
        float dark = 1 - Mth.clamp((t - 6) / 10, 0, 1);
        if (bare) dark = 0;
        if (t < 6 && !bare) { // the world goes dark first
            g.fill(0, 0, width, height, Ui.fade(0xFF02040A, Mth.clamp(t / 6, 0, 1)));
            return;
        }
        if (out < 0.35f && !bare) { // and comes back last
            g.fill(0, 0, width, height, Ui.fade(0xFF02040A, out / 0.35f));
            return;
        }
        stage.draw(g, t);
        g.pose().pushPose();
        g.pose().translate(0, 0, 500);
        float late = Mth.clamp((t - COMES - (float) flight * 0.7f) / 14, 0, 1) * out;
        if (!sub.isEmpty() && late > 0.02f) {
            Vec3 under = stage.seen(new Vec3(middleX, low - 3, 1));
            var font = Minecraft.getInstance().font;
            int k2 = font.width(sub) * 2 < width * 0.7 ? 2 : 1;
            g.pose().translate(width / 2f, (int) under.y + 4, 0);
            g.pose().scale(k2, k2, 1);
            Ui.centered(g, font, sub, 0, 0, Ui.text(Game.calm(), late));
            g.pose().popPose();
            g.pose().pushPose();
            g.pose().translate(0, 0, 500);
        }
        if (!bare) dark = Math.max(dark, 1 - Mth.clamp((out - 0.35f) / 0.65f, 0, 1));
        if (dark > 0.01f) g.fill(0, 0, width, height, Ui.fade(0xFF02040A, dark));
        g.pose().popPose();
    }
}
