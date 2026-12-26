package dev.mce.editor;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Ready lights to begin with (D76); all of them can be changed afterwards. */
final class Lamps {
    private record Ready(Item icon, String light) {}

    private static final Map<String, Ready> ALL = new LinkedHashMap<>();

    static {
        put("bulb", Items.LANTERN, "'color':'#ffd9a0','power':1.5,'range':10");
        put("spot", Items.SPYGLASS, "'color':'#fff2dc','power':3,'range':20,'cone':45");
        put("fire", Items.CAMPFIRE, "'color':'#ff8a3c','power':1.8,'range':11,'flicker':0.45");
        put("moon", Items.CLOCK, "'color':'#8fb4ff','power':2.5,'range':24,'cone':60,'edge':0.7");
        put("window", Items.GLASS_PANE, "'color':'#ffe2a8','power':4,'range':20,'cone':35,'edge':0.15,'haze':1.8");
        put("neon", Items.SEA_LANTERN, "'color':'#ff3cac','power':2,'range':9");
        put("magic", Items.AMETHYST_SHARD, "'color':'#9a5cff','power':1.6,'range':9,'flicker':0.15");
    }

    private Lamps() {}

    private static void put(String id, Item icon, String light) {
        ALL.put(id, new Ready(icon, "{" + light.replace('\'', '"') + "}"));
    }

    static List<ThingShelf.Thing> all() {
        return ALL.entrySet().stream()
                .map(e -> new ThingShelf.Thing(
                        ThingShelf.Tab.LIGHT,
                        "mce:" + e.getKey(),
                        I18n.get("mce.editor.lamp." + e.getKey()),
                        "MCE",
                        new ItemStack(e.getValue().icon)))
                .toList();
    }

    static JsonObject of(String id) {
        JsonObject o = new JsonObject();
        o.add("light", JsonParser.parseString(ALL.get(id.substring(4)).light));
        return o;
    }
}
