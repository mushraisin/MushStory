package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;

/** What of a character's face moves, where a skin has it and in what colours (D57, D58). */
public record FaceDef(boolean eyes, boolean brows, boolean mouth, Marks marks, Colors colors) {
    public static final FaceDef USUAL = new FaceDef(true, true, true, Marks.NONE, Colors.NONE);

    /** A part of the face in pixels of the usual 8x8 face; finer skins use fractions. */
    public record Box(float x, float y, float width, float height) {
        public static final Codec<Box> CODEC = Codec.FLOAT
                .listOf()
                .comapFlatMap(
                        l -> l.size() == 4
                                        && l.get(0) >= 0
                                        && l.get(1) >= 0
                                        && l.get(2) > 0
                                        && l.get(3) > 0
                                        && l.get(0) + l.get(2) <= 8
                                        && l.get(1) + l.get(3) <= 8
                                ? DataResult.success(new Box(l.get(0), l.get(1), l.get(2), l.get(3)))
                                : DataResult.error(() -> "expected [x, y, width, height] inside the 8x8 face"),
                        b -> List.of(b.x, b.y, b.width, b.height));

        public float right() {
            return x + width;
        }

        public float bottom() {
            return y + height;
        }

        /** The same part on the other side of the face. */
        public Box mirrored() {
            return new Box(8 - x - width, y, width, height);
        }

        public boolean meets(Box o) {
            return x < o.right() && o.x < right() && y < o.bottom() && o.y < bottom();
        }

        public boolean has(float px, float py) {
            return px >= x && px < right() && py >= y && py < bottom();
        }

        /** On the left of the picture, which is the right side of the character. */
        public boolean onLeft() {
            return x + width / 2 < 4;
        }
    }

    /** Places the author gave. A part nobody marked is looked for in the skin; an empty list means there is none. */
    public record Marks(
            Optional<List<Box>> eyes,
            Optional<List<Box>> pupils,
            Optional<List<Box>> brows,
            Optional<List<Box>> mouth) {
        public static final Marks NONE =
                new Marks(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        private static final Codec<List<Box>> PAIR = IndexedListCodec.of(Box.CODEC, 0, 4);
        public static final Codec<Marks> CODEC = StrictCodec.of(RecordCodecBuilder.<Marks>mapCodec(i -> i.group(
                        opt("eyes", PAIR).forGetter(Marks::eyes),
                        opt("pupils", PAIR).forGetter(Marks::pupils),
                        opt("brows", PAIR).forGetter(Marks::brows),
                        opt("mouth", IndexedListCodec.of(Box.CODEC, 0, 1)).forGetter(Marks::mouth))
                .apply(i, Marks::new)));
    }

    /** Colours to draw parts in instead of those of the skin, #rrggbb; lighter and darker pixels stay so. */
    public record Colors(
            Optional<Integer> eyes, Optional<Integer> pupils, Optional<Integer> brows, Optional<Integer> mouth) {
        public static final Colors NONE =
                new Colors(Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        public static final Codec<Colors> CODEC = StrictCodec.of(RecordCodecBuilder.<Colors>mapCodec(i -> i.group(
                        opt("eyes", Primitives.COLOR_RGB).forGetter(Colors::eyes),
                        opt("pupils", Primitives.COLOR_RGB).forGetter(Colors::pupils),
                        opt("brows", Primitives.COLOR_RGB).forGetter(Colors::brows),
                        opt("mouth", Primitives.COLOR_RGB).forGetter(Colors::mouth))
                .apply(i, Colors::new)));
    }

    public static final Codec<FaceDef> CODEC = StrictCodec.of(RecordCodecBuilder.<FaceDef>mapCodec(i -> i.group(
                    opt("eyes", Codec.BOOL, true).forGetter(FaceDef::eyes),
                    opt("brows", Codec.BOOL, true).forGetter(FaceDef::brows),
                    opt("mouth", Codec.BOOL, true).forGetter(FaceDef::mouth),
                    opt("marks", Marks.CODEC, Marks.NONE).forGetter(FaceDef::marks),
                    opt("colors", Colors.CODEC, Colors.NONE).forGetter(FaceDef::colors))
            .apply(i, FaceDef::new)));

    /** Version 1 had one switch for the whole face, one box for both eyes and a row for the lips. */
    public static JsonObject fromVersion1(JsonObject npc) {
        if (!npc.has("model") || !npc.get("model").isJsonObject()) return npc;
        JsonObject model = npc.getAsJsonObject("model");
        if (!model.has("face") || !model.get("face").isJsonObject()) return npc;
        JsonObject old = model.getAsJsonObject("face"), face = new JsonObject(), marks = new JsonObject();
        if (old.has("mouth")) face.add("mouth", old.get("mouth"));
        if (old.has("animate") && !old.get("animate").getAsBoolean())
            for (String part : new String[] {"eyes", "brows", "mouth"}) face.addProperty(part, false);
        if (old.has("eyes")
                && old.get("eyes").isJsonArray()
                && old.getAsJsonArray("eyes").size() == 4) {
            JsonArray eye = old.getAsJsonArray("eyes"), other = eye.deepCopy(), both = new JsonArray();
            other.set(
                    0,
                    new com.google.gson.JsonPrimitive(
                            8 - eye.get(0).getAsInt() - eye.get(2).getAsInt()));
            both.add(eye);
            both.add(other);
            marks.add("eyes", both);
        }
        if (old.has("lips")) {
            JsonArray lips = new JsonArray(), box = new JsonArray();
            for (int v : new int[] {3, old.get("lips").getAsInt(), 2, 1}) box.add(v);
            lips.add(box);
            marks.add("mouth", lips);
        }
        if (!marks.isEmpty()) face.add("marks", marks);
        model.add("face", face);
        return npc;
    }
}
