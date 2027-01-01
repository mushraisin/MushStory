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
import java.util.LinkedHashMap;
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
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;

/**
 * The characters of the player live in one house that is cut open (D257): each in a room of their own. One whose door is
 * shut is behind boards and chains, and whoever is hidden has no room at all. The picture goes from the whole house into a
 * room; there the shelves at the right hold what can be learned, and at the left are quests and talks.
 */
final class HouseStage extends BlockScene implements LitPaint.Place {
    private static final double FOV = 36;
    /** From the middle of one room to the next, across and up. */
    private static final int WIDE = 9, HIGH = 6;

    /** So many things stand on the shelves at once: three in a row. */
    static final int SHELF = 9;

    private static final Lamp COLD = far(0x5B80EA, 3.1), FAINT = far(0x9FB2D6, 1.05);

    private final Map<String, HouseRoom> all = new LinkedHashMap<>();
    private IsleLook roof, land;
    private int columns = 1, rows = 1;
    /** The room the picture is in, or -1; the side of it: 1 shelves, -1 quests and talks. */
    private int at = -1, side = 1, over = -1;

    private int page, thing = -1;
    private float[] lift = new float[SHELF];
    private Vec3 eye = Vec3.ZERO, aim = Vec3.ZERO;
    private boolean jump = true;

    HouseStage(PlayTools tools) {
        super(tools);
    }

    @Override
    protected String name() {
        return "house";
    }

    @Override
    protected Map<String, Vec3> handles() {
        return Map.of();
    }

    @Override
    protected Vec3 eye() {
        return eye;
    }

    @Override
    protected Vec3 aim() {
        return aim;
    }

    @Override
    protected double wide() {
        return FOV;
    }

    @Override
    protected BlockLand make() {
        return BlockLand.of("realms"); // nothing of its own: rooms, roof and land are put where they belong
    }

    // --- who lives there ---

    void open(JsonArray list, String first) {
        come();
        all.values().forEach(HouseRoom::gone);
        all.clear();
        at = over = -1;
        jump = true;
        news(list);
        List<HouseRoom> now = rooms();
        for (int i = 0; i < now.size(); i++) if (!first.isEmpty() && now.get(i).word("id").equals(first) && now.get(i).open()) go(i, 1);
        MceSounds.play("night_in", 1.05f, 0.45f);
    }

    /** Something is different now. */
    void news(JsonArray list) {
        Map<String, HouseRoom> was = new LinkedHashMap<>(all);
        int count = all.size();
        all.clear();
        for (JsonElement e : list) {
            HouseRoom r = new HouseRoom(e.getAsJsonObject()), old = was.remove(r.word("id"));
            if (old != null) {
                r.look = old.look;
                r.lives = old.lives;
                r.guest = old.guest;
                r.with = old.with;
                r.built = old.built;
                r.lit = old.lit;
                r.near = old.near;
            }
            all.put(r.word("id"), r);
        }
        was.values().forEach(HouseRoom::gone);
        place();
        if (count != all.size()) around();
        if (at >= all.size()) at = -1;
    }

    /** One or two floors; the first of them lives at the left of the lower one. */
    private void place() {
        int n = Math.max(1, all.size());
        rows = n <= 3 ? 1 : n <= 10 ? 2 : 3;
        columns = (n + rows - 1) / rows;
        int i = 0;
        for (HouseRoom r : all.values()) {
            r.x = i % columns;
            r.y = i / columns;
            i++;
        }
    }

    private void around() {
        if (roof != null) roof.close();
        if (land != null) land.close();
        roof = land = null;
    }

    @Override
    protected void gone() {
        all.values().forEach(HouseRoom::gone);
        around();
    }

    List<HouseRoom> rooms() {
        return new ArrayList<>(all.values());
    }

    HouseRoom room() {
        return at < 0 ? null : rooms().get(at);
    }

    int at() {
        return at;
    }

    int side() {
        return side;
    }

    /** Into a room, to another side of it, or back before the house with -1. */
    void go(int room, int to) {
        if (room != at) MceSounds.play(room < 0 ? SoundEvents.WOODEN_DOOR_CLOSE : SoundEvents.WOODEN_DOOR_OPEN, 1.1f, 0.5f);
        else if (to != side) MceSounds.play(SoundEvents.WOOL_STEP, 0.9f, 0.6f);
        at = room;
        side = to;
        page = 0;
        thing = -1;
    }

