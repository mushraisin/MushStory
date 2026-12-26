package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.NativeImage;
import dev.mce.client.SkinEvent;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.function.UnaryOperator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.common.NeoForge;

/** The skills of the player as the server has told them (D109). */
final class GrowLook {
    /** One memory that can be used. */
    static final class Memory {
        final String text, kind;
        /** From 1 to 0, and the minutes that are left; 0: it never fades. */
        final double left;

        final int minutes;
        private final String wanted;
        NativeImage picture;
        ResourceLocation texture;
        private DynamicTexture own;

        Memory(JsonObject o) {
            text = o.get("text").getAsString();
            kind = o.get("kind").getAsString();
            left = o.has("left") ? o.get("left").getAsDouble() : 1;
            minutes = o.has("minutes") ? o.get("minutes").getAsInt() : 0;
            wanted = string(o, "picture", "");
            if (o.has("data")) read(o.get("data").getAsString());
        }

        private void read(String data) {
            try {
                picture = NativeImage.read(
                        new ByteArrayInputStream(Base64.getDecoder().decode(data)));
                own = new DynamicTexture(picture);
                texture = Minecraft.getInstance().getTextureManager().register("mce_shard", own);
            } catch (IOException | IllegalArgumentException e) {
                picture = null;
            }
        }

        /** How strong it still is, in three steps; as the server counts it. */
        double fresh() {
            return left > 0.5 ? 1 : left > 0.2 ? 0.7 : 0.4;
        }

        /** A picture of the story comes a little later. */
        void look() {
            if (texture != null || wanted.isEmpty()) return;
            texture = NeoForge.EVENT_BUS.post(new SkinEvent(wanted)).texture();
            if (texture != null
                    && Minecraft.getInstance().getTextureManager().getTexture(texture) instanceof DynamicTexture d)
                picture = d.getPixels();
        }

        void close() {
            if (own != null) own.close();
        }
    }

    private final UnaryOperator<String> words;
    private final JsonArray kinds, skills;
    final String look, figure;
    final boolean keep;
    final List<Memory> memories = new ArrayList<>();
    /** What becomes a memory, and how far it is. */
    final List<JsonObject> doing = new ArrayList<>();

    private JsonObject in;

    GrowLook(UnaryOperator<String> words, JsonObject o) {
        this.words = words;
        kinds = o.getAsJsonArray("kinds");
        skills = o.getAsJsonArray("skills");
        look = string(o, "look", "wing");
        figure = string(o, "figure", "facing");
        keep = o.has("keep") && o.get("keep").getAsBoolean();
        in = o.getAsJsonObject("in");
        if (o.has("doing")) o.getAsJsonArray("doing").forEach(d -> doing.add(d.getAsJsonObject()));
        if (o.has("memories")) o.getAsJsonArray("memories").forEach(m -> memories.add(new Memory(m.getAsJsonObject())));
    }

    static String string(JsonObject o, String key, String usual) {
        return o.has(key) ? o.get(key).getAsString() : usual;
    }

    /** A text of the story, or one of the mod. */
    String text(String key) {
        String s = words.apply(key);
        return s.equals(key) && I18n.exists(key) ? I18n.get(key) : s;
    }

    int skills() {
        return skills.size();
    }

    JsonObject skill(int i) {
        return skills.get(i).getAsJsonObject();
    }

    String id(int i) {
        return skill(i).get("id").getAsString();
    }

    List<JsonObject> gives(int i) {
        List<JsonObject> out = new ArrayList<>();
        if (skill(i).has("gives")) skill(i).getAsJsonArray("gives").forEach(g -> out.add(g.getAsJsonObject()));
        return out;
    }

    int holds(int i) {
        return skill(i).has("holds") ? skill(i).get("holds").getAsInt() : 2;
    }

    int[] holds() {
        int[] out = new int[skills()];
        for (int i = 0; i < out.length; i++) out[i] = holds(i);
        return out;
    }

    JsonObject kind(String id) {
        for (var k : kinds) if (k.getAsJsonObject().get("id").getAsString().equals(id)) return k.getAsJsonObject();
        return kinds.get(0).getAsJsonObject();
    }

    int color(String kind) {
        return Integer.parseInt(string(kind(kind), "color", "#7aa2ff").substring(1), 16);
    }

    // --- what is where ---

    void inside(JsonObject in) {
        this.in = in;
    }

    Memory in(int skill, int piece) {
        String t = in.has(id(skill)) ? in.getAsJsonArray(id(skill)).get(piece).getAsString() : "";
        return t.isEmpty()
                ? null
                : memories.stream().filter(m -> m.text.equals(t)).findFirst().orElse(null);
    }

    String kindIn(int skill, int piece) {
        Memory m = in(skill, piece);
        return m == null ? "" : m.kind;
    }

    /** How many times a skill gives this; a pair is as strong as the weaker of the two. */
    double times(int skill, JsonObject gift) {
        String kind = string(gift, "kind", ""), with = string(gift, "with", "");
        List<Double> mine = new ArrayList<>(), other = new ArrayList<>();
        for (int i = 0; i < holds(skill); i++) {
            Memory m = in(skill, i);
            if (m == null) continue;
            if (kind.isEmpty() || kind.equals(m.kind)) mine.add(m.fresh());
            if (with.equals(m.kind)) other.add(m.fresh());
        }
        mine.sort(java.util.Comparator.reverseOrder());
        other.sort(java.util.Comparator.reverseOrder());
        if (with.isEmpty())
            return mine.stream().mapToDouble(Double::doubleValue).sum();
        if (with.equals(kind)) return mine.size() < 2 ? 0 : mine.get(1);
        return mine.isEmpty() || other.isEmpty() ? 0 : Math.min(mine.getFirst(), other.getFirst());
    }

    /** Those that are in no skill. */
    List<Memory> free() {
        List<Memory> out = new ArrayList<>(memories);
        for (int s = 0; s < skills(); s++) for (int i = 0; i < holds(s); i++) out.remove(in(s, i));
        return out;
    }

    void close() {
        memories.forEach(Memory::close);
    }
}
