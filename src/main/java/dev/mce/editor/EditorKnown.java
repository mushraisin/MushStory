package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.mce.client.MenusEvent;
import dev.mce.client.ScenePreviewEvent;
import dev.mce.data.model.SceneDef;
import dev.mce.runtime.net.EditorPayloads;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.ScenePlaces;
import dev.mce.runtime.npc.NpcEntity;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** Ids for suggestions: the story's own from the server list, items and the rest from the game. */
final class EditorKnown implements Suggest.Known {
    /** The groups a character belongs to (D281). */
    List<String> folks(String npc) {
        if (!(list.get("folks") instanceof JsonObject all)) return List.of();
        return all.keySet().stream().filter(f -> all.getAsJsonArray(f).contains(new com.google.gson.JsonPrimitive(npc))).sorted().toList();
    }

    /** Where the game keeps its nine standard player skins. */
    static final String SKINS = "minecraft:textures/entity/player/";
    /** Those the mod brings along (D217). */
    static final String OURS = "mce:textures/entity/player/";

    /** Whoever stands further away is not meant without a word. */
    private static final double NEAR = 24;

    private final Map<String, List<Suggest.Option>> game = new HashMap<>();
    private JsonObject list = new JsonObject();

    void update(JsonObject fromServer) {
        list = fromServer;
        game.clear(); // the game language or another server's tags may differ
    }

    private final EditorSession session;

    /** Asked each time: the language may not be there yet or be another one later. */
    private static List<Suggest.Option> usualTies() {
        return dev.mce.data.model.Ties.NONE.names().stream()
                .map(s -> new Suggest.Option(FormValues.number(s.from()), I18n.get(s.name())))
                .toList();
    }

    EditorKnown(EditorSession session) {
        this.session = session;
    }

    static dev.mce.client.look.Looks looks() {
        return NeoForge.EVENT_BUS.post(new MenusEvent()).menus().looks;
    }

    @Override
    public void sound(SuggestBox box, List<Suggest.Option> all, java.util.function.Consumer<String> then) {
        SoundPick.offer(box, session, all, then);
    }

