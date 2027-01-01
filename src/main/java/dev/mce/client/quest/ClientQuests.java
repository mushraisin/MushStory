package dev.mce.client.quest;

import dev.mce.data.model.ProjectDef;
import dev.mce.client.story.StoryKit;
import dev.mce.client.text.StoryLocale;
import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Projection;
import dev.mce.client.ui.Sign;
import dev.mce.client.ui.Ui;
import dev.mce.runtime.net.QuestPayloads;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Client quests (M6, D13): the journal from the server, the tracker in the top right (title,
 * open objectives, a direction arrow and distance to the marker) and the banner for news.
 */
public final class ClientQuests {
    private static final int BANNER_TICKS = 70;
    private static final int TRACKER_WIDTH = 150;
    /** The column with the arrow and the distance. */
    private static final int WAY = 36;

    private final StoryLocale locale;
    private final KeyMapping journalKey;
    private List<QuestPayloads.Quest> quests = List.of();
    private String tracked;
    private final ArrayDeque<QuestPayloads.Notify> banners = new ArrayDeque<>();
    private int bannerAge;
    /** The screen belongs to a scene: news waits until it is over. */
    private final BooleanSupplier inScene;

    /** Whether the player wants to see the place in the world. */
    private final BooleanSupplier markers;

    private final QuestMarker marker;
    private static final int DIAL = 14;
    private int[] box = new int[4]; // where the task list was drawn last
    private StoryKit kit;

    /** A place outside of the tasks the player has to come to (D69). */
    private Supplier<Optional<Vec3>> lead = Optional::empty;

    public void leads(Supplier<Optional<Vec3>> to) {
        lead = to;
    }

    /** The other half of the journal. */
    public void connect(StoryKit kit) {
        this.kit = kit;
    }

    /** The key of the journal closes it too. */
    boolean closes(Screen journal, int key, int scan) {
        if (!journalKey.matches(key, scan)) return false;
        journal.onClose();
        return true;
    }

    public ClientQuests(
            StoryLocale locale,
            KeyMapping journalKey,
            BooleanSupplier inScene,
            BooleanSupplier markers,
            Projection screen) {
        this.markers = markers;
        marker = new QuestMarker(screen);
        this.inScene = inScene;
        this.locale = locale;
        this.journalKey = journalKey;
    }

    private static final int NEWS = 160, LOOKED = 80;
    private static final float QUICK = 0.12f;
    private ProjectDef.Tasks tasks = ProjectDef.Tasks.SHORT;
    /** How long the box with the quest stays, and how much of it has come in from the side. */
    private int stays;
    private float in, before;
    private boolean reading;

    public void onJournal(QuestPayloads.Journal p) {
        var old = tracked().map(q -> List.of(q.id(), q.objectives()));
        quests = List.copyOf(p.quests());
        tasks = p.tasks();
        if (tracked().isPresent() && !tracked().map(q -> List.of(q.id(), q.objectives())).equals(old)) stays = NEWS;
    }

    /** The box comes when there is something new in it, and goes again (D261). */
    private void box(Minecraft mc) {
        boolean busy = inScene.getAsBoolean() || mc.screen != null;
        if (reading && !(mc.screen instanceof JournalScreen)) stays = Math.max(stays, LOOKED);
        reading = mc.screen instanceof JournalScreen;
        if (stays > 0 && !busy) stays--;
        boolean shown = tasks == ProjectDef.Tasks.ALWAYS || tasks == ProjectDef.Tasks.SHORT && stays > 0;
        before = in;
        in = Mth.clamp(in + (shown && tracked().isPresent() ? QUICK : -QUICK), 0, 1);
    }

    public void onNotify(QuestPayloads.Notify p) {
        if (banners.size() < 8) banners.add(p);
        if (p.kind() == 0) tracked = null; // follow the newest quest
    }

    public void reset() {
        quests = List.of();
        banners.clear();
        tracked = null;
        stays = 0;
        in = before = 0;
    }

    List<QuestPayloads.Quest> quests() {
        return quests;
    }

    String text(String key) {
        return locale.text(key);
    }

    void track(String id) {
        tracked = id;
    }

    Optional<QuestPayloads.Quest> tracked() {
        Optional<QuestPayloads.Quest> chosen = quests.stream()
                .filter(q -> q.id().equals(tracked) && q.status() == 1)
                .findFirst();
        return chosen.or(() -> quests.stream().filter(q -> q.status() == 1 && !q.thoughts()).findFirst());
    }

