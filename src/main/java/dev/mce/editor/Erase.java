package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.ui.Icon;
import dev.mce.client.ui.Ui;
import dev.mce.client.ui.UiButton;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.client.event.ScreenEvent;
import org.lwjgl.glfw.GLFW;

/**
 * Asks before a part of the story, or all of it, is deleted (D210): what goes with it and who still needs it. It
 * lies over any window of the editor; afterwards the same card brings the thing back.
 */
final class Erase {
    /** The kind of a whole story; the server calls it so too. */
    static final String STORY = "story";

    private static final int W = 250, PAD = 10, LINE = 10, SHOWN = 6;

    private enum Step {
        ASKS,
        WAITS,
        GONE
    }

    private record Line(Icon icon, int color, FormattedCharSequence words, int tint) {}

    private final EditorSession session;
    private Screen at;
    private Step step = Step.ASKS;
    private String kind, id, name, said = "";
    private Runnable left;
    private JsonObject answer;
    private List<UiButton> buttons = List.of();

    Erase(EditorSession session) {
        this.session = session;
    }

    /** Asks about a document that is open; its window closes when it is gone. */
    void ask(Screen from, DocTree tree) {
        ask(from, tree.kind, tree.id, tree.name(), () -> {
            session.request("close", "", tree.ns);
            HomeScreen.open(session);
        });
    }

    void ask(Screen from, String kind, String id) {
        ask(from, kind, id, session.known.called(kind, id), () -> {});
    }

    /** @param ns the short id of the story */
    void story(Screen from, String ns) {
        ask(from, STORY, ns, session.names.words(ns), () -> {});
    }

    private void ask(Screen from, String kind, String id, String name, Runnable left) {
        boolean whole = kind.equals("project") || kind.equals(STORY); // where a story begins is the story itself
        this.kind = whole ? STORY : kind;
        this.id = whole ? id.split(":")[0] : id;
        this.name = whole ? session.names.words(this.id) : name;
        this.left = left;
        at = from;
        said = "";
        answer = null;
        turn(Step.ASKS);
        session.request("uses", this.kind, this.id);
    }

    /** What the server knows about it. */
    void uses(JsonObject body) {
        if (at == null || step != Step.ASKS || !body.get("id").getAsString().equals(id)) return;
        answer = body;
        turn(Step.ASKS);
    }

    /** True: the answer was about what is deleted here. */
    boolean result(JsonObject r) {
        if (at == null || step != Step.WAITS || !r.has("message")) return false;
        String raw = r.get("message").getAsString();
        if (raw.startsWith("mce.editor.deleted")) {
            forget();
            left.run();
            left = () -> {};
            at = Minecraft.getInstance().screen;
            turn(Step.GONE);
            said = raw.startsWith("mce.editor.deleted_pack") ? I18n.get("mce.editor.erase.pack_back") : "";
        } else if (raw.startsWith("mce.editor.undeleted")) at = null;
        else {
            said = EditorText.message(raw);
            turn(Step.ASKS);
        }
        if (Minecraft.getInstance().screen instanceof StoryScreen s) s.again();
        if (step == Step.GONE && at instanceof PacksScreen p) p.gone(id);
        return true;
    }

    /** It is not offered as something to go on with. */
    private void forget() {
        boolean whole = kind.equals(STORY);
        session.recent.removeIf(r -> whole ? r[1].startsWith(id + ":") : r[0].equals(kind) && r[1].equals(id));
        if (whole && id.equals(session.story)) session.story = null;
    }

    private void turn(Step to) {
        step = to;
        buttons = switch (to) {
            case ASKS -> answer == null || !can()
                    ? List.of(button("gui.cancel", Icon.BACK, this::close))
                    : List.of(button("mce.editor.delete", Icon.TRASH, this::delete), button("gui.cancel", Icon.BACK, this::close));
            case WAITS -> List.of();
            case GONE -> List.of(
                    button("mce.editor.erase.undo", Icon.UNDO, () -> {
                        turn(Step.WAITS);
                        session.request("undelete", kind, id);
                    }),
                    button("gui.done", Icon.CHECK, this::close).primary());
        };
    }

    /** What was never saved is only in this window. */
    private boolean fresh() {
        return !answer.get("own").getAsBoolean() && !answer.get("pack").getAsBoolean();
    }

    private boolean can() {
        return answer.get("own").getAsBoolean() || fresh();
    }

    private void delete() {
        if (fresh()) {
            at = null;
            forget();
            left.run();
            return;
        }
        turn(Step.WAITS);
        session.request("delete", kind, id);
    }

    private void close() {
        at = null;
    }

    private static UiButton button(String key, Icon icon, Runnable does) {
        return new UiButton(Component.translatable(key), 0, 0, 20, 18, does).icon(icon);
    }

    // --- the words ---

    private void say(List<Line> to, Font font, String words, int color) {
        for (var l : font.split(Component.literal(words), W - 2 * PAD)) to.add(new Line(null, color, l, 0));
    }

