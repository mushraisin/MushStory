package dev.mce.runtime.play;

import dev.mce.MceServices;
import dev.mce.data.model.WorldRules;
import dev.mce.data.model.WorldRules.Abyss;
import dev.mce.runtime.bag.Kept;
import dev.mce.runtime.stage.Stages;
import dev.mce.runtime.story.Actions;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.DimensionTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerRespawnPositionEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Dying, falling into the void and what else an author decides for a whole world (D254). */
public final class Worlds {
    /** So far below the last ground nobody has jumped, when there is no land underneath. */
    private static final int DEEP = 10;

    private static final String MODE = "mce_mode";

    private static final class Now {
        WorldLaw law = WorldLaw.NONE;
        ResourceLocation in;
        Vec3 ground;
        float yaw;
        int stood;
        ServerLevel level;
    }

    private static final Map<UUID, Now> ALL = new HashMap<>();
    /** The laws under which somebody has died, until they are back. */
    private static final Map<UUID, WorldLaw> DIED = new HashMap<>();

    private Worlds() {}

    public static void listen(IEventBus bus) {
        bus.addListener(EventPriority.LOW, LivingDeathEvent.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            WorldLaw law = WorldLaw.of(p);
            DIED.put(p.getUUID(), law);
            Kept.aside(p, law.rules());
        });
        bus.addListener(LivingExperienceDropEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && !Kept.orbs(p)) e.setCanceled(true);
        });
        bus.addListener(PlayerRespawnPositionEvent.class, Worlds::where);
        bus.addListener(EventPriority.HIGH, PlayerEvent.PlayerRespawnEvent.class, e -> {
            if (e.isEndConquered() || !(e.getEntity() instanceof ServerPlayer p)) return;
            Kept.back(p);
            WorldLaw law = DIED.remove(p.getUUID());
            if (law != null) Actions.run(p, law.rules().revived(), law.realm().map(r -> "realm " + r).orElse("project"));
        });
        bus.addListener(EventPriority.HIGH, LivingIncomingDamageEvent.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer p) || Zones.free(p)) return;
            WorldRules r = rules(p);
            if (e.getSource().is(DamageTypeTags.IS_FALL) && !r.fall().orElse(true)) e.setCanceled(true);
            if (e.getSource().getEntity() instanceof Player by && by != p && !r.pvp().orElse(true)) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGH, BlockEvent.BreakEvent.class, e -> {
            if (e.getPlayer() instanceof ServerPlayer p && shut(p, "break")) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGH, BlockEvent.EntityPlaceEvent.class, e -> {
            if (e.getEntity() instanceof ServerPlayer p && shut(p, "build")) e.setCanceled(true);
        });
        bus.addListener(FinalizeSpawnEvent.class, e -> {
            if (!Zones.monster(e.getEntity()) || e.getSpawnType() == net.minecraft.world.entity.MobSpawnType.COMMAND) return;
            if (e.getLevel().getNearestPlayer(e.getX(), e.getY(), e.getZ(), 160, false) instanceof ServerPlayer p
                    && !rules(p).monsters().orElse(true)) e.setSpawnCancelled(true);
        });
        bus.addListener(PlayerEvent.PlayerLoggedOutEvent.class, e -> ALL.remove(e.getEntity().getUUID()));
    }

    /** The game begins anew: no snow of a story lies there, and nobody has drawn a map yet. */
    public static void begins(MinecraftServer server) {
        for (net.minecraft.server.level.ServerLevel level : server.getAllLevels()) {
            Drifts.end(level);
            Land.of(level).forget();
        }
    }

    private static WorldRules rules(ServerPlayer p) {
        Now n = ALL.get(p.getUUID());
        return n == null ? WorldRules.NONE : n.law.rules();
    }

    private static boolean shut(ServerPlayer p, String what) {
        if (Zones.free(p) || rules(p).builds().orElse(true)) return false;
        p.displayClientMessage(net.minecraft.network.chat.Component.translatable("mce.play.zone." + what), true);
        return true;
    }

    /** They come back where the world they died in says; a bed or a place of the story in the same world goes before. */
    private static void where(PlayerRespawnPositionEvent e) {
        if (e.isFromEndFight() || !(e.getEntity() instanceof ServerPlayer p)) return;
        WorldLaw law = DIED.computeIfAbsent(p.getUUID(), k -> WorldLaw.of(p)); // also one who died and left the game
        if (!law.here()) return;
        DimensionTransition t = e.getDimensionTransition();
        if (p.getRespawnPosition() != null && !t.missingRespawnBlock() && same(p, law, t)
                && (p.isRespawnForced() || law.rules().beds().orElse(true))) return;
        law.spot(p).ifPresent(s -> {
            Stages.air(s.level(), s.pos());
            e.setDimensionTransition(
                    new DimensionTransition(s.level(), s.pos(), Vec3.ZERO, law.yaw(p), 0, DimensionTransition.DO_NOTHING));
        });
    }

    private static boolean same(ServerPlayer p, WorldLaw law, DimensionTransition t) {
        if (t.newLevel() != p.serverLevel()) return false;
        return law.realm().isEmpty()
                ? Stages.same(t.newLevel(), t.pos(), p.position())
                : WorldLaw.at(p, t.newLevel(), t.pos()).map(Realms.Seen::id).equals(law.realm());
    }

    public static void tick(MinecraftServer server) {
        for (ServerPlayer p : java.util.List.copyOf(server.getPlayerList().getPlayers())) {
            if (p.isDeadOrDying()) continue;
            Now n = ALL.computeIfAbsent(p.getUUID(), k -> new Now());
            boolean moved = n.level != p.serverLevel();
            if (moved) {
                n.level = p.serverLevel();
                n.ground = null;
            }
            if (moved || p.tickCount % 10 == 0) {
                n.law = WorldLaw.of(p);
                ResourceLocation in = n.law.realm().orElse(null);
                if (!java.util.Objects.equals(in, n.in)) n.ground = null;
                n.in = in;
                mode(p, n.law.rules());
                Kept.back(p);
            }
            if (!n.law.rules().starve().orElse(true)) p.getFoodData().setExhaustion(0);
            ground(p, n);
            fall(p, n);
        }
    }

    public static void clear() {
        ALL.clear();
        DIED.clear();
    }

    /** The last place where they stood well. */
    private static void ground(ServerPlayer p, Now n) {
        boolean well = p.onGround() && !p.isPassenger() && p.serverLevel().getBlockState(p.getOnPos()).isFaceSturdy(p.serverLevel(), p.getOnPos(), net.minecraft.core.Direction.UP);
        n.stood = well ? n.stood + 1 : 0;
        if (n.stood < 5) return;
        n.ground = p.position();
        n.yaw = p.getYRot();
        if (n.stood % 20 == 5 && n.in != null && Realms.run(p.getUUID(), n.in) instanceof RealmRun r) r.stands(p);
    }

    private static void fall(ServerPlayer p, Now n) {
        WorldRules r = n.law.rules();
        if (r.abyss().isEmpty() && r.below().isEmpty() || p.isSpectator() || p.getAbilities().flying) return;
        ServerLevel l = p.serverLevel();
        if (MceServices.get().scenes().plays(p.getUUID()) || SkipRun.on(p.getUUID())) return;
        if (r.below().isPresent() ? p.getY() >= r.below().get() : !lost(l, p, n)) return;
        Abyss how = r.abyss().orElse(Abyss.DEATH);
        if (how == Abyss.DEATH) {
            if (r.below().isPresent()) p.hurt(l.damageSources().fellOutOfWorld(), Float.MAX_VALUE);
            return; // without a height the game does it itself
        }
        Vec3 to = how == Abyss.BACK ? n.ground : null;
        float yaw = n.yaw;
        ServerLevel in = l;
        if (to == null) {
            var s = n.law.spot(p);
            if (s.isEmpty() && n.ground == null) return;
            to = s.map(x -> x.pos()).orElse(n.ground);
            in = s.map(x -> x.level()).orElse(l);
            yaw = s.isPresent() ? n.law.yaw(p) : n.yaw;
        }
        p.stopRiding();
        p.setDeltaMovement(Vec3.ZERO);
        p.hurtMarked = true;
        p.fallDistance = 0;
        p.teleportTo(in, to.x, to.y, to.z, java.util.Set.of(), yaw, 0);
        int hurt = r.hurt().orElse(0);
        if (hurt > 0 && !p.hasInfiniteMaterials()) p.hurt(l.damageSources().fellOutOfWorld(), hurt);
    }

    /** There is nothing underneath, down to the end of the world. */
    private static boolean lost(ServerLevel l, ServerPlayer p, Now n) {
        if (p.getY() < l.getMinBuildHeight() - 4) return true;
        if (p.onGround() || n.ground != null && p.getY() > n.ground.y - DEEP) return false;
        return p.fallDistance > DEEP
                && l.getHeight(Heightmap.Types.MOTION_BLOCKING, p.getBlockX(), p.getBlockZ()) <= l.getMinBuildHeight();
    }

    /** Whoever builds the story is left alone. What they had before comes back with the other world. */
    private static void mode(ServerPlayer p, WorldRules r) {
        CompoundTag own = p.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        p.getPersistentData().put(Player.PERSISTED_NBT_TAG, own);
        GameType now = p.gameMode.getGameModeForPlayer();
        if (now != GameType.SURVIVAL && now != GameType.ADVENTURE) return;
        Optional<GameType> wants = r.mode().map(m -> m == WorldRules.Mode.ADVENTURE ? GameType.ADVENTURE : GameType.SURVIVAL);
        if (wants.isPresent()) {
            if (!own.contains(MODE)) own.putString(MODE, now.getName());
            if (now != wants.get()) p.setGameMode(wants.get());
        } else if (own.contains(MODE)) {
            p.setGameMode(GameType.byName(own.getString(MODE), now));
            own.remove(MODE);
        }
    }
}
