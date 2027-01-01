package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.client.MceSounds;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Ui;
import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** The words of {@link HouseStage}: who lives where, what they can learn, their quests and their talks (D257). */
final class HouseScreen extends Screen {
    private static final int ROW = 27;

    private final HouseStage stage;
    private final KeyMapping key;
    private final UnaryOperator<String> text;
    private HousePaint paint;
    private boolean leaves, said;
    /** The thing that was clicked last, counted on this page; the first row of the list that is seen. */
    private int chosen = -1, first;

    private final List<Spot> spots = new ArrayList<>();

    /** A part of the picture that can be clicked. */
    private record Spot(int x0, int y0, int x1, int y1, Runnable does) {
        boolean has(double x, double y) {
            return x >= x0 && x < x1 && y >= y0 && y < y1;
        }
    }

    HouseScreen(HouseStage stage, KeyMapping key, UnaryOperator<String> text) {
        super(Component.translatable("mce.roles.title"));
        this.stage = stage;
        this.key = key;
        this.text = text;
    }

    void news(JsonArray list) {
        HouseRoom r = stage.room();
        int had = r == null ? 0 : r.learned();
        String who = r == null ? "" : r.word("id");
        stage.news(list);
        r = stage.room();
        if (r == null || !r.word("id").equals(who)) {
            if (!who.isEmpty()) away();
        } else if (!r.open()) away();
        else if (r.learned() > had) {
            MceSounds.play(SoundEvents.PLAYER_LEVELUP, 1.3f, 0.35f);
            stage.glad();
        }
    }

    @Override
    protected void init() {
        paint = new HousePaint(stage, font, MceServices.look().style().id());
    }

    private String called(HouseRoom r) {
        String own = text.apply(r.word("name"));
        return own.isBlank() ? minecraft.player.getGameProfile().getName() : own;
    }

    // --- the hand ---

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (stage.seen() < 0.5f || leaves) return true;
        if (button == 1 && stage.at() >= 0) {
            away();
            return true;
        }
        for (int i = spots.size() - 1; i >= 0; i--) {
            if (!spots.get(i).has(mx, my)) continue;
            spots.get(i).does.run();
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        HouseRoom r = stage.room();
        if (r == null) return true;
        int way = -(int) Math.signum(dy == 0 ? dx : dy);
        if (stage.side() < 0) first = Math.max(0, first + way);
        else page(stage.page() + way);
        return true;
    }

    @Override
    public boolean keyPressed(int k, int scan, int mods) {
        if (key.matches(k, scan)) onClose();
        else if (k == GLFW.GLFW_KEY_ESCAPE && stage.at() >= 0) away();
        else if (k == GLFW.GLFW_KEY_LEFT || k == GLFW.GLFW_KEY_A) beside(-1);
        else if (k == GLFW.GLFW_KEY_RIGHT || k == GLFW.GLFW_KEY_D) beside(1);
        else if (k == GLFW.GLFW_KEY_ENTER && stage.at() >= 0 && stage.side() > 0) learn();
        else return super.keyPressed(k, scan, mods);
        return true;
    }

    /** The next one whose door is open; before the house the first of them. */
    private void beside(int way) {
        List<HouseRoom> all = stage.rooms();
        int at = stage.at() < 0 ? way > 0 ? -1 : all.size() : stage.at();
        for (int i = at + way; i >= 0 && i < all.size(); i += way) {
            if (!all.get(i).open()) continue;
            into(i, stage.side());
            return;
        }
    }

    private void into(int room, int side) {
        chosen = -1;
        first = 0;
        stage.guest("");
        stage.go(room, side);
    }

    private void away() {
        into(-1, 1);
    }

    private void page(int to) {
        int pages = Math.max(1, Mth.positiveCeilDiv(stage.room().list("steps").size(), HouseStage.SHELF));
        int now = Mth.clamp(to, 0, pages - 1);
        if (now == stage.page()) return;
        chosen = -1;
        stage.page(now);
    }

    private void shut(HouseRoom r) {
        MceSounds.play(SoundEvents.CHAIN_HIT, 0.8f, 0.8f);
    }

