package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.SceneTrialEvent;
import dev.mce.client.menu.Trial;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import dev.mce.client.ui.UiField;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.glfw.GLFW;

/** How far the story is for the author: what it remembers can be seen and changed, to try any part of it (D180). */
final class StateScreen extends Screen implements Side.On, TopBar.On {
    private static final String[] GROUPS = {"back", "people", "var", "bond", "folk", "quest", "event"};
    private static final Icon[] ICONS = {Icon.LOOP, Icon.NPC, Icon.PENCIL, Icon.FACE, Icon.NPC, Icon.STAR, Icon.BRANCH};
    private static final int TOP = 27, ROW = 20;
    /** So often it is asked for what has changed meanwhile, in ticks. */
    private static final int AGAIN = 20;

    /** A heading when {@code o} is null. */
    private record Row(String group, JsonObject o) {}

    private final Screen back;
    private final EditorSession session;
    private final SuggestBox box = new SuggestBox();
    private final List<Row> rows = new ArrayList<>();
    private JsonObject state;
    private String wanted = "";
    private int first, ticks;
    /** What is written into now, and the field for it. */
    private String writes;

    private UiField field;
    private boolean sure;
    private TopBar bar;

    StateScreen(Screen back, EditorSession session) {
        super(Component.translatable("mce.editor.state"));
        this.back = back;
        this.session = session;
    }

    private int left() {
        return session.side.left(width);
    }

    @Override
    public void go(Runnable then) {
        written();
        session.onState = j -> {};
        then.run();
    }

    @Override
    public String here() {
        return "state";
    }

    private String story() {
        return session.story == null ? "mystory" : session.story;
    }

    @Override
    protected void init() {
        session.onState = this::told;
        if (state == null) session.request("state", "", story());
        bar = new TopBar(this, left(), this::addRenderableWidget).back(this::onClose);
        UiField find = new UiField(font, width - 200, 2, 160, 15);
        find.setHint(Component.translatable("mce.editor.find").withStyle(ChatFormatting.DARK_GRAY));
        find.setValue(wanted);
        find.setResponder(v -> {
            if (v.equals(wanted)) return;
            wanted = v;
            first = 0;
            again();
        });
        addRenderableWidget(find);
        if (find.getValue().length() > 0 && field == null) setInitialFocus(find);
        String zero = sure ? "mce.editor.state.sure" : "mce.editor.state.zero";
        boolean here = minecraft.hasSingleplayerServer(), trial = here && Trial.here(); // else the world is on another computer
        int wide = Math.min(176, (width - left() - 20) / (here ? 3 : 2) - 6), x = left() + 10;
        addRenderableWidget(new UiButton(Component.translatable(zero), x, height - 26, wide, 18, this::zero).icon(Icon.PLAY));
        if (here) {
            UiButton play = new UiButton(Component.translatable(trial ? "mce.trial.end" : "mce.editor.begin.play"), x + 2 * (wide + 6), height - 26, wide, 18, () -> {
                        if (trial) Trial.end();
                        else Trial.begin(null);
                    })
                    .icon(trial ? Icon.BACK : Icon.FACE);
            play.setTooltip(Tooltip.create(Component.translatable("mce.editor.begin.play.tip")));
            addRenderableWidget(play);
        }
        boolean winds = NeoForge.EVENT_BUS.post(SceneTrialEvent.Always.ask()).on();
        UiButton wind = new UiButton(Component.translatable("mce.editor.state.wind"), x + wide + 6, height - 26, wide, 18, () -> {
            NeoForge.EVENT_BUS.post(SceneTrialEvent.Always.set(!winds));
            again();
        });
        wind.setTooltip(Tooltip.create(Component.translatable("mce.editor.state.wind.tip")));
        addRenderableWidget(wind.icon(Icon.UNDO)).picked(winds);
        rows();
        for (int i = first; i < rows.size() && y(i) + ROW <= height - 34; i++)
            if (rows.get(i).o != null) controls(rows.get(i), y(i));
    }

    private int y(int row) {
        return TOP + 2 + (row - first) * ROW;
    }

    private void rows() {
        rows.clear();
        if (state == null) return;
        for (String group : GROUPS) {
            List<Row> own = new ArrayList<>();
            for (JsonElement e : state.getAsJsonArray(group)) {
                Row r = new Row(group, e.getAsJsonObject());
                if ((name(r) + " " + id(r)).toLowerCase(Locale.ROOT).contains(wanted.strip().toLowerCase(Locale.ROOT)))
                    own.add(r);
            }
            if (own.isEmpty()) continue;
            rows.add(new Row(group, null));
            rows.addAll(own);
        }
        first = Math.clamp(first, 0, Math.max(0, rows.size() - (height - 34 - TOP) / ROW));
    }

    private static String id(Row r) {
        return r.o.get("id").getAsString();
    }

    private static String now(Row r) {
        return r.o.get("now").getAsString();
    }

    private String name(Row r) {
        if (!r.group.equals("var"))
            return session.known.called(
                    switch (r.group) {
                        case "back" -> r.o.get("kind").getAsString();
                        case "bond", "people" -> "npc";
                        case "event" -> "trigger";
                        default -> r.group;
                    },
                    id(r));
        return id(r).substring(id(r).indexOf(':') + 1).replace('_', ' ');
    }

