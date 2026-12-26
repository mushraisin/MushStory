package dev.mce.client.npc;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import org.lwjgl.opengl.GL11;

/** Characters that stand like statues now, and their skins made of a block (D112). */
public final class Statues {
    private record Key(String material, ResourceLocation skin) {}

    /** Entity to the block it is made of, or an empty text. */
    private final Map<Integer, String> all = new HashMap<>();

    private final Map<Key, ResourceLocation> skins = new HashMap<>();

    public void put(int entity, String material) {
        all.put(entity, material);
    }

    public void remove(int entity) {
        all.remove(entity);
    }

    public void clear() {
        all.clear();
        skins.values().forEach(Minecraft.getInstance().getTextureManager()::release);
        skins.clear();
    }

    public boolean is(Entity e) {
        return all.containsKey(e.getId());
    }

    /** The skin as it is, or cut out of the block. */
    ResourceLocation skin(Entity e, ResourceLocation skin) {
        String material = all.getOrDefault(e.getId(), "");
        return material.isEmpty() ? skin : skins.computeIfAbsent(new Key(material, skin), k -> cut(k, skins.size()));
    }

    /** The picture of the block, lighter and darker where the skin is. */
    private static ResourceLocation cut(Key k, int number) {
        Minecraft mc = Minecraft.getInstance();
        var state =
                BuiltInRegistries.BLOCK.get(ResourceLocation.parse(k.material)).defaultBlockState();
        NativeImage block = mc.getBlockRenderer()
                .getBlockModelShaper()
                .getParticleIcon(state)
                .contents()
                .getOriginalImage();
        mc.getTextureManager().getTexture(k.skin).bind();
        int w = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_WIDTH);
        int h = GlStateManager._getTexLevelParameter(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_HEIGHT);
        NativeImage out = new NativeImage(w, h, false);
        out.downloadTexture(0, false);
        double[][] here = new double[h][w];
        double sum = 0;
        int count = 0;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = out.getPixelRGBA(x, y);
                here[y][x] = (c >>> 24) < 128 ? -1 : light(c);
                if (here[y][x] < 0) continue;
                sum += here[y][x];
                count++;
            }
        double middle = sum / Math.max(1, count);
        int side = Math.min(block.getWidth(), block.getHeight()), fine = Math.max(1, w / 64);
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int c = out.getPixelRGBA(x, y);
                if ((c >>> 24) == 0) continue;
                // a face is cut as deep on a dark skin as on a light one
                double around = around(here, x, y, 4 * fine, middle), l = Math.max(0, here[y][x]);
                double by = 0.98
                        + 0.42 * Mth.clamp((l - around) / (18 + 0.45 * around), -1, 0.7)
                        + 0.14 * Mth.clamp((around - middle) / 70, -1, 1);
                int b = block.getPixelRGBA(x * side / 16 / fine % side, y * side / 16 / fine % side);
                out.setPixelRGBA(x, y, c & 0xFF000000 | part(b, 16, by) | part(b, 8, by) | part(b, 0, by));
            }
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("mce", "statue/" + number);
        mc.getTextureManager().register(id, new DynamicTexture(out));
        return id;
    }

    /** How light the skin is around a pixel, inside its part of the picture. */
    private static double around(double[][] all, int x, int y, int r, double usual) {
        double sum = 0;
        int count = 0, x0 = x / (2 * r) * 2 * r, y0 = y / (2 * r) * 2 * r;
        for (int v = y0; v < Math.min(all.length, y0 + 2 * r); v++)
            for (int u = x0; u < Math.min(all[v].length, x0 + 2 * r); u++)
                if (all[v][u] >= 0) {
                    sum += all[v][u];
                    count++;
                }
        return count == 0 ? usual : sum / count;
    }

    private static double light(int c) {
        return 0.3 * (c & 255) + 0.59 * (c >> 8 & 255) + 0.11 * (c >> 16 & 255);
    }

    private static int part(int c, int at, double by) {
        return Mth.clamp((int) Math.round((c >> at & 255) * by), 0, 255) << at;
    }
}