    private void tell(String what, JsonElement value) {
        if (said) return;
        JsonObject o = new JsonObject();
        o.addProperty("role", stage.room().word("id"));
        o.add(what, value);
        PlayView.send("roles", o);
    }

    /** What closes the window: the server goes on with it. */
    private void goes(String what, JsonElement value) {
        MceSounds.play(SoundEvents.BOOK_PAGE_TURN, 0.9f, 0.9f);
        tell(what, value);
        said = true;
        onClose();
    }

    private JsonObject step(int i) {
        if (i < 0) return null;
        List<JsonObject> steps = stage.room().list("steps");
        int n = stage.page() * HouseStage.SHELF + i;
        return n < steps.size() ? steps.get(n) : null;
    }

    private void learn() {
        JsonObject s = step(chosen);
        if (s == null) return;
        if (s.get("may").getAsString().equals("can")) tell("learn", s.get("id"));
        else MceSounds.play(SoundEvents.CHAIN_HIT, 1.1f, 0.5f);
    }

    @Override
    public void tick() {
        if (leaves && !stage.on()) super.onClose();
    }

    private void bye() {
        if (said) return;
        said = true;
        JsonObject o = new JsonObject();
        o.addProperty("close", true);
        PlayView.send("roles", o);
    }

    @Override
    public void onClose() {
        bye();
        leaves = true;
        stage.leave();
    }

