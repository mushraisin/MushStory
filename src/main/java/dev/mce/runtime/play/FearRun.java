package dev.mce.runtime.play;

import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Inner;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.story.Actions;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;

/** How afraid the player is (D94). When something is seen is decided here, what it looks like by the client. */
public final class FearRun extends OwnRun<Inner.Fear> implements Measured {
    private static final int STEP = 5;
    /** Nothing comes sooner than this after something else, in ticks. */
    private static final int GAP = 50;

    private final int[] next;
    private double level, told = -1;
    private int age, quiet, shown;
    private boolean full;

    FearRun(Inner.Fear what) {
        super(what);
        next = new int[what.seen().size()];
        level = Math.max(0, what.add());
    }

    @Override
    public int level(String what) {
        return (int) Math.round(level);
    }

    /** A fright on top of what is there; a whole new kind of fear keeps how afraid the player is. */
    @Override
    protected boolean again(Inner.Fear now) {
        if (now.add() == 0) return false;
        level = Math.clamp(level + now.add(), 0, 100);
        return true;
    }

    @Override
    protected boolean tell(ServerPlayer p, JsonObject o, boolean first) {
        told = level;
        o.addProperty("level", level);
        return true;
    }

    /** An author looks at it: everything comes at once, one after another. */
    private boolean tried() {
        return where.startsWith("mce_try:");
    }

    @Override
    protected boolean tick(ServerPlayer p) {
        age++;
        if (busy(p)) return true;
        if (age % STEP == 0) {
            if (tried()) level = Math.min(85, level + 6);
            else feel(p, STEP / 20.0);
            if (Math.abs(level - told) >= 1 || level == 0 && told != 0) {
                told = level;
                JsonObject o = new JsonObject();
                o.addProperty("level", level);
                send(p, o);
            }
        }
        if (--quiet < 0) vision(p);
        if (level < 70) full = false;
        if (level < 100 || full) return true;
        full = true;
        Actions.run(p, what.full(), where);
        return true;
    }

    private void feel(ServerPlayer p, double seconds) {
        double up = 0;
        if (what.rise() > 0) up += dark(p) * 100 / what.rise();
        if (what.npc().isPresent()) {
            var npc = MceServices.get().npcs().find(p, what.npc().get(), 14);
            if (npc.isPresent()) up += 14 * (1 - npc.get().distanceTo(p) / 14);
        }
        if (what.monsters() && monster(p)) up += 4;
        up /= 1 + GrowRun.more(p, "fear");
        if (up > 0) level = Math.min(100, level + up * seconds);
        else if (what.calm() > 0) level = Math.max(0, level - 100 / what.calm() * seconds);
    }

    /** 0 in the light, 1 in full darkness; a torch in a hand counts as light. */
    private static double dark(ServerPlayer p) {
        int light = Math.max(
                Math.max(Handlights.light(p), Lenses.light(p)),
                p.level().getMaxLocalRawBrightness(BlockPos.containing(p.getEyePosition())));
        for (ItemStack s : p.getHandSlots())
            if (s.getItem() instanceof BlockItem b)
                light = Math.max(
                        light, b.getBlock().defaultBlockState().getLightEmission(p.level(), p.blockPosition()));
        return Math.clamp((7 - light) / 5.0, 0, 1);
    }

    private static boolean monster(ServerPlayer p) {
        return !p.level()
                .getEntitiesOfClass(
                        LivingEntity.class,
                        p.getBoundingBox().inflate(10),
                        e -> e instanceof Enemy && e.isAlive() && p.hasLineOfSight(e))
                .isEmpty();
    }

    private void vision(ServerPlayer p) {
        var all = what.seen();
        if (tried()) {
            if (age > 30) show(p, shown++ % all.size());
            quiet = age > 30 ? 80 : 0;
            return;
        }
        for (int i = 0; i < all.size(); i++) {
            Inner.Vision v = all.get(i);
            if (level < v.from() || level <= 0 || age < next[i]) continue;
            double often = 1 + (level - v.from()) / 100;
            next[i] = age + (int) (v.every() * 20 * (0.7 + 0.6 * p.getRandom().nextDouble()) / often);
            show(p, i);
            quiet = GAP;
            return;
        }
    }

    private void show(ServerPlayer p, int i) {
        JsonObject o = new JsonObject();
        o.addProperty("vision", i);
        send(p, o);
        Actions.run(p, what.seen().get(i).actions(), where);
    }

    private static void send(ServerPlayer p, JsonObject o) {
        MceNetwork.send(p, new PlayPayloads.Told("fear", true, o.toString()));
    }

    @Override
    protected void save(JsonObject o) {
        o.addProperty("level", level);
    }

    @Override
    protected void load(JsonObject o) {
        level = o.has("level") ? o.get("level").getAsDouble() : 0;
    }
}
