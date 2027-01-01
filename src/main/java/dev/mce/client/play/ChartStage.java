package dev.mce.client.play;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexSorting;
import com.mojang.math.Axis;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

/** The table with the map: where the eye is, what stands on the land and the light (D106). */
public final class ChartStage {
    private static final float VIEW = 38 * Mth.DEG_TO_RAD, NEAR = 4, FAR = 1600;

    /** Where the eye looks, how far it is, and how it is turned, in degrees. */
    public Vec3 focus;

    public float away, turn = 0, tilt = 52;
    /** How much of the window is taken from the right, 0 to 1. */
    float aside;

    public ChartLand land;
    /** What lies on the table; null when there is none. */
    private ChartProps props;

    private ResourceLocation heights;
    private float tall;
    private final String look;
    private VertexBuffer mesh;
    private Matrix4f view = new Matrix4f(), lens = new Matrix4f();
    private int width = 1, height = 1;
    public float rise;

    /** The piece of the player; null for an author, who only looks. */
    private final HeroFigure me;

    Vec3 mothAt;
    private double dodge;
    private boolean right = true;

    ChartStage(PlayTools tools, String look) {
        this.look = look;
        Optional<ResourceLocation> none = Optional.empty();
        me = new HeroFigure(tools, new HeroCard(0, dev.mce.data.model.Hero.ME, "", "", none, none, none, null), false);
    }

    public ChartStage(String look) {
        this.look = look;
        me = null;
    }

    /** New land; {@code lamps} stand on it. */
    public void show(ChartLand land, List<Vec3> lamps, Vec3 from) {
        if (look.equals("mist")) {
            show(land, ChartMist.make(land, lamps, from));
            return;
        }
        this.land = land;
        if (mesh != null) mesh.close();
        props = new ChartProps(land.cells, look);
        mesh = ChartMesh.of(land, look, lamps, from);
    }

    void show(ChartLand land, ChartMist.Made made) {
        this.land = land;
        if (mesh != null) mesh.close();
        mesh = made.upload();
        heights = made.picture();
        tall = made.tall();
    }

    public void gone() {
        if (mesh != null) mesh.close();
        mesh = null;
        if (me != null) me.gone();
    }

    /** How big things on the map are beside its cells. */
    public float scale() {
        return land.cells / 128f * Mth.clamp(away / (land.cells * 0.9f), 0.45f, 1.1f);
    }

    // --- the eye ---

    public void aim(int width, int height) {
        this.width = width;
        this.height = height;
        lens = new Matrix4f().translation(-aside, 0, 0).perspective(VIEW, width / (float) height, NEAR, FAR);
        view = new Matrix4f()
                .translation(0, 0, -away)
                .rotateX(tilt * Mth.DEG_TO_RAD)
                .rotateY(turn * Mth.DEG_TO_RAD)
                .translate((float) -focus.x, (float) -focus.y, (float) -focus.z);
    }

    /** Where a point of the map is in the window: x, y and how far it is. */
    public Vec3 seen(Vec3 at) {
        Vector4f v = new Vector4f((float) at.x, (float) at.y, (float) at.z, 1);
        lens.transform(view.transform(v));
        return new Vec3((v.x / v.w + 1) / 2 * width, (1 - v.y / v.w) / 2 * height, v.w);
    }

    /** The point of the land under the mouse, or of the floor when it is beside. */
    public Vec3 under(double mx, double my) {
        float x = (float) (mx / width * 2 - 1), y = (float) (1 - my / height * 2);
        Matrix4f back = new Matrix4f(lens).mul(view).invert();
        Vector4f a = back.transform(new Vector4f(x, y, -1, 1)), b = back.transform(new Vector4f(x, y, 1, 1));
        Vec3 from = new Vec3(a.x / a.w, a.y / a.w, a.z / a.w), to = new Vec3(b.x / b.w, b.y / b.w, b.z / b.w);
        Vec3 way = to.subtract(from).normalize();
        double floor = way.y < -0.01 ? -from.y / way.y : FAR;
        for (double d = Math.max(0, floor - 140); d < floor; d += 0.4) {
            Vec3 at = from.add(way.scale(d));
            if (at.y <= land.top(Mth.floor(at.x), Mth.floor(at.z))) return at;
        }
        return from.add(way.scale(floor));
    }

