package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Hero;
import dev.mce.runtime.anim.Touches;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.glfw.GLFW;

/**
 * The answers of a choice (D50). The picked one is shown in the picture as if the cursor were on it, with
 * {@link AnswerMarks} to pull the hand and the answer itself.
 */
final class AnswerPanel {
    private static final int WIDTH = KeyPanel.WIDTH, ROW = 14;

    private enum What {
        TEXT,
        LEAD,
        HAND,
        ANIM,
        SPOT,
        ADD
    }

    private record Line(What what, int answer) {}

    private final Handles.Host host;
    private final Suggest.Known known;
    private final SuggestBox box;
    final AnswerMarks marks;
    private List<Line> lines = List.of();
    private JsonObject key;
    private int picked, first, left, top, bottom;
    private String typed; // null: not typing

    AnswerPanel(Handles.Host host, Projection screen, Suggest.Known known, SuggestBox box) {
        this.host = host;
        this.known = known;
        this.box = box;
        marks = new AnswerMarks(host, screen);
    }

    void bodies(Map<String, Touches.Body> now) {
        marks.bodies = now;
    }

    /** The answer that is shown as if it were pointed at, or -1. */
    int shown() {
        return key != null && Answers.cursor(key) ? picked : -1;
    }

    void layout(int width, int top, int bottom, JsonObject now) {
        left = width - WIDTH - 3;
        this.top = top;
        if (now != key) {
            enter();
            if (now != null) picked = first = 0;
        }
        key = Answers.choice(now) ? now : null;
        lines = new ArrayList<>();
        this.bottom = top;
        marks.answer = null;
        if (key == null) return;
        int n = Answers.of(key).size();
        picked = Math.clamp(picked, 0, Math.max(0, n - 1));
        if (n > 0 && Answers.cursor(key)) marks.answer = answer();
        for (int i = 0; i < n; i++) {
            lines.add(new Line(What.TEXT, i));
            if (i != picked) continue;
            lines.add(new Line(What.LEAD, i));
            if (!Answers.cursor(key)) continue;
            lines.add(new Line(What.HAND, i));
            lines.add(new Line(What.ANIM, i));
            lines.add(new Line(What.SPOT, i));
        }
        if (n < Answers.MOST) lines.add(new Line(What.ADD, n));
        int rows = Math.clamp((bottom - top - 22) / ROW, 0, lines.size());
        first = Math.clamp(first, 0, lines.size() - rows);
        this.bottom = top + 22 + rows * ROW;
    }

    int bottom() {
        return bottom;
    }

    boolean over(double mx, double my) {
        return key != null && mx >= left && mx < left + WIDTH && my >= top && my < bottom;
    }

    private Line at(double my) {
        int i = (int) Math.floor((my - top - 18) / ROW) + first;
        return my >= top + 18 && my < bottom - 4 && i < lines.size() ? lines.get(i) : null;
    }

    private JsonObject answer() {
        return Answers.answer(key, picked);
    }

    private void change(Runnable does) {
        host.remember().run();
        does.run();
        host.changed().run();
    }

    // --- the mouse ---

    boolean click(double mx, double my) {
        enter();
        if (!over(mx, my)) return false;
        Line l = at(my);
        if (l == null) return true;
        if (l.what == What.ADD) {
            change(() -> Answers.add(key, host.tree().newKey("text", "...")));
            picked = l.answer;
            return true;
        }
        if (l.what == What.TEXT && mx >= left + WIDTH - 15 && Answers.of(key).size() > 1) {
            change(() -> Answers.of(key).remove(l.answer));
            return true;
        }
        boolean mine = picked == l.answer;
        picked = l.answer;
        host.changed().run(); // the picture shows another answer
        switch (l.what) {
            case TEXT -> {
                if (mine || words(l.answer).isEmpty()) typed = words(l.answer);
            }
            case LEAD -> lead();
            case HAND -> hand();
            case ANIM -> anim();
            case SPOT ->
                change(() -> {
                    if (answer().has("spot")) answer().remove("spot");
                    else marks.spot(answer(), host.frame().toLocal(HereKeys.ahead(Minecraft.getInstance())));
                });
            default -> {}
        }
        return true;
    }

    private void lead() {
        List<Suggest.Option> all = new ArrayList<>();
        all.add(new Suggest.Option("on", I18n.get("mce.editor.answer.on")));
        all.add(new Suggest.Option("new", I18n.get("mce.editor.answer.new")));
        for (Suggest.Option o : Suggest.checkpoints(host.tree()))
            all.add(new Suggest.Option(
                    "go " + o.value(), I18n.get("mce.editor.answer.go", o.value()) + ", " + o.label()));
        for (Suggest.Option o : known.of("scene"))
            if (!o.value().equals(host.tree().id))
                all.add(new Suggest.Option("scene " + o.value(), I18n.get("mce.editor.answer.scene", o.value())));
        JsonObject a = answer();
        box.open(
                all,
                o -> change(() -> {
                    String[] w = o.value().split(" ");
                    if (w.length == 2) Answers.lead(a, w[0], w[1]);
                    else if (w[0].equals("on")) Answers.lead(a, "", "");
                    else Answers.lead(a, "go", Answers.path(host.doc()));
                }));
    }

    private void hand() {
        List<Suggest.Option> all = new ArrayList<>();
        for (String h : new String[] {"none", "right", "left"})
            all.add(new Suggest.Option(h, I18n.get("mce.editor.answer.hand." + h)));
        JsonObject a = answer();
        box.open(
                all,
                o -> change(() -> {
                    Answers.drop(a, true);
                    if (!o.value().equals("none")) marks.begin(a, o.value());
                }));
    }

