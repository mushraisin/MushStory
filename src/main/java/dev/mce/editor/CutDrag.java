package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.ui.Mods;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.TrackKey.Level;
import java.util.List;
import java.util.Map;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;

/** The mouse on the scale of a scene (D184): picks, pulls, stretches, draws a frame around many keys. */
final class CutDrag {
    private enum Mode {
        NONE,
        SEEK,
        END,
        MOVE,
        LEFT,
        RIGHT,
        BORDER,
        BOX,
        TALL,
        LINE
    }

    private final TimelineScreen s;
    private final CutView view;
    private Mode mode = Mode.NONE;
    private CutView.Hit on = CutView.NOTHING;
    private double fromX, fromY, x, y;
    private boolean moved;
    private long clicked;
    private Map<JsonObject, Integer> times = Map.of();
    private List<Integer> points = List.of();
    private int[] offsets = {0};
    private int base, number;
    private List<JsonObject> had = List.of();
    private List<Level> levels = List.of();

    CutDrag(TimelineScreen s) {
        this.s = s;
        view = s.view;
    }

    boolean busy() {
        return mode != Mode.NONE;
    }

    /** The mouse is over something and holds nothing. */
    void over(CutView.Hit h, double mx, double my) {
        if (mode != Mode.LINE) view.held = h.on() == CutView.On.LINE ? hold(mx, my) : null;
    }

    private SoundLine.Hold hold(double mx, double my) {
        return SoundLine.find(view, view.loud, view.loudBox(), mx, my);
    }

    /** Something on the scale is pulled, so it must not move by itself. */
    boolean still() {
        return mode != Mode.NONE && mode != Mode.TALL;
    }

    boolean click(double mx, double my, int button) {
        if (Math.abs(my - view.top()) <= 2) {
            start(Mode.TALL, mx, my);
            return true;
        }
        on = view.at(mx, my, s.picks);
        if (on.on() == CutView.On.NOTHING) return my >= view.top();
        boolean twice = Util.getMillis() - clicked < 300 && Math.hypot(mx - fromX, my - fromY) < 4;
        clicked = Util.getMillis();
        fromX = mx;
        fromY = my;
        int time = Math.min(view.scale.time(mx), SceneKeys.duration(s.tree.doc));
        if (button == 1) {
            if (on.item() != null && !s.picks.has(on.item().key())) pick(false);
            if (on.shot() != null && on.item() == null && !on.shot().keys().stream().allMatch(s.picks::has)) pick(false);
            view.held = on.on() == CutView.On.LINE ? hold(mx, my) : null;
            if (on.on() == CutView.On.NAME && !on.row().who().isEmpty()) s.row(on.row().who());
            s.right.open(mx, my, s.keys.menu(on, time));
            return true;
        }
        if (button != 0) return true;
        switch (on.on()) {
            case RULER -> {
                start(Mode.SEEK, mx, my);
                s.seek(time);
            }
            case END -> start(Mode.END, mx, my);
            case ARROW -> view.rows.turn(on.row().who());
            case NAME -> name(twice);
            case PLUS -> s.adds.plus(on.row());
            case EMPTY -> {
                if (twice && on.row() != null) {
                    s.seek(time);
                    s.adds.plus(on.row());
                    return true;
                }
                had = Mods.shift() ? List.copyOf(s.picks.all()) : List.of();
                start(Mode.BOX, mx, my);
            }
            case SHOT -> {
                pick(Mods.shift());
                start(Mode.SEEK, mx, my);
                s.seek(time);
            }
            case BORDER -> {
                number = on.shot().number();
                start(Mode.BORDER, mx, my);
            }
            case LINE -> {
                view.held = hold(mx, my);
                if (twice && view.held.grip() == SoundLine.Grip.LINE) {
                    s.keys.point(time);
                    view.held = new SoundLine.Hold(SoundLine.Grip.POINT, SoundLine.levels(view.loud).indexOf(SoundLine.levels(view.loud).stream()
                            .filter(l -> l.t() == time - Shots.time(view.loud)).findFirst().orElseThrow()));
                }
                start(Mode.LINE, mx, my);
            }
            case LEFT, RIGHT -> {
                if (!s.picks.has(on.item().key())) pick(false);
                start(on.on() == CutView.On.LEFT ? Mode.LEFT : Mode.RIGHT, mx, my);
            }
            default -> {
                if (Mods.shift()) pick(true);
                else if (!s.picks.has(on.item().key())) pick(false);
                else s.picks.add(on.item().key());
                if (twice && on.item().key() == view.loud) {
                    s.keys.point(time);
                    return true;
                }
                if (twice) s.typing();
                start(Mode.MOVE, mx, my);
            }
        }
        return true;
    }

    private void pick(boolean more) {
        List<JsonObject> keys = on.item() != null ? List.of(on.item().key()) : on.shot().keys();
        if (more) s.picks.toggle(keys);
        else s.picks.only(keys);
        s.picked();
    }

    private void name(boolean twice) {
        CutRows.Row r = on.row();
        if (!r.who().isEmpty()) {
            s.row(r.who());
            if (twice) view.rows.turn(r.who());
        } else {
            s.picks.only(r.keys());
            s.picked();
        }
    }

    private void start(Mode m, double mx, double my) {
        mode = m;
        moved = false;
        fromX = x = mx;
        fromY = y = my;
    }

