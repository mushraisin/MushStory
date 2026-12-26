package dev.mce.client.play;

import dev.mce.client.MceSounds;
import dev.mce.data.model.Far;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Somebody is looked for on the band; words come through as well as the radio is tuned (D105). */
final class RadioScreen extends FarScreen {
    private static final double SHARP = 0.1, LOST = 0.7, CLEAR = 0.6;
    private static final String NOISE = ".:-~/=";
    /** Ticks a signal has to be held. */
    private static final int HOLD = 14;

    private final MceSounds.Loop noise = new MceSounds.Loop("far_static", 1);
    /** Heard since the radio is open: they do not begin again by themselves. */
    private final Set<String> heard = new HashSet<>();

    private double at, drawn, angle;
    private Double wanted;
    private FarContact with;
    private boolean turning, sliding;
    private int held;

    RadioScreen(FarView view, String look, FarContact call) {
        super(view, "radio", look, call);
        at = drawn = view.tuned;
        minecraft().getSoundManager().play(noise);
    }

    private static net.minecraft.client.Minecraft minecraft() {
        return net.minecraft.client.Minecraft.getInstance();
    }

    // --- the signal ---

    private double clear(FarContact c) {
        double tuned = Mth.clamp((LOST - Math.abs(at - c.at())) / (LOST - SHARP), 0, 1);
        return tuned * c.reach(minecraft.player.position());
    }

    private FarContact near() {
        FarContact best = null;
        for (FarContact c : people()) if (c.talk() && (best == null || clear(c) > clear(best))) best = c;
        return best != null && clear(best) > 0 ? best : null;
    }

    private double clear() {
        FarContact c = talks() ? with : near();
        return c == null ? talks() ? 1 : 0 : clear(c);
    }

    @Override
    protected boolean ready() {
        return clear() >= CLEAR;
    }

    @Override
    protected String through(String s) {
        double clear = clear();
        if (clear > 0.97) return s;
        StringBuilder out = new StringBuilder(s);
        long now = net.minecraft.Util.getMillis() / 130;
        for (int i = 0; i < s.length(); i++) {
            long k = i * 7349L + (now + i % 5) / 3 * 15485863L;
            k = (k ^ k >>> 13) * 1274126177L >>> 16 & 1023;
            if (s.charAt(i) != ' ' && k / 1023.0 > clear) out.setCharAt(i, NOISE.charAt((int) (k % NOISE.length())));
        }
        return out.toString();
    }

    private void tune(double to) {
        double was = at;
        at = view.tuned = Mth.clamp(to, Far.LOW, Far.HIGH);
        if ((int) (was * 5) != (int) (at * 5)) MceSounds.play(SoundEvents.COMPARATOR_CLICK, 1.9f, 0.12f);
    }

    @Override
    public void tick() {
        super.tick();
        if (wanted != null) {
            tune(at + Mth.clamp(wanted - at, -0.35, 0.35));
            if (Math.abs(wanted - at) < 0.02) wanted = null;
        }
        double clear = clear();
        noise.level((float) (0.42 - 0.38 * clear));
        FarContact c = near();
        boolean fresh = c != null && (c.calls() || !c.talked()) && !heard.contains(c.key());
        held = !talks() && wanted == null && fresh && clear >= CLEAR ? held + 1 : 0;
        if (held >= HOLD) listen(c);
    }

    private void listen(FarContact c) {
        heard.add(c.key());
        with = c;
        MceSounds.play(SoundEvents.NOTE_BLOCK_BIT.value(), 1.4f, 0.35f);
        connect(c);
    }

    @Override
    public void removed() {
        noise.end();
        if (figure != null) figure.gone();
    }

    // --- the panel ---

    private static String number(double at) {
        return String.format(Locale.ROOT, "%.1f", at);
    }

    @Override
    protected String idle() {
        FarContact c = near();
        String key = c == null
                ? "mce.play.far.search"
                : c.reach(minecraft.player.position()) < CLEAR
                        ? "mce.play.far.weak"
                        : clear(c) < CLEAR
                                ? "mce.play.far.closer"
                                : heard(c) ? "mce.play.far.again" : "mce.play.far.signal";
        return number(at) + "   " + I18n.get(key);
    }

    private boolean heard(FarContact c) {
        return c.talked() || heard.contains(c.key());
    }

    @Override
    protected String label(FarContact c) {
        return heard(c) ? number(c.at()) + "  " + c.called() : null;
    }

    @Override
    protected boolean chosen(FarContact c) {
        return Math.abs(at - c.at()) < 0.15;
    }

    @Override
    protected void choose(FarContact c) {
        if (chosen(c) && ready()) listen(c);
        else wanted = c.at();
    }

