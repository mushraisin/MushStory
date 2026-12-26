package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.mce.client.MceSounds;
import dev.mce.client.light.StoryLights;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Lamp;
import dev.mce.data.model.Places.ShopLook;
import dev.mce.runtime.net.ShopPayloads;
import dev.mce.runtime.play.Fragments;
import dev.mce.runtime.story.VillagerTrades;
import java.util.List;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Where things are sold (D166): a stand of blocks in the dark, the trader behind it, the goods before them. The lantern
 * runs along its chain to what the player points at.
 */
final class ShopStage extends BlockScene {
    /** Goods stand from here to there, at most so many at once; how high, and where the front of the stand is. */
    private static final double LEFT = -1.165, WIDE = 4.45, TOP = 1.07, DEEP = 1.12, FRONT = 1.52;

    private static final int MOST = 5;
    /** So wide is a thing with the plate of its name, in dots of the screen. */
    static final int PLATE = 86;
    private static final double FOV = 43;
    private static final Vec3 TRADER = new Vec3(-2.35, 0.12, 0.12), EYE = new Vec3(0.3, 1.95, 6.1), AIM = new Vec3(0.3, 1.2, 1);
    private static final Lamp COLD = far(0x3C62D8, 2.2), FAINT = far(0x7C90B4, 0.5);

    private ShopLook look = ShopLook.WAGON;
    private String who = "", corner = "";
    private List<ShopPayloads.Ware> goods = List.of();
    private ShopTrader trader;
    private BlockLand land;
    private double hangs, runs, swings;
    private float turned, down;
    /** The thing pointed at, or -1; the one that was bought and how long ago, in seconds. */
    private int at = -1, sold = -1;

    private double since;
    /** The row slides so far. */
    float row;
    /** For each thing, 0 to 1. */
    private float[] lift = {};

    ShopStage(PlayTools tools) {
        super(tools);
    }

    @Override
    protected String name() {
        return "shop";
    }

    @Override
    protected java.util.Map<String, Vec3> handles() {
        java.util.Map<String, Vec3> all = new java.util.LinkedHashMap<>();
        if (trader != null) all.put("trader", TRADER.add(moved("trader")).add(0, 1.5, 0));
        all.put("goods", new Vec3(LEFT + WIDE / 2, TOP, DEEP).add(moved("goods")));
        all.put("lamp", lantern());
        return all;
    }

    @Override
    protected Vec3 eye() {
        return EYE;
    }

    @Override
    protected Vec3 aim() {
        return AIM;
    }

    @Override
    protected double wide() {
        return FOV;
    }

    void open(ShopPayloads.Shop shop) {
        come();
        look = shop.look();
        corner = shop.corner();
        who = shop.who();
        goods(shop.goods());
        at = sold = -1;
        row = 0;
        MceSounds.play("night_in", 1.25f, 0.45f);
    }

    void goods(List<ShopPayloads.Ware> all) {
        goods = all;
        if (lift.length != all.size()) lift = new float[all.size()];
    }

    /** @param x, y the mouse from the middle of the screen, -1 to 1 */
    void at(int thing, float x, float y) {
        if (thing >= 0 && thing != at) MceSounds.play(SoundEvents.CHAIN_STEP, 1.3f, 0.25f);
        if (thing >= 0) at = thing;
        mouse(x, y);
    }

    /** The trader has sold it, or will not. */
    void deal(int thing, boolean done) {
        if (done) {
            sold = thing;
            since = 0;
        }
        if (trader != null) trader.answers(done);
    }

    @Override
    protected BlockLand make() {
        land = BlockLand.of(look.id);
        if (!corner.isEmpty()) land = land.with(JsonParser.parseString(corner).getAsJsonObject(), new JsonObject());
        trader = ShopTrader.of(tools, who);
        hangs = runs = swings = 0;
        return land;
    }

    @Override
    protected void gone() {
        if (trader != null) trader.gone();
        trader = null;
    }

    // --- places ---

    /** How far apart things stand: words need their room in a small window too. */
    private double apart() {
        return Math.max(WIDE / MOST, (PLATE + 2) / dots(FRONT));
    }

