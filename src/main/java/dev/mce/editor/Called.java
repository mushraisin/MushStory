package dev.mce.editor;

import com.google.gson.JsonObject;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** What an id is called in the language of the author: ready animations and effects, sounds, items, blocks (D77). */
final class Called {
    /** Kinds of damage an author may think of; the rest can be typed. */
    static final List<String> DAMAGES = Arrays.asList(
            ("fall arrow trident explosion player_attack in_fire lava fireball lightning_bolt cactus sweet_berry_bush"
                            + " falling_anvil stalagmite fly_into_wall freeze drown magic")
                    .split(" "));

    static List<Suggest.Option> damages() {
        return DAMAGES.stream()
                .map(d -> new Suggest.Option("minecraft:" + d, I18n.get("mce.editor.damage." + d)))
                .toList();
    }

    private static final Map<String, String> OWN = new HashMap<>();

    private Called() {}

    /** What the author has called their own effects, movements and the rest. */
    static void update(JsonObject list) {
        OWN.clear();
        if (!(list.get("kinds") instanceof JsonObject kinds)) return;
        for (var k : kinds.entrySet())
            for (var d : k.getValue().getAsJsonArray()) {
                JsonObject o = d.getAsJsonObject();
                String label = Suggest.text(o, "label");
                if (!label.isBlank()) OWN.put(k.getKey() + " " + o.get("id").getAsString(), label);
            }
    }

    /** The name, or nothing when there is only the id. */
    static Optional<String> of(String source, String id) {
        if (id.startsWith("mce:") && !id.contains("/")) {
            for (String kind : new String[] {"anim", "effect", "npc"}) {
                String key = "mce." + kind + "." + id.substring(4);
                if (source.equals(kind.equals("anim") ? "animation" : kind) && I18n.exists(key))
                    return Optional.of(I18n.get(key));
            }
        }
        String own = OWN.get(source + " " + id);
        if (own != null) return Optional.of(own);
        if (id.startsWith("#") && source.matches("item_or_tag|biome"))
            return Optional.ofNullable(ResourceLocation.tryParse(id.substring(1))).flatMap(Called::group);
        ResourceLocation at = ResourceLocation.tryParse(id.replaceAll("\\[.*", ""));
        if (at == null || !id.contains(":")) return Optional.empty();
        return switch (source) {
            case "sound" -> sound(at);
            case "advancement" -> {
                var known = net.minecraft.client.Minecraft.getInstance().getConnection();
                var one = known == null ? null : known.getAdvancements().get(at);
                yield one == null
                        ? Optional.empty()
                        : one.value().display().map(d -> d.getTitle().getString());
            }
            case "biome", "dimension" -> {
                String key = (source.equals("biome") ? "" : "mce.") + at.toLanguageKey(source);
                yield I18n.exists(key) ? Optional.of(I18n.get(key)) : Optional.empty();
            }
            case "item", "item_or_tag" ->
                BuiltInRegistries.ITEM
                        .getOptional(at)
                        .map(i -> i.getDescription().getString());
            case "block" ->
                BuiltInRegistries.BLOCK.getOptional(at).map(b -> b.getName().getString());
            case "entity" ->
                BuiltInRegistries.ENTITY_TYPE
                        .getOptional(at)
                        .map(t -> t.getDescription().getString());
            case "harm" ->
                DAMAGES.contains(at.getPath())
                        ? Optional.of(I18n.get("mce.editor.damage." + at.getPath()))
                        : of("entity", id).or(() -> of("npc", id));
            default -> Optional.empty();
        };
    }

    /** Any of a kind of items: logs, swords, food. */
    static Optional<String> group(ResourceLocation tag) {
        String key = "mce.group." + tag.getPath().replace('/', '.');
        return I18n.exists(key) ? Optional.of(I18n.get(key)) : Optional.empty();
    }

    /** Sounds are called as the game's own subtitles call them. */
    private static Optional<String> sound(ResourceLocation id) {
        if (Minecraft.getInstance() == null) return Optional.empty();
        var events = Minecraft.getInstance().getSoundManager().getSoundEvent(id);
        return events == null || events.getSubtitle() == null
                ? Optional.empty()
                : Optional.of(events.getSubtitle().getString());
    }

    /** The name or the last part of the id. */
    static String brief(String source, String id) {
        return of(source, id)
                .orElseGet(() ->
                        id.replaceAll("\\[.*", "").replaceAll(".*[:/]", "").replace('_', ' '));
    }
}