    /** What had begun, and how long ago. */
    private static String before(Row r) {
        int s = r.o.get("ago").getAsInt();
        return I18n.get("mce.editor.state.back." + r.o.get("kind").getAsString()) + ", "
                + (s < 60 ? I18n.get("mce.editor.state.ago.s", s) : I18n.get("mce.editor.state.ago.m", s / 60));
    }

    /** What it is called to be so close. */
    private String step(Row r) {
        double much = Double.parseDouble(now(r)), best = -1;
        String called = "";
        for (Suggest.Option o : session.known.of((r.group.equals("folk") ? "standing " : "tie ") + id(r))) {
            double from = Double.parseDouble(o.value());
            if (from > much || from < best) continue;
            best = from;
            called = I18n.get(o.label());
        }
        return called;
    }

    // --- what can be done with a line ---

    private void controls(Row r, int y) {
        int right = width - 18;
        switch (r.group) {
            case "back" -> {
                put(Component.translatable("mce.editor.state.go"), right - 90, y, 90, () -> {
                    session.request("state", "back", r.o.get("n").getAsString());
                    minecraft.setScreen(null);
                });
                return;
            }
            case "people" -> {
                put(Component.translatable("mce.editor.state.people.here"), right - 56, y, 56, () -> meet(r, "here"));
                put(Component.translatable("mce.editor.state.people.to"), right - 116, y, 56, () -> meet(r, "to")).active = r.o.has("far");
                return;
            }
            case "bond", "folk" -> {
                number(r, y, right, 0, 100, 5);
                return;
            }
            case "quest" -> {
                choice(r, y, right, "mce.editor.state.quest.", List.of("not_started", "active", "completed", "failed"));
                return;
            }
            case "event" -> {
                put(Component.translatable("mce.editor.state.run"), right - 74, y, 74, () -> {
                            session.request("play", "trigger", id(r));
                            minecraft.setScreen(null); // it is seen in the world
                        })
                        .icon(Icon.PLAY);
                boolean was = now(r).equals("true");
                put(Component.translatable("mce.editor.state.event." + was), right - 178, y, 100, () -> to(r, "" + !was))
                        .picked(was);
                return;
            }
            default -> {}
        }
        String type = r.o.get("type").getAsString();
        if (type.equals("bool")) {
            boolean yes = now(r).equals("true");
            put(Component.translatable("mce.editor.state." + (yes ? "yes" : "no")), right - 60, y, 60, () -> to(r, "" + !yes))
                    .picked(yes);
        } else if (r.o.has("all")) {
            List<String> all = new ArrayList<>();
            for (JsonElement e : r.o.getAsJsonArray("all")) all.add(e.getAsString());
            choice(r, y, right, "", all);
        } else if (type.equals("string")) words(r, y, right - 160, 160);
        else number(r, y, right, -1e9, 1e9, 1);
    }

    /** It is seen in the world. */
    private void meet(Row r, String how) {
        session.request("state", "people", id(r) + "=" + how);
        minecraft.setScreen(null);
    }

    private UiButton put(Component text, int x, int y, int w, Runnable does) {
        return addRenderableWidget(new UiButton(text, x, y, w, ROW - 3, does));
    }

    /** Less, the number, more; with Shift ten times as much. */
    private void number(Row r, int y, int right, double min, double max, int by) {
        double now = Double.parseDouble(now(r));
        for (int way : new int[] {-1, 1}) {
            UiButton b = put(Component.literal(way < 0 ? "-" : "+"), way < 0 ? right - 100 : right - 18, y, 18, () -> {
                double next = Math.clamp(now + way * by * (hasShiftDown() ? 10 : 1), min, max);
                to(r, next == Math.rint(next) ? Long.toString((long) next) : Double.toString(next));
            });
            b.active = way < 0 ? now > min : now < max;
        }
        words(r, y, right - 79, 58);
    }

    /** One of these: a click opens the list. */
    private void choice(Row r, int y, int right, String words, List<String> all) {
        java.util.function.UnaryOperator<String> say = v -> words.isEmpty() ? v : I18n.get(words + v);
        put(Component.literal(say.apply(now(r))), right - 120, y, 120, () -> {
            box.near(right - 120, y + ROW + 4);
            box.open(all.stream().map(v -> new Suggest.Option(v, say.apply(v))).toList(), o -> to(r, o.value()));
        });
    }

    /** What stands there; a click lets one write another. */
    private void words(Row r, int y, int x, int w) {
        if (!id(r).equals(writes)) {
            put(Component.literal(now(r).isEmpty() ? "-" : Ui.fit(font, now(r), w - 8)), x, y, w, () -> {
                writes = id(r);
            });
            return;
        }
        String typed = field == null ? now(r) : field.getValue();
        boolean fresh = field == null;
        field = new UiField(font, x, y, w, ROW - 3);
        field.setMaxLength(200);
        field.setValue(typed);
        if (fresh) field.setHighlightPos(0);
        addRenderableWidget(field);
        setFocused(field);
    }

