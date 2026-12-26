package dev.mce.editor;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.Uses;
import dev.mce.runtime.timeline.AnchorFrame;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Where something of a story is, as the author would say it: which block and how far, not numbers (D142). */
final class Spots {
    /**
     * @param area in the world; null when it is not known in this world or is in another dimension
     * @param block what stands there, null when this is a place and not a block
     * @param radius of a round place, else 0
     * @param name what it is, without how far
     * @param ok false: the author has something to do here
     */
    record Spot(AABB area, BlockPos block, double radius, String name, boolean ok) {
        boolean seen() {
            return area != null;
        }

        Vec3 middle() {
            return area.getCenter();
        }

        /** "Lectern, 14 blocks from here". */
        String words() {
            return seen() ? name + ", " + far(middle()) : name;
        }
    }

    private final EditorSession session;
    private final DocTree tree;

    Spots(EditorSession session, DocTree tree) {
        this.session = session;
        this.tree = tree;
    }

    /** The place this line is about, if it is about one. */
    Optional<Spot> of(DocTree.Row r) {
        if (zone(r)) return Optional.of(zone(r.parent().getAsJsonObject()));
        if (tree.kind.equals("scene") || Minecraft.getInstance().level == null || r.key() == null)
            return Optional.empty(); // a scene has its own picture
        if (r.key().equals(Offers.STANDS)) return Optional.of(stands());
        if (Suggest.source(tree, r).equals("anchor") && r.value().isJsonPrimitive())
            return Optional.of(anchor(r.value().getAsString()));
        if (!r.key().matches("pos|center") || !DocTree.numbers(r.value())) return Optional.empty();
        return HerePlaces.anchor(tree, r)
                .flatMap(a -> session.known.place(a, Minecraft.getInstance().level))
                .map(f -> point(f.toWorld(vec(r.value().getAsJsonArray()))));
    }

    /** Where the character is in this world, the nearest of them if there are several. */
    private Spot stands() {
        var all = session.known.stands(tree.id, false);
        if (all.isEmpty()) {
            boolean other = !session.known.stands(tree.id, true).isEmpty();
            return new Spot(null, null, 0, I18n.get("mce.editor." + (other ? "spot.elsewhere" : "stands.none")), other);
        }
        Vec3 at = all.get(0);
        BlockPos b = BlockPos.containing(at.x, at.y - 0.1, at.z);
        String name = name(b);
        if (all.size() > 1) name = I18n.get("mce.editor.stands.more", name, all.size() - 1);
        AABB body = new AABB(at.x - 0.35, at.y, at.z - 0.35, at.x + 0.35, at.y + 1.9, at.z + 0.35);
        return new Spot(body, null, 0, name, true);
    }

    /** Where an event happens, or where the rules of a place hold. */
    private static boolean zone(DocTree.Row r) {
        return "shape".equals(r.key())
                && r.value().isJsonObject()
                && r.parent() instanceof JsonObject
                && Minecraft.getInstance().level != null;
    }

    /** The event is about a block, not about somebody who comes there. */
    static boolean block(JsonObject event) {
        return event.has("when") && event.get("when").getAsString().matches("use|look");
    }

    private static V3 vec(JsonArray a) {
        return new V3(a.get(0).getAsDouble(), a.get(1).getAsDouble(), a.get(2).getAsDouble());
    }

    private Spot anchor(String name) {
        Spot no = missing(name);
        if (no != null) return no;
        AnchorFrame f = session.known.place(name, Minecraft.getInstance().level).orElseThrow();
        Vec3 at = new Vec3(f.x(), f.y(), f.z());
        AABB area = new AABB(at.x - 0.5, at.y, at.z - 0.5, at.x + 0.5, at.y + 1.8, at.z + 0.5);
        return new Spot(area, null, 0, name.equals(PlaceBox.own(tree)) ? tree.name() : DocWords.plain(name), true);
    }

    /** It is not in this world, or not in this dimension; null when it is here. */
    private Spot missing(String name) {
        if (session.known.place(name, Minecraft.getInstance().level).isPresent()) return null;
        boolean known = session.known.has("anchor", name);
        String label = session.known.stages().stream().anyMatch(o -> o.get("id").getAsString().equals(name))
                ? session.known.called("anchor", name) // a location: it is meant to be somewhere else
                : I18n.get(known ? "mce.editor.spot.elsewhere" : "mce.editor.spot.none");
        return new Spot(null, null, 0, label, false);
    }

    private Spot point(V3 at) {
        var level = Minecraft.getInstance().level;
        BlockPos b = Uses.block(level, new Vec3(at.x(), at.y(), at.z()));
        if (level.isLoaded(b) && level.getBlockState(b).isAir()) {
            if (level.getBlockState(b.below()).isAir())
                return new Spot(new AABB(b), null, 0, I18n.get("mce.editor.spot.air"), true);
            b = b.below(); // whoever stands there stands on it
        }
        return new Spot(whole(b), b, 0, name(b), true);
    }

