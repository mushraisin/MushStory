package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.data.model.Bag;
import dev.mce.data.model.Handlight;
import dev.mce.runtime.bag.Carried;
import dev.mce.runtime.story.Actions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/** One kind of light of one player (D111): runs down in the hand, fails, is filled again. */
final class HandlightRun extends OwnRun<Handlight> {
    /** Below this a loose contact shows. */
    private static final double LOW = 0.3;
    /** Others are told again so often, in ticks: somebody may have come near. */
    private static final int AGAIN = 40;
    /** So long a flame stands the wind. */
    private static final int STANDS = 9;
    /** Of 15: as dark as at night under the sky, and as light as beside a torch or in the evening. */
    private static final int DARK = 5, BRIGHT = 8;

    private final Handlight.Full full;
    /** Of a thing that is none of the mod; its own ones carry it with them. */
    private double left = 1;

    /** While the author looks at it in the game: what was in the hand before, and where. */
    private ItemStack lent;

    /** Burnt since it was last written on the item. */
    private double spent;

    private int slot;
    /** It is on the belt, not in a hand. */
    private boolean hangs, hung;

    /** On the belt it burns only where it is dark (D175). */
    private boolean sleeps;

    private int turns;
    private boolean lit = true, held, failed;
    private int age, blown, blows, waits, ready;
    private double now = 1;

    HandlightRun(Handlight what) {
        super(what);
        full = what.full();
    }

    boolean shines() {
        return held && lit && !failed && now > 0;
    }

    double left() {
        return now;
    }

    boolean falls(ServerPlayer p, Vec3 at) {
        if (!shines()) return false;
        Vec3 way = at.subtract(p.getEyePosition());
        double far = way.length();
        if (far > full.reach() * 0.85) return false;
        // the wide ring of the beam
        return full.shape() == Handlight.Shape.ROUND
                || far < 2
                || way.scale(1 / far).dot(p.getLookAngle()) > 0.88;
    }

    private ItemStack held(ServerPlayer p) {
        var item = BuiltInRegistries.ITEM.get(what.item());
        hangs = false;
        if (item == Items.AIR) return ItemStack.EMPTY;
        if (!where.equals(Handlights.BELT)) for (ItemStack s : p.getHandSlots()) if (s.is(item)) return s;
        hangs = true;
        for (ItemStack s : Handlights.hanging(p)) if (s.is(item)) return s;
        return ItemStack.EMPTY;
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        age++;
        if (ready > 0) ready--;
        if (age == 1 && where.startsWith("mce_try:") && held(p).isEmpty()) lend(p);
        ItemStack s = held(p);
        boolean was = held, own = Handlights.own(s);
        String before = "" + shines() + (int) (now * 25) + failed + hung;
        hung = hangs;
        held = !s.isEmpty();
        if (!held) {
            if (was) say(p, false);
            return true;
        }
        now = Math.max(0, (own ? Handlights.left(s) : left) - spent);
        lit = failed || !own || Handlights.lit(s);
        if (rests(p, !was) && lit) {
            if (own && spent > 0) keep(s, true, true);
            lit = false;
        }
        if (lit && now > 0) burn(p, s, own);
        if (!was || age % AGAIN == 0 || !before.equals("" + shines() + (int) (now * 25) + failed + hung)) say(p, true);
        return true;
    }

    /**
     * Whether it is light enough here without it. It does not answer at once, so it does not flicker beside a torch.
     *
     * @param first it was hung there just now
     */
    private boolean rests(ServerPlayer p, boolean first) {
        Bag rules = Carried.of(p).rules();
        if (!hangs || rules != null && rules.lamp() == Bag.Lamp.ALWAYS) return sleeps = false;
        int light = p.serverLevel().getMaxLocalRawBrightness(BlockPos.containing(p.getEyePosition()));
        boolean now = sleeps ? light > DARK : light >= BRIGHT;
        turns = now == sleeps ? 0 : turns + 1;
        if (first ? now != sleeps : turns > (sleeps ? 10 : 30)) {
            sleeps = now;
            turns = 0;
            if (!first && lit) sound(p, now ? SoundEvents.CANDLE_EXTINGUISH : SoundEvents.FLINTANDSTEEL_USE, 0.3f, now ? 0.9f : 1.2f);
        }
        return sleeps;
    }

    private void lend(ServerPlayer p) {
        ItemStack s = new ItemStack(BuiltInRegistries.ITEM.get(what.item()));
        if (s.isEmpty()) return;
        if (Handlights.own(s)) s.set(Handlights.LIT.get(), true);
        slot = p.getInventory().selected;
        lent = p.getInventory().getItem(slot);
        p.getInventory().setItem(slot, s);
    }

    private void burn(ServerPlayer p, ItemStack s, boolean own) {
        if (own && full.weak() == Handlight.Weak.WIND && wind(p)) {
            s.set(Handlights.LIT.get(), false);
            lit = false;
            sound(p, SoundEvents.CANDLE_EXTINGUISH, 1, 1);
            return;
        }
        if (failed) return;
        if (full.minutes() > 0) {
            double part = 1 / (full.minutes() * 1200 * (1 + GrowRun.more(p, "light")));
            spent += part;
            now -= part;
        }
        if (full.weak() == Handlight.Weak.CONTACT && now < LOW && --waits <= 0) {
            waits = 160 + p.getRandom().nextInt(300);
            // the first time it only gets ready to fail
            if (blows < 0) {
                failed = true;
                if (own) s.set(Handlights.LIT.get(), false);
                blows = 1 + p.getRandom().nextInt(3);
                sound(p, SoundEvents.LEVER_CLICK, 0.5f, 1.6f);
            } else blows = -1;
        }
        if (now > 0) keep(s, own, age % 20 == 0);
        else empties(p, s, own);
    }