    /** What is pulled and what it can stick to. */
    private void begin() {
        JsonObject doc = s.tree.doc;
        if (mode != Mode.SEEK && mode != Mode.BOX && mode != Mode.TALL) s.history.remember(s.tree);
        times = CutEdit.times(doc, s.picks);
        points = new java.util.ArrayList<>(CutScale.points(doc, s.picks, s.time));
        points.addAll(SoundWaves.beats(doc, s.picks)); // shots change on the beat of the music
        base = on.item() == null ? 0 : on.item().from();
        if (mode == Mode.LINE) levels = SoundLine.levels(view.loud);
        offsets = mode != Mode.MOVE
                ? new int[] {0}
                : times.entrySet().stream()
                        .flatMapToInt(e -> java.util.stream.IntStream.of(
                                e.getValue() - base, e.getValue() - base + SceneKeys.length(e.getKey())))
                        .distinct()
                        .toArray();
    }

    void drag(double mx, double my) {
        x = mx;
        y = my;
        if (!moved) {
            if (Math.hypot(mx - fromX, my - fromY) < 3) return;
            moved = true;
            begin();
        }
        JsonObject doc = s.tree.doc;
        CutScale scale = view.scale;
        int time = scale.time(mx);
        switch (mode) {
            case SEEK -> s.seek(Mods.shift() ? time : scale.stick(time, points, offsets));
            case TALL -> s.session.tall = (int) (s.height - my);
            case END -> {
                SceneKeys.duration(doc, Math.max(5, scale.stick(time, points, offsets)));
                s.changed();
            }
            case MOVE -> {
                int by = time - scale.time(fromX);
                CutEdit.shift(doc, times, scale.stick(Math.max(0, base + by), points, offsets) - base);
                s.changed();
            }
            case LEFT -> {
                int[] at = place(on.item().key());
                CutEdit.from(doc, at[0], on.item().key(), scale.stick(time, points, offsets));
                s.changed();
            }
            case RIGHT -> {
                CutEdit.till(on.item().key(), scale.stick(time, points, offsets));
                SceneKeys.duration(doc, SceneKeys.duration(doc));
                s.changed();
            }
            case LINE -> {
                SoundLine.Box b = view.loudBox();
                int at = view.held.grip() == SoundLine.Grip.LINE ? scale.time(fromX) : scale.stick(time, points, offsets);
                SoundLine.pull(view, view.loud, view.held, levels, at, b.loud(my), b.loud(my) - b.loud(fromY));
                s.changed();
            }
            case BORDER -> {
                List<Shots.Shot> all = Shots.of(doc);
                Shots.border(doc, all.get(number - 1), all.get(number), scale.stick(time, points, offsets));
                s.changed();
            }
            case BOX -> {
                s.picks.only(had);
                view.inside(fromX, fromY, x, y).forEach(s.picks::add);
                s.picked();
            }
            default -> {}
        }
    }

    private int[] place(JsonObject key) {
        s.picks.add(key);
        return s.picks.place(s.tree.doc);
    }

    void release() {
        Mode was = mode;
        mode = Mode.NONE;
        view.scale.guide = -1;
        if (was == Mode.MOVE && moved) {
            CutEdit.settle(s.tree.doc, s.picks);
            s.changed();
        } else if (was == Mode.MOVE && s.picks.size() == 1) {
            // a click shows what the key does
            JsonObject k = on.item().key();
            int t = Shots.time(k), till = t + SceneKeys.length(k);
            if (s.time < t || s.time >= Math.max(till, t + 1)) s.seek(SceneKeys.seen(k, 0));
        } else if (was == Mode.BOX && !moved) {
            s.unpick();
            s.seek(Math.min(view.scale.time(fromX), SceneKeys.duration(s.tree.doc)));
        }
        s.picked();
    }

    /** The frame around many keys, and the time of what is pulled beside the mouse. */
    void render(GuiGraphics g, Font font) {
        if (!moved || mode == Mode.NONE) return;
        if (mode == Mode.BOX) {
            int x0 = (int) Math.min(fromX, x), x1 = (int) Math.max(fromX, x);
            int y0 = (int) Math.min(fromY, y), y1 = (int) Math.max(fromY, y);
            g.fill(x0, y0, x1, y1, 0x28F0C27B);
            Ui.frame(g, x0, y0, x1, y1, Ui.gold());
            return;
        }
        if (mode == Mode.SEEK || mode == Mode.TALL) return;
        if (mode == Mode.LINE) {
            told(g, font, line());
            return;
        }
        int time = switch (mode) {
            case MOVE, LEFT -> Shots.time(on.item().key());
            case RIGHT -> CutEdit.end(on.item().key());
            case BORDER -> Shots.of(s.tree.doc).get(number).from();
            default -> SceneKeys.duration(s.tree.doc);
        };
        told(g, font, I18n.get("mce.editor.cut.at", CutPaint.seconds(time, 1)));
    }

    /** The number that is pulled now. */
    private String line() {
        JsonObject key = view.loud;
        if (key == null) return "";
        List<Level> all = SoundLine.levels(key);
        return switch (view.held.grip()) {
            case IN -> I18n.get("mce.editor.cut.line.in", CutPaint.seconds(SceneKeys.number(key, "fadeIn"), 1));
            case OUT -> I18n.get("mce.editor.cut.line.out", CutPaint.seconds(SceneKeys.number(key, "fadeOut"), 1));
            case POINT -> I18n.get("mce.editor.cut.line.point", Math.round(all.get(view.held.number()).volume() * 100), CutPaint.seconds(Shots.time(key) + all.get(view.held.number()).t(), 1));
            case LINE -> I18n.get("mce.editor.cut.line.all", Math.round(SoundLine.of(key).level(view.scale.time(fromX) - Shots.time(key)) * 100));
        };
    }

    private void told(GuiGraphics g, Font font, String words) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        StageScreen.told(g, font, words, (int) Math.min(x + 8, g.guiWidth() - font.width(words) - 14), (int) y - 18);
        g.pose().popPose();
    }
}
