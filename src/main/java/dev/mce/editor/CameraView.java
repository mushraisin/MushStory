package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.resources.language.I18n;

/** How a camera key looks at the scene, as one choice instead of four fields (D49). */
final class CameraView {
    private CameraView() {}

    /** {@code side}, {@code eyes <who>} or {@code behind <who>}. */
    static String of(JsonObject key) {
        String who = key.has("target") && key.get("target").isJsonPrimitive()
                ? key.get("target").getAsString()
                : "";
        if (key.has("perspective") && key.get("perspective").getAsString().equals("first")) return "eyes " + who;
        return key.has("follow") && key.get("follow").getAsBoolean() ? "behind " + who : "side";
    }

    static List<Suggest.Option> all(DocTree tree) {
        List<Suggest.Option> out = new ArrayList<>(List.of(new Suggest.Option("side", name("side"))));
        for (String how : new String[] {"eyes", "behind"})
            for (Suggest.Option who : Suggest.bodies(tree)) {
                String v = how + " " + (who.value().equals("player") ? "" : "actor:") + who.value();
                out.add(new Suggest.Option(v, name(v)));
            }
        return out;
    }

    static String name(String view) {
        String[] w = view.split(" ", 2);
        if (w.length == 1) return I18n.get("mce.editor.view.side");
        boolean player = w[1].equals("player") || w[1].isEmpty();
        return player
                ? I18n.get("mce.editor.view." + w[0])
                : I18n.get("mce.editor.view." + w[0] + "_of", w[1].replace("actor:", ""));
    }

    /** A picture from the side starts in front of the one it is about; pull it with the mouse from there. */
    static void set(JsonObject key, String view) {
        if (view.equals(of(key))) return;
        for (String f : new String[] {"perspective", "follow", "offset", "pos", "rot", "target", "smooth", "fov"})
            key.remove(f);
        String[] w = view.split(" ", 2);
        key.addProperty("target", w.length > 1 ? w[1] : "player");
        switch (w[0]) {
            case "eyes" -> {
                key.addProperty("perspective", "first");
                key.addProperty("fov", 80);
            }
            case "behind" -> {
                key.addProperty("follow", true);
                key.add("offset", SceneKeys.vec(-3, 1, 0.8));
            }
            default -> key.add("pos", SceneKeys.vec(3.5, 1.8, -2));
        }
    }
}