    /** So many are seen at once. */
    int many() {
        return Mth.clamp((int) (WIDE / apart() + 0.01), 1, MOST);
    }

    /** The middle of the bottom of a thing. */
    private Vec3 thing(int i) {
        double step = apart(), free = WIDE - Math.min(goods.size(), many()) * step;
        return new Vec3(LEFT + free / 2 + (i - row + 0.5) * step, TOP, DEEP).add(moved("goods"));
    }

    /** 1 where a thing is seen whole, 0 past the ends of the row. */
    float shown(int i) {
        return Mth.clamp(1 + (many() - 1) / 2f - Math.abs(i - row - (many() - 1) / 2f), 0, 1);
    }

    /** Left, top, right, bottom of a thing and its price on the screen. */
    float[] box(int i) {
        Vec3 c = thing(i).add(0, 0, FRONT - DEEP);
        float[] middle = spot(c), side = spot(c.add(apart() * 0.5, 0, 0));
        float half = side[0] - middle[0];
        return new float[] {middle[0] - half, spot(c.add(0, 1.0, 0))[1], middle[0] + half, spot(c.add(0, -0.96, 0))[1]};
    }

    /** Where the lantern is on the screen, from its left upper corner. */
    float[] lamp() {
        return spot(lantern());
    }

    int color() {
        return land.color("color", 0xFFB45E);
    }

    String look() {
        return look.id;
    }

    /** How much a thing is the one pointed at. */
    float lift(int i) {
        return i < lift.length ? lift[i] : 0;
    }

    // --- time ---

