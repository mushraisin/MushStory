package dev.mce.client.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.client.MceSounds;
import dev.mce.client.light.StoryLights;
import dev.mce.data.model.Lamp;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** A bench under a lantern: a find lies on it under earth, the player has a brush, and what is noticed gets a tag on a thread (D273). */
final class UnearthStage extends BlockScene {
    /** How large the find is, in blocks, and where the tags lie beside it. */
    private static final double SIZE = 16 * UnearthCover.DOT, ASIDE = 1.5;

    /** Something to notice. */
    static final class Tag {
        double x, y;
        String words;
        boolean found;
        /** 0 to 1: it is there. */
        float out;
    }

    final UnearthCover cover = new UnearthCover();
    final List<Tag> tags = new ArrayList<>();
    /** The one its author has hold of, or -1. */
    int picked = -1;

    private BlockLand land;
    private ItemStack item = ItemStack.EMPTY;
    /** On the bench, from the middle of the find. */
    private Vec3 hand = Vec3.ZERO;

    private double wayX, wayZ, stroke;
    private boolean brushes;
    private long heard;
    private float lift;
    boolean taken;

    UnearthStage(PlayTools tools) {
        super(tools);
    }

    @Override
    protected String name() {
        return "unearth";
    }

    private BlockLand land() {
        if (land == null) land = BlockLand.of("unearth");
        return land;
    }

    private Vec3 at(String field) {
        double[] a = land().numbers(field);
        return new Vec3(a[0], a[1], a[2]);
    }

    @Override
    protected Vec3 eye() {
        return at("eye");
    }

    @Override
    protected Vec3 aim() {
        return at("aim");
    }

    @Override
    protected double wide() {
        return land().number("wide", 50);
    }

    @Override
    protected BlockLand make() {
        land = null;
        return land();
    }

    @Override
    protected Map<String, Vec3> handles() {
        return Map.of("find", bench());
    }

    private Vec3 bench() {
        return new Vec3(0, land().number("table", 1) + 0.004, 0.1).add(moved("find"));
    }

