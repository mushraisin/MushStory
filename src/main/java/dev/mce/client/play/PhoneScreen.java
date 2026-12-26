package dev.mce.client.play;

import dev.mce.client.MceSounds;
import dev.mce.client.look.Tint;
import dev.mce.client.play.FarContact.Said;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.DialoguePayloads;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** A talk in messages; those of before are still there (D105). */
final class PhoneScreen extends FarScreen {
    private static final int HEAD = 22, ROW = 28, TYPING = 16;
    /** Whose messages are open; null: the list. */
    private FarContact open;

    private final List<Said> before = new ArrayList<>(), now = new ArrayList<>();
    private int seen = -1, scroll, longest;
    private boolean taken;

    PhoneScreen(FarView view, String look, FarContact call) {
        super(view, "phone", look, call);
        if (call != null) open(call);
    }

    private void open(FarContact c) {
        open = c;
        scroll = 0;
        remember();
    }

    @Override
    protected boolean beside() {
        return false;
    }

    // --- the talk ---

    @Override
    protected void showLine(DialoguePayloads.Line p, boolean was) {
        if (line != null) arrive();
        super.showLine(p, was);
        scroll = 0;
        if (open == null)
            people().stream()
                    .filter(c -> c.npc().equals(p.speaker().orElse("-")))
                    .findFirst()
                    .ifPresent(this::open);
    }

    @Override
    protected boolean typed() {
        return false;
    }

    /** The message is there. */
    private void arrive() {
        if (complete || line == null) return;
        complete = true;
        now.add(new Said("them", fullText));
        MceSounds.play(SoundEvents.NOTE_BLOCK_PLING.value(), 1.7f, 0.18f);
    }

    @Override
    protected void showChoice(DialoguePayloads.Choice p) {
        arrive();
        super.showChoice(p);
        scroll = 0;
    }

    @Override
    protected void primary() {
        if (line == null || choice != null) return;
        if (complete) super.primary();
        else arrive();
    }

    @Override
    protected void pick(int i) {
        if (sent || choice == null || i < 0 || i >= choice.options().size()) return;
        DialoguePayloads.Option o = choice.options().get(i);
        if (!o.enabled()) return;
        now.add(new Said("me", client.locale().text(o.textKey())));
        MceSounds.play(SoundEvents.NOTE_BLOCK_HAT.value(), 1.6f, 0.3f);
        super.pick(i);
    }

    @Override
    public void tick() {
        super.tick();
        if (line != null && choice == null && ticks >= Math.min(TYPING + fullText.length() / 6, 34)) arrive();
        if (call != null && !taken && age == 6) {
            taken = true;
            connect(call);
        }
        if (open != null && !talks() && seen != view.news) remember();
    }

    /** What was said before this talk, as the server keeps it. */
    private void remember() {
        seen = view.news;
        var kept = view.log(by, open.key());
        if (kept == null) return; // no phone of their own: only this talk
        before.clear();
        before.addAll(kept);
        now.clear();
    }

    // --- the hand ---

    private int[] screen(int x, int y) {
        int[] s = look.part("screen");
        return new int[] {x + s[0] + 3, y + s[1] + 3, x + s[2] - 3, y + s[3] - 3};
    }

    /** What can be tapped now. */
    private record Tap(int x0, int y0, int x1, int y1, Runnable does) {}

    private final List<Tap> taps = new ArrayList<>();

    private Tap at(double mx, double my) {
        for (Tap t : taps) if (mx >= t.x0 && mx < t.x1 && my >= t.y0 && my < t.y1) return t;
        return null;
    }