    @Override
    public List<Suggest.Option> of(String what) {
        return switch (what) {
            case "item", "item_or_tag", "entity", "particle", "block", "potion" -> {
                if (!game.containsKey(what)) game.put(what, registry(what));
                yield game.get(what);
            }
            case "harm" -> // whoever strikes, then falls, arrows, fire
                Stream.of(of("npc"), Called.damages(), of("entity"))
                        .flatMap(List::stream)
                        .toList();
            case "mod" ->
                net.neoforged.fml.ModList.get().getMods().stream()
                        .map(m -> new Suggest.Option(m.getModId(), m.getDisplayName()))
                        .toList();
            case "sound" -> sounds();
            case "land" -> dev.mce.client.sky.LandPicture.names().stream()
                    .map(n -> new Suggest.Option(n, PlanetCard.name(n)))
                    .toList();
            case String goal
            when goal.startsWith("objective ") -> {
                String quest = goal.substring(10) + "#";
                yield options(list.getAsJsonArray("objectives")).stream()
                        .filter(o -> o.value().startsWith(quest))
                        .map(o -> new Suggest.Option(o.value().substring(quest.length()), o.label()))
                        .toList();
            }
            case String near
            when near.startsWith("standing ") -> { // what it is called when a group thinks so much of somebody
                String folk = near.substring(9) + "#";
                yield options(list.getAsJsonArray("standings")).stream()
                        .filter(o -> o.value().startsWith(folk))
                        .map(o -> new Suggest.Option(o.value().substring(folk.length()), o.label()))
                        .toList();
            }
            case String tie
            when tie.startsWith("tie ") -> { // what it is called to be so close to somebody
                String npc = tie.substring(4) + "#";
                List<Suggest.Option> own = options(list.getAsJsonArray("ties")).stream()
                        .filter(o -> o.value().startsWith(npc))
                        .map(o -> new Suggest.Option(o.value().substring(npc.length()), o.label()))
                        .toList();
                yield own.isEmpty() ? usualTies() : own;
            }
            case "skin" -> { // those of the stories first
                if (!game.containsKey(what)) game.put(what, registry(what));
                yield Stream.concat(
                                options(list.getAsJsonArray("skins")).stream()
                                        .map(o -> o.label().isBlank() ? new Suggest.Option(o.value(), SkinsScreen.name(o.value())) : o), game.get(what).stream())
                        .toList();
            }
            case "effect", "npc", "animation" -> // the ready ones are called in plain words
                options(list.has("kinds") ? list.getAsJsonObject("kinds").getAsJsonArray(what) : null).stream()
                        .map(o -> Called.of(what, o.value())
                                .map(name -> new Suggest.Option(o.value(), name))
                                .orElse(o))
                        .toList();
            case "hero" ->
                Stream.concat(Stream.of(new Suggest.Option("me", I18n.get("mce.editor.hero.me"))), of("npc").stream())
                        .toList();
            case "style" ->
                looks().styles.all().stream()
                        .map(s -> new Suggest.Option(s, StyleScreen.name(s)))
                        .toList();
            case "build" -> options(list.getAsJsonArray("builds"));
            case "picture" -> options(list.getAsJsonArray("pictures"));
            case "shot" -> options(list.getAsJsonArray("shots"));
            case "model3d" -> options(list.getAsJsonArray("models"));
            case "move" -> options(list.getAsJsonArray("moves"));
            case "reached" ->
                Stream.concat(of("chapter").stream(), of("ending").stream()).toList();
            case "biome" -> biomes();
            case "advancement" ->
                Minecraft.getInstance().getConnection().getAdvancements().getTree().nodes().stream()
                        .filter(n -> n.advancement().display().isPresent())
                        .map(n -> n.holder().id().toString())
                        .sorted()
                        .map(a -> new Suggest.Option(a, Called.of(what, a).orElse("")))
                        .toList();
            case "dimension" ->
                Minecraft.getInstance().getConnection().levels().stream()
                        .map(l -> l.location().toString())
                        .sorted()
                        .map(l -> new Suggest.Option(l, Called.of(what, l).orElse("")))
                        .toList();
            case "machine" -> dev.mce.client.play.Machine.names().stream().map(n -> new Suggest.Option(n, net.minecraft.client.resources.language.I18n.exists("mce.editor.ask.look." + n) ? net.minecraft.client.resources.language.I18n.get("mce.editor.ask.look." + n) : "")).toList();
            case "anchor" -> Places.all(options(list.getAsJsonArray("anchors")));
            case "answer", "signal", "target", "mover", "weightless", "ray", "dome", "gun", "effort", "haunt", "tape", "dolls", "loose", "variable", "chapter", "ending" -> options(list.getAsJsonArray(what + "s"));
            default -> options(list.has("kinds") ? list.getAsJsonObject("kinds").getAsJsonArray(what) : null);
        };
    }

    /** Kinds of country first, then each of them. */
    private static List<Suggest.Option> biomes() {
        var all = Minecraft.getInstance().level.registryAccess().registryOrThrow(Registries.BIOME);
        return Stream.concat(
                        all.getTagNames()
                                .map(t -> "#" + t.location())
                                .filter(t -> Called.of("biome", t).isPresent()),
                        all.keySet().stream().map(Object::toString))
                .sorted()
                .map(b -> new Suggest.Option(b, Called.of("biome", b).orElse("")))
                .toList();
    }

    /** The story's own sounds come before those of the game. */
    private List<Suggest.Option> sounds() {
        String own = I18n.get("mce.editor.sound.own");
        return Stream.concat(
                        options(list.getAsJsonArray("sounds")).stream()
                                .map(o -> new Suggest.Option(o.value(), own + ": " + SoundPick.words(o.value()))),
                        registry("sound").stream())
                .toList();
    }

    /** The list knows it at once; the server answers with the whole list. */
    @Override
    public void declare(String id, String type) {
        if (has("variable", id)) return;
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("label", type);
        if (!list.has("variables")) list.add("variables", new JsonArray());
        list.getAsJsonArray("variables").add(o);
        if (Minecraft.getInstance().getConnection() != null)
            PacketDistributor.sendToServer(new EditorPayloads.Request("declare", type, id));
    }

    /** Whether a document of the list lies in this world and not in a pack. */
    static boolean own(JsonObject doc) {
        return doc.has("workspace") && doc.get("workspace").getAsBoolean();
    }