    void hover(int room, float x, float y) {
        if (room != over && room >= 0) MceSounds.play(SoundEvents.WOOD_STEP, 1.2f, 0.25f);
        over = room;
        mouse(x, y);
    }

    void page(int to) {
        if (page != to) lift = new float[SHELF];
        page = to;
    }

    int page() {
        return page;
    }

    /** The thing on the shelves that is pointed at, counted on this page. */
    void thing(int i) {
        if (i != thing && i >= 0) MceSounds.play(SoundEvents.AMETHYST_BLOCK_STEP, 1.3f, 0.4f);
        thing = i;
    }

    /** Who sits with the character now; "" is nobody. */
    void guest(String who) {
        HouseRoom r = room();
        if (r == null || who.equals(r.with)) return;
        if (r.guest != null) r.guest.gone();
        r.guest = who.isEmpty() ? null : HeroFigure.of(tools, who, "");
        r.with = who;
    }

    /** They have learned something. */
    void glad() {
        if (room() != null && room().lives != null) room().lives.does("mce:nod");
    }

    // --- places ---

    private Vec3 corner(HouseRoom r) {
        return new Vec3((r.x - (columns - 1) / 2.0) * WIDE, r.y * HIGH, 0);
    }

    /** Left, top, right, bottom of a room on the screen. */
    float[] box(int i) {
        Vec3 c = corner(rooms().get(i));
        float[] a = spot(c.add(-4.5, 4.5, 2.5)), b = spot(c.add(4.5, -1, 2.5));
        return new float[] {a[0], a[1], b[0], b[1]};
    }

    /** The middle of the bottom of a thing on the shelves. */
    private static Vec3 shelf(int i) {
        return new Vec3(1 + i % 3, 3 - i / 3, -0.55);
    }

    /** The same on the screen: its middle, its bottom, and how large a block is there. */
    float[] stands(int i) {
        Vec3 c = corner(room()).add(shelf(i));
        float[] a = spot(c), b = spot(c.add(1, 0, 0));
        return new float[] {a[0], a[1], b[0] - a[0]};
    }

    /** Where the head of the character is on the screen. */
    float[] head() {
        return spot(corner(room()).add(feet(room())).add(0, 2.1, 0));
    }

    private static Vec3 feet(HouseRoom r) {
        return new Vec3(0, 0, 1);
    }

    // --- time ---

    @Override
    protected void step(float dt) {
        HouseRoom in = room();
        // the whole house fits into the window, its name above it and the keys below
        double high = rows * HIGH + 7.5, broad = columns * WIDE + 5, half = Math.tan(Math.toRadians(FOV / 2));
        var w = Minecraft.getInstance().getWindow();
        double far = Math.max(high / (2 * half), broad / (2 * half * w.getWidth() / Math.max(1.0, w.getHeight())));
        Vec3 to = new Vec3(0, rows * HIGH / 2.0 + 0.4, 0), from = new Vec3(0, to.y + far * 0.07, far + 2.5);
        if (in != null) {
            Vec3 c = corner(in);
            to = c.add(1.25 * side, 1.6, -1);
            from = c.add(0.85 * side, 1.95, 7);
        }
        float k = jump ? 1 : 1 - (float) Math.exp(-dt * 4.2);
        eye = eye.lerp(from, k);
        aim = aim.lerp(to, k);
        jump = false;
        int i = 0;
        boolean built = false;
        for (HouseRoom r : all.values()) {
            String wants = r.open() ? r.word("room") : "shut";
            if (!built && !r.built.equals(wants) && seen() > 0) { // one in a frame
                boolean first = r.built.isEmpty();
                if (r.look != null) r.look.close();
                r.look = new IsleLook(BlockLand.of("room_" + wants).isle());
                r.built = wants;
                built = true;
                if (!first && r.open()) MceSounds.play(SoundEvents.CHAIN_BREAK, 0.8f, 0.9f);
                if (r.lives != null) r.lives.gone();
                r.lives = r.open() ? HeroFigure.of(tools, r.word("hero"), r.word("doing")) : null;
            }
            boolean bright = at < 0 ? r.open() : i == at;
            float goal = !r.open() || r.look == null ? 0 : bright ? (i == over && at < 0 ? 1.25f : 1) : 0.35f;
            r.lit += Mth.clamp(goal - r.lit, -dt * 1.8f, dt * 1.8f);
            r.near = Mth.clamp(r.near + (i == at ? dt * 2 : -dt * 2), 0, 1);
            body(r, dt);
            i++;
        }
        if (land == null && !built && seen() > 0) {
            int left = -columns * WIDE / 2 + (0), right = left + columns * WIDE - 1;
            land = new IsleLook(HouseYard.land(left, right));
            roof = new IsleLook(HouseYard.roof(left, right, left + WIDE * (all.size() - columns * (rows - 1))));
        }
        for (int n = 0; n < SHELF; n++) lift[n] = Mth.clamp(lift[n] + (n == thing ? dt * 5 : -dt * 4), 0, 1);
    }

