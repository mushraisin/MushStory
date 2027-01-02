package dev.mce.editor;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.npc.GeoDoll;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Figure;
import dev.mce.data.model.Gender;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.net.NpcPayloads;
import dev.mce.runtime.story.GeoFiles;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;

/** How a character looks, next to its form, and the way to dress it in a skin of one's own (D56). */
final class NpcLook {
    static final int WIDTH = 130;

    private final EditorSession session;
    private final DocTree tree;
    private final FigureView figure = new FigureView();
    private SkinDoll doll;
    private GeoDoll beast;
    private final WhoDoll moving = new WhoDoll();
    private String move;
    private boolean asking, turning, slim;

    NpcLook(EditorSession session, DocTree tree) {
        this.session = session;
        this.tree = tree;
    }

    boolean shown() {
        return model() != null;
    }

    /** Only a character with the body of a player wears skins and has a face. */
    boolean person() {
        JsonObject m = model();
        return m != null && (!m.has("kind") || m.get("kind").getAsString().equals("player"));
    }

    private JsonObject model() {
        boolean has = tree.kind.equals("npc")
                && tree.doc.has("model")
                && tree.doc.get("model").isJsonObject();
        return has ? tree.doc.getAsJsonObject("model") : null;
    }

    void layout(int x0, int y0, int x1, int y1) {
        figure.layout(x0, y0, x1, y1);
    }

    // --- a skin from a file ---

    /** Opens the file window, one at a time; {@code told} gets what to say. */
    void ask(java.util.function.Consumer<String> told) {
        if (asking) return;
        asking = true;
        SkinPick.ask(files -> told.accept(take(files)), () -> asking = false);
    }

    /** Sends a skin or a 3D model to the server; the character changes when the answer comes. */
    String take(List<Path> files) {
        try {
            if (ModelPick.is(files)) {
                ModelPick pick = ModelPick.read(files);
                session.model(tree.ns, pick, person() ? "" : text("model"));
                return I18n.get(pick.left() > 0 ? "mce.editor.model.left" : "mce.editor.saving", pick.left());
            }
            if (!person()) return "! " + I18n.get("mce.editor.skin.no_player");
            SkinPick pick = SkinPick.read(files.get(0));
            slim = pick.slim();
            session.skin(tree.ns, pick);
            return I18n.get("mce.editor.saving");
        } catch (IOException e) {
            return "! " + I18n.get(e.getMessage());
        }
    }

    /** Puts a skin together (D260). @param of the part with the skin, null for the character's own @param then what gets its name */
    void dress(JsonObject of, java.util.function.BiConsumer<String, Boolean> then, java.util.function.Consumer<String> told) {
        JsonObject m = of != null ? of : model();
        String id = tree.id.substring(tree.id.indexOf(':') + 1).replaceAll("[^a-z0-9_]", "_");
        WardrobeScreen.ask(new WardrobeScreen.Ask(
                Suggest.text(m, "skin"),
                Suggest.text(tree.doc, "gender").equals(Gender.FEMALE.id),
                Figure.named(Suggest.text(m, "bust")),
                id.length() > 30 ? id.substring(0, 30) : id,
                session.known.of("skin"),
                pick -> {
                    instead = then;
                    told.accept(send(pick));
                }));
    }

    private java.util.function.BiConsumer<String, Boolean> instead;

    private String send(SkinPick pick) {
        slim = pick.slim();
        session.skin(tree.ns, pick);
        return I18n.get("mce.editor.saving");
    }

    private String text(String field) {
        JsonObject m = model();
        return m != null && m.has(field) ? m.get(field).getAsString() : "";
    }

    /** The skin or the model is in the story: puts it on. */
    String arrived(JsonObject answer) {
        if (answer.has("model")) {
            String id = answer.get("model").getAsString();
            if (person() || !text("model").equals(id)) {
                tree.history.remember(tree);
                JsonObject now = new JsonObject();
                now.addProperty("kind", "geckolib");
                now.addProperty("model", id);
                tree.doc.add("model", now);
            }
        } else if (instead != null && answer.has("skin")) {
            instead.accept(answer.get("skin").getAsString(), slim);
            instead = null;
        } else if (person()) {
            tree.history.remember(tree);
            model().addProperty("skin", answer.get("skin").getAsString());
            model().addProperty("slim", slim);
        }
        session.request("list", "", ""); // the new one is in the list for other characters too
        return EditorText.result(answer);
    }

