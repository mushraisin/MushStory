package dev.mce.client.play;

import dev.mce.client.MceSounds;
import dev.mce.client.ui.Aside;
import dev.mce.client.ui.Covers;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/** The map on a table: the player turns it, picks a place and puts their own piece there (D106). */
final class ChartScreen extends Screen implements Aside, Covers {
    private static final int HERE = 12;

    final ChartView view;
    final ChartView.Chart chart;
    final ChartStage stage;
    final ChartRoam roam = new ChartRoam(this);
    private final ChartCard card = new ChartCard(this);
    /** Which place it opened at. */
    private String first;

    ChartView.Place picked;
    private ChartView.Place over;
    private int age;
    private long last;
    /** Why the player cannot go, for a while. */
    String no = "";

    int noAge;

    /** The piece in the hand of the player, or null. */
    Vec3 lifted;

    private boolean moves, turns;
    private double pressX, pressY;

    private String to;
    private int trip, tripAge;
    private long tripTime;

    ChartScreen(ChartView view, ChartView.Chart chart, String at) {
        super(Component.translatable("mce.play.map.title"));
        this.view = view;
        this.chart = chart;
        first = at;
        stage = new ChartStage(view.tools, chart.look);
        roam.open();
        ChartView.ask(chart, "who", "");
    }

    // --- news ---

    /** The land is there: from where it is looked at first. */
    void begin(boolean me) {
        for (ChartView.Place p : chart.places) if (p.id().equals(first)) pick(p);
        if (me) {
            stage.focus = here();
            stage.away = land() * 0.95f;
            return;
        }
        Vec3 middle = new Vec3(land() / 2, 0, land() / 2);
        stage.focus = picked != null ? spot(picked) : middle.lerp(here(), 0.4);
        stage.away = land() * (picked != null ? 0.9f : chart.edges != null ? 1.25f : 1.45f);
    }

    void fresh(ChartView.Chart c) {
        if (c != chart) return;
        String was = picked == null ? "" : picked.id();
        picked = c.places.stream().filter(p -> p.id().equals(was)).findFirst().orElse(null);
        roam.fresh();
    }

    void refused(String why) {
        no = I18n.get("mce.play.map.no." + why);
        noAge = 70;
        to = null;
        MceSounds.play(SoundEvents.NOTE_BLOCK_BASS.value(), 0.7f, 0.5f);
    }

    void trip(String id, int ticks, long time) {
        to = id;
        trip = ticks;
        tripAge = 0;
        tripTime = time;
    }

    // --- where all is ---

    boolean inWorld() {
        return minecraft == null
                || minecraft.level.dimension().location().toString().equals(chart.world);
    }

    Vec3 here() {
        var p = net.minecraft.client.Minecraft.getInstance().player;
        Vec3 at = chart.land.near(p.position());
        if (stage.land == null) return at;
        for (ChartView.Place o : chart.places) { // beside what stands there
            Vec3 by = at.subtract(spot(o)).multiply(1, 0, 1);
            double room = 6.4 * stage.scale(), d = by.length();
            if (d >= room) continue;
            double a = (stage.turn - 12) * Mth.DEG_TO_RAD;
            Vec3 way = d > 1.5 ? by.scale(1 / d) : new Vec3(Math.cos(a), 0, Math.sin(a));
            Vec3 to = spot(o).add(way.scale(room));
            return stage.ground(to.x, to.z);
        }
        return at;
    }

    private Vec3 spot(ChartView.Place p) {
        return chart.land.spot(p.at().x, p.at().z);
    }

    double far(ChartView.Place p) {
        return p.at().distanceTo(minecraft.player.position());
    }

    boolean here(ChartView.Place p) {
        return inWorld() && far(p) <= HERE;
    }

    boolean goes(ChartView.Place p) {
        return p != null && p.travel() && to == null && (!inWorld() || far(p) > HERE);
    }

    private void pick(ChartView.Place p) {
        if (p == picked) return;
        picked = p;
        noAge = 0;
        if (p != null) MceSounds.play(SoundEvents.AMETHYST_BLOCK_HIT, 1.3f, 0.6f);
    }

    private void go(ChartView.Place p) {
        if (!goes(p)) return;
        pick(p);
        ChartView.ask(chart, "go", p.id());
        MceSounds.play(SoundEvents.WOOD_PLACE, 1.1f, 0.8f);
    }

    /** The place whose piece or name is under the mouse. */
    private ChartView.Place at(double mx, double my) {
        ChartView.Place best = null;
        double near = 15;
        for (ChartView.Place p : chart.places) {
            if (!chart.land.has(p.at())) continue;
            Vec3 s = stage.seen(spot(p).add(0, 2.5 * stage.scale(), 0));
            double d = Math.hypot(s.x - mx, s.y - my);
            if (d < near) {
                near = d;
                best = p;
            }
        }
        return best;
    }

    // --- time ---