    void open(JsonObject o) {
        if (!stays()) come();
        item = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(o.get("item").getAsString())));
        cover.lay(IsleLook.state(o.has("cover") ? o.get("cover").getAsString() : "minecraft:dirt"));
        List<Tag> was = new ArrayList<>(tags);
        tags.clear();
        JsonArray all = o.has("tags") ? o.getAsJsonArray("tags") : new JsonArray();
        for (JsonElement e : all) {
            JsonObject t = e.getAsJsonObject();
            Tag now = new Tag();
            now.x = t.getAsJsonArray("at").get(0).getAsDouble();
            now.y = t.getAsJsonArray("at").get(1).getAsDouble();
            now.words = t.has("text") ? tools.text().apply(t.get("text").getAsString()) : "";
            if (o.has("show")) { // while it is made its tags do not come anew each time
                now.found = o.get("clean").getAsBoolean();
                now.out = tags.size() < was.size() && now.found ? was.get(tags.size()).out : 0;
            }
            tags.add(now);
        }
        taken = false;
        lift = 0;
        brushes = false;
    }

    @Override
    protected void gone() {}

    ItemStack item() {
        return item;
    }

    // --- the brush ---

    /** Where the mouse, 0 to 1 from the left and from the top, is over the bench. */
    void point(double x, double y) {
        mouse((float) (x * 2 - 1), (float) (y * 2 - 1));
        Vec3 way = tools.screen().ray(x, y), eye = tools.screen().eye();
        if (!on() || way.y > -0.05) return;
        Vec3 b = bench();
        double t = (middle.y + b.y + 0.08 - eye.y) / way.y;
        Vec3 now = eye.add(way.scale(t)).subtract(middle).subtract(b);
        double dx = now.x - hand.x, dz = now.z - hand.z, far = Math.hypot(dx, dz);
        if (brushes && far > 0.004 && far < 3) {
            wayX = dx / far;
            wayZ = dz / far;
            stroke += far;
            boolean off = false;
            int steps = (int) Math.ceil(far / 0.08);
            for (int i = 1; i <= steps; i++) off |= cover.brush(hand.x + dx * i / steps, hand.z + dz * i / steps, wayX, wayZ, far / steps);
            long ms = net.minecraft.Util.getMillis();
            if (ms - heard > 210) {
                heard = ms;
                MceSounds.play(off ? SoundEvents.BRUSH_GRAVEL : SoundEvents.BRUSH_GENERIC, 0.9f + (float) Math.random() * 0.25f, off ? 0.7f : 0.3f);
            }
        }
        hand = now;
    }

    void brush(boolean on) {
        brushes = on;
    }

    /** What has come to light since the last look, or -1. */
    int finds() {
        for (int i = 0; i < tags.size(); i++) {
            Tag t = tags.get(i);
            if (t.found || !cover.seen(t.x, t.y)) continue;
            t.found = true;
            MceSounds.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.1f, 0.8f);
            MceSounds.play(SoundEvents.BOOK_PAGE_TURN, 1.3f, 0.5f);
            return i;
        }
        return -1;
    }

    /** @return whether that was the last of the earth */
    boolean cleaned() {
        if (!cover.clean() || cover.left() == 0) return false;
        cover.blow();
        MceSounds.play(SoundEvents.BRUSH_SAND_COMPLETED, 1, 0.9f);
        return true;
    }

    @Override
    protected void step(float dt) {
        cover.step(dt);
        for (Tag t : tags) t.out = Mth.clamp(t.out + (t.found ? dt * 2.2f : -dt * 4), 0, 1);
        lift = Mth.clamp(lift + (taken ? dt * 0.75f : -dt * 3), 0, 1);
    }

    boolean away() {
        return lift >= 1;
    }

    // --- where things are ---

    /** A place of the find, from the middle of the scene. */
    private Vec3 spot(Tag t) {
        return bench().add((t.x - 0.5) * SIZE, 0.11, (t.y - 0.5) * SIZE);
    }

    /** Where the ring of its tag lies: at the nearer side, in order from above. */
    private Vec3 ring(Tag t) {
        boolean left = left(t);
        List<Tag> same = tags.stream().filter(o -> left(o) == left).sorted(java.util.Comparator.comparingDouble(o -> o.y)).toList();
        int i = same.indexOf(t);
        double z = (i - (same.size() - 1) / 2.0) * Math.min(0.85, 2.0 / Math.max(1, same.size() - 1 + 0.001));
        return bench().add(left ? -ASIDE : ASIDE, 0.03, z);
    }

    boolean left(Tag t) {
        long before = tags.stream().filter(o -> o != t && o.x < t.x).count();
        return before < (tags.size() + 1) / 2 && (t.x < 0.5 || tags.size() > 1) && !(tags.size() > 1 && before == 0 && tags.stream().allMatch(o -> o == t || o.x == t.x) && tags.indexOf(t) > 0);
    }

    /** On the screen. */
    float[] tagAt(Tag t) {
        return spot(ring(t));
    }

    // --- the picture ---

    private static final int DIM = LightTexture.pack(IsleLook.DIM + 1, 0);

    @Override
    protected void things(PoseStack pose, MultiBufferSource to) {
        Vec3 b = bench();
        var items = Minecraft.getInstance().getItemRenderer();
        boolean thick = items.getModel(item, null, null, 0).isGui3d();
        float up = Math.min(1, lift * 1.8f);
        up = up * up * (3 - 2 * up);
        pose.pushPose();
        pose.translate(b.x, b.y + 0.05 + up * 0.8, b.z + up * 0.7);
        pose.mulPose(Axis.XP.rotationDegrees(-90 + up * 50));
        pose.mulPose(Axis.ZP.rotationDegrees(up * 8));
        pose.scale((float) SIZE, (float) SIZE, thick ? 0.12f : (float) SIZE);
        items.renderStatic(item, ItemDisplayContext.NONE, LightTexture.pack(IsleLook.DIM + 1 + Math.round(up * 6), 0), OverlayTexture.NO_OVERLAY, pose, to, Minecraft.getInstance().level, 0);
        pose.popPose();
        pose.pushPose();
        pose.translate(b.x, b.y, b.z);
        cover.draw(pose, to, DIM);
        pose.popPose();
        for (int i = 0; i < tags.size(); i++) {
            Tag t = tags.get(i);
            if (t.out <= 0 || up > 0.2) continue;
            Vec3 from = spot(t), end = ring(t).add(left(t) ? -0.06 : 0.06, 0.02, 0), now = from.lerp(end, t.out * (2 - t.out));
            int color = i == picked ? 0xFFFFD966 : 0xFFC8553A;
            var wool = BoardArt.of(to, BoardArt.WOOL);
            Vec3 last = from;
            for (int k = 1; k <= 8; k++) { // it lies loose
                double p = k / 8.0;
                Vec3 next = from.lerp(now, p).add(0, 0.14 * Math.sin(Math.PI * p), 0.07 * Math.sin(p * 6.28) * (i % 2 == 0 ? 1 : -1));
                BoardArt.rope(pose, wool, last, next, 0.014f, DIM, color);
                last = next;
            }
            pose.pushPose(); // a pin in the find
            pose.translate(from.x, from.y - 0.05, from.z);
            new dev.mce.client.ui.Cuboids(to.getBuffer(dev.mce.client.ui.Cuboids.world()), scaled(pose)).light(DIM).box("gold_block", -0.5f, 0, -0.5f, 1, 1.4f, 1);
            pose.popPose();
        }
        if (on() && Minecraft.getInstance().screen instanceof UnearthScreen && !taken && cover.left() > 0) brush(pose, to, items, b);
    }

    private static PoseStack scaled(PoseStack pose) {
        pose.scale(0.06f, 0.06f, 0.06f);
        return pose;
    }

    private void brush(PoseStack pose, MultiBufferSource to, net.minecraft.client.renderer.entity.ItemRenderer items, Vec3 b) {
        double rub = brushes ? Math.sin(stroke * 16) * 14 : 0;
        pose.pushPose();
        pose.translate(b.x + hand.x, b.y + cover.top(hand.x, hand.z) + (brushes ? 0.03 : 0.16), b.z + hand.z);
        pose.mulPose(Axis.YP.rotationDegrees((float) (-35 + rub)));
        pose.mulPose(Axis.ZP.rotationDegrees(14)); // the handle is up, in the hand
        pose.scale(1.05f, 1.05f, 1.05f);
        pose.mulPose(Axis.ZP.rotationDegrees(180)); // its hair is at the upper right of the picture
        pose.translate(-0.34, -0.22, 0);
        items.renderStatic(new ItemStack(Items.BRUSH), ItemDisplayContext.NONE, DIM, OverlayTexture.NO_OVERLAY, pose, to, Minecraft.getInstance().level, 0);
        pose.popPose();
    }

    // --- the light ---

    @Override
    protected void lamps(StoryLights lights, Vec3 o) {
        lights.faint("cold", o.add(5, 6, 5).toVector3f(), far(0x6F8FE8, 1.3));
        lights.faint("warm", o.add(-2, 5, 5).toVector3f(), far(0xFFD2A0, 0.8));
        var room = room(o);
        double alive = LitPaint.flame((float) (clock * 20 % 100_000));
        int color = land().color("color", 0xFFBF7A);
        for (IsleLook.Glow g : isle.glows) lights.add(g, o.add(g.at()).add(0.15, 0.55, 0.35).toVector3f(), new Lamp(color, land().number("power", 3) * alive, 9, Optional.empty(), 0.35, 0.05, true, 0.1), room);
    }

    /** For self-tests. */
    String describe() {
        return on() ? "\nunearth left " + Math.round(cover.left() * 100) + "% tags " + tags.stream().filter(t -> t.found).count() : "";
    }
}