    /** A document made just now; the server answers with the whole list later. */
    void add(String kind, String id, String name) {
        JsonObject o = new JsonObject();
        o.addProperty("id", id);
        o.addProperty("label", name);
        o.addProperty("workspace", true);
        if (!list.has("kinds")) list.add("kinds", new JsonObject());
        JsonObject kinds = list.getAsJsonObject("kinds");
        if (!kinds.has(kind)) kinds.add(kind, new JsonArray());
        kinds.getAsJsonArray(kind).add(o);
    }

    @Override
    public void anchor(String name) {
        var p = Minecraft.getInstance().player;
        JsonObject o = new JsonObject();
        o.addProperty("id", name);
        o.addProperty("label", "");
        o.addProperty("in", p.level().dimension().location().toString());
        o.addProperty("x", p.getBlockX() + 0.5);
        o.addProperty("y", p.getY());
        o.addProperty("z", p.getBlockZ() + 0.5);
        o.addProperty("yaw", Math.round(p.getYRot() / 90f) * 90f);
        if (!list.has("anchors")) list.add("anchors", new JsonArray());
        list.getAsJsonArray("anchors").add(o);
        PacketDistributor.sendToServer(new EditorPayloads.Request("anchor", "", name));
    }

    /** Locations of the author, each with its ground, hour and weather (D214). */
    List<JsonObject> stages() {
        List<JsonObject> out = new ArrayList<>();
        if (list.has("stages")) for (JsonElement e : list.getAsJsonArray("stages")) out.add(e.getAsJsonObject());
        return out;
    }

    /** A place set in this world, if it is in {@code level}'s dimension. */
    Optional<AnchorFrame> place(String anchor, Level level) {
        JsonArray all = list.getAsJsonArray("anchors");
        if (all == null) return Optional.empty();
        String here = level.dimension().location().toString();
        for (JsonElement e : all) {
            JsonObject o = e.getAsJsonObject();
            if (o.get("id").getAsString().equals(anchor)
                    && o.get("in").getAsString().equals(here)) {
                return Optional.of(new AnchorFrame(
                        o.get("x").getAsDouble(),
                        o.get("y").getAsDouble(),
                        o.get("z").getAsDouble(),
                        o.get("yaw").getAsFloat()));
            }
        }
        return Optional.empty();
    }

    @Override
    public Optional<String> near() {
        var p = Minecraft.getInstance().player;
        if (p == null) return Optional.empty();
        List<String> all = of("npc").stream().map(Suggest.Option::value).toList();
        return p.level().getEntitiesOfClass(NpcEntity.class, p.getBoundingBox().inflate(NEAR)).stream()
                .sorted(java.util.Comparator.comparingDouble(n -> n.distanceToSqr(p)))
                .flatMap(n -> n.npcId().stream())
                .map(Object::toString)
                .filter(all::contains)
                .findFirst();
    }

    /** Where a character stands in this dimension, the nearest first; {@code elsewhere}: only in others. */
    List<Vec3> stands(String npc, boolean elsewhere) {
        var p = Minecraft.getInstance().player;
        String here = p.level().dimension().location().toString();
        List<Vec3> out = new ArrayList<>();
        if (list.has("stands"))
            for (JsonElement e : list.getAsJsonArray("stands")) {
                JsonObject o = e.getAsJsonObject();
                if (o.get("id").getAsString().equals(npc) && o.get("in").getAsString().equals(here) != elsewhere)
                    out.add(new Vec3(
                            o.get("x").getAsDouble(), o.get("y").getAsDouble(), o.get("z").getAsDouble()));
            }
        out.sort(java.util.Comparator.comparingDouble(v -> v.distanceToSqr(p.position())));
        return out;
    }

    /** A moment of a scene draft with the places it points at. */
    ScenePreviewEvent.Shot shot(SceneDef scene, AnchorFrame frame, Level level, int tick, boolean running) {
        var places = ScenePlaces.of(scene, frame, name -> place(name, level));
        return new ScenePreviewEvent.Shot(scene, frame, places, tick, running);
    }

