package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;

/** The scale of a scene under its picture (D184): where everything on it is, and how it looks. */
final class CutView {
    static final int TOOLS = 18, RULER = 11, FOOT = 13, ROW = 13;
    /** The floor of points when bars lie under them. */
    static final int DOTS = 9;

    static final int FILM = 21 + FOOT, CHIP = 13;

    /** What is under the mouse. */
    enum On {
        NOTHING,
        RULER,
        END,
        ARROW,
        NAME,
        PLUS,
        EMPTY,
        ITEM,
        LEFT,
        RIGHT,
        SHOT,
        BORDER,
        LINE
    }

    /**
     * @param item a key, or null
     * @param shot a shot, the one before the border for a border; or null
     */
    record Hit(On on, CutRows.Row row, CutRows.Item item, Shots.Shot shot) {}

    static final Hit NOTHING = new Hit(On.NOTHING, null, null, null);

    /** A line where it is now; {@code lanes}: which floor each of its keys is on. */
    record Line(CutRows.Row row, int y, int h, int[] lanes) {
        /** Where bars begin: under the points, if there are any. */
        int bars() {
            boolean dots = false, bars = false;
            for (CutRows.Item i : row.items()) {
                dots |= dot(i);
                bars |= !dot(i);
            }
            return y + (dots && bars ? DOTS : 0);
        }
    }

    final DocTree tree;
    final CutRows rows;
    final CutScale scale = new CutScale();
    final CutThumbs pictures = new CutThumbs();
    final ShotWalls walls;
    List<Line> lines = List.of();
    List<Shots.Shot> shots = List.of();
    int top, bottom, width, names, down;
    /** The line of a character or a thing that is worked on, or empty. */
    private static final int CARD = 172;
    String picked = "";
    /** The picked sound, tall enough for the line of its loudness; or null. */
    JsonObject loud;
    /** What of its line the mouse is over or holds, or null. */
    SoundLine.Hold held;

    private JsonObject reveals;

    CutView(DocTree tree, ShotWalls.Host film) {
        this.tree = tree;
        walls = new ShotWalls(film);
        rows = new CutRows(tree);
    }

    // --- where things are ---

    /** @param still nothing on the scale may move by itself: something is pulled */
    void layout(int width, int top, int bottom, boolean still) {
        this.width = width;
        this.top = top;
        this.bottom = bottom;
        names = Math.clamp(width / 6, 92, 132);
        scale.layout(names + 7, width - 4, SceneKeys.duration(tree.doc), still);
        shots = Shots.of(tree.doc);
        pictures.follow(shots);
        if (!still) walls.tick(shots);
        List<Line> out = new ArrayList<>();
        int y = first() - down;
        for (CutRows.Row r : rows.all()) {
            if (r.kind() == CutRows.Kind.CAMERA) {
                out.add(new Line(r, ruler() + RULER, FILM, new int[0]));
                continue;
            }
            int[] lanes = lanes(r);
            int most = 0;
            for (int l : lanes) most = Math.max(most, l);
            int h = ROW + most * (ROW - 1) + (loud(r) < 0 ? 0 : SoundLine.MORE);
            h += new Line(r, 0, h, lanes).bars();
            out.add(new Line(r, y, h, lanes));
            y += h;
        }
        lines = out;
        if (reveals != null && !still) revealed();
        int over = Math.max(0, y + down - bottom);
        if (down > over) down = over;
    }

    /** The place under the buttons. */
    int ruler() {
        return top + TOOLS;
    }

    /** Where the lines under the camera begin. */
    int first() {
        return ruler() + RULER + FILM + 1;
    }

    /** How tall it is with all of its lines. */
    int wants() {
        int h = TOOLS + RULER + FILM + 4;
        for (Line l : lines) if (l.row.kind() != CutRows.Kind.CAMERA) h += l.h;
        return h;
    }

    /** @param own what the author pulled it to, or 0 */
    int tall(int own, int height) {
        int most = Math.max(least(), height - CutBar.TOP - 100);
        // unless the author pulls it, it leaves room for the longest card beside the picture
        int usual = Math.min(Math.min(wants(), height * 2 / 5), height - CutBar.TOP - CARD);
        return Math.clamp(own > 0 ? own : usual, least(), most);
    }

    static int least() {
        return TOOLS + RULER + FILM + 2;
    }

    int top() {
        return top;
    }

    int names() {
        return names;
    }

    /** Goes up or down to the line of a key that has just been picked. */
    void reveal(JsonObject key) {
        reveals = key;
    }

