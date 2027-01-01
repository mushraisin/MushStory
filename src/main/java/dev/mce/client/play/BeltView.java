package dev.mce.client.play;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.mce.client.dialogue.DialogueScreen;
import dev.mce.client.ui.Ui;
import dev.mce.data.model.Action;
import dev.mce.data.model.Bag;
import dev.mce.data.model.Show;
import dev.mce.runtime.bag.Carried;
import dev.mce.runtime.play.Handlights;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** Health, food and what is at hand at the bottom of the screen (D101), in place of what the game shows there. */
final class BeltView extends PlayView {
    private static final int POCKETS = Carried.HAND;
    /** How far the chosen one is lifted. */
    private static final int LIFT = 4;
    /** With {@code quiet} it goes after so many ticks. */
    private static final int WAIT = 100;

    private static final Show.Belt RAIL = new Show.Belt(Show.Kind.RAIL, true, true, true, true, false);

    private static final Set<ResourceLocation> OURS = Set.of(
            VanillaGuiLayers.HOTBAR,
            VanillaGuiLayers.EXPERIENCE_BAR,
            VanillaGuiLayers.EXPERIENCE_LEVEL,
            VanillaGuiLayers.JUMP_METER,
            VanillaGuiLayers.PLAYER_HEALTH,
            VanillaGuiLayers.ARMOR_LEVEL,
            VanillaGuiLayers.FOOD_LEVEL);

    private final HungerView hunger;
    private final HandlightView lights;
    private final BooleanSupplier wanted;
    private final Vessel heart = new Vessel();
    private final Lantern lantern = new Lantern();
    private final CaseLook frame = new CaseLook();
    private final float[] lift = new float[POCKETS], liftWas = new float[POCKETS], fast = new float[POCKETS];
    private final ItemStack[] had = new ItemStack[POCKETS];

    private Show.Belt what;
    private String taken;
    private boolean shown;
    /** The window of the bag draws the belt itself then. */
    BooleanSupplier inBag = () -> false;

    private IntSupplier wounds = () -> 0;
    private float up, upWas, level, levelWas, spark;
    private int still, chosen, food;
    /** How wide it is now, and how high the case or the rail stands. */
    private int wide = 190, high = CaseLook.HIGH;
    private float health;
    private long drawn;

    /** @param wanted the player wants it */
    BeltView(HungerView hunger, HandlightView lights, BooleanSupplier wanted) {
        this.lights = lights;
        this.hunger = hunger;
        this.wanted = wanted;
    }

    /** Each open wound is a crack in the glass. */
    void wounds(IntSupplier open) {
        wounds = open;
    }

    @Override
    void on(JsonObject o) {
        Action.CODEC.parse(JsonOps.INSTANCE, o).result().ifPresent(a -> what = (Show.Belt) a);
        still = 0;
    }

    @Override
    void off(JsonObject o) {
        what = null;
    }

    @Override
    void reset() {
        what = null;
        up = upWas = 0;
    }

    /** The belt is there instead of what the game has. */
    private boolean on() {
        LocalPlayer p = Minecraft.getInstance().player;
        return what != null && what.look() != Show.Kind.GAME && any(less.apply(what)) && wanted.getAsBoolean() && p != null && !p.isSpectator();
    }

    private boolean glass() {
        return on() && (what.look() == Show.Kind.GLASS || what.look() == Show.Kind.RAIL);
    }

    /** Something else fills the screen: neither this nor the signs beside it are drawn. */
    java.util.function.BooleanSupplier away = () -> false;

    /** What a panel of the author stands in for is not drawn here (D236). */
    java.util.function.UnaryOperator<Show.Belt> less = b -> b;

    private static boolean any(Show.Belt b) {
        return b.health() || b.food() || b.items() || b.level();
    }

    /** The author wants pockets on a rail instead of the case. */
    boolean rail() {
        return what != null && what.look() == Show.Kind.RAIL;
    }

