package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;

/** Which movements belong together (D145): the ready ones by {@code moves.json}, the author's own, those of 3D models. */
record MoveGroups(Map<String, List<Suggest.Option>> all) {
    static final String EVERY = "all", OWN = "own", MODEL = "model", FACE = "face";
    private static final ResourceLocation READY = ResourceLocation.fromNamespaceAndPath("mce", "moves.json");

    static MoveGroups of(List<Suggest.Option> offered) {
        JsonObject ready = new JsonObject();
        try (var in = Minecraft.getInstance().getResourceManager().openAsReader(READY)) {
            ready = JsonParser.parseReader(in).getAsJsonObject();
        } catch (IOException e) {
            // without the list everything is only under "all"
        }
        return of(offered, ready);
    }

    static MoveGroups of(List<Suggest.Option> offered, JsonObject ready) {
        Map<String, Suggest.Option> byId = new LinkedHashMap<>();
        for (Suggest.Option o : offered) byId.put(o.value(), o);
        Map<String, List<Suggest.Option>> out = new LinkedHashMap<>();
        List<Suggest.Option> every = new ArrayList<>(), own = new ArrayList<>(), model = new ArrayList<>();
        out.put(EVERY, every);
        out.put(OWN, own);
        out.put(MODEL, model);
        for (Suggest.Option o : offered) {
            if (o.label().startsWith("3D ")) model.add(o);
            else if (!o.value().startsWith("mce:")) own.add(o);
        }
        every.addAll(own);
        every.addAll(model);
        for (Map.Entry<String, JsonElement> g : ready.entrySet()) {
            List<Suggest.Option> in = new ArrayList<>();
            for (JsonElement id : (JsonArray) g.getValue()) {
                Suggest.Option o = byId.get("mce:" + id.getAsString());
                if (o != null) in.add(o);
            }
            if (!in.isEmpty()) out.put(g.getKey(), in);
            every.addAll(in);
        }
        out.values().removeIf(List::isEmpty);
        return new MoveGroups(out);
    }

    /** The one a movement is in, or all of them. */
    String of(String id) {
        return all.entrySet().stream()
                .filter(e -> !e.getKey().equals(EVERY))
                .filter(e -> e.getValue().stream().anyMatch(o -> o.value().equals(id)))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(EVERY);
    }

    /** Where to look first for a field nobody has filled in. */
    String forField(String key) {
        String g =
                switch (key) {
                    case "walk", "run", "gait", "sneak" -> "go";
                    case "idle" -> "stand";
                    case "climb", "air", "water" -> "climb";
                    default -> EVERY;
                };
        return all.containsKey(g) ? g : EVERY;
    }

    static String name(String group) {
        return I18n.get("mce.moves." + group);
    }
}
