package dev.mce.runtime.power;

import dev.mce.MceServices;
import dev.mce.data.model.Power;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.scene.Afloat;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;

/** Places where nothing weighs (D282). Players move by themselves, their own game does it; here are beings and things. */
public final class Floating {
    /** Written on what has lost its weight, so that it never stays so when the game ends in the middle of it. */
    private static final String MARK = "mce_weightless";

    /** So long somebody may sink after it, in ticks. */
    private static final int MOST = 300;

    private static final Map<UUID, Integer> SINK = new HashMap<>();

    private Floating() {}

    /** From now on somebody comes down softly. */
    static void soft(ServerPlayer p) {
        SINK.put(p.getUUID(), MOST);
    }

    /** Whoever has floated comes down softly, also when nothing is left of the place. */
    static void sink(MinecraftServer server) {
        SINK.entrySet().removeIf(e -> {
            ServerPlayer p = server.getPlayerList().getPlayer(e.getKey());
            if (p == null || e.getValue() <= 0) return true;
            Afloat.hold(p);
            p.resetFallDistance();
            e.setValue(e.getValue() - 1);
            return e.getValue() < MOST - 20 && p.onGround();
        });
    }

    public static void listen(IEventBus bus) {
        bus.addListener(EntityJoinLevelEvent.class, e -> {
            if (!e.getLevel().isClientSide) heavy(e.getEntity());
        });
    }

    static AABB room(OpenPower o, Power.Weightless w) {
        return new AABB(o.at.x - w.radius(), o.at.y - 1, o.at.z - w.radius(), o.at.x + w.radius(), o.at.y + w.high(), o.at.z + w.radius());
    }

    static boolean in(OpenPower o, Power.Weightless w, Entity e) {
        if (w.self()) return o.who.contains(e.getUUID());
        double x = e.getX() - o.at.x, z = e.getZ() - o.at.z, y = e.getY() - o.at.y;
        return x * x + z * z <= w.radius() * w.radius() && y > -1 && y < w.high();
    }

    static void tick(ServerLevel level, OpenPower o, Power.Weightless w) {
        boolean works = o.works();
        for (ServerPlayer p : List.copyOf(level.players())) {
            boolean in = works && p.isAlive() && !p.isSpectator() && in(o, w, p);
            if (in) soft(p);
            if (in != o.in.contains(p.getUUID())) body(p, in);
            Powers.meets(o, p, in, w.entered());
        }
        if (w.self()) return;
        for (Entity e : level.getEntities((Entity) null, room(o, w).inflate(3), Floating::floats)) {
            boolean in = works && in(o, w, e);
            if (!in) heavy(e);
            else {
                if (!e.isNoGravity()) {
                    e.setNoGravity(true);
                    e.getPersistentData().putBoolean(MARK, true);
                }
                if (!e.getPersistentData().getBoolean(MARK)) continue; // it has never weighed anything
                bear(o, w, e);
            }
        }
    }

    private static final ResourceLocation MOVES = ResourceLocation.fromNamespaceAndPath("mce", "weightless");

    private static void body(ServerPlayer p, boolean floats) {
        var all = MceServices.get().animations();
        if (floats) all.play(p, MOVES, true, 1);
        else all.stop(p);
    }

    /** Each thing hangs at a height of its own and goes round slowly. */
    private static void bear(OpenPower o, Power.Weightless w, Entity e) {
        double own = (e.getId() * 0.618) % 1, top = o.at.y + w.high() * (0.3 + 0.5 * own);
        double up = Math.clamp((top - e.getY()) / 3, -1, 1) * Math.max(0.4, w.rise()) / 20;
        Vec3 v = e.getDeltaMovement();
        double turn = (e.tickCount + e.getId() * 37) * 0.03, soft = e instanceof ItemEntity ? 0.006 : 0.003;
        e.setDeltaMovement(v.x * 0.99 + Math.cos(turn) * soft, v.y + (up - v.y) * 0.08, v.z * 0.99 + Math.sin(turn) * soft);
        e.resetFallDistance();
        if (e.tickCount % 10 == 0) e.hasImpulse = true;
    }

    private static boolean floats(Entity e) {
        return !(e instanceof ServerPlayer) && !(e instanceof NpcEntity) && !e.isPassenger() && (e instanceof LivingEntity || e instanceof ItemEntity || e instanceof VehicleEntity);
    }

    private static void heavy(Entity e) {
        if (!e.getPersistentData().getBoolean(MARK)) return;
        e.getPersistentData().remove(MARK);
        e.setNoGravity(false);
        e.resetFallDistance();
        if (e instanceof LivingEntity x && !e.onGround()) x.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, MOST, 0, false, false));
    }

    static void end(ServerLevel level, OpenPower o) {
        if (!(o.what instanceof Power.Weightless w)) return;
        for (ServerPlayer p : List.copyOf(level.players())) if (o.in.contains(p.getUUID())) body(p, false);
        if (w.self()) return;
        for (Entity e : level.getEntities((Entity) null, room(o, w).inflate(6), Floating::floats)) heavy(e);
    }
}