    private void revealed() {
        for (Line l : lines) {
            if (l.row.kind() == CutRows.Kind.CAMERA || l.row.items().stream().noneMatch(i -> i.key() == reveals)) continue;
            int over = l.y + l.h - bottom, above = first() - l.y;
            if (above > 0) down -= above;
            else if (over > 0) down += Math.min(over, -above);
            break;
        }
        reveals = null;
    }

    /** Lines up and down; with Shift along the time, with Ctrl closer and farther. */
    void wheel(double mx, double by) {
        if (dev.mce.client.ui.Mods.ctrl()) scale.zoom(by, Math.max(mx, scale.left()));
        else if (dev.mce.client.ui.Mods.shift()) scale.scroll(-by * 40);
        else down = Math.max(0, down - (int) Math.signum(by) * ROW);
    }

    /** Only a point, not a bar and not a word on the scale. */
    static boolean dot(CutRows.Item i) {
        return i.type().matches("actor|prop|pose|camera|planet");
    }

    /** Only says that a movement is over. */
    static boolean ends(CutRows.Item i) {
        return i.type().equals("anim") && !i.bar();
    }

    private int wide(CutRows.Item i) {
        return Math.max(CHIP, i.bar() ? scale.x(i.till()) - scale.x(i.from()) : 0);
    }

