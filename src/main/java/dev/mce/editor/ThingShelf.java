package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.MceMod;
import dev.mce.runtime.npc.Worn;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.fml.ModList;

/** Everything the game and its mods have to put into a scene (D48), and the search in it. */
final class ThingShelf {
    enum Tab {
        ITEM,
        /** What is put on: armour, heads, a pumpkin; any other item is among the rest (D249). */
        WEAR,
        /** Any of a kind: logs, swords, food (D146). */
        GROUP,
        BLOCK,
        ENTITY,
        LIGHT;

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** {@code icon} is empty when nothing pictures it. */
    record Thing(Tab tab, String id, String name, String mod, ItemStack icon) {
        JsonObject prop() {
            if (tab == Tab.LIGHT) return Lamps.of(id);
            JsonObject o = new JsonObject();
            o.addProperty(tab.id(), id);
            return o;
        }
    }

    /** Entities without a look of their own. */
    private static final Set<String> UNSEEN =
            Set.of("player", "marker", "interaction", "area_effect_cloud", "fishing_bobber", "lightning_bolt");

    private ThingShelf() {}

    static List<Thing> all(Tab tab) {
        List<Thing> out = new ArrayList<>();
        switch (tab) {
            case ITEM ->
                BuiltInRegistries.ITEM.forEach(i -> {
                    if (i != Items.AIR)
                        out.add(thing(
                                tab,
                                BuiltInRegistries.ITEM.getKey(i),
                                i.getDescription().getString(),
                                new ItemStack(i)));
                });
            case WEAR -> all(Tab.ITEM).stream().filter(t -> worn(t.icon) != null).sorted(java.util.Comparator.comparing(t -> worn(t.icon))).forEach(out::add);
            case BLOCK ->
                BuiltInRegistries.BLOCK.forEach(b -> {
                    boolean nothing = b.defaultBlockState().isAir() || b == Blocks.MOVING_PISTON;
                    if (!nothing)
                        out.add(thing(
                                tab,
                                BuiltInRegistries.BLOCK.getKey(b),
                                b.getName().getString(),
                                new ItemStack(b)));
                });
            case ENTITY ->
                BuiltInRegistries.ENTITY_TYPE.forEach(t -> {
                    ResourceLocation id = BuiltInRegistries.ENTITY_TYPE.getKey(t);
                    if (id.getNamespace().equals(MceMod.MOD_ID)) return;
                    if (id.getNamespace().equals("minecraft") && UNSEEN.contains(id.getPath())) return;
                    SpawnEggItem egg = SpawnEggItem.byId(t);
                    ItemStack icon = new ItemStack(egg != null ? egg : BuiltInRegistries.ITEM.get(id));
                    out.add(thing(tab, id, t.getDescription().getString(), icon));
                });
            case LIGHT -> out.addAll(Lamps.all());
            case GROUP -> groups(out);
        }
        return out;
    }

    /** Where it is put on, or null; the head comes first. */
    private static Integer worn(ItemStack s) {
        var e = net.minecraft.world.item.Equipable.get(s);
        int at = e == null ? -1 : Worn.PLACES.indexOf(e.getEquipmentSlot());
        return at < 0 ? null : at;
    }

    /** Those the author may think of come first, the inner ones of the game not at all. */
    private static void groups(List<Thing> out) {
        BuiltInRegistries.ITEM.getTags().forEach(t -> {
            var id = t.getFirst().location();
            var in = t.getSecond();
            if (in.size() < 2 || id.getPath().startsWith("enchantable/")) return;
            ItemStack icon = new ItemStack(in.get(0));
            String name = Called.group(id).orElse(DocWords.plain(id.getPath())).replaceFirst("^(any|будь-\\S+) ", "");
            out.add(new Thing(Tab.GROUP, "#" + id, name, "", icon));
        });
        out.sort(java.util.Comparator.comparing((Thing t) -> Called.group(ResourceLocation.parse(t.id.substring(1)))
                        .isEmpty())
                .thenComparing(Thing::name));
    }

    /** What pictures an id of a form; empty when nothing does. */
    static ItemStack icon(String source, String id) {
        if (id.startsWith("#") && source.equals("item_or_tag")) {
            var tag = ResourceLocation.tryParse(id.substring(1));
            if (tag == null) return ItemStack.EMPTY;
            return BuiltInRegistries.ITEM
                    .getTag(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, tag))
                    .filter(in -> in.size() > 0)
                    .map(in -> new ItemStack(in.get((int) (net.minecraft.Util.getMillis() / 1200 % in.size()))))
                    .orElse(ItemStack.EMPTY);
        }
        ResourceLocation at = ResourceLocation.tryParse(id.replaceAll("\\[.*", ""));
        if (at == null || id.isEmpty()) return ItemStack.EMPTY;
        return switch (source) {
            case "item", "item_or_tag" -> new ItemStack(BuiltInRegistries.ITEM.get(at));
            case "block" -> new ItemStack(BuiltInRegistries.BLOCK.get(at));
            default -> ItemStack.EMPTY;
        };
    }

    private static Thing thing(Tab tab, ResourceLocation id, String name, ItemStack icon) {
        String mod = ModList.get()
                .getModContainerById(id.getNamespace())
                .map(m -> m.getModInfo().getDisplayName())
                .orElse(id.getNamespace());
        return new Thing(tab, id.toString(), name, mod, icon);
    }

    /** Every word must be in the name or the id; a word with {@code @} is about the mod. */
    static List<Thing> find(List<Thing> all, String typed) {
        String[] words = typed.strip().toLowerCase(Locale.ROOT).split("\\s+");
        return all.stream().filter(t -> matches(t, words)).toList();
    }

    private static boolean matches(Thing t, String[] words) {
        String name = t.name.toLowerCase(Locale.ROOT), mod = t.mod.toLowerCase(Locale.ROOT);
        for (String w : words) {
            boolean fits = w.startsWith("@")
                    ? mod.contains(w.substring(1))
                            || t.id.substring(0, t.id.indexOf(':')).contains(w.substring(1))
                    : name.contains(w) || t.id.contains(w);
            if (!fits) return false;
        }
        return true;
    }
}
