package dev.mce.editor;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.client.SkinEvent;
import dev.mce.core.PngNote;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntBinaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** The pictures of the wardrobe: what each thing would look like on this very character (D260). */
final class WardrobeLook {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Editor/");
    /** The note in the picture of a skin that was put together here. */
    static final String NOTE = "mce-dress";

    private static final int MOST = 120, AT_ONCE = 6;

    private final Map<String, ResourceLocation> made = new LinkedHashMap<>(64, 0.75f, true);
    private final NativeImage sheet;
    final Tailor tailor;
    private String based = "";
    private NativeImage base;
    private int next, left;

    WardrobeLook() throws IOException {
        sheet = read(ResourceLocation.parse("mce:textures/gui/wardrobe/pieces.png"));
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(ResourceLocation.parse("mce:wardrobe.json"));
                Reader r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            tailor = new Tailor(JsonParser.parseReader(r).getAsJsonArray(), dots(sheet));
        } catch (IOException | RuntimeException e) {
            sheet.close();
            throw e instanceof IOException io ? io : new IOException(e);
        }
    }

    private static NativeImage read(ResourceLocation id) throws IOException {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
            return NativeImage.read(in);
        }
    }

    private static IntBinaryOperator dots(NativeImage image) {
        return (x, y) -> x < image.getWidth() && y < image.getHeight() ? PaintColors.swap(image.getPixelRGBA(x, y)) : 0;
    }

    /** A new picture; only a few are made in one moment, so that the window never stops. */
    void frame() {
        left = AT_ONCE;
    }

    /** Null while it is not made yet. */
    ResourceLocation of(Dress d, boolean now) {
        String key = d.text();
        ResourceLocation known = made.get(key);
        if (known != null) return known;
        if (!now && left-- <= 0) return null;
        int[] dots = sew(d);
        if (dots == null) return null;
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mce", "dynamic/wardrobe/" + next++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image(dots)));
        made.put(key, id);
        Iterator<ResourceLocation> old = made.values().iterator();
        if (made.size() > MOST) {
            Minecraft.getInstance().getTextureManager().release(old.next());
            old.remove();
        }
        return id;
    }

    private int[] sew(Dress d) {
        if (d.base().isEmpty()) return tailor.sew(d, null);
        NativeImage below = below(d.base());
        return below == null ? null : tailor.sew(d, dots(below));
    }

    /** Null while it is on its way from the server. */
    private NativeImage below(String id) {
        if (id.equals(based)) return base;
        ResourceLocation at = NeoForge.EVENT_BUS.post(new SkinEvent(id)).texture();
        if (at == null) return null;
        NativeImage found;
        if (Minecraft.getInstance().getTextureManager().getTexture(at) instanceof DynamicTexture t && t.getPixels() != null) {
            NativeImage own = t.getPixels();
            found = new NativeImage(own.getWidth(), own.getHeight(), false);
            found.copyFrom(own);
        } else {
            try {
                found = read(at);
            } catch (IOException e) {
                LOGGER.warn("Cannot read the skin {}", id, e);
                return null;
            }
        }
        if (base != null) base.close();
        based = id;
        return base = found;
    }

    /** Skins drawn finer than usual cannot be dressed: their dots are smaller than those of the clothes. */
    boolean fine(String id) {
        NativeImage i = id.isEmpty() ? null : below(id);
        return i != null && i.getWidth() != Tailor.SIDE;
    }

    private static NativeImage image(int[] dots) {
        NativeImage out = new NativeImage(Tailor.SIDE, Tailor.SIDE, true);
        for (int i = 0; i < dots.length; i++) out.setPixelRGBA(i % Tailor.SIDE, i / Tailor.SIDE, PaintColors.swap(dots[i]));
        return out;
    }

    /** As a skin for the story; what it is made of is written inside. Null while the skin below is not there yet. */
    SkinPick pick(Dress d, String name) throws IOException {
        int[] dots = sew(d);
        if (dots == null) return null;
        try (NativeImage image = image(dots)) {
            return new SkinPick(name, PngNote.put(image.asByteArray(), NOTE, d.text()), d.slim());
        }
    }

    void close() {
        made.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        made.clear();
        sheet.close();
        if (base != null) base.close();
    }
}