    // --- a 3D model ---

    /** What the model of the character can do, from the list of the server. */
    private List<String> moves() {
        String of = text("model");
        if (!of.contains(GeoFiles.DIR)) return List.of();
        String label = "3D "
                + of.substring(of.indexOf(GeoFiles.DIR) + GeoFiles.DIR.length()).replace(GeoFiles.GEO, "");
        String ns = of.substring(0, of.indexOf(':') + 1);
        return session.known.of("move").stream()
                .filter(o -> o.label().equals(label) && o.value().startsWith(ns))
                .map(o -> o.value().substring(ns.length()))
                .toList();
    }

    /** What the button says that shows the animations one after another. */
    String playing() {
        return moves().isEmpty()
                ? I18n.get("mce.editor.model.no_moves")
                : I18n.get("mce.editor.model.move", move == null ? moves().get(0) : move);
    }

    void next() {
        List<String> all = moves();
        if (all.isEmpty()) return;
        move = all.get((all.indexOf(move == null ? all.get(0) : move) + 1) % all.size());
        if (beast != null) beast.show(move);
    }

    private void beast(GuiGraphics g, Font font, int x, int bottom) {
        Minecraft mc = Minecraft.getInstance();
        doll = null;
        if (beast == null || beast.level() != mc.level) {
            beast = new GeoDoll(mc.level);
            figure.init(beast);
        }
        List<String> all = moves();
        if (move != null && !all.contains(move)) move = null;
        if (move == null && !all.isEmpty()) {
            move = all.contains("idle") ? "idle" : all.get(0);
            beast.show(move);
        }
        ResourceLocation id = ResourceLocation.tryParse(text("model"));
        if (id == null) return;
        String picture = text("texture"), moves = text("animations");
        float scale = model().has("scale") ? model().get("scale").getAsFloat() : 1;
        beast.wear(
                new NpcPayloads.Geo(
                        id.toString(),
                        picture.isEmpty() ? GeoFiles.beside(id, ".png").toString() : picture,
                        moves.isEmpty() ? GeoFiles.beside(id, GeoFiles.MOVES).toString() : moves,
                        scale,
                        model().has("glass") && model().get("glass").getAsBoolean()),
                Optional.empty());
        GeoFiles.Size size = beast.size();
        figure.fit(size.width() * scale, size.height() * scale);
        figure.render(g, new BodyPose());
        hint(g, font, "mce.editor.model.drop", x, bottom);
    }

    // --- the picture ---

    boolean press(double mx, double my) {
        turning = shown() && figure.over(mx, my);
        return turning;
    }

    boolean drag(double dx, double dy) {
        if (turning) figure.turn(dx, dy);
        return turning;
    }

    void release() {
        turning = false;
    }

    boolean zoom(double mx, double my, double notches) {
        if (!shown() || !figure.over(mx, my)) return false;
        figure.zoom(mx, my, notches);
        return true;
    }

    /** @param hot the line of the form under the mouse, or null: a movement in it is shown */
    void render(GuiGraphics g, Font font, int x, int bottom, DocTree.Row hot) {
        if (!person()) {
            beast(g, font, x, bottom);
            return;
        }
        beast = null;
        Minecraft mc = Minecraft.getInstance();
        if (doll == null || !doll.of(mc.player)) {
            doll = new SkinDoll(mc.player);
            figure.init(doll);
        }
        doll.wear(model());
        doll.holds(tree.doc);
        figure.fit(0.6f, Math.max(1.9f, doll.tall()));
        JsonElement idle = tree.doc.get("idle");
        String does = hot != null && Suggest.source(tree, hot).equals("animation")
                ? hot.value().getAsString()
                : idle == null ? null : idle.getAsString();
        figure.render(g, moving.pose(does));
        hint(g, font, "mce.editor.skin.drop", x, bottom);
    }

    private static void hint(GuiGraphics g, Font font, String key, int x, int bottom) {
        List<net.minecraft.util.FormattedCharSequence> hint = Ui.rows(font, I18n.get(key), WIDTH - 12);
        int y = bottom - 3 - hint.size() * 9;
        for (var row : hint) {
            g.drawString(font, row, x + 6, y, Ui.muted());
            y += 9;
        }
    }
}