    /** What a document is called, for the eyes of the author. */
    String called(String kind, String id) {
        return of(kind).stream()
                .filter(o -> o.value().equals(id) && !o.label().isBlank())
                .map(Suggest.Option::label)
                .findFirst()
                .orElseGet(() -> kind.equals("anchor") ? world(id) : DocWords.plain(id));
    }

    /** A name nothing of this kind has yet: "Scene", "Scene 2", ... */
    String fresh(String kind, String name) {
        java.util.Set<String> all = new java.util.HashSet<>();
        of(kind).forEach(o -> all.add(o.label()));
        String out = name;
        for (int n = 2; all.contains(out); n++) out = name + " " + n;
        return out;
    }

    /** A place with no name of its own in another world is called by that world. */
    private String world(String anchor) {
        JsonArray all = list.getAsJsonArray("anchors");
        String here = Minecraft.getInstance().level.dimension().location().toString();
        if (all != null)
            for (JsonElement e : all) {
                JsonObject o = e.getAsJsonObject();
                if (!o.get("id").getAsString().equals(anchor)) continue;
                String in = o.get("in").getAsString();
                if (!in.equals(here)) return Places.name(net.minecraft.resources.ResourceLocation.parse(in));
            }
        return DocWords.plain(anchor);
    }

    /** The short ids of all stories of this world. */
    List<String> stories() {
        List<String> out = new java.util.ArrayList<>();
        if (list.has("namespaces")) list.getAsJsonArray("namespaces").forEach(e -> out.add(e.getAsString()));
        out.remove("mce");
        return out;
    }

    boolean has(String kind, String id) {
        return of(kind).stream().anyMatch(o -> o.value().equals(id));
    }

    private static List<Suggest.Option> options(JsonArray a) {
        List<Suggest.Option> out = new ArrayList<>();
        if (a == null) return out;
        for (JsonElement e : a) {
            JsonObject o = e.getAsJsonObject();
            out.add(new Suggest.Option(
                    o.get("id").getAsString(), o.has("label") ? o.get("label").getAsString() : ""));
        }
        return out;
    }

    private static List<Suggest.Option> registry(String what) {
        List<Suggest.Option> out = new ArrayList<>();
        switch (what) {
            case "entity" ->
                BuiltInRegistries.ENTITY_TYPE.forEach(t -> out.add(new Suggest.Option(
                        BuiltInRegistries.ENTITY_TYPE.getKey(t).toString(),
                        t.getDescription().getString())));
            case "skin" -> {
                for (String id : OurSkins.ALL.keySet()) out.add(new Suggest.Option(id, SkinsScreen.name(id)));
                for (String arms : new String[] {"slim", "wide"})
                    for (String name : "alex ari efe kai makena noor steve sunny zuri".split(" "))
                        out.add(new Suggest.Option(
                                SKINS + arms + "/" + name + ".png",
                                SkinsScreen.name(SKINS + arms + "/" + name + ".png")));
            }
            case "potion" ->
                BuiltInRegistries.MOB_EFFECT.forEach(m -> out.add(new Suggest.Option(
                        BuiltInRegistries.MOB_EFFECT.getKey(m).toString(),
                        m.getDisplayName().getString())));
            case "particle" ->
                BuiltInRegistries.PARTICLE_TYPE.keySet().forEach(id -> out.add(new Suggest.Option(id.toString(), "")));
            case "block" ->
                BuiltInRegistries.BLOCK.forEach(b -> out.add(new Suggest.Option(
                        BuiltInRegistries.BLOCK.getKey(b).toString(),
                        b.getName().getString())));
            case "sound" ->
                BuiltInRegistries.SOUND_EVENT
                        .keySet()
                        .forEach(id -> out.add(new Suggest.Option(
                                id.toString(), Called.of("sound", id.toString()).orElse(""))));
            default -> {
                BuiltInRegistries.ITEM.forEach(i -> out.add(new Suggest.Option(
                        BuiltInRegistries.ITEM.getKey(i).toString(),
                        i.getDescription().getString())));
                if (what.equals("item_or_tag"))
                    BuiltInRegistries.ITEM
                            .getTagNames()
                            .forEach(t -> out.add(new Suggest.Option(
                                    "#" + t.location(),
                                    Called.group(t.location()).orElse(""))));
            }
        }
        out.sort(Comparator.comparing(Suggest.Option::value));
        return out;
    }
}