    private void keep(ItemStack s, boolean own, boolean write) {
        if (own && !write) return;
        if (own) s.set(Handlights.LEFT.get(), (float) now);
        else left = now;
        spent = 0;
    }

    private void empties(ServerPlayer p, ItemStack s, boolean own) {
        now = 0;
        keep(s, own, true);
        failed = false;
        if (own) s.set(Handlights.LIT.get(), false);
        sound(p, full.fuel().isEmpty() ? SoundEvents.CANDLE_EXTINGUISH : SoundEvents.LEVER_CLICK, 0.8f, 0.7f);
        if (full.fuel().isEmpty() && !p.hasInfiniteMaterials()) {
            s.shrink(1);
            left = 1;
        } else if (full.fuel().isEmpty()) {
            now = 1;
            keep(s, own, true);
        }
        Actions.run(p, what.empty(), where);
    }

    /** Running, a jump and water are too much for a flame. */
    private boolean wind(ServerPlayer p) {
        if (p.isUnderWater()) return true;
        blown = p.isSprinting() || p.fallDistance > 1.5f ? blown + 1 : Math.max(0, blown - 1);
        if (blown < STANDS) return false;
        blown = 0;
        return true;
    }

    // --- by hand ---

    /** Right click with a light of the mod. */
    void use(ServerPlayer p, ItemStack s) {
        if (ready > 0) return;
        double rest = Handlights.left(s);
        if (failed && !p.isShiftKeyDown()) {
            strike(p);
            return;
        }
        if (rest <= 0 || p.isShiftKeyDown() && rest < 0.95) {
            if (fill(p, s)) return;
            if (rest <= 0) {
                sound(p, SoundEvents.LEVER_CLICK, 0.4f, 1.5f);
                return;
            }
        }
        if (full.weak() == Handlight.Weak.WIND && p.isUnderWater()) return;
        lit = !Handlights.lit(s);
        s.set(Handlights.LIT.get(), lit);
        failed = false;
        ready = 5;
        boolean flame = full.shape() == Handlight.Shape.ROUND;
        if (flame) sound(p, lit ? SoundEvents.FLINTANDSTEEL_USE : SoundEvents.CANDLE_EXTINGUISH, 0.7f, 1);
        else sound(p, SoundEvents.LEVER_CLICK, 0.7f, lit ? 1.3f : 1.1f);
    }

    /** @return whether there was something to fill it with */
    boolean fill(ServerPlayer p, ItemStack s) {
        boolean own = Handlights.own(s);
        if (full.fuel().isEmpty() || (own ? Handlights.left(s) : left) > 0.95) return false;
        ItemStack more = Handlights.fuel(p, full.fuel().get(), s);
        if (more.isEmpty()) return false;
        more.shrink(1);
        now = left = 1;
        keep(s, own, true);
        if (own) s.set(Handlights.LIT.get(), true);
        failed = false;
        blows = 0;
        ready = 12;
        waits = 0;
        boolean flame = full.shape() == Handlight.Shape.ROUND;
        sound(p, flame ? SoundEvents.BOTTLE_FILL : SoundEvents.IRON_TRAPDOOR_CLOSE, 0.7f, flame ? 0.8f : 1.7f);
        JsonObject o = about(p);
        o.addProperty("filled", true);
        show(p, "handlight", true, o);
        return true;
    }

    /** The player strikes it. */
    @Override
    protected void done(ServerPlayer p, JsonObject o) {
        if (o.has("hit") && held && failed && ready <= 0) strike(p);
    }

    private void strike(ServerPlayer p) {
        ready = 4;
        sound(p, SoundEvents.COPPER_HIT, 0.9f, 1.3f);
        Hunts.noise(p.serverLevel(), p.position(), 7);
        if (--blows > 0) return;
        failed = false;
        blows = 0;
        ItemStack s = held(p);
        if (Handlights.own(s)) s.set(Handlights.LIT.get(), true);
        say(p, true);
    }

    private static void sound(ServerPlayer p, SoundEvent what, float loud, float pitch) {
        p.level().playSound(null, p.getX(), p.getEyeY(), p.getZ(), what, SoundSource.PLAYERS, loud, pitch);
    }

    // --- everybody around sees it ---

    private void say(ServerPlayer p, boolean on) {
        show(p, "handlight", on, about(p));
    }

    private JsonObject about(ServerPlayer p) {
        JsonObject o = new JsonObject();
        o.addProperty("name", what.name());
        o.addProperty("lit", lit && now > 0);
        o.addProperty("failed", failed);
        o.addProperty("hangs", hangs);
        if (sleeps) o.addProperty("sleeps", true);
        o.addProperty("left", Math.round(now * 1000) / 1000.0);
        o.addProperty("shape", full.shape().id);
        o.addProperty("reach", full.reach());
        o.addProperty("color", full.color());
        full.fuel().ifPresent(f -> o.addProperty("fuel", f.toString()));
        return o;
    }

    @Override
    protected void end(ServerPlayer p) {
        if (held) say(p, false);
        if (lent != null) p.getInventory().setItem(slot, lent);
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("left", left);
    }

    @Override
    protected void load(JsonObject o) {
        left = o.has("left") ? o.get("left").getAsDouble() : 1;
    }
}