    @Override
    protected boolean handled(double mx, double my) {
        Tap t = at(across(mx), down(my));
        if (t == null) return false;
        t.does.run();
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        scroll = Mth.clamp(scroll + (int) (dy * 14), 0, longest);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (!talks() && call == null && open != null && key == GLFW.GLFW_KEY_ESCAPE) {
            open = null;
            return true;
        }
        if (!talks() && open != null && open.talk() && key == GLFW.GLFW_KEY_SPACE) {
            connect(open);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    protected String idle() {
        return "";
    }

    @Override
    protected void choose(FarContact c) {}

    @Override
    protected boolean chosen(FarContact c) {
        return false;
    }

    @Override
    protected String label(FarContact c) {
        return null;
    }

    // --- the picture ---

    @Override
    protected int accent() {
        return 0xFF6EA8FF;
    }

    @Override
    protected int left() {
        return Math.round(width * 0.1f);
    }

    @Override
    protected int top() {
        return (height - high()) / 2;
    }

    private HeroFigure figure;
    private String shown = "";
    private FarContact over;
    private float come, down = 3;

    /** Whoever writes stands in the dark with a phone of their own. */
    @Override
    protected void room(GuiGraphics g, float alpha, float partial) {
        FarContact c = open != null ? open : over;
        String npc = c == null ? "" : c.npc();
        if (!npc.equals(shown)) {
            shown = npc;
            come = 0;
            if (figure != null) figure.gone();
            figure = npc.isEmpty() ? null : HeroFigure.of(view.tools, npc, "");
        }
        come = Math.min(1, come + 0.05f);
        var here = new FarRoom.Light(left() + wide() * 0.5, height * 0.45, width * 0.6, 0.3f, 0.5f, 1f);
        int cx = words() + space() / 2;
        var there =
                new FarRoom.Light(cx - 20, height * 0.8, width * 0.4, 0.28f, 0.48f, 1f).dim(figure == null ? 0 : come);
        FarRoom.blocks(g, "deepslate_tiles", 0, 0, width, height, dot(), List.of(here, there), 1.3);
        if (figure != null) {
            float size = height * 0.64f;
            boolean writes = line != null && choice == null && !complete || asked > 0 && !talks();
            var by = new FarRoom.Light(0, 0, 1, 0.7f, 0.86f, 1.15f).dim(0.95 * come);
            down += ((writes ? 26 : 3) - down) * 0.08f; // to their own phone
            FarRoom.figure(g, figure, cx, height + size * 0.46, size, -16, down, by, 1);
        } else PhonePaint.clock(g, cx, alpha);
        g.fillGradient(0, height / 2, width, height, 0x00000000, 0xC0000000);
        FarRoom.dust(g, width, height, here, alpha);
    }

    @Override
    public void removed() {
        if (figure != null) figure.gone();
    }

    @Override
    protected void device(GuiGraphics g, int x, int y, int mx, int my, float partial) {
        FarLook.glow(g, x + look.w / 2, y + look.h / 2, look.h * 7 / 10, 0xFF4C86E0, 0.3f);
        look.draw(g, x, y);
        taps.clear();
        int[] s = screen(x, y);
        PhonePaint.status(g, s);
        s[1] += PhonePaint.STATUS;
        if (open == null) list(g, s, mx, my);
        else chat(g, s, mx, my);
    }

    private ResourceLocation skin(FarContact c) {
        return c.skin().isEmpty() ? null : client.faces().texture(c.skin());
    }

    private void list(GuiGraphics g, int[] s, int mx, int my) {
        PhonePaint.text(g, I18n.get("mce.play.far.messages"), s[0] + 5, s[1] + 5, Tint.PHONE_WORDS.now());
        long news = people().stream().filter(c -> c.talk() && !c.talked()).count();
        if (news > 0) {
            String n = String.valueOf(news);
            int w = font.width(n) + 7;
            PhonePaint.bubble(g, s[2] - 5 - w, s[1] + 2, s[2] - 5, s[1] + 14, Tint.PHONE_MINE.now(), Tint.PHONE_MY_EDGE.now());
            PhonePaint.text(g, n, s[2] - 1 - w, s[1] + 4, Tint.PHONE_WARM.now());
        }
        g.fill(s[0] + 4, s[1] + HEAD - 5, s[2] - 4, s[1] + HEAD - 4, 0x604670B4);
        int y = s[1] + HEAD - 1;
        if (people().isEmpty())
            for (var row : font.split(Component.literal(I18n.get("mce.play.far.empty")), s[2] - s[0] - 12)) {
                g.drawString(font, row, s[0] + 6, y + 6, Tint.PHONE_SOFT.now(), false);
                y += 10;
            }
        clip(g, s[0], s[1] + HEAD - 3, s[2], s[3]);
        longest = Math.max(0, people().size() * ROW - (s[3] - y));
        y -= Math.min(scroll, longest);
        FarContact under = null;
        for (FarContact c : people()) {
            boolean over = mx >= s[0] && mx < s[2] && my >= y && my < y + ROW && my < s[3];
            if (over) {
                under = c;
                g.fill(s[0] + 2, y, s[2] - 2, y + ROW - 2, 0x384670B4);
            }
            PhonePaint.face(g, c, skin(c), s[0] + 7, y + 5, 16);
            boolean fresh = c.talk() && !c.talked();
            int tx = s[0] + 29, room = s[2] - tx - (fresh ? 16 : 6);
            var all = view.log(by, c.key());
            String last = all == null || all.isEmpty()
                    ? fresh ? I18n.get("mce.play.far.new") : ""
                    : PhonePaint.said(all.getLast());
            PhonePaint.text(
                    g,
                    Ui.fit(font, c.called(), room),
                    tx,
                    y + (last.isEmpty() ? 9 : 4),
                    over ? 0xFFFFFFFF : Tint.PHONE_WORDS.now());
            PhonePaint.text(g, Ui.fit(font, last, room), tx, y + 15, fresh ? Tint.PHONE_MY_EDGE.now() : Tint.PHONE_SOFT.now());
            if (fresh) {
                g.fill(s[2] - 12, y + 9, s[2] - 6, y + 15, Tint.PHONE_MY_EDGE.now());
                g.fill(s[2] - 11, y + 8, s[2] - 7, y + 16, Tint.PHONE_MY_EDGE.now());
                g.fill(s[2] - 11, y + 9, s[2] - 9, y + 11, Tint.PHONE_WARM.now());
            }
            taps.add(new Tap(s[0], Math.max(y, s[1] + HEAD), s[2], Math.min(y + ROW, s[3]), () -> tapped(c)));
            y += ROW;
        }
        over = under;
        g.disableScissor();
    }

    private void tapped(FarContact c) {
        MceSounds.play(SoundEvents.UI_BUTTON_CLICK.value(), 1.4f, 0.2f);
        open(c);
        if (c.talk() && !c.talked()) connect(c);
    }

    private void chat(GuiGraphics g, int[] s, int mx, int my) {
        boolean back = call == null && !talks();
        int hx = s[0] + 5;
        if (back) {
            boolean over = mx >= s[0] && mx < s[0] + 14 && my >= s[1] && my < s[1] + HEAD - 4;
            PhonePaint.arrow(g, hx, s[1] + 8, over ? Tint.PHONE_WARM.now() : Tint.PHONE_SOFT.now());
            taps.add(new Tap(s[0], s[1], s[0] + 14, s[1] + HEAD - 4, () -> open = null));
            hx += 11;
        }
        PhonePaint.face(g, open, skin(open), hx + 1, s[1] + 3, 12);
        boolean writes = line != null && choice == null && !complete || asked > 0 && !talks();
        String does = writes ? I18n.get("mce.play.far.writes") : "";
        PhonePaint.text(
                g, Ui.fit(font, open.called(), s[2] - hx - 26 - font.width(does)), hx + 18, s[1] + 5, Tint.PHONE_WORDS.now());
        PhonePaint.text(g, does, s[2] - 5 - font.width(does), s[1] + 5, Tint.PHONE_MY_EDGE.now());
        g.fill(s[0] + 4, s[1] + HEAD - 5, s[2] - 4, s[1] + HEAD - 4, 0x604670B4);
        int floor = answers(g, s, mx, my);
        messages(g, s, s[1] + HEAD - 2, floor);
    }

    /** @return where the messages have to end */
    private int answers(GuiGraphics g, int[] s, int mx, int my) {
        int y = s[3] - 4, room = s[2] - s[0] - 8;
        if (choice != null && !sent) {
            for (int i = choice.options().size() - 1; i >= 0; i--) {
                DialoguePayloads.Option o = choice.options().get(i);
                List<FormattedCharSequence> rows = font.split(Component.literal(label(o)), room - 22);
                int h = rows.size() * 10 + 7, top = y - h, n = i;
                button(g, s[0] + 4, top, s[2] - 4, y, o.enabled(), mx, my, () -> pick(n));
                PhonePaint.text(
                        g,
                        String.valueOf(i + 1),
                        s[0] + 10,
                        top + 4,
                        o.enabled() ? Tint.PHONE_MY_EDGE.now() : Tint.PHONE_SOFT.now());
                int ty = top + 4;
                for (var r : rows) {
                    g.drawString(font, r, s[0] + 20, ty, o.enabled() ? Tint.PHONE_WARM.now() : Tint.PHONE_SOFT.now(), false);
                    ty += 10;
                }
                y = top - 3;
            }
            if (choice.timeoutTicks() > 0) {
                float part = Mth.clamp(timeoutLeft / (float) choice.timeoutTicks(), 0, 1);
                g.fill(
                        s[0] + 5,
                        y - 1,
                        s[0] + 5 + (int) ((room - 2) * part),
                        y + 1,
                        part < 0.3f ? 0xFFFF5A46 : Tint.PHONE_MY_EDGE.now());
                y -= 4;
            }
            return y - 1;
        }
        String words = line != null
                ? complete && !sent ? I18n.get("mce.play.far.next") : null
                : call == null && open.talk() && asked == 0 ? I18n.get("mce.play.far.write") : null;
        if (words == null) return y;
        button(g, s[0] + 4, y - 17, s[2] - 4, y, true, mx, my, () -> {
            if (line != null) primary();
            else connect(open);
        });
        PhonePaint.text(g, words, (s[0] + s[2] - font.width(words)) / 2, y - 12, Tint.PHONE_WARM.now());
        return y - 21;
    }

    private void button(GuiGraphics g, int x0, int y0, int x1, int y1, boolean on, int mx, int my, Runnable does) {
        boolean over = on && mx >= x0 && mx < x1 && my >= y0 && my < y1;
        PhonePaint.bubble(
                g,
                x0,
                y0,
                x1,
                y1,
                over ? 0xFF7A5226 : 0xFF2A2030,
                on ? over ? Tint.PHONE_WARM.now() : Tint.PHONE_MY_EDGE.now() : 0xFF4A5470);
        taps.add(new Tap(x0, y0, x1, y1, does));
    }

    private void messages(GuiGraphics g, int[] s, int top, int floor) {
        clip(g, s[0], top, s[2], floor);
        int y = floor - 2 + Math.min(scroll, longest), first = y, wrap = s[2] - s[0] - 34;
        boolean typing = line != null && choice == null && !complete || asked > 0 && !talks();
        List<Said> all = new ArrayList<>(before);
        all.addAll(now);
        y = PhonePaint.talk(g, s, all, typing, y, wrap);
        longest = Math.max(0, first - y - (floor - top) + 4);
        g.disableScissor();
    }
}