    @Override
    protected List<String> keys() {
        return List.of("A", "", "D", I18n.get("mce.play.far.tune"));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        int way = key == GLFW.GLFW_KEY_A || key == GLFW.GLFW_KEY_LEFT
                ? -1
                : key == GLFW.GLFW_KEY_D || key == GLFW.GLFW_KEY_RIGHT ? 1 : 0;
        if (way != 0) {
            wanted = null;
            tune(at + way * 0.1);
            return true;
        }
        FarContact c = near();
        if (!talks() && key == GLFW.GLFW_KEY_SPACE && c != null && ready()) {
            listen(c);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    // --- the hand ---

    @Override
    protected boolean handled(double mx, double my) {
        double x = across(mx), y = down(my);
        wanted = null;
        turning = look.knob(x, y);
        angle = angle(x, y);
        if (look.parts.has("band")) {
            int[] b = look.part("band");
            sliding = !turning && x >= b[0] && x < b[2] && y >= b[1] && y < b[3];
            if (sliding) slide(x);
        }
        return turning || sliding;
    }

    private void slide(double x) {
        int[] b = look.part("band");
        tune(Mth.lerp(Mth.clamp((x - b[0] - 7) / (b[2] - b[0] - 15), 0, 1), Far.LOW, Far.HIGH));
    }

    private double angle(double x, double y) {
        int[] k = look.part("knob");
        return Math.atan2(x - k[0], k[1] - y);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        double x = across(mx), y = down(my);
        if (sliding) slide(x);
        if (!turning) return true;
        double now = angle(x, y), by = now - angle;
        if (by > Math.PI) by -= 2 * Math.PI;
        if (by < -Math.PI) by += 2 * Math.PI;
        angle = now;
        tune(at + by / (2 * Math.PI) * TURN);
        return true;
    }

    /** So much of the band is one turn of the knob. */
    private static final double TURN = 5;

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        turning = sliding = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        wanted = null;
        tune(at + dy * 0.2);
        return true;
    }

    // --- the picture ---

    @Override
    protected int accent() {
        return 0xFFF0A848;
    }

    @Override
    protected int left() {
        return Math.round(width * 0.04f);
    }

    @Override
    protected int top() {
        return Math.max((height - high()) / 2, height - high() - 14);
    }

    private HeroFigure figure;
    private String shown = "";

    /** Whoever sends: seen as well as they are heard. */
    private void sender(FarContact c) {
        String npc = c == null ? "" : c.npc();
        if (npc.equals(shown)) return;
        shown = npc;
        if (figure != null) figure.gone();
        figure = npc.isEmpty() ? null : HeroFigure.of(view.tools, npc, "");
    }

    @Override
    protected void room(GuiGraphics g, float alpha, float partial) {
        double time = net.minecraft.Util.getMillis() % 1_000_000 / 1000.0, clear = clear();
        FarContact c = talks() ? with : near();
        sender(c);
        double lit = 0.9 + 0.06 * Math.sin(time * 17) * (1 - clear) + 0.05 * Math.sin(time * 1.7);
        var lamp = new FarRoom.Light(left() + wide() * 0.5, top() + high() * 0.4, width * 0.62, 0.95f, 0.5f, 0.2f)
                .dim(lit);
        int table = height - Math.round(34 * dot());
        FarRoom.blocks(g, "dark_oak_planks", 0, 0, width, table, dot(), List.of(lamp), 1);
        int cx = words() + space() / 2 + 6, from = left() + wide() - 8;
        double loud = line != null && choice == null && !complete ? 1 : 0.4;
        if (clear > 0) FarLook.wave(g, from, width, height * 2 / 5, height / 9, time, clear, loud, 0x60F0A848);
        FarRoom.noise(g, cx, height * 0.36, space() * 0.55, height * 0.4, dot(), clear, 0xFFB08050);
        if (figure != null && clear > 0) {
            float size = height * 0.55f;
            var by = new FarRoom.Light(0, 0, 1, 0.98f, 0.72f, 0.5f).dim(0.35 + 0.6 * clear);
            FarRoom.figure(g, figure, cx, height + size * 0.24, size, -16, 2, by, clear);
        }
        FarRoom.table(g, "spruce_planks", width, height, table, dot(), List.of(lamp));
        int dark = Math.min(said, height - 30);
        g.fillGradient(0, dark - 70, width, dark + 8, 0x00000000, 0xC4000000);
        g.fill(0, dark + 8, width, height, 0xC4000000);
        FarRoom.dust(g, width, height, lamp, alpha);
    }

    @Override
    protected void device(GuiGraphics g, int x, int y, int mx, int my, float partial) {
        double time = net.minecraft.Util.getMillis() % 1_000_000 / 1000.0, clear = clear();
        drawn += (at - drawn) * 0.5;
        float lit = (float) (0.75 + 0.2 * clear + 0.05 * Math.sin(time * 17));
        FarLook.glow(g, x + look.w / 2, y + look.h / 2 - 16, look.w * 6 / 10, 0xFFE08A30, 0.34f * lit);
        look.draw(g, x, y);
        look.needle(g, x, y, (drawn - Far.LOW) / (Far.HIGH - Far.LOW), lit);
        look.knob(g, x, y, (drawn - Far.LOW) / TURN, turning || look.knob(mx - x, my - y));
        boolean says = line != null && choice == null && !complete;
        look.wave(g, x, y, time, clear, says ? 1 : 0.35, clear > 0.5 ? 0xFF78DCFF : 0xFF5C86A8);
        look.lamp(g, x, y, 0, 0xFFFF503C, choice != null ? 1 : 0);
        look.lamp(g, x, y, 1, 0xFF5CE68C, (float) clear);
    }
}