    @Override
    public void tick() {
        age++;
        if (noAge > 0) noAge--;
        if (to != null) tripAge++;
        if (to == null && age % 40 == 0) ChartView.ask(chart, "who", "");
        if (to == null && lifted == null) roam.tick();
        if (to != null && tripAge > trip + 60) to = null; // nothing was heard of it
        if (to != null && tripAge < trip && tripAge % 7 == 3) MceSounds.play(SoundEvents.WOOD_STEP, 1.5f, 0.35f);
    }

    private double way(float partial) {
        double u = Mth.clamp((tripAge + partial) / trip, 0, 1);
        return u * u * (3 - 2 * u);
    }

    private ChartView.Place goal() {
        return to == null
                ? null
                : chart.places.stream()
                        .filter(p -> p.id().equals(to))
                        .findFirst()
                        .orElse(null);
    }

    // --- the picture ---

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        long now = net.minecraft.Util.getMillis();
        float dt = last == 0 ? 0 : Math.min(0.1f, (now - last) / 1000f), t = Ui.settle((age + partial) / 12f);
        last = now;
        g.fill(0, 0, width, height, 0xFF010102);
        roam.step();
        if (stage.land == null) return;
        if (!moves) roam.hold();
        float shift = picked != null && to == null ? ChartCard.WIDE / (float) width : 0;
        stage.aside += (shift - stage.aside) * (1 - (float) Math.exp(-dt * 7));
        stage.rise = age >= 90 ? 1000 : (age + partial) * 4.2f;
        double low = stage.ground(stage.focus.x, stage.focus.z).y - stage.focus.y;
        stage.focus = stage.focus.add(0, low * (1 - Math.exp(-dt * 5)), 0);
        stage.aim(width, height);
        over = to == null && lifted == null && !moves && !turns ? at(mx, my) : over;
        ChartView.Place goal = goal();
        Vec3 me = here(), feet = me;
        float facing = 180 - stage.turn;
        if (lifted != null) {
            Vec3 u = stage.under(mx, my);
            over = null;
            double best = 9 * stage.scale();
            for (ChartView.Place p : chart.places) {
                double d = spot(p).subtract(u).horizontalDistance();
                if (p.travel() && d < best) {
                    best = d;
                    over = p;
                }
            }
            feet = lifted =
                    lifted.lerp((over != null ? spot(over) : u).add(0, 5 * stage.scale(), 0), 1 - Math.exp(-dt * 16));
        } else if (goal != null) {
            double k = way(partial);
            Vec3 end = spot(goal), at = me.lerp(end, k);
            int hops = Math.max(2, (int) (me.distanceTo(end) / (6 * stage.scale())));
            double up = Math.abs(Math.sin(k * hops * Math.PI)) * 2.6 * stage.scale();
            feet = stage.ground(at.x, at.z);
            feet = feet.with(net.minecraft.core.Direction.Axis.Y, Math.max(feet.y, 0) + up);
            facing = (float) Math.toDegrees(Math.atan2(-(end.x - me.x), end.z - me.z));
            stage.focus = stage.focus.lerp(feet, 1 - Math.exp(-dt * 3));
            stage.away += (land() * 0.62f - stage.away) * (1 - (float) Math.exp(-dt * 1.4));
        }
        stage.moth(perch(me, goal), dt);
        double time = minecraft.level.getDayTime() + (goal != null ? tripTime * way(partial) : 0);
        stage.draw(
                g,
                pieces(partial),
                chart.edges == null || chart.land.has(minecraft.player.position()) ? feet : null,
                facing,
                dashes(me, partial),
                Math.floorMod((long) time, 24000L));
        card.sides(g, t);
        stage.moth(g, t, names(g, t));
        if (picked != null && to == null) card.draw(g, t, mx, my);
        if (to == null) card.keys(g, t);
        float dark = Math.max(
                1 - Math.min(1, (age + partial) / 10f), goal == null ? 0 : (tripAge + partial - trip + 12) / 11);
        if (dark > 0) g.fill(0, 0, width, height, Ui.fade(0xFF02040A, Math.min(1, dark)));
    }

    /** On a journey the land at its end is made ready behind the map. */
    @Override
    public boolean covers() {
        return to == null;
    }

    private float land() {
        return stage.land.cells;
    }

    /** Where the moth is: at what the player looks at, else where the story leads, else with the player. */
    private Vec3 perch(Vec3 me, ChartView.Place goal) {
        ChartView.Place p = goal != null ? goal : over != null ? over : picked;
        float k = stage.scale();
        if (p != null) return spot(p).add(0, 8.5 * k, 0);
        var lead = inWorld() ? view.tools.goal().get() : java.util.Optional.<Vec3>empty();
        return lead.map(v -> chart.land.near(v).add(0, 6 * k, 0)).orElseGet(() -> me.add(0, 8.5 * k, 0));
    }

    private List<ChartStage.Piece> pieces(float partial) {
        List<ChartStage.Piece> out = new ArrayList<>();
        for (ChartView.Place p : chart.places) {
            if (!chart.land.has(p.at())) continue;
            Vec3 at = spot(p);
            float come = Mth.clamp((stage.rise - (float) Math.min(240, at.distanceTo(here())) - 14) / 20, 0, 1);
            if (come <= 0) continue;
            boolean on = p == over || p == picked;
            float up = on ? (float) Math.abs(Math.sin(HeroFigure.ticks() / 7)) * 0.7f * stage.scale() : 0;
            float size = 5.6f * (on ? 1.18f : 1) * Ui.settle(come);
            out.add(new ChartStage.Piece(at, ChartStage.item(p.icon()), size, up, 20 - stage.turn));
        }
        for (ChartView.Other o : chart.others)
            if (chart.land.has(o.at()))
                out.add(new ChartStage.Piece(
                        chart.land.spot(o.at().x, o.at().z), ChartCard.head(o), 5, 0, 180 - stage.turn));
        return out;
    }

    /** The way over the land to the place the player looks at. */
    private List<Vec3> dashes(Vec3 me, float partial) {
        ChartView.Place p = goal() != null ? goal() : over != null ? over : picked;
        List<Vec3> out = new ArrayList<>();
        if (p == null || !p.travel() || !inWorld()) return out;
        Vec3 end = spot(p);
        double all = me.subtract(end).horizontalDistance(), step = 2.1 * stage.scale();
        double from = to == null ? 0 : way(partial) * all, run = HeroFigure.ticks() / 14 % 1 * step;
        for (double d = 3 * stage.scale() + run; d < all - 2.5 * stage.scale(); d += step) {
            if (d < from) continue;
            Vec3 at = me.lerp(end, d / all);
            out.add(stage.ground(at.x, at.z).add(0, 0.5 * stage.scale(), 0));
        }
        return out;
    }

    /** Names above the places; one that would cover another is left out. */
    private List<int[]> names(GuiGraphics g, float alpha) {
        List<int[]> taken = new ArrayList<>();
        List<ChartView.Place> order = new ArrayList<>(chart.places);
        order.sort(java.util.Comparator.comparingInt(p -> p == over ? 0 : p == picked ? 1 : 2));
        order.removeIf(p -> !chart.land.has(p.at()));
        for (ChartView.Place p : order) card.name(g, p.name(), spot(p), p == over || p == picked, alpha, taken);
        for (ChartView.Other o : chart.others)
            if (chart.land.has(o.at()))
                card.name(g, o.name(), chart.land.spot(o.at().x, o.at().z), false, alpha, taken);
        return taken;
    }

    // --- the hand ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (to != null || stage.land == null) return true;
        pressX = mx;
        pressY = my;
        if (button == 1) turns = true;
        if (button != 0) return true;
        if (card.button(mx, my)) {
            go(picked);
            return true;
        }
        Vec3 me = stage.seen(here().add(0, 4 * stage.scale(), 0));
        if (inWorld() && at(mx, my) == null && Math.hypot(me.x - mx, me.y - my) < 16) {
            lifted = here();
            MceSounds.play(SoundEvents.ITEM_PICKUP, 0.8f, 0.4f);
        } else moves = true;
        return true;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (to != null || stage.land == null) return true;
        if (turns && button == 1) {
            stage.turned(dx, dy);
        } else if (moves && button == 0) {
            stage.moved(mx, my, dx, dy);
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        boolean click = Math.hypot(mx - pressX, my - pressY) < 3;
        if (lifted != null) {
            ChartView.Place p = over;
            lifted = null;
            if (p != null && !click) go(p);
            else MceSounds.play(SoundEvents.WOOD_PLACE, 1.4f, 0.4f);
        } else if (button == 0 && moves && click) pick(at(mx, my));
        moves = turns = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double sx, double sy) {
        if (to != null || stage.land == null) return true;
        stage.zoomed(sy);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (to != null) return true;
        if (key == GLFW.GLFW_KEY_ESCAPE || view.key.matches(key, scan)) onClose();
        else if (key == GLFW.GLFW_KEY_SPACE && chart.edges != null && !goes(picked)) roam.home();
        else if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_ENTER) go(picked);
        else if (key == GLFW.GLFW_KEY_TAB && view.next(chart) != null) view.turn(view.next(chart));
        else if (!chart.places.isEmpty()) {
            int by = key == GLFW.GLFW_KEY_D || key == GLFW.GLFW_KEY_RIGHT
                    ? 1
                    : key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_LEFT ? -1 : 0;
            int n = chart.places.size(), i = chart.places.indexOf(picked);
            if (by != 0) pick(chart.places.get(Math.floorMod(i < 0 ? (by > 0 ? 0 : -1) : i + by, n)));
        }
        return true;
    }

    @Override
    public void removed() {
        stage.gone();
        roam.gone();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