    @Override
    public void removed() {
        bye();
        stage.leave();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // --- the picture ---

    @Override
    public void renderBackground(GuiGraphics g, int mx, int my, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        spots.clear();
        float a = stage.seen();
        float x = mx / (float) width * 2 - 1, y = my / (float) height * 2 - 1;
        if (a <= 0.02f) return;
        paint.alpha = a;
        if (stage.room() == null) house(g, mx, my, x, y);
        else {
            stage.hover(-1, x, y);
            inside(g, stage.room(), mx, my);
        }
    }

    private void house(GuiGraphics g, int mx, int my, float x, float y) {
        String head = title.getString();
        Game.heading(g, font, head, width / 2, 12, Math.max(90, font.width(head) / 2 + 44), paint.fade(Game.text()));
        List<HouseRoom> all = stage.rooms();
        if (all.isEmpty()) Game.centered(g, font, I18n.get("mce.roles.none"), width / 2f, height / 2f, paint.fade(Game.soft()));
        int over = -1;
        for (int i = 0; i < all.size(); i++) {
            float[] b = stage.box(i);
            if (mx >= b[0] && mx < b[2] && my >= b[1] && my < b[3]) over = i;
        }
        stage.hover(over, x, y);
        for (int i = 0; i < all.size(); i++) {
            HouseRoom r = all.get(i);
            float[] b = stage.box(i);
            int at = i;
            spots.add(new Spot((int) b[0], (int) b[1], (int) b[2], (int) b[3], r.open() ? () -> into(at, 1) : () -> shut(r)));
            paint.door(g, called(r), (b[0] + b[2]) / 2, b[3], (int) (b[2] - b[0]) - 6, !r.open(), i == over, r.is("now"), r.fresh());
        }
        if (over < 0) return;
        HouseRoom r = all.get(over);
        String words = text.apply(r.word(r.open() ? "about" : "shut"));
        if (words.isBlank() && !r.open()) words = I18n.get("mce.roles.locked");
        if (!words.isBlank()) paint.said(g, null, Game.rows(font, words, Math.min(320, width - 60), 2), width / 2, height - 8);
    }

    private void inside(GuiGraphics g, HouseRoom r, int mx, int my) {
        int w = paint.name(g, called(r), r.is("now") ? I18n.get("mce.roles.now") : "", 14, 12);
        spots.add(new Spot(14, 12, 14 + w, 42, this::away));
        List<JsonObject> steps = r.list("steps");
        boolean tells = !r.list("tasks").isEmpty() || !r.list("talks").isEmpty();
        int y = height - 34, x = 14;
        x += tab(g, "mce.roles.back", x, y, false, mx, my, this::away) + 6;
        if (!steps.isEmpty() && tells) {
            x += tab(g, "mce.roles.steps", x, y, stage.side() > 0, mx, my, () -> into(stage.at(), 1)) + 6;
            x += tab(g, "mce.roles.tells", x, y, stage.side() < 0, mx, my, () -> into(stage.at(), -1)) + 6;
        } else if (tells && stage.side() > 0) stage.go(stage.at(), -1);
        else if (!tells && stage.side() < 0) stage.go(stage.at(), 1);
        if (r.is("plays")) {
            String s = I18n.get("mce.roles.play");
            int wide = paint.wide(s, 112);
            boolean lit = in(mx, my, width - 14 - wide, height - 38, wide, 30);
            paint.go(g, s, width - 14 - wide, height - 38, wide, lit, true);
            spots.add(new Spot(width - 14 - wide, height - 38, width - 14, height - 8, () -> goes("play", new com.google.gson.JsonPrimitive(true))));
        }
        if (stage.side() > 0) shelves(g, r, steps, mx, my);
        else rows(g, r, mx, my);
    }

    private int tab(GuiGraphics g, String label, int x, int y, boolean on, int mx, int my, Runnable does) {
        String s = I18n.get(label);
        int w = paint.wide(s, 60);
        paint.tab(g, s, x, y, w, on, in(mx, my, x, y, w, 26));
        if (!on) spots.add(new Spot(x, y, x + w, y + 26, does));
        return w;
    }

    private static boolean in(int mx, int my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    // --- what can be learned ---

    private void shelves(GuiGraphics g, HouseRoom r, List<JsonObject> steps, int mx, int my) {
        if (steps.isEmpty()) return;
        String price = r.word("price");
        paint.purse(g, price, r.about.get("has").getAsInt(), width - 14, 14);
        int over = -1, from = stage.page() * HouseStage.SHELF;
        for (int i = 0; i < HouseStage.SHELF && from + i < steps.size(); i++) {
            float[] at = stage.stands(i);
            int half = (int) (at[2] * 0.47f), x = (int) at[0], low = (int) at[1];
            if (in(mx, my, x - half, low - (int) (at[2] * 0.75f), 2 * half, (int) at[2])) over = i;
            int n = i;
            spots.add(new Spot(x - half, low - (int) (at[2] * 0.75f), x + half, low + (int) (at[2] * 0.25f), () -> pick(n)));
        }
        stage.thing(over >= 0 ? over : chosen);
        for (int i = 0; i < HouseStage.SHELF && from + i < steps.size(); i++) {
            float[] at = stage.stands(i);
            paint.tag(g, steps.get(from + i), price, at[0], at[1] + at[2] * 0.06f, i == chosen || i == over);
        }
        int middle = (int) stage.stands(1)[0];
        int pages = Mth.positiveCeilDiv(steps.size(), HouseStage.SHELF);
        if (pages > 1) paint.pips(g, pages, stage.page(), middle, height - 20);
        JsonObject s = step(over >= 0 ? over : chosen);
        if (s == null) return;
        String may = s.get("may").getAsString();
        List<FormattedCharSequence> rows = new ArrayList<>();
        int room = Math.min(260, 2 * (width - middle) - 60);
        if (s.has("about")) rows.addAll(Game.rows(font, text.apply(s.get("about").getAsString()), room, 2));
        String gives = HouseRoom.gives(s);
        if (!gives.isEmpty()) for (var row : Game.rows(font, gives, room, 2)) rows.add(FormattedCharSequence.composite(row));
        String why = why(r, s, may);
        boolean button = why.isEmpty();
        int low = height - 42 - (r.is("plays") ? 4 : 0);
        if (button) {
            String label = I18n.get("mce.roles.learn");
            int wide = paint.wide(label, 120);
            boolean lit = in(mx, my, middle - wide / 2, low - 30, wide, 30);
            if (over < 0 || over == chosen) {
                paint.go(g, label, middle - wide / 2, low - 30, wide, lit, true);
                spots.add(new Spot(middle - wide / 2, low - 30, middle + wide / 2, low, this::learn));
            }
            low -= 34;
        } else rows.addAll(Game.rows(font, why, room, 2));
        paint.said(g, text.apply(s.get("name").getAsString()), rows, middle, low);
    }

    private void pick(int i) {
        MceSounds.play(SoundEvents.ITEM_PICKUP, 0.8f, 0.3f);
        chosen = i;
    }

    /** Why it cannot be learned now; empty when it can. */
    private String why(HouseRoom r, JsonObject s, String may) {
        return switch (may) {
            case "can" -> "";
            case "done" -> I18n.get("mce.roles.done");
            case "dear" -> I18n.get("mce.roles.dear." + r.word("price"), s.get("cost").getAsInt() - r.about.get("has").getAsInt());
            case "needs" -> {
                List<String> names = new ArrayList<>();
                for (JsonElement n : s.getAsJsonArray("needs"))
                    for (JsonObject o : r.list("steps"))
                        if (o.get("id").equals(n) && o.get("has").getAsInt() == 0) names.add(text.apply(o.get("name").getAsString()));
                yield I18n.get("mce.roles.needs", String.join(", ", names));
            }
            default -> I18n.get("mce.roles.later");
        };
    }

    // --- quests and talks ---

    private void rows(GuiGraphics g, HouseRoom r, int mx, int my) {
        List<Line> all = new ArrayList<>();
        List<JsonObject> tasks = r.list("tasks"), talks = r.list("talks");
        if (!tasks.isEmpty()) all.add(new Line(I18n.get("mce.roles.tasks"), null, true));
        tasks.forEach(t -> all.add(new Line(text.apply(t.get("name").getAsString()), t, true)));
        if (!talks.isEmpty()) all.add(new Line(I18n.get("mce.roles.talks"), null, false));
        talks.forEach(t -> all.add(new Line(text.apply(t.get("name").getAsString()), t, false)));
        int top = 54, wide = Math.min(260, width / 2 - 24), fits = Math.max(1, (height - 84 - top) / ROW);
        first = Mth.clamp(first, 0, Math.max(0, all.size() - fits));
        Line over = null;
        for (int i = first; i < Math.min(all.size(), first + fits); i++) {
            Line l = all.get(i);
            int y = top + (i - first) * ROW;
            if (l.about == null) {
                paint.head(g, l.name, 18, y + 12, wide);
                continue;
            }
            boolean may = l.task ? l.about.get("state").getAsString().equals("new") : l.about.get("may").getAsBoolean(), lit = in(mx, my, 14, y, wide, 24);
            if (lit) over = l;
            paint.row(g, l.name, state(l), 14, y, wide, lit && may, may, l.about.get("points").getAsInt());
            if (may) spots.add(new Spot(14, y, 14 + wide, y + 24, () -> goes(l.task ? "quest" : "talk", l.about.get(l.task ? "quest" : "at"))));
        }
        if (all.size() > fits) Game.bar(g, 14, 14 + wide, top + fits * ROW + 2, (first + fits) / (float) all.size(), Game.gold(), paint.alpha * 0.6f);
        stage.guest(over == null || over.task || !over.about.has("with") ? "" : over.about.get("with").getAsString());
        if (over == null) return;
        String words = over.task && over.about.has("about") ? text.apply(over.about.get("about").getAsString())
                : !over.task && over.about.has("called") ? I18n.get("mce.roles.with", text.apply(over.about.get("called").getAsString())) : "";
        if (!words.isBlank()) paint.said(g, null, Game.rows(font, words, wide - 40, 2), 14 + wide / 2, height - 42);
    }

    /** @param about null for a heading */
    private record Line(String name, JsonObject about, boolean task) {}

    private static String state(Line l) {
        if (l.task) {
            String s = l.about.get("state").getAsString();
            return I18n.get("mce.roles.state." + s);
        }
        return I18n.get(!l.about.get("heard").getAsBoolean() ? "mce.roles.state.talk" : l.about.get("may").getAsBoolean() ? "mce.roles.state.again" : "mce.roles.state.heard");
    }

    static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath("mce", path);
    }
}