    void onLayer(RenderGuiLayerEvent.Pre e) {
        if (!on()) return;
        var gui = Minecraft.getInstance().gui;
        if (OURS.contains(e.getName())) e.setCanceled(true);
        // what the game puts above the hearts goes above the rail, and above the moth
        if (glass()) gui.leftHeight = gui.rightHeight = Math.max(gui.rightHeight, high + (high == BeltRow.HIGH ? 12 : CaseLook.MOTH + 12));
    }

    /** The hotbar of the game keeps its nine places: those the player does not have are closed. */
    void onLayerDone(RenderGuiLayerEvent.Post e) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isSpectator() || glass() || !e.getName().equals(VanillaGuiLayers.HOTBAR)) return;
        Carried c = Carried.of(p);
        GuiGraphics g = e.getGuiGraphics();
        if (Minecraft.getInstance().options.hideGui) return;
        for (int i = 0; i < Carried.HAND; i++) {
            int x = g.guiWidth() / 2 - 88 + i * 20, y = g.guiHeight() - 19;
            if (!c.there(p.getInventory(), i)) g.fill(x, y, x + 16, y + 16, 0xC0101014);
        }
    }

    // --- room beside it for others ---

    /** Where something stands that is so far from the usual hotbar, from the middle of the screen. */
    int beside(GuiGraphics g, int far) {
        return (glass() && over(g) == 0 ? wide / 2 + 36 : 91) + far;
    }

    /** How much higher it stands when there is no room to the right. */
    int over(GuiGraphics g) {
        return glass() && g.guiWidth() / 2 < wide / 2 + 100 ? high - 2 : 0;
    }

    /** The same to the left, behind the heart and the other hand; the size is half of what stands there. */
    int before(LocalPlayer p, int size) {
        return glass() ? wide / 2 + (high == BeltRow.HIGH ? 79 : 38) + size : 91 + (p.getOffhandItem().isEmpty() ? 5 : 35) + size;
    }

    // --- every tick ---

    @Override
    void tick(LocalPlayer p, boolean free) {
        if (!glass()) return;
        heart.tick(p);
        lantern.tick(p, hunger.full(p.getFoodData().getFoodLevel()), hunger.warm());
        var bag = p.getInventory();
        boolean woken = bag.selected != chosen;
        if (woken || p.getHealth() != health || p.getFoodData().getFoodLevel() != food) still = 0;
        chosen = bag.selected;
        health = p.getHealth();
        food = p.getFoodData().getFoodLevel();
        for (int i = 0; i < POCKETS; i++) {
            ItemStack now = bag.getItem(i);
            if (had[i] == null) had[i] = ItemStack.EMPTY;
            boolean more = !now.isEmpty() && (!ItemStack.isSameItem(now, had[i]) || now.getCount() > had[i].getCount());
            if (more) {
                fast[i] -= 1.3f; // something falls into it
                still = 0;
                woken = true;
            }
            had[i] = now.copy();
            liftWas[i] = lift[i];
            fast[i] = (fast[i] + ((i == chosen ? LIFT : 0) - lift[i]) * 0.34f) * 0.68f;
            lift[i] += fast[i];
        }
        levelWas = level;
        float now = p.experienceProgress;
        if (now != level) spark = 1;
        level = now < level - 0.5f ? now : level + Mth.clamp(now - level, -0.03f, 0.03f);
        spark = Math.max(0, spark - 0.05f);
        frame.tick(woken, spark);
        upWas = up;
        boolean hard = health < p.getMaxHealth() * 0.4f || hunger.full(food) < 0.25f;
        still++;
        var screen = Minecraft.getInstance().screen;
        boolean there =
                !(screen instanceof DialogueScreen) && (!what.quiet() || still < WAIT || hard || screen != null);
        up += ((there ? 1 : 0) - up) * 0.22f;
    }

    // --- the picture ---

    @Override
    void render(GuiGraphics g, float partial) {
        if (glass() && !inBag.getAsBoolean()) draw(g, less.apply(what), partial);
    }

    /**
     * In the window of the bag it is there in any case, as things are laid on it.
     *
     * @param taken the place whose thing the pointer has, or null
     */
    void drawIn(GuiGraphics g, float partial, String taken) {
        this.taken = taken;
        shown = true;
        draw(g, rail() ? RAIL : Show.Belt.USUAL, partial);
        this.taken = null;
        shown = false;
    }

    private void draw(GuiGraphics g, Show.Belt what, float partial) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.gameMode == null) return;
        long now = Util.getMillis();
        if (now - drawn > 400) up = upWas = 0; // after a scene it comes up again
        drawn = now;
        float shown = this.shown ? 1 : Mth.lerp(partial, upWas, up);
        if (shown < 0.01f) return;
        g.pose().pushPose();
        g.pose()
                .translate(
                        0,
                        Math.round((1 - shown) * 48 * mc.getWindow().getGuiScale())
                                / mc.getWindow().getGuiScale(),
                        0);
        BeltRow row = BeltRow.of(p, what.look() == Show.Kind.RAIL, g.guiWidth());
        wide = row.rail || what.items() ? row.wide() : 2 * CaseLook.ALONE;
        high = row.high();
        int x0 = what.items() || row.rail ? row.from(g.guiWidth()) : g.guiWidth() / 2, y = g.guiHeight() - high;
        if (row.rail) rail(g, p, what, row, x0, y, partial);
        else inCase(g, p, what, row, x0, y, partial);
        g.pose().popPose();
    }

    private ItemStack in(LocalPlayer p, BeltRow.Place o) {
        int slot = o.slot() < 0 ? 40 : o.slot();
        if (("s" + slot).equals(taken)) return ItemStack.EMPTY;
        ItemStack s = p.getInventory().getItem(slot);
        return o.loop() == Bag.Loop.LIGHT && lights.burns(p, s) == 0 ? Handlights.out(s) : s;
    }

    /** How bright a lamp in a loop of the belt burns. */
    private float burns(LocalPlayer p, BeltRow.Place o) {
        return o.loop() == Bag.Loop.LIGHT ? lights.burns(p, in(p, o)) : 0;
    }

    private float lifted(BeltRow.Place o, float partial) {
        return o.slot() < 0 ? 0 : Mth.lerp(partial, liftWas[o.slot()], lift[o.slot()]);
    }

    private void inCase(GuiGraphics g, LocalPlayer p, Show.Belt what, BeltRow row, int cx, int y, float partial) {
        boolean lives = Minecraft.getInstance().gameMode.canHurtPlayer(), horse = p.jumpableVehicle() != null;
        boolean left = lives && what.health(), right = lives && what.food();
        int side = what.items() ? row.side : CaseLook.ALONE, end = what.items() ? row.end : CaseLook.ALONE;
        frame.body(g, row, cx, y, what.items(), what.level() || horse);
        if (what.items() || what.level()) frame.branches(g, cx - side, cx + end, y, left, right);
        if (left) heart.draw(g, p, cx - side - 35, y + 2, wounds.getAsInt(), hunger.mends(), partial);
        if (right) lantern.draw(g, cx + end + 11, y + 2, partial);
        if (right) meals(g, cx + end + 36, y + 6);
        if (what.items()) {
            frame.niche(g, p, in(p, row.hand), cx + row.hand.x(), y, row.hand, 0, 0, partial);
            for (BeltRow.Place o : row.all) {
                float on = Mth.clamp(lifted(o, partial) / LIFT, 0, 1.4f);
                frame.niche(g, p, in(p, o), cx + o.x(), y, o, on, burns(p, o), partial);
            }
        }
        if (what.level() || horse)
            frame.vial(
                    g,
                    cx,
                    y,
                    horse ? p.getJumpRidingScale() : Mth.lerp(partial, levelWas, level),
                    horse,
                    lives && what.level() ? p.experienceLevel : 0,
                    partial);
        if (what.items() || what.level()) frame.moth(g, cx, y, partial);
    }

    private void rail(GuiGraphics g, LocalPlayer p, Show.Belt what, BeltRow row, int x0, int y, float partial) {
        Minecraft mc = Minecraft.getInstance();
        int hand = x0 + row.hand.x();
        boolean lives = mc.gameMode.canHurtPlayer();
        boolean left = lives && what.health(), right = lives && what.food();
        if (left && what.items()) BeltArt.link(g, hand - 14, hand - 5, y);
        else if (left) BeltArt.link(g, x0 - 24, x0 - 5, y);
        if (right) BeltArt.link(g, x0 + wide + 5, x0 + wide + 21, y);
        if (what.items()) BeltArt.rail(g, hand - 1, hand + 21, y);
        if (what.items() || what.level()) level(g, p, what, row, x0, y, partial);
        if (left) heart.draw(g, p, (what.items() ? hand : x0) - 41, y + 1, wounds.getAsInt(), hunger.mends(), partial);
        if (right) lantern.draw(g, x0 + wide + 10, y + 2, partial);
        if (right) meals(g, x0 + wide + 35, y + 6);
        if (what.items()) {
            for (BeltRow.Place o : row.all) {
                BeltPocket.draw(
                        g,
                        p,
                        in(p, o),
                        x0 + o.x(),
                        y,
                        o.slot() < BeltRow.LONG,
                        o.loop(),
                        lifted(o, partial),
                        o.slot() == chosen,
                        burns(p, o),
                        partial);
            }
            BeltPocket.draw(g, p, in(p, row.hand), hand, y, false, null, 0, false, 0, partial);
        }
        if (what.level() && lives && p.experienceLevel > 0 && p.jumpableVehicle() == null)
            BeltPocket.number(g, mc.font, "" + p.experienceLevel, g.guiWidth() / 2, y - 9);
    }

    /** What the food still gives: the meals beside the lantern, each with its time. */
    private void meals(GuiGraphics g, int x, int y) {
        for (var f : hunger.fed) {
            g.pose().pushPose();
            g.pose().translate(x, y, 0);
            g.pose().scale(0.5f, 0.5f, 1);
            g.renderItem(f.of(), 0, 0);
            g.pose().popPose();
            g.fill(x, y + 9, x + 8, y + 10, 0xC00B0E1C);
            g.fill(x, y + 9, x + Math.round(8 * f.left()), y + 10, 0xFFFFC46A);
            y += 12;
            if (y > g.guiHeight() - 10) {
                y -= 24;
                x += 11;
            }
        }
    }

    /** The rail is the experience, or how far the horse is going to jump. */
    private void level(GuiGraphics g, LocalPlayer p, Show.Belt what, BeltRow row, int x0, int y, float partial) {
        BeltArt.rail(g, x0 - 3, x0 + wide + 3, y);
        boolean horse = p.jumpableVehicle() != null;
        if (!what.level() && !horse) return;
        float full = horse ? p.getJumpRidingScale() : Mth.lerp(partial, levelWas, level);
        int end = x0 + Math.round(wide * full);
        boolean moth = BeltArt.style().isEmpty();
        int up = horse ? 0xFFFFD78A : moth ? 0xFF96DEFF : 0xFFC6F07A,
                down = horse ? 0xFFDE7A2C : moth ? 0xFF3A8CE2 : 0xFF5E9E2E;
        g.fill(x0, y + 2, end, y + 3, up);
        g.fill(x0, y + 3, end, y + 4, down);
        if (spark > 0 && !horse && end > x0)
            g.fill(Math.max(x0, end - 3), y + 2, end, y + 4, Ui.fade(0xFFFFFFFF, spark));
        for (BeltRow.Place o : row.all) if (o.x() > 0) g.fill(x0 + o.x() - 1, y + 2, x0 + o.x(), y + 4, 0xFF0B0E1C);
    }
}