    private List<Line> lines(Font font) {
        List<Line> out = new ArrayList<>();
        if (step == Step.GONE) {
            say(out, font, name, Ui.text());
            if (!said.isEmpty()) say(out, font, said, Ui.soft());
            return out;
        }
        say(out, font, name, Ui.text());
        if (answer == null) say(out, font, I18n.get("mce.editor.loading"), Ui.muted());
        else if (!can()) say(out, font, I18n.get("mce.editor.erase.pack"), Ui.soft());
        else if (fresh()) say(out, font, I18n.get("mce.editor.erase.fresh"), Ui.soft());
        else {
            int stands = answer.get("stands").getAsInt();
            boolean pack = answer.get("pack").getAsBoolean();
            if (kind.equals(STORY)) {
                say(out, font, I18n.get("mce.editor.erase.parts", answer.get("parts").getAsInt(), stands), Ui.soft());
                say(out, font, I18n.get("mce.editor.erase.progress"), Ui.soft());
            } else if (stands > 0 && !pack) say(out, font, I18n.get("mce.editor.erase.stands", stands), Ui.soft());
            if (pack) say(out, font, I18n.get("mce.editor.erase.pack_too"), Ui.soft());
            users(out, font);
        }
        if (!said.isEmpty()) say(out, font, said, Ui.red());
        return out;
    }

    /** Who still needs it: there something else has to be chosen. */
    private void users(List<Line> out, Font font) {
        var uses = answer.getAsJsonArray("uses");
        if (uses.isEmpty() || answer.get("pack").getAsBoolean()) return;
        out.add(null);
        say(out, font, I18n.get("mce.editor.erase.uses"), Ui.gold());
        int n = uses.size() > SHOWN ? SHOWN - 1 : uses.size();
        for (JsonElement e : uses.asList().subList(0, n)) {
            JsonObject o = e.getAsJsonObject();
            String of = o.get("kind").getAsString();
            String words = Component.translatable("mce.editor.one." + of).getString() + ": "
                    + session.known.called(of, o.get("id").getAsString());
            var shown = Component.literal(Ui.fit(font, words, W - 2 * PAD - 14)).getVisualOrderText();
            out.add(new Line(Kinds.icon(of), Ui.text(), shown, StoryGraph.color(of)));
        }
        if (uses.size() > n) say(out, font, I18n.get("mce.editor.erase.more", uses.size() - n), Ui.muted());
        say(out, font, I18n.get("mce.editor.erase.then"), Ui.soft());
    }

    // --- the card ---

    private boolean open(Screen s) {
        if (at != s && step != Step.WAITS) at = null;
        return at != null && at == s;
    }

    void onKey(ScreenEvent.KeyPressed.Pre e) {
        if (!open(e.getScreen())) return;
        e.setCanceled(true);
        if (e.getKeyCode() == GLFW.GLFW_KEY_ESCAPE) at = null;
    }

    void onClick(ScreenEvent.MouseButtonPressed.Pre e) {
        if (!open(e.getScreen())) return;
        e.setCanceled(true);
        for (UiButton b : buttons) if (b.mouseClicked(e.getMouseX(), e.getMouseY(), e.getButton())) return;
    }

    void render(ScreenEvent.Render.Post e) {
        Screen s = e.getScreen();
        if (!open(s)) return;
        GuiGraphics g = e.getGuiGraphics();
        Font font = Minecraft.getInstance().font;
        List<Line> lines = lines(font);
        int high = PAD + 14 + lines.size() * LINE + 6 + 18 + PAD, x = (s.width - W) / 2, y = Math.max(2, (s.height - high) / 2);
        g.pose().pushPose();
        g.pose().translate(0, 0, 950); // over the help too
        g.fill(0, 0, s.width, s.height, Ui.deep(0x90));
        Ui.panel(g, x, y, x + W, y + high);
        Ui.panel(g, x, y, x + W, y + high); // twice: no text may show through
        String title = I18n.get(step == Step.GONE
                ? "mce.editor.erase.gone"
                : kind.equals(STORY) ? "mce.editor.erase.story" : "mce.editor.erase." + kind);
        g.drawString(font, title, x + PAD, y + PAD - 1, Ui.gold());
        int to = y + PAD + 14;
        for (Line l : lines) {
            if (l != null) {
                if (l.icon != null) l.icon.draw(g, x + PAD, to - 1, l.tint);
                g.drawString(font, l.words, x + PAD + (l.icon == null ? 0 : 14), to, l.color);
            }
            to += LINE;
        }
        int w = (W - 2 * PAD - 4) / 2, bx = x + W - PAD - buttons.size() * (w + 4) + 4;
        for (UiButton b : buttons) {
            b.setPosition(bx, y + high - PAD - 18);
            b.setWidth(w);
            b.render(g, e.getMouseX(), e.getMouseY(), e.getPartialTick());
            bx += w + 4;
        }
        g.pose().popPose();
    }
}
