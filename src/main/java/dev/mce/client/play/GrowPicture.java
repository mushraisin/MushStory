package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.Action;
import dev.mce.data.model.Grow;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

/** The skills of an action as the player will see them, for the window of the author (D109). */
public final class GrowPicture {
    private static final List<String> SHOTS = List.of("comic_1", "comic_2", "comic_3");

    private static final int WIDE = 640, TALL = 360;

    private final UnaryOperator<String> words;
    private String shown = "";
    private GrowLook all;
    private GlassPaint glass;
    /** The skills over a picture of the author, small. */
    private GrowOwn own;

    private float small;
    private int x, y;

    public GrowPicture(UnaryOperator<String> words) {
        this.words = words;
    }

    /** @param action a "growth" as it is written now; one with a mistake is not taken over */
    public void of(JsonObject action, int wide, int tall) {
        String now = action + "/" + wide + "/" + tall;
        if (now.equals(shown)) return;
        shown = now;
        var parsed = Action.CODEC.parse(JsonOps.INSTANCE, action).result();
        if (parsed.isEmpty() || !(parsed.get() instanceof Grow.Skills s)) return;
        Grow.Skills whole = s.whole();
        JsonObject o = Action.CODEC
                .encodeStart(JsonOps.INSTANCE, whole)
                .result()
                .orElseThrow()
                .getAsJsonObject();
        JsonArray memories = new JsonArray();
        JsonObject in = new JsonObject();
        int n = 0;
        for (Grow.Skill k : whole.skills()) { // about half of it is filled, so that both are seen
            JsonArray a = new JsonArray();
            for (int i = 0; i < k.holds(); i++, n++) {
                boolean has = n % 2 == 0;
                a.add(has ? "m" + n : "");
                if (!has) continue;
                JsonObject m = new JsonObject();
                m.addProperty("text", "m" + n);
                m.addProperty(
                        "kind", whole.kinds().get(n / 2 % whole.kinds().size()).id());
                m.addProperty("picture", "mce:mce/pictures/" + SHOTS.get(n / 2 % SHOTS.size()) + ".png");
                memories.add(m);
            }
            in.add(k.id(), a);
        }
        o.add("in", in);
        o.add("memories", memories);
        close();
        shown = now;
        all = new GrowLook(words, o);
        if (all.look.equals("own")) {
            small = (float) (wide / (WIDE * GrowOwn.PART));
            own = new GrowOwn(all);
            own.fit(WIDE, TALL);
            return;
        }
        boolean wing = all.look.equals("wing");
        double size = Math.min(1, Math.min((tall - 8) / (wing ? 330.0 : 250), (wide - 8) / (wing ? 226.0 : 250)));
        glass = new GlassPaint(new Glass(all.look, all.holds(), size), all.skills());
        for (int k = 0; k < all.skills(); k++)
            for (int i = 0; i < all.holds(k); i++) {
                var m = all.in(k, i);
                if (m == null) continue;
                var p = new GlassPaint.Piece();
                p.filled = 1;
                p.color = all.color(m.kind);
                glass.put(k * 3 + i, p);
            }
    }

    /** What a gift is about, without a number. */
    public static String gift(String what) {
        return GrowCard.gift(what, 1)
                .replaceAll("[+]1[^ ]*( бл[.]| blocks?)?", "")
                .replaceAll(" +", " ")
                .strip();
    }

    /** What a gift gives, in the words the player reads. */
    public static String gift(String what, double much) {
        return GrowCard.gift(what, much);
    }

    /** @param skill the one the author works on, or -1 */
    public void draw(GuiGraphics g, int x0, int y0, int x1, int y1, int skill) {
        if (own != null) {
            x = x0;
            y = (y0 + y1) / 2 - Math.round(TALL * small / 2);
            g.enableScissor(x0, Math.max(y0, y), x1, Math.min(y1, y + Math.round(TALL * small)));
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(small, small, 1);
            GrowPlace.Hand hand = new GrowPlace.Hand();
            hand.skill = skill;
            own.draw(g, hand, 0, 9);
            g.pose().popPose();
            g.disableScissor();
            return;
        }
        if (glass == null) return;
        g.fill(x0, y0, x1, y1, 0xFF05070F);
        x = (x0 + x1 - glass.glass.w) / 2;
        y = (y0 + y1 - glass.glass.h) / 2;
        for (int k = 0; k < all.skills(); k++) {
            for (int i = 0; i < all.holds(k); i++) {
                var m = all.in(k, i);
                if (m == null) continue;
                m.look();
                var p = glass.pieces[k * 3 + i];
                if (p.picture == m.picture) continue;
                p.picture = m.picture;
                glass.put(k * 3 + i, p);
            }
        }
        glass.step(skill, 1);
        glass.draw(g, x, y, 1);
        if (skill < 0 || skill >= all.skills()) return;
        var font = Minecraft.getInstance().font;
        String name = all.text(all.skill(skill).get("name").getAsString());
        g.drawString(font, name, (x0 + x1 - font.width(name)) / 2, y1 - 12, 0xFFFFFFFF);
    }

    /** The skill at this place of the screen, or -1. */
    public int at(double mx, double my) {
        if (own != null) return own.skill((mx - x) / small, (my - y) / small);
        return glass == null ? -1 : glass.glass.skill((int) mx - x, (int) my - y);
    }

    /** Where a skill would stand in the author's picture: parts of it from 0 to 1, or null when it has places of its own. */
    public double[] place(double mx, double my) {
        if (own == null) return null;
        double px = (mx - x) / small / (WIDE * GrowOwn.PART), py = (my - y) / small / (TALL - GrowOwn.TRAY);
        return new double[] {Math.round(Math.clamp(px, 0.05, 0.95) * 100) / 100.0, Math.round(Math.clamp(py, 0.05, 0.9) * 100) / 100.0};
    }

    public void close() {
        own = null;
        if (glass != null) glass.close();
        if (all != null) all.close();
        glass = null;
        shown = "";
    }
}
