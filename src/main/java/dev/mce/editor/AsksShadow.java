package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.mce.client.TryPlayEvent;
import dev.mce.client.ui.Icon;
import dev.mce.data.model.Shade;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;

/** A thing whose shadow is a picture (D272): it hangs in its place as the player will see it, and is turned with the mouse. */
final class AsksShadow extends Asks {
    private static final String BLOCK = "minecraft:oak_planks";
    /** How the thing is turned in the picture. */
    private double yaw = 24, tilt = 12;

    AsksShadow(AskScreen on) {
        super(on);
        ask("shadow", Icon.EYE, TEAL).says(() -> names(o()).replace(", ", "\n")).card(c -> {
            List<String> all = pictures();
            for (int i = 0; i < all.size(); i++) {
                int n = i;
                c.tile(Icon.PENCIL, called(all.get(i)), false, () -> draw(n));
            }
            if (all.size() < 2) c.tile(Icon.PLUS, say("shadow.more"), false, () -> draw(1));
            c.line(say(all.size() < 2 ? "shadow.one" : "shadow.two"));
            for (int i = 0; i < all.size(); i++) {
                int n = i;
                c.button(Icon.EYE, say("shadow.see", called(all.get(i))), () -> face(n));
            }
            if (all.size() > 1) c.button(Icon.CROSS, say("shadow.less"), () -> write(all.subList(0, 1)));
        });
        ask("shadow.look", Icon.THING, GOLD)
                .says(() -> on.form.values.name("block", text("block", BLOCK)) + "\n" + say(is("hint", true) ? "shadow.chalk" : "shadow.blind"))
                .thing(() -> new ItemStack(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(text("block", BLOCK)))))
                .card(c -> {
                    c.choice(say("shadow.block"), on.form.values.name("block", text("block", BLOCK)), () -> on.pick(row("block")));
                    boolean hint = is("hint", true);
                    c.button(hint ? Icon.CHECK : Icon.CROSS, say("shadow.hint"), () -> put("hint", new JsonPrimitive(!hint)));
                });
        ends("solved", "solved", Icon.STAR, BLUE);
    }

    private static List<String> pictures(JsonObject o) {
        List<String> out = new ArrayList<>();
        if (o.get("pictures") instanceof JsonArray a) for (JsonElement e : a) out.add(e.getAsString());
        return out;
    }

    private List<String> pictures() {
        return pictures(o());
    }

    static String called(String picture) {
        return Shade.known().contains(picture) ? I18n.get("mce.editor.shade." + picture) : I18n.get("mce.editor.drawn");
    }

    static String names(JsonObject o) {
        return String.join(", ", pictures(o).stream().map(AsksShadow::called).toList());
    }

    private void write(List<String> all) {
        JsonArray a = new JsonArray();
        all.forEach(a::add);
        put("pictures", a);
    }

    private void draw(int i) {
        List<String> all = new ArrayList<>(pictures());
        Minecraft.getInstance().setScreen(new ShadeScreen(on, i < all.size() ? all.get(i) : "star", s -> {
            if (i < all.size()) all.set(i, s);
            else all.add(s);
            write(all);
            face(i);
        }));
    }

    /** The thing is turned so that this one is seen. */
    private void face(int i) {
        yaw = -90 * i;
        tilt = 0;
        shows();
    }

    @Override
    boolean own() {
        return true;
    }

    @Override
    void turn(double dx, double dy) {
        yaw += dx * 0.55;
        tilt = Mth.clamp(tilt + dy * 0.4, -40, 40);
        shows();
    }

    @Override
    void shows() {
        List<String> all = pictures();
        if (all.isEmpty() || !all.stream().allMatch(Shade::is)) return;
        JsonObject o = new JsonObject();
        o.addProperty("show", true);
        o.add("pictures", o().get("pictures"));
        o.addProperty("block", text("block", BLOCK));
        o.addProperty("hint", is("hint", true));
        o.addProperty("yaw", yaw);
        o.addProperty("tilt", tilt);
        NeoForge.EVENT_BUS.post(new TryPlayEvent("shadow", true, o.toString()));
    }

    @Override
    void gone() {
        NeoForge.EVENT_BUS.post(new TryPlayEvent("shadow", false, "{\"show\":true}"));
    }
}
