package dev.mce.client.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import java.util.Map;

/** What a wall is built of when the author has not chosen it: what suits the style of the windows (D107). */
record WallLook(String wall, String letters, String frame) {
    private static final Map<String, WallLook> USUAL = Map.of(
            "moth", of("deepslate_tiles", "sea_lantern", "dark_oak_planks"),
            "paper", of("smooth_sandstone", "ochre_froglight", "stripped_spruce_wood"),
            "oak", of("spruce_planks", "glowstone", "stripped_dark_oak_wood"),
            "deepslate", of("deepslate_bricks", "ochre_froglight", "polished_deepslate"),
            "forest", of("mossy_stone_bricks", "verdant_froglight", "stripped_oak_wood"),
            "machine", of("polished_blackstone_bricks", "copper_block", "cut_copper"),
            "nether", of("nether_bricks", "shroomlight", "crimson_planks"));

    private static WallLook of(String wall, String letters, String frame) {
        return new WallLook("minecraft:" + wall, "minecraft:" + letters, "minecraft:" + frame);
    }

    /** @param o may say what the wall and the letters are made of */
    static WallLook of(JsonObject o) {
        WallLook usual = USUAL.getOrDefault(MceServices.look().style().id(), USUAL.get("moth"));
        return new WallLook(
                o != null && o.has("wall") ? o.get("wall").getAsString() : usual.wall,
                o != null && o.has("letters") ? o.get("letters").getAsString() : usual.letters,
                usual.frame);
    }

    /** The author wants a wall; else what is shown stands in the dark by one light (D134). */
    static boolean walls(JsonObject o) {
        if (!o.has("look")) return false;
        JsonObject l = o.getAsJsonObject("look");
        return l.has("as") && (l.get("as").getAsString().equals("wall") || carved(l));
    }

    static boolean carved(JsonObject o) {
        return o != null && o.has("as") && o.get("as").getAsString().equals("carved");
    }
}
