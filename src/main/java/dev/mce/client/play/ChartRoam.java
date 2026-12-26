package dev.mce.client.play;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Which part of the known land the map shows (D139). Whoever moves or zooms the map gets the next part before they come to
 * the edge. A new part is made beside the picture, which stays until the new one is ready.
 */
final class ChartRoam {
    private static final int LEAST = 256, NEAR = 512, WIDEST = 8192, POLL = 20, WAIT = 60;

    private record Made(JsonObject told, ChartLand land, List<Vec3> lamps, ChartMist.Made mist) {}

    private final ChartScreen screen;
    private JsonObject told;
    private CompletableFuture<Made> job;
    private int asked, poll;
    /** The next land is looked at from the player again. */
    private boolean begins = true, home;

    private int number = -1;
    /** Whose land is shown. */
    private String world = "";

    ChartRoam(ChartScreen screen) {
        this.screen = screen;
    }

    void told(JsonObject o) {
        told = o;
        asked = 0;
    }

    /** As it is seen at first. */
    void open() {
        begins = true;
        asked = WAIT;
        ChartView.ask(screen.chart, "land", "");
    }

    /** To the player, wherever the eye was. */
    void home() {
        begins = home = true;
        var p = net.minecraft.client.Minecraft.getInstance().player;
        ask(p.getBlockX() - NEAR / 2, p.getBlockZ() - NEAR / 2, NEAR, -1);
    }

    /** Something of the map has changed; the eye stays where it is, unless it is another world. */
    void fresh() {
        ChartLand l = screen.stage.land;
        if (l == null || !world.equals(screen.chart.world)) open();
        else ask(l.x0, l.z0, l.cells * l.step, -1);
    }

    // --- what is asked for ---

    void tick() {
        ChartLand l = screen.stage.land;
        if (asked > 0) asked--;
        if (l == null || asked > 0 || job != null || told != null || begins) return;
        int wide = l.cells * l.step, want = wide;
        double x = l.x0 + screen.stage.focus.x * l.step, z = l.z0 + screen.stage.focus.z * l.step;
        if (screen.chart.edges != null) {
            float near = screen.stage.away / l.cells;
            if (near > 1.3f && wide < widest()) want = wide * 2;
            if (near < 0.42f && wide > LEAST) want = wide / 2;
            double off = Math.max(Math.abs(x - l.x0 - wide / 2.0), Math.abs(z - l.z0 - wide / 2.0));
            if (want != wide || off > wide * 0.2) {
                ask((int) x - want / 2, (int) z - want / 2, want, -1);
                return;
            }
        }
        if (++poll % POLL == 0) ask(l.x0, l.z0, wide, number);
    }

    private void ask(int x, int z, int wide, int has) {
        asked = has < 0 ? WAIT : 0;
        ChartView.ask(screen.chart, "land", x + " " + z + " " + wide + " " + has);
    }

    /** All that is known fits into so much. */
    private int widest() {
        int[] e = screen.chart.edges;
        int all = (int) (Math.max(e[2] - e[0], e[3] - e[1]) * 1.2);
        return Math.clamp(Mth.smallestEncompassingPowerOfTwo(Math.max(1, all)), LEAST, WIDEST);
    }

    /** The eye does not go further than the known land. */
    void hold() {
        ChartLand l = screen.stage.land;
        int[] e = screen.chart.edges;
        if (e == null || e[2] <= e[0]) return;
        Vec3 f = screen.stage.focus;
        screen.stage.focus = new Vec3(
                Mth.clamp(f.x, (e[0] - l.x0) / (double) l.step, (e[2] - l.x0) / (double) l.step),
                f.y,
                Mth.clamp(f.z, (e[1] - l.z0) / (double) l.step, (e[3] - l.z0) / (double) l.step));
    }

    // --- what comes ---

    void step() {
        if (job == null && told != null) {
            JsonObject o = told;
            told = null;
            ChartView.Chart c = screen.chart;
            var p = net.minecraft.client.Minecraft.getInstance().player;
            List<ChartView.Place> places = c.places;
            Vec3 me = p.position();
            job = CompletableFuture.supplyAsync(() -> make(o, c.look, places, me), Util.backgroundExecutor());
        }
        if (job == null || !job.isDone()) return;
        CompletableFuture<Made> done = job;
        job = null;
        if (!done.isCompletedExceptionally()) show(done.join());
    }

    private static Made make(JsonObject o, String look, List<ChartView.Place> places, Vec3 me) {
        ChartLand l = new ChartLand(
                o.get("land").getAsString(),
                o.get("x").getAsInt(),
                o.get("z").getAsInt(),
                o.get("step").getAsInt(),
                o.get("size").getAsInt(),
                !look.equals("table") && !look.equals("mist"));
        List<Vec3> lamps = new ArrayList<>();
        for (ChartView.Place p : places) if (p.travel()) lamps.add(l.spot(p.at().x, p.at().z));
        for (ChartView.Place p : places) l.clear(p.at().x, p.at().z);
        return new Made(o, l, lamps, look.equals("mist") ? ChartMist.make(l, lamps, l.spot(me.x, me.z)) : null);
    }

    private void show(Made m) {
        ChartStage stage = screen.stage;
        ChartLand was = stage.land, now = m.land;
        if (was != null && !begins) {
            double k = was.step / (double) now.step;
            stage.focus = over(stage.focus, was, now);
            stage.away *= (float) k;
            if (stage.mothAt != null) stage.mothAt = over(stage.mothAt, was, now);
            if (screen.lifted != null) screen.lifted = over(screen.lifted, was, now);
        } else stage.mothAt = null;
        screen.chart.land = now;
        world = screen.chart.world;
        if (m.told.has("edges")) {
            int[] e = new int[4];
            for (int i = 0; i < 4; i++)
                e[i] = m.told.getAsJsonArray("edges").get(i).getAsInt();
            screen.chart.edges = e;
        }
        number = m.told.get("number").getAsInt();
        if (m.mist != null) stage.show(now, m.mist);
        else stage.show(now, m.lamps, screen.here());
        if (begins) screen.begin(home || screen.chart.places.isEmpty() && screen.chart.edges != null);
        begins = home = false;
    }

    /** The same place of the world on another piece of land. */
    private static Vec3 over(Vec3 at, ChartLand was, ChartLand now) {
        double k = was.step / (double) now.step;
        return new Vec3(
                (was.x0 + at.x * was.step - now.x0) / now.step,
                at.y * k,
                (was.z0 + at.z * was.step - now.z0) / now.step);
    }

    /** The window is closed; what is still being made is thrown away. */
    void gone() {
        if (job != null)
            job.thenAccept(m -> {
                if (m.mist != null) m.mist.close();
            });
        job = null;
    }
}