    /** On the land at these two numbers. */
    public Vec3 ground(double x, double z) {
        return new Vec3(x, land.at(Mth.floor(x), Mth.floor(z)), z);
    }

    public void turned(double dx, double dy) {
        turn = Mth.wrapDegrees(turn + (float) dx * 0.5f);
        tilt = Mth.clamp(tilt + (float) dy * 0.4f, 24, 88);
    }

    /** So far away the eye may be. */
    double zoom(double far) {
        return Mth.clamp(far, land.cells * 0.22, land.cells * 1.9);
    }

    /** Where the eye is itself. */
    Vec3 eye() {
        Vector4f v = new Matrix4f(view).invert().transform(new Vector4f(0, 0, 0, 1));
        return new Vec3(v.x, v.y, v.z);
    }

    /** From the eye through this point of the window; one long. */
    Vec3 way(double mx, double my) {
        float x = (float) (mx / width * 2 - 1), y = (float) (1 - my / height * 2);
        Vector4f v = new Matrix4f(lens).invert().transform(new Vector4f(x, y, 1, 1));
        Vector3f w = new Vector3f(v.x / v.w, v.y / v.w, v.z / v.w).normalize();
        new Matrix4f(view).invert().transformDirection(w);
        return new Vec3(w.x, w.y, w.z);
    }

    // --- the picture ---

    /** Something that stands on the map; what stands higher is lifted by {@code up}. */
    public record Piece(Vec3 at, ItemStack what, float size, float up, float turn) {}