    /** Whoever lives there looks at what is pointed at, at the guest, or at the player. */
    private void body(HouseRoom r, float dt) {
        if (r.lives == null) return;
        Vec3 home = middle.add(corner(r)), me = home.add(feet(r));
        float yaw = 0, look = Mth.sin((float) clock * 0.4f + r.x * 2) * 16, down = 4;
        if (r.near > 0.5f) {
            Vec3 to = side > 0 && thing >= 0 ? home.add(shelf(thing)) : r.guest != null ? home.add(1.55, 1.5, 0.9) : middle.add(eye);
            Vec3 way = to.subtract(me.add(0, 1.6, 0));
            look = Mth.clamp((float) Math.toDegrees(Math.atan2(-way.x, way.z)), -70, 70);
            down = Mth.clamp((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())), -25, 30);
            yaw = look * (r.guest != null ? 0.75f : 0.4f);
        }
        float k = Math.min(1, dt * 5);
        float yBody = r.lives.body.yBodyRot, yHead = r.lives.body.getYRot();
        r.lives.put(me, yBody + Mth.wrapDegrees(yaw - yBody) * k, yHead + Mth.wrapDegrees(look - yHead) * k, r.lives.body.getXRot() + (down - r.lives.body.getXRot()) * k);
        if (r.guest != null) r.guest.put(home.add(1.55, 0, 0.75), 62, 72, 2);
    }

    // --- the picture ---

    private void isles(RenderLevelStageEvent e, boolean clear) {
        Matrix4f see = see(e);
        for (HouseRoom r : all.values()) {
            Vec3 c = corner(r);
            if (r.look != null) r.look.draw(new Matrix4f(see).translate((float) c.x, (float) c.y, (float) c.z), e.getProjectionMatrix(), clear);
        }
        float half = columns % 2 == 0 ? -0.5f : 0;
        if (land != null) land.draw(new Matrix4f(see).translate(-half, 0, 0), e.getProjectionMatrix(), clear);
        if (roof != null) roof.draw(new Matrix4f(see).translate(-half, rows * HIGH - 1, 0), e.getProjectionMatrix(), clear);
    }

    @Override
    void render(RenderLevelStageEvent e) {
        if (on() && e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) isles(e, false);
        super.render(e);
        if (on() && e.getStage() == RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) isles(e, true);
    }

    @Override
    protected void things(PoseStack pose, MultiBufferSource to) {
        for (HouseRoom r : all.values()) {
            Vec3 c = corner(r);
            pose.pushPose();
            pose.translate(c.x, c.y, c.z);
            if (r.look != null) r.look.bodies(pose, to);
            if (r.open() && r.look != null) {
                List<JsonObject> steps = r.list("steps");
                int first = r == room() ? page * SHELF : 0;
                for (int i = 0; i < SHELF && first + i < steps.size(); i++) step(pose, to, steps.get(first + i), i, r == room());
            }
            pose.popPose();
        }
    }

    private void step(PoseStack pose, MultiBufferSource to, JsonObject s, int i, boolean here) {
        float up = here ? dev.mce.client.ui.Ui.settle(lift[i]) : 0;
        boolean has = s.get("has").getAsInt() > 0;
        Vec3 at = shelf(i);
        pose.pushPose();
        pose.translate(at.x, at.y + up * 0.06, at.z + up * 0.25);
        pose.mulPose(Axis.YP.rotationDegrees(14 - i % 3 * 9 + (float) (up * Math.sin(clock * 1.3) * 30)));
        float size = (has ? 1.25f : 1.05f) + 0.2f * up;
        pose.scale(size, size, size);
        pose.translate(0, 0.125, 0);
        var mc = Minecraft.getInstance();
        ItemStack thing = new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(s.get("item").getAsString())));
        mc.getItemRenderer().renderStatic(thing, ItemDisplayContext.GROUND, LightTexture.pack(IsleLook.DIM + (has ? 5 : 1), 0), OverlayTexture.NO_OVERLAY, pose, to, mc.level, 0);
        pose.popPose();
    }

    @Override
    protected void bodies(PoseStack pose, MultiBufferSource to, Vec3 from) {
        for (HouseRoom r : all.values()) {
            if (r.lives != null) r.lives.draw(from, pose, to, LightTexture.pack(IsleLook.DIM + 1, 0));
            if (r.guest != null && r.near > 0) r.guest.draw(from, pose, to, LightTexture.pack(IsleLook.DIM + 1, 0));
        }
    }

    // --- the light ---

    @Override
    protected void lamps(StoryLights lights, Vec3 o) {
        lights.faint("cold", o.add(-14, 18, 16).toVector3f(), COLD);
        lights.faint("faint", o.add(6, 8, 26).toVector3f(), FAINT);
        for (HouseRoom r : all.values()) {
            if (r.look == null || r.lit <= 0.02f) continue;
            Vec3 c = o.add(corner(r));
            StoryLights.Room walls = r.look.room(new Matrix4f().translation(c.toVector3f()));
            double alive = LitPaint.flame((float) (clock * 20 % 100_000) + r.x * 70 + r.y * 31);
            lights.add(r.word("id"), c.add(0, 3.05, 0.5).toVector3f(), new Lamp(r.color(), 2.5 * r.lit * alive, 8, Optional.empty(), 0.35, 0.25, true, 0.03), walls);
            // what the character is seen by, as from a second lamp before the room
            lights.add(r.word("id") + " front", c.add(-1.4 * side, 2.0, 3.4).toVector3f(), new Lamp(0xFFD8B4, (0.6 + 0.65 * r.near) * r.lit, 7, Optional.empty(), 0.35, 0, false, 0), walls);
            if (r.near > 0) lights.add(r.word("id") + " shelves", c.add(2.1, 3.3, 1.5).toVector3f(), new Lamp(0xFFE0BC, 0.9 * r.near * r.lit, 5, Optional.empty(), 0.35, 0, false, 0), walls);
            for (IsleLook.Glow g : r.look.glows) {
                Lamp l = g.lamp();
                lights.add(g, c.add(g.at()).toVector3f(), new Lamp(l.color(), l.power() * 0.28 * r.lit, 4, Optional.empty(), 0.35, 0.1, false, l.flicker()), walls);
            }
        }
        if (land == null) return;
        double half = columns % 2 == 0 ? 0.5 : 0;
        Vec3 over = o.add(half, rows * HIGH - 1, 0);
        for (IsleLook.Glow g : roof.glows) // the terrace
            if (g.at().y < -1) lights.add(g, over.add(g.at()).toVector3f(), new Lamp(g.lamp().color(), 1.7, 7, Optional.empty(), 0.35, 0.1, false, 0.04), roof.room(new Matrix4f().translation(over.toVector3f())));
        for (IsleLook.Glow g : land.glows)
            lights.add(g, o.add(g.at()).add(half, 0, 0).toVector3f(), new Lamp(g.lamp().color(), 1.3, 7, Optional.empty(), 0.35, 0.1, false, 0.04), land.room(new Matrix4f().translation(o.add(half, 0, 0).toVector3f())));
    }

    @Override
    public void light(float x, float y, float power, float[] out) {
        out[0] = Math.min(1, 0.74f * power);
        out[1] = Math.min(1, 0.72f * power);
        out[2] = Math.min(1, 0.74f * power);
    }
}