    private Spot zone(JsonObject of) {
        JsonObject o = of.getAsJsonObject("shape");
        String name = Suggest.text(of, "anchor");
        Spot no = missing(name);
        if (no != null)
            return new Spot(null, null, 0, I18n.get("mce.editor.spot." + (block(of) ? "pick_block" : "pick_place")), false);
        AnchorFrame f = session.known.place(name, Minecraft.getInstance().level).orElseThrow();
        AABB area = area(f, o);
        Vec3 middle = area.getCenter();
        double large = Math.max(area.getXsize(), Math.max(area.getYsize(), area.getZsize()));
        if (block(of) && large < 2.6) {
            BlockPos b = BlockPos.containing(middle);
            if (Math.min(area.getXsize(), area.getZsize()) > 1.6 || !solid(b)) b = nearest(area, b);
            boolean empty = !solid(b);
            return new Spot(
                    empty ? area : whole(b), empty ? null : b, 0, empty ? I18n.get("mce.editor.spot.empty") : name(b), !empty);
        }
        if (o.has("sphere")) {
            double r = o.getAsJsonObject("sphere").get("radius").getAsDouble();
            return new Spot(area, null, r, I18n.get("mce.editor.spot.around", FormValues.number(r)), true);
        }
        String size = I18n.get(
                "mce.editor.spot.box",
                Math.round(area.getXsize()),
                Math.round(area.getYsize()),
                Math.round(area.getZsize()));
        return new Spot(area, null, 0, size, true);
    }

    private static boolean solid(BlockPos b) {
        var level = Minecraft.getInstance().level;
        return !level.isLoaded(b) || !level.getBlockState(b).isAir();
    }

    /** Of a small zone around several blocks: the one that is not air and nearest to its middle. */
    private static BlockPos nearest(AABB area, BlockPos middle) {
        return BlockPos.betweenClosedStream(area.deflate(0.05))
                .filter(Spots::solid)
                .map(BlockPos::immutable)
                .min(java.util.Comparator.comparingDouble(b -> b.distSqr(middle)))
                .orElse(middle);
    }

    /** The zone in the world; a turned one gets the box around it. */
    static AABB area(AnchorFrame f, JsonObject shape) {
        if (shape.has("sphere")) {
            JsonObject s = shape.getAsJsonObject("sphere");
            V3 c = f.toWorld(vec(s.getAsJsonArray("center")));
            double r = s.get("radius").getAsDouble();
            return new AABB(c.x() - r, c.y() - r, c.z() - r, c.x() + r, c.y() + r, c.z() + r);
        }
        JsonObject b = shape.getAsJsonObject("box");
        V3 one = f.toWorld(vec(b.getAsJsonArray("min"))), two = f.toWorld(vec(b.getAsJsonArray("max")));
        return new AABB(one.x(), one.y(), one.z(), two.x(), two.y(), two.z());
    }

    /** Both halves of a door, a bed or a double chest: whoever clicks one means the whole. */
    static AABB whole(BlockPos b) {
        BlockState s = Minecraft.getInstance().level.getBlockState(b);
        AABB one = new AABB(b);
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            boolean low = s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
            return one.minmax(new AABB(low ? b.above() : b.below()));
        }
        if (s.getBlock() instanceof BedBlock) return one.minmax(new AABB(b.relative(BedBlock.getConnectedDirection(s))));
        if (s.getBlock() instanceof ChestBlock && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE)
            return one.minmax(new AABB(b.relative(ChestBlock.getConnectedDirection(s))));
        return one;
    }

    /** The block as an item, to be seen beside its name; empty for those that cannot be held. */
    static ItemStack thing(BlockPos b) {
        return new ItemStack(Minecraft.getInstance().level.getBlockState(b).getBlock());
    }

    static String name(BlockPos b) {
        var level = Minecraft.getInstance().level;
        if (!level.isLoaded(b)) return I18n.get("mce.editor.spot.far_block");
        return level.getBlockState(b).getBlock().getName().getString();
    }

    /** "14 blocks from here", with the right word for the number. */
    static String far(Vec3 at) {
        int n = (int) Math.round(Minecraft.getInstance().player.position().distanceTo(at));
        if (n < 2) return I18n.get("mce.editor.spot.here");
        boolean teen = n % 100 > 10 && n % 100 < 15;
        String form = n % 10 == 1 && !teen ? "one" : n % 10 > 1 && n % 10 < 5 && !teen ? "few" : "many";
        return I18n.get("mce.editor.spot.far." + form, n);
    }
}