    /** What was written is taken. */
    private void written() {
        if (writes == null) return;
        String what = writes, typed = field == null ? null : field.getValue();
        writes = null;
        field = null;
        for (Row r : rows) if (typed != null && r.o != null && id(r).equals(what) && !typed.equals(now(r))) to(r, typed);
    }

    private void to(Row r, String next) {
        session.request("state", r.group, id(r) + "=" + next);
    }

    /** All of it is forgotten, so it takes two clicks. */
    private void zero() {
        if (sure) {
            session.request("state", "reset", story());
            minecraft.setScreen(null);
            return;
        }
        sure = true;
        again();
    }

    private void told(JsonObject now) {
        if (now.equals(state) || minecraft == null || minecraft.screen != this) return;
        state = now;
        again();
    }

    private void again() {
        boolean finds = writes == null && getFocused() instanceof UiField f && f != field;
        rebuildWidgets();
        if (finds) for (var w : children()) if (w instanceof UiField f && f != field) setFocused(f);
    }

    @Override
    public void tick() {
        if (++ticks % AGAIN == 0 && writes == null && !box.visible()) session.request("state", "", story());
    }

    // --- input and drawing ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (box.visible()) return box.click(mx, my) || true;
        if (field != null && !field.isMouseOver(mx, my)) written();
        boolean was = sure;
        boolean done = super.mouseClicked(mx, my, button);
        if (writes != null && field == null) {
            again();
            return true;
        }
        if (was && sure) {
            sure = false;
            again();
        }
        return done;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int by = -(int) Math.signum(dy);
        if (box.visible()) return box.scroll(mx, my, by);
        written();
        first += by * 2;
        again();
        return true;
    }

    @Override
    public boolean charTyped(char c, int mods) {
        return box.visible() ? box.type(c) : super.charTyped(c, mods);
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (box.visible()) return box.key(key) || true;
        if (field != null && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER)) {
            written();
            again();
            return true;
        }
        if (field != null && key == GLFW.GLFW_KEY_ESCAPE) {
            writes = null;
            field = null;
            again();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g, mx, my, partial);
        bar.render(g, Icon.CHECK, title.getString() + ": " + session.names.words(story()), false);
        Ui.panel(g, left() + 6, TOP - 4, width - 8, height - 32);
        if (rows.isEmpty()) {
            String none = state == null ? "mce.editor.loading" : wanted.isBlank() ? "mce.editor.state.none" : "mce.editor.find.none";
            g.drawString(font, Component.translatable(none), left() + 16, TOP + 4, Ui.muted());
        }
        for (int i = first; i < rows.size() && y(i) + ROW <= height - 34; i++) {
            Row r = rows.get(i);
            int y = y(i);
            if (r.o == null) {
                ICONS[List.of(GROUPS).indexOf(r.group)].draw(g, left() + 15, y + 4, Ui.gold());
                g.drawString(font, Component.translatable("mce.editor.state.of." + r.group), left() + 30, y + 6, Ui.gold());
                g.fill(left() + 14, y + ROW - 2, width - 14, y + ROW - 1, Ui.line());
                continue;
            }
            if (my >= y - 1 && my < y + ROW - 1 && mx > left() + 10 && mx < width - 10 && !box.visible())
                g.fill(left() + 10, y - 1, width - 10, y + ROW - 2, Ui.HOVER);
            g.drawString(font, Ui.fit(font, name(r), (width - left()) / 2 - 40), left() + 30, y + 5, Ui.text());
            String step = switch (r.group) {
                case "bond", "folk" -> step(r);
                case "back" -> before(r);
                case "people" -> StateWords.does(r.o, now(r));
                case "event" -> StateWords.waits(r.o, session);
                default -> "";
            };
            boolean wrong = r.group.equals("people") && (r.o.has("stuck") || now(r).matches("nowhere|dead|hidden"));
            int end = width - (r.group.equals("people") ? 142 : r.group.equals("event") ? 204 : 126);
            int room = end - left() - 40 - Math.min(font.width(name(r)), (width - left()) / 2 - 40);
            boolean cut = font.width(step) > room;
            if (cut && my >= y - 1 && my < y + ROW - 1 && mx > end - room && mx < end && !box.visible())
                setTooltipForNextRenderPass(Component.literal(step));
            if (cut) step = Ui.fit(font, step, room);
            g.drawString(font, step, end - font.width(step), y + 5, wrong ? Ui.gold() : Ui.muted());
        }
        int n = (height - 34 - TOP) / ROW;
        if (rows.size() > n) {
            int h = height - 36 - TOP, bar = Math.max(10, h * n / rows.size());
            int top = TOP + (h - bar) * first / (rows.size() - n);
            g.fill(width - 11, top, width - 9, top + bar, Ui.gold());
        }
        for (var w : renderables) w.render(g, mx, my, partial);
        box.render(g, font, mx, my, width - 12, height - 34);
    }

    @Override
    public void onClose() {
        written();
        session.onState = j -> {};
        minecraft.setScreen(back);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
