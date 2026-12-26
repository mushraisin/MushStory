package dev.mce.client.npc;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.runtime.net.AssetPayloads;
import dev.mce.runtime.net.ScenePayloads;
import dev.mce.runtime.story.GeoFiles;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import software.bernie.geckolib.cache.GeckoLibCache;
import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.loading.json.raw.Model;
import software.bernie.geckolib.loading.json.typeadapter.KeyFramesAdapter;
import software.bernie.geckolib.loading.object.BakedAnimations;
import software.bernie.geckolib.loading.object.BakedModelFactory;
import software.bernie.geckolib.loading.object.GeometryTree;

/**
 * 3D models of characters (D59). One that a resource pack has comes from GeckoLib; one that lies in a
 * story is asked from the server once, like the skins (D17).
 */
public final class Geos {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Models");
    static final BakedGeoModel NOTHING = new BakedGeoModel(List.of(), null);
    private static final BakedAnimations STILL = new BakedAnimations(Map.of());

    private final Map<String, BakedGeoModel> models = new HashMap<>();
    private final Map<String, BakedAnimations> moves = new HashMap<>();
    private final Map<String, ResourceLocation> pictures = new HashMap<>();
    private final Map<String, GeoFiles.Size> sizes = new HashMap<>();
    private final Set<String> asked = new HashSet<>();
    private int version;

    /** Counts what arrived: animations chosen before that are chosen again. */
    int version() {
        return version;
    }

    BakedGeoModel model(ResourceLocation id) {
        BakedGeoModel m = GeckoLibCache.getBakedModels().get(id);
        if (m == null) m = models.get(id.toString());
        if (m == null) ask(id);
        return m != null ? m : NOTHING;
    }

    BakedAnimations moves(ResourceLocation id) {
        BakedAnimations a = GeckoLibCache.getBakedAnimations().get(id);
        if (a == null) a = moves.get(id.toString());
        if (a == null) ask(id);
        return a != null ? a : STILL;
    }

    /** Null while it is on its way. */
    ResourceLocation picture(ResourceLocation id) {
        ResourceLocation known = pictures.get(id.toString());
        if (known != null) return known;
        if (Minecraft.getInstance().getResourceManager().getResource(id).isPresent()) {
            pictures.put(id.toString(), id);
            return id;
        }
        ask(id);
        return null;
    }

    /** How much room a model of a story takes; the usual while it is on its way. */
    public GeoFiles.Size size(String model) {
        return sizes.getOrDefault(model, GeoFiles.Size.USUAL);
    }

    private void ask(ResourceLocation id) {
        if (asked.add(id.toString()) && Minecraft.getInstance().getConnection() != null)
            PacketDistributor.sendToServer(new AssetPayloads.Ask(id.toString()));
    }

    /** Takes what belongs to a model; false for other files. */
    public boolean onData(AssetPayloads.Data data) {
        String id = data.id();
        if (!id.contains(":" + GeoFiles.DIR)) return false;
        version++;
        if (data.png().length == 0) {
            if (!id.endsWith(GeoFiles.MOVES)) LOGGER.warn("Server has no {}", id); // not everybody moves
            return true;
        }
        try {
            if (id.endsWith(".png")) picture(id, data.png());
            else if (id.endsWith(GeoFiles.MOVES)) moves.put(id, bakeMoves(json(data)));
            else {
                JsonObject file = json(data);
                models.put(id, bake(file));
                sizes.put(id, GeoFiles.size(file));
            }
        } catch (Exception e) { // whatever GeckoLib does not like in a file of an author
            LOGGER.warn("Cannot read {}", id, e);
        }
        return true;
    }

    private static JsonObject json(AssetPayloads.Data data) {
        return KeyFramesAdapter.GEO_GSON.fromJson(ScenePayloads.gunzip(data.png()), JsonObject.class);
    }

    static BakedGeoModel bake(JsonObject file) {
        Model raw = KeyFramesAdapter.GEO_GSON.fromJson(file, Model.class);
        return BakedModelFactory.DEFAULT_FACTORY.constructGeoModel(GeometryTree.fromModel(raw));
    }

    static BakedAnimations bakeMoves(JsonObject file) {
        return KeyFramesAdapter.GEO_GSON.fromJson(file.getAsJsonObject("animations"), BakedAnimations.class);
    }

    private void picture(String id, byte[] png) throws java.io.IOException {
        ResourceLocation rl = ResourceLocation.fromNamespaceAndPath("mce", "dynamic/" + id.replace(':', '/'));
        Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(NativeImage.read(png)));
        pictures.put(id, rl);
    }

    /** On logout: the next server may have other models of the same name. */
    public void clear() {
        pictures.values().stream()
                .filter(rl -> rl.getNamespace().equals("mce"))
                .forEach(Minecraft.getInstance().getTextureManager()::release);
        pictures.clear();
        models.clear();
        moves.clear();
        sizes.clear();
        asked.clear();
        version++;
    }
}
