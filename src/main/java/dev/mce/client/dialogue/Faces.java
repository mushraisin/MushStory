package dev.mce.client.dialogue;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.mce.client.anim.FaceLayer;
import dev.mce.core.PngNote;
import dev.mce.runtime.net.AssetPayloads;
import dev.mce.runtime.net.DialoguePayloads;
import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Skins for NPCs and speaker faces. A skin found in the client's resources is used as is; one
 * that only the server has (a datapack or the world workspace, D17) is asked for once and
 * registered as a texture when it arrives.
 */
public final class Faces {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Faces");
    private final Map<String, ResourceLocation> resolved = new HashMap<>();
    private final Set<String> asked = new HashSet<>();
    private final Set<ResourceLocation> registered = new HashSet<>();

    /** What a skin was put together of in the editor, by its id (D260). */
    private final Map<String, String> dresses = new HashMap<>();

    public String dress(String skin) {
        return dresses.get(skin);
    }

    /** Texture for a payload skin value, or null while it is not known (yet). */
    public ResourceLocation texture(String skin) {
        if (skin.equals(DialoguePayloads.OWN_SKIN))
            return Minecraft.getInstance().player.getSkin().texture();
        ResourceLocation known = resolved.get(skin);
        if (known != null) return known;
        if (skin.equals("default") || skin.equals("default_slim")) return DefaultPlayerSkin.getDefaultTexture();
        ResourceLocation rl = ResourceLocation.tryParse(skin);
        if (rl == null) return null;
        Minecraft mc = Minecraft.getInstance();
        if (mc.getResourceManager().getResource(rl).isPresent()) {
            resolved.put(skin, rl);
            return rl;
        }
        if (asked.add(skin) && mc.getConnection() != null) PacketDistributor.sendToServer(new AssetPayloads.Ask(skin));
        return null;
    }

    public void onData(AssetPayloads.Data data) {
        if (data.png().length == 0) {
            LOGGER.warn("Server has no image {}", data.id());
            return;
        }
        try {
            NativeImage image = NativeImage.read(new java.io.ByteArrayInputStream(data.png()));
            boolean effect = data.id().matches("[^:]+:mce/(effects|pictures)/.*"); // of any size
            boolean old = image.getWidth() == 64 && image.getHeight() == 32;
            if (!old && !effect && !AssetPayloads.skinSize(image.getWidth(), image.getHeight())) {
                LOGGER.warn("{} is {}x{}, a skin must be 64x64", data.id(), image.getWidth(), image.getHeight());
                image.close();
                return;
            }
            ResourceLocation rl = ResourceLocation.fromNamespaceAndPath(
                    "mce", "dynamic/" + data.id().replace(':', '/').toLowerCase(java.util.Locale.ROOT));
            Minecraft.getInstance().getTextureManager().register(rl, new DynamicTexture(image));
            registered.add(rl);
            resolved.put(data.id(), rl);
            PngNote.read(data.png(), "mce-dress").ifPresent(t -> dresses.put(data.id(), t));
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Cannot read image {}", data.id(), e);
        }
    }

    /** On logout: forget everything, the next server may have other images. */
    public void clear() {
        resolved.clear();
        dresses.clear();
        FaceLayer.forget(); // the same name may be another picture there
        asked.clear();
        registered.forEach(Minecraft.getInstance().getTextureManager()::release);
        registered.clear();
    }

    public static void draw(GuiGraphics g, ResourceLocation skin, int x, int y, int size, float alpha) {
        RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, alpha);
        g.blit(skin, x, y, size, size, 8f, 8f, 8, 8, 64, 64); // face
        g.blit(skin, x, y, size, size, 40f, 8f, 8, 8, 64, 64); // hat layer
        g.setColor(1f, 1f, 1f, 1f);
        RenderSystem.disableBlend();
    }
}
