package dev.mce.client.story;

import dev.mce.client.play.CodeScreen;
import dev.mce.client.play.ExamineScreen;
import dev.mce.client.play.ShopScreen;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.QuestPayloads;
import dev.mce.runtime.net.ShopPayloads;
import java.util.List;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** Client half of the story kit (D42): notes, large titles, code locks and hints over blocks. */
public final class StoryKit {
    private static final int IN = 16, OUT = 20;
    /** The kind of news a found note is, see {@link QuestPayloads.Notify}. */
    public static final int FOUND = 5;

    public static final int CLUE = 7;

    private final StoryLocale locale;
    /** A scene plays: windows wait until it is over. */
    private final BooleanSupplier inScene;

    private final Consumer<QuestPayloads.Notify> news;

    private List<KitPayloads.Note> notes = List.of();
    private List<KitPayloads.Story> stories = List.of();
    private final ClockHud clocks;
    private final FightHud fight;
    private final FightMarks marks = new FightMarks();
    private java.util.function.Supplier<List<dev.mce.client.play.FolksView.Folk>> folks = List::of;
    private String prompt;
    private Screen waiting;
    private KitPayloads.Title title;
    private int age;

    public StoryKit(StoryLocale locale, BooleanSupplier inScene, Consumer<QuestPayloads.Notify> news) {
        this.locale = locale;
        this.inScene = inScene;
        this.news = news;
        clocks = new ClockHud(locale);
        fight = new FightHud(locale);
    }

    /** Those who belong together, for the journal. */
    public void folks(java.util.function.Supplier<List<dev.mce.client.play.FolksView.Folk>> from) {
        folks = from;
    }

    public List<dev.mce.client.play.FolksView.Folk> folks() {
        return folks.get();
    }

    // --- payloads ---

    public void onNotes(KitPayloads.Notes p) {
        notes = List.copyOf(p.all());
        Optional<KitPayloads.Note> fresh = notes.stream()
                .filter(n -> p.fresh().filter(n.id()::equals).isPresent())
                .findFirst();
        if (fresh.isEmpty()) return;
        if (p.open()) waiting = open(null, fresh.get());
        else news.accept(new QuestPayloads.Notify(FOUND, fresh.get().title(), Optional.empty()));
    }

    public void onStories(KitPayloads.Stories p) {
        stories = List.copyOf(p.all());
    }

    public void onTitle(KitPayloads.Title p) {
        title = p;
        age = 0;
    }

    public void onLock(KitPayloads.Lock p) {
        waiting = new CodeScreen(p, locale.text(p.text()));
    }

    public void onExamine(KitPayloads.Examine p) {
        waiting = new ExamineScreen(p, locale::text);
    }

    /** After something was bought the same shop comes again. */
    public void onShop(ShopPayloads.Shop p) {
        if (Minecraft.getInstance().screen instanceof ShopScreen s && s.token() == p.token()) s.update(p);
        else waiting = shops.apply(p, locale.text(p.text()));
    }

    /** Makes the window of a shop. */
    public void shops(BiFunction<ShopPayloads.Shop, String, Screen> shops) {
        this.shops = shops;
    }

    private BiFunction<ShopPayloads.Shop, String, Screen> shops;

    public FightHud fight() {
        return fight;
    }

    private BesideHud beside;

    public void beside(BesideHud hud) {
        beside = hud;
    }

    public BesideHud beside() {
        return beside;
    }

    public FightMarks marks() {
        return marks;
    }

    public ClockHud clocks() {
        return clocks;
    }

    public void onLockResult(KitPayloads.LockResult p) {
        if (Minecraft.getInstance().screen instanceof CodeScreen s && s.token() == p.token())
            s.result(p.right(), p.left());
    }

    public void onPrompt(KitPayloads.Prompt p) {
        prompt = p.text().orElse(null);
    }