    public static ItemStack item(String icon) {
        ItemStack s = icon.isEmpty()
                ? ItemStack.EMPTY
                : new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.parse(icon)));
        return s.isEmpty() ? new ItemStack(Items.LANTERN) : s;
    }

    /**
     * @param me where the player stands
     * @param dashes a way over the land
     * @param time of the day, in ticks
     */
    public void draw(GuiGraphics g, List<Piece> pieces, Vec3 me, float facing, List<Vec3> dashes, double time) {
        g.flush();
        ShaderInstance shader = Minecraft.getInstance().gameRenderer.getShader(props == null ? "mce:land" : "mce:map");
        RenderSystem.backupProjectionMatrix();
        RenderSystem.setProjectionMatrix(lens, VertexSorting.DISTANCE_TO_ORIGIN);
        var stack = RenderSystem.getModelViewStack();
        stack.pushMatrix();
        stack.identity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.clear(256, Minecraft.ON_OSX);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        if (shader != null && mesh != null) land(shader, time);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        PoseStack pose = new PoseStack();
        pose.mulPose(view);
        light();
        MultiBufferSource.BufferSource to =
                Minecraft.getInstance().renderBuffers().bufferSource();
        if (props != null) props.draw(pose, to);
        for (Piece p : pieces) piece(p, pose, to);
        for (Vec3 d : dashes) dash(d, pose, to);
        if (me != null) body(me, facing, pose, to);
        to.endBatch();
        stack.popMatrix();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.restoreProjectionMatrix();
        RenderSystem.clear(256, Minecraft.ON_OSX);
        Lighting.setupFor3DItems();
        if (props != null) props.flames(g, this, Mth.clamp(rise / 40, 0, 1));
    }

    boolean table() {
        return props != null;
    }

    int height() {
        return height;
    }

    /** Things are lit from the upper left, wherever the eye is. */
    private void light() {
        Vector3f a = view.transformDirection(new Vector3f(-0.5f, 0.9f, 0.4f)),
                b = view.transformDirection(new Vector3f(0.6f, 0.7f, 0.6f));
        RenderSystem.setShaderLights(a.normalize(), b.normalize());
    }

    private void land(ShaderInstance s, double time) {
        double day = Math.sin(time / 24000 * 2 * Math.PI), up = Mth.clamp(day * 2.2 + 0.25, 0, 1);
        double low = Mth.clamp(1 - Math.abs(day) * 3, 0, 1); // morning and evening are red
        double turn = time / 24000 * 2 * Math.PI;
        Vector3f sun = new Vector3f((float) Math.cos(turn) * 0.8f, 0.75f, 0.45f).normalize();
        set(s, "Sun", sun.x, sun.y, sun.z);
        set(s, "Day", 0.08 + up * (0.72 + 0.1 * low), 0.1 + up * (0.66 - 0.14 * low), 0.16 + up * (0.5 - 0.22 * low));
        set(s, "Air", 0.24 + up * 0.14, 0.28 + up * 0.13, 0.44 + up * 0.04);
        set(s, "Middle", land.cells / 2.0, 0, land.cells / 2.0);
        Vec3 m = mothAt == null ? focus : mothAt;
        set(s, "Moth", m.x, m.y + 1, m.z);
        if (props != null) {
            Vec3 a = props.candle(0), b = props.candle(1);
            set(s, "Candle", a.x, a.y, a.z);
            set(s, "Other", b.x, b.y, b.z);
        } else {
            mist(s, turn, up, low);
        }
        s.safeGetUniform("Shine").set((float) (1.15 - 0.5 * up));
        s.safeGetUniform("Rise").set(rise);
        s.safeGetUniform("Clock").set((float) (HeroFigure.ticks() / 20 % 3600));
        RenderSystem.setShaderTexture(0, InventoryMenu.BLOCK_ATLAS);
        mesh.bind();
        mesh.drawWithShader(view, lens, s);
        VertexBuffer.unbind();
    }

    /** The sun stands low, so that all throws a shadow; at night it is the moon. */
    private void mist(ShaderInstance s, double turn, double up, double low) {
        boolean night = up < 0.2;
        Vector3f sun = new Vector3f((float) Math.cos(night ? turn + Math.PI : turn) * 0.6f - 0.25f, 0.8f, -0.45f);
        sun.normalize();
        set(s, "Sun", sun.x, sun.y, sun.z);
        if (night) set(s, "Day", 0.2, 0.27, 0.52);
        else set(s, "Day", up * (0.92 + 0.12 * low), up * (0.84 - 0.2 * low), up * (0.74 - 0.32 * low));
        set(s, "Air", 0.2 + up * 0.18, 0.25 + up * 0.22, 0.4 + up * 0.17);
        set(s, "Eye", focus.x, focus.y, focus.z);
        s.safeGetUniform("Cells").set((float) land.cells);
        s.safeGetUniform("Tall").set(tall);
        s.safeGetUniform("Shift")
                .set((float) Math.floorMod(land.x0 / land.step, 4096), (float) Math.floorMod(land.z0 / land.step, 4096));
        RenderSystem.setShaderTexture(1, heights);
    }

    private static void set(ShaderInstance s, String name, double x, double y, double z) {
        s.safeGetUniform(name).set((float) x, (float) y, (float) z);
    }

    private void piece(Piece p, PoseStack pose, MultiBufferSource to) {
        Minecraft mc = Minecraft.getInstance();
        boolean block = p.what.getItem() instanceof BlockItem
                && mc.getItemRenderer().getModel(p.what, mc.level, null, 0).isGui3d();
        float k = p.size * scale();
        pose.pushPose();
        pose.translate(p.at.x, p.at.y + p.up, p.at.z);
        pose.mulPose(Axis.YP.rotationDegrees(p.turn));
        pose.scale(k, k, k);
        boolean lantern = p.what.is(Items.LANTERN) || p.what.is(Items.SOUL_LANTERN);
        if (lantern) { // the item is flat, the block is not
            var state = ((BlockItem) p.what.getItem()).getBlock().defaultBlockState();
            pose.scale(1.5f, 1.5f, 1.5f);
            pose.translate(-0.5, 0, -0.5);
            mc.getBlockRenderer()
                    .renderSingleBlock(state, pose, to, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
        } else {
            if (!block) { // a flat one looks at the player
                pose.mulPose(Axis.YP.rotationDegrees(180 - turn - p.turn));
                pose.mulPose(Axis.XP.rotationDegrees((90 - tilt) * 0.2f + 12));
                pose.scale(1.25f, 1.25f, 1.25f);
            }
            if (block) pose.scale(0.72f, 0.72f, 0.72f);
            pose.translate(0, block ? 0.5 : 0.45, 0);
            var how = block ? ItemDisplayContext.NONE : ItemDisplayContext.FIXED;
            mc.getItemRenderer()
                    .renderStatic(
                            p.what, how, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, pose, to, mc.level, 0);
        }
        pose.popPose();
    }

    private void dash(Vec3 at, PoseStack pose, MultiBufferSource to) {
        float k = 0.85f * scale();
        var box = net.minecraft.world.phys.AABB.ofSize(at.add(0, 0.25 * k, 0), k, k * 0.5, k);
        net.minecraft.client.renderer.LevelRenderer.addChainedFilledBoxVertices(
                pose,
                to.getBuffer(net.minecraft.client.renderer.RenderType.debugFilledBox()),
                box.minX,
                box.minY,
                box.minZ,
                box.maxX,
                box.maxY,
                box.maxZ,
                0.62f,
                0.86f,
                1f,
                1f);
        ((MultiBufferSource.BufferSource) to).endBatch(net.minecraft.client.renderer.RenderType.debugFilledBox());
    }

    /** The player as a piece of a game, on a small stone. */
    private void body(Vec3 at, float facing, PoseStack pose, MultiBufferSource to) {
        float k = 4.4f * scale();
        piece(
                new Piece(at, new ItemStack(Items.POLISHED_ANDESITE_SLAB), 4.4f, -k * 0.25f + 0.25f * k * 0, 0),
                pose,
                to);
        me.put(Vec3.ZERO, facing, facing, 0);
        pose.pushPose();
        pose.translate(at.x, at.y + k * 0.25, at.z);
        pose.scale(k, k, k);
        var all = Minecraft.getInstance().getEntityRenderDispatcher();
        all.setRenderShadow(false);
        me.draw(Vec3.ZERO, pose, to, LightTexture.FULL_BRIGHT);
        all.setRenderShadow(true);
        pose.popPose();
    }

    /** It is too small for its model here, so it is a picture; seen from the side, its wings beat. */
    void moth(GuiGraphics g, float alpha, List<int[]> words) {
        if (mothAt == null) return;
        Vec3 at = seen(mothAt).add(0, -14, 0);
        double to = 0;
        for (int i = 0; i < 24; i++) { // to the side where it covers no words
            double x = at.x + (to = (i + 1) / 2 * (i % 2 == 0 ? 6 : -6));
            if (words.stream().noneMatch(b -> x > b[0] - 15 && x < b[2] + 15 && at.y > b[1] - 11 && at.y < b[3] + 11))
                break;
        }
        dodge += (to - dodge) * 0.12;
        MothPicture.draw(g, at.x + dodge, at.y, right, alpha, 40);
    }

    /** The moth goes over to a place and stays above it; it is seen from its side. */
    void moth(Vec3 goal, float dt) {
        if (mothAt == null) mothAt = goal;
        Vec3 way = goal.subtract(mothAt);
        double much = 1 - Math.exp(-dt * 3.2);
        double wave = Math.sin(HeroFigure.ticks() / 9) * 0.35 * scale();
        mothAt = mothAt.add(way.x * much, way.y * much, way.z * much).add(0, wave * dt * 2, 0);
        double aside = way.x * Math.cos(turn * Mth.DEG_TO_RAD) + way.z * Math.sin(turn * Mth.DEG_TO_RAD);
        if (Math.abs(aside) > 1.5) right = aside > 0;
    }
}