    /** Keys that lie over each other go to floors of their own. */
    private int[] lanes(CutRows.Row r) {
        int[] out = new int[r.items().size()];
        List<Integer> free = new ArrayList<>();
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < out.length; i++) order.add(i);
        order.sort(java.util.Comparator.comparingInt(i -> r.items().get(i).from()));
        for (int n : order) {
            CutRows.Item i = r.items().get(n);
            if (dot(i)) continue;
            int x = scale.x(i.from()), lane = 0;
            while (lane < free.size() && free.get(lane) > x && lane < 5) lane++;
            if (lane == free.size()) free.add(0);
            free.set(lane, x + wide(i));
            out[n] = lane;
        }
        return out;
    }

    /** Where the bar of a key ends; a moment takes the room up to the next one for its words. */
    int end(Line l, int n) {
        CutRows.Item i = l.row.items().get(n);
        int x = scale.x(i.from());
        if (i.bar()) return Math.max(x + 6, scale.x(i.till()));
        if (ends(i)) return x + CHIP - 1;
        int till = x + 90;
        for (int k = 0; k < l.lanes.length; k++) {
            CutRows.Item o = l.row.items().get(k);
            if (k != n && !dot(o) && l.lanes[k] == l.lanes[n] && o.from() >= i.from() && scale.x(o.from()) > x)
                till = Math.min(till, scale.x(o.from()) - 1);
        }
        int words = net.minecraft.client.Minecraft.getInstance().font.width(i.words()) + 20;
        return Math.max(x + CHIP - 1, Math.min(till, x + words));
    }

    int y(Line l, int n) {
        int tall = loud(l.row);
        return l.bars() + l.lanes[n] * (ROW - 1) + (tall >= 0 && l.lanes[n] > l.lanes[tall] ? SoundLine.MORE : 0);
    }

    /** The number of the tall sound in a line, or -1. */
    private int loud(CutRows.Row r) {
        if (loud != null && r.kind() == CutRows.Kind.SOUND)
            for (int n = 0; n < r.items().size(); n++) if (r.items().get(n).key() == loud) return n;
        return -1;
    }

    /** The height of a bar. */
    int tall(CutRows.Item i) {
        return ROW - 2 + (i.key() == loud ? SoundLine.MORE : 0);
    }

    /** Where the tall sound is, or null. */
    SoundLine.Box loudBox() {
        for (Line l : lines) {
            int n = loud(l.row);
            if (n >= 0) return new SoundLine.Box(scale.x(l.row.items().get(n).from()), end(l, n) - 1, y(l, n), y(l, n) + tall(l.row.items().get(n)));
        }
        return null;
    }

    /** The first thing of the same kind that is there wins: points before bars, ends before middles. */
    Hit at(double mx, double my, Picks picks) {
        if (my < ruler() || my >= bottom || mx < 0 || mx >= width) return NOTHING;
        if (my < ruler() + RULER) {
            if (mx < scale.left() - 6) return NOTHING;
            boolean end = Math.abs(mx - scale.x(SceneKeys.duration(tree.doc))) <= 5;
            return new Hit(end ? On.END : On.RULER, null, null, null);
        }
        for (Line l : lines) {
            boolean camera = l.row.kind() == CutRows.Kind.CAMERA;
            if (my < l.y || my >= l.y + l.h || !camera && my < first()) continue;
            if (mx < names) {
                On on = mx >= names - 13 ? On.PLUS : arrow(l.row) && mx < 14 ? On.ARROW : On.NAME;
                return new Hit(on, l.row, null, null);
            }
            return camera ? film(l, mx, my) : line(l, mx, my, picks);
        }
        return NOTHING;
    }

    static boolean arrow(CutRows.Row r) {
        return r.kind() == CutRows.Kind.BODY;
    }

    private Hit film(Line l, double mx, double my) {
        if (Math.abs(my - (l.y + FILM - FOOT)) <= 4.5)
            for (CutRows.Item i : l.row.items()) {
                Shots.Shot s = Shots.with(tree.doc, i.key());
                if (s != null && !s.still() && Math.abs(mx - pointX(s, i)) <= 4) return new Hit(On.ITEM, l.row, i, s);
            }
        for (int n = 1; n < shots.size(); n++)
            if (Math.abs(mx - scale.x(shots.get(n).from())) <= 3)
                return new Hit(On.BORDER, l.row, null, shots.get(n - 1));
        for (Shots.Shot s : shots)
            if (mx >= scale.x(s.from()) && mx < scale.x(s.till())) return new Hit(On.SHOT, l.row, null, s);
        return new Hit(On.EMPTY, l.row, null, null);
    }

    /** Points at the very ends of a shot are drawn inside of it. */
    float pointX(Shots.Shot s, CutRows.Item i) {
        return Math.clamp(scale.x(i.from()), scale.x(s.from()) + 5, Math.max(scale.x(s.from()) + 5, scale.x(s.till()) - 6));
    }

    private Hit line(Line l, double mx, double my, Picks picks) {
        List<CutRows.Item> items = l.row.items();
        boolean under = l.bars() > l.y && my >= l.bars();
        for (int n = items.size() - 1; n >= 0; n--)
            if (!under && dot(items.get(n)) && Math.abs(mx - scale.x(items.get(n).from())) <= 4.5)
                return new Hit(On.ITEM, l.row, items.get(n), null);
        for (int n = items.size() - 1; n >= 0; n--) {
            CutRows.Item i = items.get(n);
            if (dot(i) || my < y(l, n) || my >= y(l, n) + tall(i) + 2) continue;
            int x0 = scale.x(i.from()), x1 = end(l, n);
            if (i.key() == loud && SoundLine.find(this, loud, loudBox(), mx, my) != null) return new Hit(On.LINE, l.row, i, null);
            if (picks.has(i.key()) && i.bar() && CutEdit.stretches(i.key())) { // the handles reach out of the bar
                if (mx >= x0 - 4 && mx < x0 + 3) return new Hit(On.LEFT, l.row, i, null);
                if (mx >= x1 - 3 && mx < x1 + 4) return new Hit(On.RIGHT, l.row, i, null);
            }
            if (mx < x0 || mx >= x1) continue;
            boolean pulls = i.bar() && CutEdit.stretches(i.key()) && x1 - x0 > 18;
            On on = pulls && mx >= x1 - 4 ? On.RIGHT : pulls && mx < x0 + 3 ? On.LEFT : On.ITEM;
            return new Hit(on, l.row, i, null);
        }
        return new Hit(On.EMPTY, l.row, null, null);
    }

    /** All keys inside of a frame pulled with the mouse. */
    List<JsonObject> inside(double ax, double ay, double bx, double by) {
        double x0 = Math.min(ax, bx), x1 = Math.max(ax, bx), y0 = Math.min(ay, by), y1 = Math.max(ay, by);
        List<JsonObject> out = new ArrayList<>();
        for (Line l : lines)
            for (int n = 0; n < l.row.items().size(); n++) {
                CutRows.Item i = l.row.items().get(n);
                boolean dot = dot(i), camera = l.row.kind() == CutRows.Kind.CAMERA;
                int y = dot ? l.y : y(l, n), h = !dot ? tall(i) + 2 : l.bars() > l.y ? DOTS : l.h, x = scale.x(i.from());
                if (y + h <= y0 || y >= y1 || !camera && y + h <= first()) continue;
                if (x <= x1 && (dot ? x : end(l, n)) >= x0) out.add(i.key());
            }
        return out;
    }
}