    private void anim() {
        List<Suggest.Option> all =
                new ArrayList<>(List.of(new Suggest.Option("none", I18n.get("mce.editor.answer.hand.none"))));
        all.addAll(known.of("animation"));
        JsonObject a = answer();
        JsonElement now = a.get("anim");
        MovesScreen.ask(new MovesScreen.Ask(
                "anim",
                Hero.ME,
                now != null && now.isJsonPrimitive() ? now.getAsString() : "",
                all,
                id -> change(() -> Answers.anim(a, id.equals("none") ? "" : id)),
                null,
                null));
    }

    boolean scroll(double mx, double my, int by) {
        if (!over(mx, my)) return false;
        first += by;
        return true;
    }

    // --- typing ---

    private String words(int i) {
        JsonObject a = Answers.answer(key, i);
        String s = a.has("text") ? host.tree().text.getOrDefault(a.get("text").getAsString(), "") : "";
        return s.equals("...") ? "" : s;
    }

    boolean type(char c) {
        if (typed == null) return false;
        if (typed.length() < 80) typed += c;
        return true;
    }

    boolean key(int code) {
        if (typed == null) return false;
        switch (code) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_TAB -> enter();
            case GLFW.GLFW_KEY_ESCAPE -> typed = null;
            case GLFW.GLFW_KEY_BACKSPACE -> typed = typed.substring(0, Math.max(0, typed.length() - 1));
            default -> {}
        }
        return true;
    }

    private void enter() {
        if (typed == null || key == null) return;
        String text = typed.strip();
        typed = null;
        if (text.equals(words(picked))) return;
        change(() -> {
            JsonObject a = answer();
            if (!a.has("text")) a.addProperty("text", host.tree().newKey("text", "..."));
            String id = a.get("text").getAsString();
            host.tree().text.put(id, text.isEmpty() ? "..." : text);
            host.tree().changedText.add(id);
        });
    }

    // --- drawing ---

    void render(GuiGraphics g, Font font, double mx, double my) {
        if (key == null) return;
        Ui.panel(g, left, top, left + WIDTH, bottom);
        g.drawString(font, I18n.get("mce.editor.answers"), left + 6, top + 5, Ui.gold());
        Line hot = over(mx, my) ? at(my) : null;
        for (int i = first; i < lines.size(); i++) {
            int y = top + 18 + (i - first) * ROW;
            if (y + ROW > bottom - 3) break;
            line(g, font, lines.get(i), y, lines.get(i) == hot);
        }
    }

    private void line(GuiGraphics g, Font font, Line l, int y, boolean hot) {
        int right = left + WIDTH - 2;
        boolean head = l.what == What.TEXT;
        if (hot || head && l.answer == picked) g.fill(left + 2, y, right, y + ROW - 1, hot ? Ui.HOVER : Ui.picked());
        if (l.what == What.ADD) {
            Icon.PLUS.draw(g, left + 6, y + 2, Ui.green());
            g.drawString(font, I18n.get("mce.editor.answer.add"), left + 19, y + 3, hot ? Ui.text() : Ui.soft(), false);
            return;
        }
        if (head) {
            boolean typing = typed != null && l.answer == picked;
            String words = typing ? typed + "_" : words(l.answer);
            boolean none = words.isEmpty();
            String shown = Ui.fit(font, none ? I18n.get("mce.editor.answer.words") : words, WIDTH - 38);
            g.drawString(font, l.answer + 1 + ".", left + 6, y + 3, Ui.gold(), false);
            g.drawString(font, shown, left + 19, y + 3, typing ? Ui.gold() : none ? Ui.off() : Ui.text(), false);
            if (Answers.of(key).size() > 1) Icon.CROSS.draw(g, right - 11, y + 2, hot ? Ui.red() : Ui.off());
            return;
        }
        String name = I18n.get("mce.editor.answer." + l.what.name().toLowerCase(Locale.ROOT));
        g.drawString(font, name, left + 10, y + 3, Ui.soft(), false);
        int x = left + 64;
        Ui.inset(g, x, y + 1, right - 4, y + ROW - 1);
        g.drawString(font, Ui.fit(font, value(l), right - x - 10), x + 3, y + 3, Ui.text(), false);
    }

    private String value(Line l) {
        JsonObject a = Answers.answer(key, l.answer);
        return switch (l.what) {
            case LEAD -> {
                if (!Answers.goes(a).isEmpty()) yield I18n.get("mce.editor.answer.go", Answers.goes(a));
                JsonObject then = a.has("then") ? a.getAsJsonObject("then") : new JsonObject();
                yield then.has("scene")
                        ? I18n.get("mce.editor.answer.scene", then.get("scene").getAsString())
                        : I18n.get("mce.editor.answer.on");
            }
            case HAND -> {
                String h = Answers.hand(a);
                String to = Answers.lean(a, true)
                        .filter(x -> x.has("to"))
                        .map(x -> ": " + x.get("to").getAsString())
                        .orElse("");
                yield I18n.get("mce.editor.answer.hand." + (h.isEmpty() ? "none" : h)) + to;
            }
            case ANIM ->
                Answers.lean(a, false)
                        .map(x -> x.get("anim").getAsString())
                        .orElseGet(() -> I18n.get("mce.editor.answer.hand.none"));
            case SPOT -> I18n.get("mce.editor.answer.spot." + (a.has("spot") ? "own" : "row"));
            default -> "";
        };
    }
}
