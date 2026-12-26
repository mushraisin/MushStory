package dev.mce.client.scene;

import dev.mce.client.ui.Dots;
import dev.mce.client.ui.Game;
import dev.mce.client.ui.Keys;
import dev.mce.runtime.net.FightPayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.Input;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Dodging and blocking as the player does it (D81): keys, the push, the weapon across, the lean of the picture. */
public final class FightKeys {
    private static final int AGAIN = 16, TOLD = 160, LEAN = 9, BACK = 34;
    private static final double PUSH = 0.82;

    private final KeyMapping dodge;
    private final BooleanSupplier film;
    /** Who the player fights with, or -1. */
    private final IntSupplier foe;

    private FightPayloads.Skills can = new FightPayloads.Skills(false, false, false);
    private boolean guards;
    private float up, upWas, flash, flashWas;
    private int again, told, lean, back;
    private float side, ahead;

    public FightKeys(KeyMapping dodge, BooleanSupplier film, IntSupplier foe) {
        this.dodge = dodge;
        this.film = film;
        this.foe = foe;
    }

    public void on(FightPayloads.Skills s) {
        can = s;
        told = s.news() && (s.dodge() || s.block()) ? TOLD : 0;
    }

    public void on(FightPayloads.Blocked b) {
        flash = b.inTime() ? 1 : 0.35f;
        if (b.inTime()) back = BACK;
    }

    public void reset() {
        can = new FightPayloads.Skills(false, false, false);
        guards = false;
        up = upWas = flash = flashWas = 0;
        told = lean = back = 0;
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.isPaused()) return;
        boolean free = !film.getAsBoolean() && mc.screen == null && !p.isDeadOrDying() && !p.isSpectator();
        if (again > 0) again--;
        if (told > 0 && free) told--;
        if (lean > 0) lean--;
        if (back > 0) back--;
        flashWas = flash;
        flash *= 0.78f;
        boolean asked = false;
        while (dodge.consumeClick()) asked = true;
        if (asked && free && can.dodge() && again == 0 && p.onGround() && !p.isPassenger()) dodge(p);
        boolean g = free && can.block() && lean == 0 && mc.options.keyUse.isDown() && armed(p) && (guards || !busy(mc));
        if (g != guards) {
            guards = g;
            PacketDistributor.sendToServer(new FightPayloads.Guard(g));
        }
        if (guards) p.setSprinting(false);
        upWas = up;
        up += ((guards ? 1 : 0) - up) * 0.55f;
    }

    private void dodge(LocalPlayer p) {
        Input in = p.input;
        float f = Math.signum(in.forwardImpulse), s = Math.signum(in.leftImpulse);
        if (f == 0 && s == 0) f = -1; // nothing held: away from what is before the player
        Vec3 to = new Vec3(s, 0, f).normalize().yRot((float) Math.toRadians(-p.getYRot()));
        p.setDeltaMovement(to.x * PUSH, 0.16, to.z * PUSH);
        again = AGAIN;
        lean = LEAN;
        side = -s;
        ahead = f;
        var way = s > 0
                ? FightPayloads.Way.LEFT
                : s < 0 ? FightPayloads.Way.RIGHT : f > 0 ? FightPayloads.Way.AHEAD : FightPayloads.Way.BACK;
        PacketDistributor.sendToServer(new FightPayloads.Dodge(way));
    }

    private static boolean armed(LocalPlayer p) {
        ItemStack s = p.getMainHandItem();
        return s.is(ItemTags.SWORDS) || s.is(ItemTags.AXES) || s.is(ItemTags.MACE_ENCHANTABLE);
    }

    /** The right button has something else to do: a door, a chest, a talk. */
    private boolean busy(Minecraft mc) {
        HitResult hit = mc.hitResult;
        if (hit instanceof EntityHitResult e && hit.getType() == HitResult.Type.ENTITY)
            return e.getEntity().getId() != foe.getAsInt()
                    && BuiltInRegistries.ENTITY_TYPE
                            .getKey(e.getEntity().getType())
                            .getNamespace()
                            .equals("mce");
        if (!(hit instanceof BlockHitResult b) || hit.getType() != HitResult.Type.BLOCK) return false;
        BlockState s = mc.level.getBlockState(b.getBlockPos());
        return s.getMenuProvider(mc.level, b.getBlockPos()) != null
                || s.hasBlockEntity()
                || s.is(BlockTags.DOORS)
                || s.is(BlockTags.TRAPDOORS)
                || s.is(BlockTags.FENCE_GATES)
                || s.is(BlockTags.BUTTONS)
                || s.is(net.minecraft.world.level.block.Blocks.LEVER);
    }

    /** An axe takes no bark off while it blocks. */
    public void onUse(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        if (guards && e.isAttack()) {
            e.setCanceled(true);
            e.setSwingHand(false);
        }
        if (!e.isUseItem() || !can.block() || mc.player == null || !armed(mc.player)) return;
        if (!guards && busy(mc)) return;
        e.setCanceled(true);
        e.setSwingHand(false);
    }

    public void onInput(MovementInputUpdateEvent e) {
        if (!guards) return;
        e.getInput().forwardImpulse *= 0.45f;
        e.getInput().leftImpulse *= 0.45f;
        e.getInput().jumping = false;
    }

    public void onHand(RenderHandEvent e) {
        float u = Mth.lerp(e.getPartialTick(), upWas, up);
        if (e.getHand() != InteractionHand.MAIN_HAND || u < 0.01f) return;
        LocalPlayer p = Minecraft.getInstance().player;
        float s = p != null && p.getMainArm() == HumanoidArm.LEFT ? -1 : 1;
        float kick = Mth.lerp(e.getPartialTick(), flashWas, flash);
        var pose = e.getPoseStack();
        pose.translate(-0.42f * s * u, 0.02f * u - 0.05f * kick, -0.3f * u + 0.14f * kick);
        pose.translate(0.56f * s, -0.52f, -0.72f);
        pose.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(46 * s * u));
        pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-18 * s * u));
        pose.translate(-0.56f * s, 0.52f, 0.72f);
    }

    public void onAngles(ViewportEvent.ComputeCameraAngles e) {
        if (lean == 0) return;
        double t = 1 - (lean - e.getPartialTick()) / LEAN, a = Math.sin(Math.PI * Mth.clamp(t, 0, 1));
        e.setRoll(e.getRoll() + (float) (a * side * 6));
        e.setPitch(e.getPitch() + (float) (a * ahead * 3));
    }

    public void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || film.getAsBoolean()) return;
        float partial = delta.getGameTimeDeltaPartialTick(false);
        int cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        if (back > 0 && mc.screen == null) { // the time to strike back runs round the crosshair
            float left = (back - partial) / BACK;
            Dots.ring(g, cx, cy, 11 + 6 * Mth.lerp(partial, flashWas, flash), 2, 0, 360 * left, Game.shine());
        }
        if (told > 0) keys(g, mc, cx, g.guiHeight() - Keys.LOW, Math.min(1, Math.min(told, TOLD - told + 1) / 12f));
    }

    private void keys(GuiGraphics g, Minecraft mc, int cx, int y, float alpha) {
        List<Keys.Does> all = new ArrayList<>();
        if (can.dodge()) all.add(new Keys.Does(dodge, I18n.get("mce.fight.dodge")));
        if (can.block()) all.add(new Keys.Does(mc.options.keyUse, I18n.get("mce.fight.block")));
        Keys.row(g, mc.font, cx, y, alpha, all);
    }
}