    public void reset() {
        notes = List.of();
        stories = List.of();
        prompt = null;
        waiting = null;
        title = null;
        clocks.reset();
        fight.reset();
        beside.reset();
        marks.reset();
    }

    // --- for the journal ---

    /** The newest first. */
    public List<KitPayloads.Note> notes() {
        return notes.reversed();
    }

    public List<KitPayloads.Story> stories() {
        return stories;
    }

    public Sheet sheet(KitPayloads.Note note) {
        return new Sheet(note, locale::text);
    }

    public Screen open(Screen back, KitPayloads.Note note) {
        return new NoteScreen(back, sheet(note));
    }

    // --- every tick and frame ---

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.isPaused()) return;
        clocks.tick();
        fight.tick();
        marks.tick();
        boolean free = mc.screen == null && !inScene.getAsBoolean();
        if (waiting != null && free) {
            if (waiting instanceof NoteScreen)
                mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1));
            mc.setScreen(waiting);
            waiting = null;
        } else if (title != null && (free || inScene.getAsBoolean()) && ++age > title.ticks()) title = null;
    }

    /** Large words are on the screen, the crosshair would cross them. */
    public boolean titled() {
        return title != null;
    }

    /** What the block in front of the player is for. */
    public void renderPrompt(GuiGraphics g) {
        Minecraft mc = Minecraft.getInstance();
        if (prompt == null || title != null || mc.options.hideGui || mc.screen != null || mc.player == null) return;
        prompt(g, mc, locale.text(prompt));
    }

    /** The key to use something and what it does, under the crosshair. */
    public static void prompt(GuiGraphics g, Minecraft mc, String does) {
        var use = new Keys.Does(mc.options.keyUse, does);
        Keys.row(g, mc.font, g.guiWidth() / 2, g.guiHeight() / 2 + 20, 1, List.of(use));
    }

    /** Large words in the middle: they come out of the dark, a line grows under them. */
    public void renderTitle(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (title == null || mc.options.hideGui || age == 0) return;
        float t = age + delta.getGameTimeDeltaPartialTick(false);
        float in = Mth.clamp(t / IN, 0, 1), out = Mth.clamp((title.ticks() - t) / OUT, 0, 1);
        float alpha = in * out;
        if (alpha < 0.02f) return;
        Font font = mc.font;
        int w = g.guiWidth(), h = g.guiHeight(), cy = Math.round(h * 0.4f);
        int dark = Ui.fade(Ui.deep(0xB0), alpha), clear = Ui.deep(0);
        g.fillGradient(0, cy - 70, w, cy - 25, clear, dark);
        g.fill(0, cy - 25, w, cy + 35, dark);
        g.fillGradient(0, cy + 35, w, cy + 80, dark, clear);
        String text = locale.text(title.text());
        float scale = Math.min(3, w * 0.6f / Math.max(1, font.width(text)));
        g.pose().pushPose();
        g.pose().translate(w / 2f, cy, 0);
        g.pose().scale(scale, scale, 1);
        float x = -(font.width(text) - 1) / 2f;
        g.drawString(font, text, x, -Ui.INK / 2f - 1, Ui.text(Game.bright(), alpha), false);
        g.pose().popPose();
        int y = cy + Math.round(scale * Ui.INK / 2) + 9;
        int half = Math.round(90 * Ui.settle((t - 4) / 26f));
        Game.rule(g, w / 2, w / 2 + half, y, Game.shine(), alpha);
        Game.rule(g, w / 2, w / 2 - half, y, Game.shine(), alpha);
        float late = Mth.clamp((t - 12) / IN, 0, 1) * out;
        if (title.sub().isPresent() && late > 0.02f)
            Ui.centered(
                    g,
                    font,
                    locale.text(title.sub().get()),
                    w / 2f,
                    Projection.snap(y + 9 + (1 - Ui.settle(late)) * 4),
                    Ui.text(Game.calm(), late));
    }
}