    /** Where the player is led now. */
    public Optional<Vec3> goal() {
        return lead.get().or(() -> tracked().flatMap(QuestPayloads.Quest::marker));
    }

    /** Something is written in the journal. */
    public boolean any() {
        return !quests.isEmpty() || !kit.notes().isEmpty();
    }

    public void open() {
        Minecraft.getInstance().setScreen(new JournalScreen(this, kit));
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isPaused()) box(mc);
        while (journalKey.consumeClick()) if (mc.screen == null && mc.player != null) open();
        if (!banners.isEmpty() && !mc.isPaused() && !inScene.getAsBoolean() && ++bannerAge > BANNER_TICKS) {
            banners.poll();
            bannerAge = 0;
        }
    }

    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.player == null) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        float here = Ui.settle(Mth.lerp(partial, before, in));
        if (tracked().isEmpty() || here <= 0) box = new int[4];
        if (markers.getAsBoolean()) lead.get().ifPresent(to -> marker.render(g, mc, to, Sign.REACH, box, partial));
        tracked().ifPresent(q -> {
            if (markers.getAsBoolean()) q.marker().ifPresent(m -> marker.render(g, mc, m, work(q), box, partial));
            if (here <= 0) return;
            g.pose().pushPose();
            g.pose().translate((1 - here) * (TRACKER_WIDTH + 24), 0, 0);
            renderTracker(g, mc, q, partial);
            g.pose().popPose();
        });
        int top = trackerTop(g) - 5;
        kit.clocks().render(g, box[3] == 0 ? top : Math.round(Mth.lerp(here, top, box[3] + 5)));
        renderBanner(g, mc.font, partial);
    }

    /** So much of the top of the screen a boss and the news take now. */
    public int taken() {
        QuestPayloads.Notify n = banners.peek();
        return kit.fight().low() + (n == null ? 0 : n.kind() == 4 ? 20 : 48);
    }

    /** The marker stands for the first thing to do. */
    private static Sign work(QuestPayloads.Quest q) {
        return q.objectives().stream()
                .filter(o -> !o.done())
                .findFirst()
                .map(ClientQuests::sign)
                .orElse(Sign.QUEST);
    }

    private void renderBanner(GuiGraphics g, Font font, float partial) {
        QuestPayloads.Notify n = banners.peek();
        if (n == null) return;
        float t = bannerAge + partial;
        float alpha = Mth.clamp(Math.min(t / 6f, (BANNER_TICKS - t) / 10f), 0f, 1f);
        if (alpha <= 0.02f) return;
        String head = switch (n.kind()) {
            case 0 -> "mce.quest.started";
            case 1 -> "mce.quest.objective";
            case 2 -> "mce.quest.completed";
            case StoryKit.FOUND -> "mce.note.found";
            case StoryKit.CLUE -> "mce.clue.new";
            case 8 -> "mce.quest.thought";
            case 9 -> "mce.quest.answer";
            default -> "mce.quest.failed";
        };
        int color =
                n.kind() == 3 ? Game.bad() : n.kind() == 2 ? Game.good() : n.kind() == 4 ? Game.bright() : Game.shine();
        String title = text(n.titleKey());
        String line = Ui.fit(font, n.textKey().map(this::text).orElse(title), g.guiWidth() - 90);
        int cx = g.guiWidth() / 2, low = kit.fight().low(); // under a boss it comes from below
        int y = 22 + low + Math.round((1f - Ui.settle(t / 8f)) * (low > 0 ? 12 : -12));
        if (n.kind() == 4) { // story message: just the text, one line
            Game.ribbon(g, cx, y - 5, y + 12, font.width(title) / 2 + 18, color, alpha);
            Ui.centered(g, font, title, cx, y, Ui.text(Game.bright(), alpha));
            return;
        }
        Component top = Component.translatable(head);
        Game.ribbon(g, cx, y + 3, y + 39, Math.max(font.width(line), font.width(top)) / 2 + 22, color, alpha);
        Sign sign = n.kind() == 0
                ? Sign.QUEST
                : n.kind() == 1
                        ? Sign.CHECK
                        : n.kind() == 2
                                ? Sign.STAR
                                : n.kind() == StoryKit.FOUND || n.kind() == 8 || n.kind() == 9
                                        ? Sign.NOTE
                                        : n.kind() == StoryKit.CLUE ? Sign.EYE : Sign.CROSS;
        sign.medal(g, cx, y - 1, alpha);
        Ui.centered(g, font, top.getVisualOrderText(), cx, y + 14, Ui.text(color, alpha));
        Ui.centered(g, font, line, cx, y + 25, Ui.text(Game.bright(), alpha));
    }

    /** What kind of work an objective is. */
    static Sign sign(QuestPayloads.Objective o) {
        return switch (o.kind()) {
            case "talk" -> Sign.TALK;
            case "kill" -> Sign.KILL;
            case "collect", "give" -> Sign.COLLECT;
            case "reach" -> Sign.REACH;
            case "custom" -> Sign.STAR;
            case "think" -> Sign.NOTE;
            default -> Sign.GOAL;
        };
    }

    private static int trackerTop(GuiGraphics g) {
        return Math.max(70, g.guiHeight() / 4);
    }

    private void renderTracker(GuiGraphics g, Minecraft mc, QuestPayloads.Quest q, float partial) {
        Font font = mc.font;
        // below the toast column (recipes, advancements) so the two never cover each other
        int x = g.guiWidth() - TRACKER_WIDTH - 6, y = trackerTop(g);
        List<QuestPayloads.Objective> open =
                q.objectives().stream().filter(o -> !o.done()).limit(4).toList();
        // long objectives wrap to two lines instead of being cut
        List<List<net.minecraft.util.FormattedCharSequence>> rows = new java.util.ArrayList<>();
        int lines = 0;
        for (QuestPayloads.Objective o : open) {
            String count = o.need() > 1 ? " " + o.have() + "/" + o.need() : "";
            var split = font.split(
                    Component.literal(text(o.textKey()) + count),
                    TRACKER_WIDTH - 17 - (q.marker().isPresent() ? WAY : 0));
            List<net.minecraft.util.FormattedCharSequence> row = split.subList(0, Math.min(2, split.size()));
            rows.add(row);
            lines += row.size();
        }
        boolean way = q.marker().isPresent();
        int height = 17 + Math.max(way ? 41 : 0, lines * (font.lineHeight + 1) + open.size() * 3 - 3);
        box = new int[] {x - 9, y - 9, x + TRACKER_WIDTH + 3, y + height + 8};
        Game.slip(g, box[0], box[1], box[2], box[3], 1);
        String title = text(q.titleKey());
        title = Ui.fit(font, title, TRACKER_WIDTH - 4);
        Game.words(g, font, title, x, y, Game.gold());
        Game.rule(g, x, x + TRACKER_WIDTH - 6, y + 11, Game.line(), 1);
        y += 17;
        int spare = box[3] - 8 - y - 41; // the dial and the distance stand in the middle of what is left
        if (way) renderArrow(g, mc, q.marker().get(), x + TRACKER_WIDTH - 4 - WAY / 2, y + spare / 2, partial);
        for (int i = 0; i < open.size(); i++) {
            int color = open.get(i).optional() ? Game.muted() : Game.text();
            sign(open.get(i)).draw(g, x, y - 1, open.get(i).optional() ? 0.6f : 1);
            for (var line : rows.get(i)) {
                Game.words(g, font, line, x + 14, y, color);
                y += font.lineHeight + 1;
            }
            y += 3;
        }
    }

    /** Which way to go from where the player looks, how far, and whether it is above or below. */
    private static void renderArrow(GuiGraphics g, Minecraft mc, Vec3 target, int cx, int top, float partial) {
        Vec3 to = target.subtract(mc.player.getPosition(partial));
        int far = (int) Math.round(to.horizontalDistance());
        boolean other = Math.abs(to.y) > 4; // another floor
        int cy = top + DIAL;
        Game.medal(g, cx, cy, 1);
        String d = Component.translatable("mce.quest.distance", far).getString();
        int wide = Ui.ink(mc.font, d) + (other ? 11 : 0), left = cx - wide / 2, y = cy + DIAL + 5;
        if (other) Dots.pointer(g, left + 3, y + 3, to.y < 0 ? 180 : 0, 1);
        Game.words(g, mc.font, d, left + (other ? 11 : 0), y, Game.soft());
        if (far < 2) { // right here
            Sign.REACH.at(g, cx, cy, 1);
            return;
        }
        float turn = (float) Math.toDegrees(Math.atan2(-to.x, to.z)) - mc.player.getViewYRot(partial);
        Dots.pointer(g, cx, cy, turn, 1);
    }
}
