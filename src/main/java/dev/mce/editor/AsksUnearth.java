package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** A find under earth on a bench (D273): what it is, and the tags that are pulled to their places on it. */
final class AsksUnearth extends Asks {
    private static final String DIRT = "minecraft:dirt";
    private static final int MOST = 6;
    /** The find is so wide in the picture of the game, as a share of its height. */
    private static final double WIDE = 0.55;

    /** Which question is open is known by its card: on the tags the find is clean. */
    private boolean tags;

    private int tag;

    AsksUnearth(AskScreen on) {
        super(on);
        ask("unearth", Icon.THING, GOLD)
                .says(() -> called("item", "item") + "\n" + say("unearth.under", cover()))
                .thing(this::item)
                .card(c -> {
                    tags = false;
                    pick(c, say("unearth.item"), "item", "item");
                    c.choice(say("unearth.cover"), cover(), () -> on.pick(row("cover")));
                    c.line(say("unearth.about"));
                });
        ask("unearth.tags", Icon.NOTE, TEAL)
                .says(() -> list("tags").isEmpty() ? say("nothing") : String.join("\n", list("tags").stream().map(this::words).toList()))
                .fields("tags")
                .card(c -> {
                    tags = true;
                    List<JsonObject> all = list("tags");
                    tag = Math.clamp(tag, 0, Math.max(0, all.size() - 1));
                    for (int i = 0; i < all.size(); i++) {
                        int n = i;
                        c.tile(Icon.NOTE, say("unearth.tag", i + 1), i == tag, () -> {
                            tag = n;
                            on.form.reveal(path + ".tags[" + n + "]", false);
                            on.changed();
                        });
                    }
                    if (all.size() < MOST) c.tile(Icon.PLUS, say("unearth.more"), false, this::more);
                    if (!all.isEmpty()) {
                        c.line(say("unearth.pull"));
                        c.button(Icon.CROSS, say("unearth.less", tag + 1), () -> {
                            remember();
                            o().getAsJsonArray("tags").remove(tag);
                            on.changed();
                        });
                    }
                });
        ends("solved", "solved", Icon.STAR, BLUE);
    }

    private ItemStack item() {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(text("item", "minecraft:clock"))));
    }

    private String cover() {
        return on.form.values.name("block", text("cover", DIRT));
    }

    private String words(JsonObject t) {
        String key = Suggest.text(t, "text");
        return key.isEmpty() ? "..." : tree.text.getOrDefault(key, key).replace("\n", " ");
    }

    private void more() {
        remember();
        if (!(o().get("tags") instanceof JsonArray)) o().add("tags", new JsonArray());
        JsonArray all = o().getAsJsonArray("tags");
        double[][] usual = {{0.35, 0.35}, {0.65, 0.5}, {0.4, 0.7}, {0.6, 0.25}, {0.5, 0.5}, {0.7, 0.7}};
        JsonObject t = new JsonObject();
        place(t, usual[all.size() % usual.length][0], usual[all.size() % usual.length][1]);
        t.addProperty("text", tree.newKey("text", say("unearth.words")));
        all.add(t);
        tag = all.size() - 1;
        on.changed();
        on.form.reveal(path + ".tags[" + tag + "]", false);
    }

    private static void place(JsonObject t, double x, double y) {
        JsonArray at = new JsonArray();
        at.add(Math.round(Mth.clamp(x, 0, 1) * 1000) / 1000.0);
        at.add(Math.round(Mth.clamp(y, 0, 1) * 1000) / 1000.0);
        t.add("at", at);
    }

    @Override
    boolean own() {
        return true;
    }

    @Override
    String help() {
        return tags ? "help.tags" : "help.bench";
    }

    @Override
    void turn(double dx, double dy) {
        List<JsonObject> all = list("tags");
        if (!tags || tag >= all.size()) return;
        JsonArray at = all.get(tag).getAsJsonArray("at");
        double size = on.height * WIDE;
        place(all.get(tag), at.get(0).getAsDouble() + dx / size, at.get(1).getAsDouble() + dy / size);
        tree.dirty = true;
        on.changed();
    }

    @Override
    void shows() {
        if (!o().has("item")) return;
        JsonObject o = new JsonObject();
        o.addProperty("show", true);
        o.addProperty("clean", tags);
        o.addProperty("item", text("item", "minecraft:clock"));
        o.addProperty("cover", text("cover", DIRT));
        o.addProperty("picked", tags ? tag : -1);
        JsonArray out = new JsonArray();
        for (JsonObject t : list("tags")) { // as they are in the form, saved or not
            JsonObject x = new JsonObject();
            x.add("at", t.get("at"));
            x.addProperty("text", words(t));
            out.add(x);
        }
        o.add("tags", out);
        NeoForge.EVENT_BUS.post(new TryPlayEvent("unearth", true, o.toString()));
    }

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("unearth", false, "{\"show\":true}"));
    }
}