    @Override
    protected void step(float dt) {
        since += dt;
        for (int i = 0; i < lift.length; i++) lift[i] = Mth.clamp(lift[i] + (i == at ? dt * 5 : -dt * 4), 0, 1);
        // the lantern is pulled there and swings on
        double goal = at < 0 || at >= goods.size() ? 0.6 : Mth.clamp(thing(at).x, -3, 3.6), before = runs;
        runs += ((goal - hangs) * 26 - runs * 8.5) * dt;
        hangs += runs * dt;
        swings += (-(runs - before) * 0.055 - swings * 2.2 * dt) + 0.004 * Math.sin(clock * 1.3) * dt * 10;
        swings = Mth.clamp(swings, -0.5, 0.5);
        if (trader == null) return;
        Vec3 to = at >= 0 && at < goods.size() && clock % 9 < 6.5 ? thing(at).add(0, 0.3, 0) : EYE;
        Vec3 way = to.subtract(TRADER.add(moved("trader")).add(0, 1.6, 0));
        float yaw = (float) Math.toDegrees(Math.atan2(-way.x, way.z)),
                low = (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance()));
        turned += (Mth.clamp(yaw, -62, 40) - turned) * Math.min(1, dt * 4.5f);
        down += (low - down) * Math.min(1, dt * 4.5f);
        trader.put(middle.add(TRADER).add(moved("trader")), Mth.clamp(turned * 0.35f, -20, 14) - 8, turned, down);
    }

    // --- drawing ---

    @Override
    protected void things(PoseStack pose, MultiBufferSource to) {
        lantern(pose, to);
        for (int i = 0; i < goods.size(); i++) thing(pose, to, i);
    }

    @Override
    protected void bodies(PoseStack pose, MultiBufferSource to, Vec3 eye) {
        if (trader != null) trader.draw(eye, pose, to, LightTexture.pack(IsleLook.DIM + 1, 0));
    }

    private void thing(PoseStack pose, MultiBufferSource to, int i) {
        ShopPayloads.Ware w = goods.get(i);
        double goes = i == sold ? Mth.clamp(since / 0.55, 0, 1) : 1;
        boolean gone = w.left() == 0;
        float size = shown(i);
        if (size <= 0.02f) return;
        if (goes < 1)
            one(pose, to, w, thing(i).lerp(EYE.add(0, -1.1, -1.4), goes * goes), 1 - 0.5f * (float) goes, (float) goes * 200);
        if (gone) return;
        float up = Ui.settle(lift[i]);
        // a little turned to the player; the one pointed at goes round slowly
        float turn = 14 - i * 7 + (float) (up * Math.sin(clock * 1.1) * 32);
        float grown = goes < 1 && w.left() != 0 ? (float) Mth.clamp(goes * 2 - 1, 0, 1) : 1;
        int n = sells(w) ? w.price() : w.count(), many = n >= 16 ? 3 : n > 1 ? 2 : 1;
        for (int k = 0; k < many; k++)
            one(
                    pose,
                    to,
                    w,
                    thing(i).add(k * 0.12 - (many - 1) * 0.06, up * 0.12 + k * 0.015, -k * 0.1),
                    size * grown,
                    turn + k * 11);
    }

    private void one(PoseStack pose, MultiBufferSource to, ShopPayloads.Ware w, Vec3 at, float size, float turn) {
        if (size <= 0.02f) return;
        Minecraft mc = Minecraft.getInstance();
        pose.pushPose();
        pose.translate(at.x, at.y, at.z);
        pose.mulPose(Axis.YP.rotationDegrees(turn));
        pose.scale(1.45f * size, 1.45f * size, 1.45f * size);
        pose.translate(0, 0.125, 0);
        mc.getItemRenderer()
                .renderStatic(
                        sells(w) ? w.pay() : w.item(),
                        ItemDisplayContext.GROUND,
                        LightTexture.pack(IsleLook.DIM + 2, 0),
                        OverlayTexture.NO_OVERLAY,
                        pose,
                        to,
                        mc.level,
                        0);
        pose.popPose();
    }

    /** At a villager: the player gives this and gets the money, so it lies there and not the money. */
    boolean sells(ShopPayloads.Ware w) {
        return folk() && money(w.item()) && !money(w.pay());
    }

    boolean folk() {
        return who.startsWith(VillagerTrades.BODY);
    }

    private static boolean money(ItemStack s) {
        return Fragments.is(s) || s.is(Items.EMERALD);
    }

    /** From the middle of the place. */
    private Vec3 lantern() {
        return new Vec3(hangs + Math.sin(swings) * 0.8, 3.1 - Math.cos(swings) * 0.82, 2.25).add(moved("lamp"));
    }

    private void lantern(PoseStack pose, MultiBufferSource to) {
        var render = Minecraft.getInstance().getBlockRenderer();
        BlockState chain = Blocks.CHAIN.defaultBlockState(),
                rope = chain.setValue(RotatedPillarBlock.AXIS, net.minecraft.core.Direction.Axis.X);
        int dim = LightTexture.pack(IsleLook.DIM, 0);
        Vec3 off = moved("lamp");
        pose.pushPose();
        pose.translate(off.x, off.y, off.z);
        for (int x = -5; x <= 5; x++) { // what it runs along
            pose.pushPose();
            pose.translate(x - 0.5, 2.6, 1.75);
            render.renderSingleBlock(rope, pose, to, dim, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
        pose.pushPose();
        pose.translate(hangs, 3.1, 2.25);
        pose.mulPose(Axis.ZP.rotation((float) swings));
        pose.scale(0.72f, 0.72f, 0.72f);
        pose.translate(-0.5, -0.72, -0.5);
        render.renderSingleBlock(chain, pose, to, dim, OverlayTexture.NO_OVERLAY);
        pose.translate(0, -0.66, 0);
        render.renderSingleBlock(land.block("lantern", "minecraft:lantern"), pose, to, LightTexture.pack(15, 0), OverlayTexture.NO_OVERLAY);
        pose.popPose();
        pose.popPose();
    }

    @Override
    protected void lamps(StoryLights lights, Vec3 o) {
        lights.faint("cold", o.add(6, 7, -5).toVector3f(), COLD);
        lights.faint("faint", o.add(1, 5, 9).toVector3f(), FAINT);
        var room = room(o);
        double alive = LitPaint.flame((float) (clock * 20 % 100_000));
        lights.add(
                "lantern",
                o.add(lantern()).add(0, -0.22, 0).toVector3f(),
                new Lamp(color(), 3.2 * alive, 7.5, Optional.empty(), 0.35, 0.6, true, 0.05),
                room);
        for (IsleLook.Glow g : isle.glows)
            lights.add(g, o.add(g.at()).toVector3f(), g.lamp().with(g.lamp().power() * 0.8, g.lamp().color()), room);
    }
}
