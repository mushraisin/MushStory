package dev.mce.runtime.save;

import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.physics.Bodies;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerContainerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Tells {@link Played} what to remember. Who is in creative builds; everybody else plays. */
public final class PlayedWatch {
    /** So far around a player things happen because of them. */
    private static final double REACH = 160;

    private record Chest(BlockPos pos, CompoundTag inside) {}

    /** The worlds somebody plays in now, with everybody there. */
    private static Map<Level, List<ServerPlayer>> plays = Map.of();

    private static final Map<UUID, Chest> opened = new HashMap<>();
    /** What a story changes now and remembers itself; only what follows from it is new. */
    private static final List<BlockPos> story = new ArrayList<>();
    /** Everything is being put back, or changes in a way that is known. */
    private static int quiet;
    /** In this tick an author builds, with a hand or a command; or a player breaks and places. */
    private static boolean builds, hand;

    private PlayedWatch() {}

    public static void listen(IEventBus bus) {
        bus.addListener((ServerTickEvent.Pre e) -> {
            builds = hand = false;
            if (e.getServer().getTickCount() % 5 == 0) look(e.getServer());
        });
        bus.addListener((ServerStoppedEvent e) -> {
            plays = Map.of();
            opened.clear();
            story.clear();
            quiet = 0;
            builds = hand = false;
        });
        bus.addListener(EventPriority.LOWEST, PlayedWatch::broken);
        bus.addListener(EventPriority.LOWEST, PlayedWatch::placed);
        bus.addListener(EventPriority.HIGHEST, PlayedWatch::used);
        bus.addListener((PlayerContainerEvent.Close e) -> {
            if (!(e.getEntity() instanceof ServerPlayer p)) return;
            Chest c = opened.remove(p.getUUID());
            if (c == null || c.inside.equals(inside(p.serverLevel(), c.pos))) return;
            both(p.serverLevel(), c.pos).forEach(b -> Played.get(p.server).meant(p.level().dimension(), b));
        });
        bus.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.EntityInteractSpecific e) -> touched(e.getEntity(), e.getTarget()));
        bus.addListener(EventPriority.HIGHEST, (PlayerInteractEvent.EntityInteract e) -> touched(e.getEntity(), e.getTarget()));
        bus.addListener(EventPriority.HIGHEST, (AttackEntityEvent e) -> touched(e.getEntity(), e.getTarget()));
        bus.addListener(EventPriority.LOWEST, PlayedWatch::dies);
        bus.addListener(EventPriority.LOWEST, PlayedWatch::joins);
        bus.addListener((EntityLeaveLevelEvent e) -> {
            var why = e.getEntity().getRemovalReason();
            if (e.getLevel() instanceof ServerLevel level && why != null && why.shouldDestroy() && thing(e.getEntity()))
                Played.get(level.getServer()).left(e.getEntity());
        });
        bus.addListener((CommandEvent e) -> {
            var by = e.getParseResults().getContext().getSource();
            if (by.getEntity() instanceof ServerPlayer p && builds(p)) builds = true;
        });
    }

    /** For tests: as if some ticks had passed. */
    public static void look(MinecraftServer server) {
        Map<Level, List<ServerPlayer>> now = new IdentityHashMap<>();
        for (ServerLevel level : server.getAllLevels())
            if (level.players().stream().anyMatch(p -> !p.isSpectator() && !builds(p))) now.put(level, List.copyOf(level.players()));
        plays = now;
    }

    private static boolean builds(ServerPlayer p) {
        return p.gameMode.isCreative();
    }

    /** Whoever is nearest plays; the work of an author is not remembered. */
    private static boolean playing(Level level, double x, double y, double z) {
        List<ServerPlayer> all = plays.get(level);
        if (all == null) return false;
        ServerPlayer near = null;
        double far = REACH * REACH;
        for (ServerPlayer p : all) {
            double d = p.distanceToSqr(x, y, z);
            if (p.isSpectator() || d >= far) continue;
            near = p;
            far = d;
        }
        return near != null && !builds(near);
    }

    /** What is changed in here comes back in another way, with all that follows from it. */
    public static void quietly(Runnable change) {
        quiet++;
        try {
            change.run();
        } finally {
            quiet--;
        }
    }

    /** A story changes this block and remembers it; a button that it presses may open a door far away, which it does not. */
    public static void story(BlockPos pos, Runnable change) {
        story.add(pos);
        try {
            change.run();
        } finally {
            story.removeLast();
        }
    }

    /** Before a block becomes another one: whether {@link #changes} wants to hear of it. */
    public static boolean hears(Level level) {
        return quiet == 0 && (builds || !story.isEmpty() || plays.containsKey(level));
    }

    public static void changes(ServerLevel level, BlockPos pos, BlockState was, BlockEntity holder) {
        MinecraftServer server = level.getServer();
        if (!server.isSameThread() || story.contains(pos)) return;
        if (Bodies.there() && Bodies.get().of(level, pos) != null) return; // a block of a thing that moves, which comes back as a whole
        boolean own = !story.isEmpty();
        if (!own && builds) Played.get(server).meant(level.dimension(), pos);
        else if (own || playing(level, pos.getX(), pos.getY(), pos.getZ())) {
            Played.get(server).first(level, pos.immutable(), was, holder);
            if (hand) Played.get(server).byHand(level.dimension(), pos);
        }
    }

    /** A story changes it for good, whoever is there. */
    public static void remember(ServerLevel level, BlockPos pos) {
        Played.get(level.getServer()).first(level, pos.immutable(), level.getBlockState(pos), level.getBlockEntity(pos));
    }

    // --- blocks ---

    private static void broken(BlockEvent.BreakEvent e) {
        if (!(e.getPlayer() instanceof ServerPlayer p) || e.isCanceled()) return;
        Played all = Played.get(p.server);
        if (builds(p)) {
            builds = true;
            all.meant(p.level().dimension(), e.getPos());
            return;
        }
        hand = true;
        remember(p.serverLevel(), e.getPos());
        all.byHand(p.level().dimension(), e.getPos());
    }

    private static void placed(BlockEvent.EntityPlaceEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || e.isCanceled()) return;
        List<BlockPos> all = e instanceof BlockEvent.EntityMultiPlaceEvent m
                ? m.getReplacedBlockSnapshots().stream().map(s -> s.getPos()).toList()
                : List.of(e.getPos());
        for (BlockPos b : all)
            if (builds(p)) Played.get(p.server).meant(p.level().dimension(), b);
            else Played.get(p.server).byHand(p.level().dimension(), b);
    }

    /** What is in a chest changes without the block: it is looked at before it opens, also before its loot is there. */
    private static void used(PlayerInteractEvent.RightClickBlock e) {
        if (!(e.getEntity() instanceof ServerPlayer p) || p.isSpectator()) return;
        ServerLevel level = p.serverLevel();
        if (level.getBlockEntity(e.getPos()) == null) return;
        if (builds(p)) {
            opened.put(p.getUUID(), new Chest(e.getPos().immutable(), inside(level, e.getPos())));
            return;
        }
        both(level, e.getPos()).forEach(b -> remember(level, b));
    }

    private static List<BlockPos> both(ServerLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        if (!(s.getBlock() instanceof ChestBlock) || s.getValue(ChestBlock.TYPE) == ChestType.SINGLE) return List.of(pos);
        return List.of(pos, pos.relative(ChestBlock.getConnectedDirection(s)));
    }

    private static CompoundTag inside(ServerLevel level, BlockPos pos) {
        CompoundTag out = new CompoundTag();
        for (BlockPos b : both(level, pos)) {
            BlockEntity holder = level.getBlockEntity(b);
            if (holder != null) out.put(b.toShortString(), holder.saveWithFullMetadata(level.registryAccess()));
        }
        return out;
    }

    // --- whoever lives there ---

    /** Something set up that a click changes, no creature. */
    private static boolean thing(Entity e) {
        return e instanceof ArmorStand || e instanceof HangingEntity || e instanceof VehicleEntity;
    }

    private static void touched(Player by, Entity e) {
        if (!(by instanceof ServerPlayer p) || !thing(e)) return;
        if (builds(p)) Played.get(p.server).meant(e);
        else first(p.server, e, tag(e));
    }

    private static void first(MinecraftServer server, Entity e, CompoundTag tag) {
        if (tag != null && !dev.mce.MceServices.get().progress().world().made(e)) Played.get(server).first(e, tag);
    }

    private static CompoundTag tag(Entity e) {
        CompoundTag tag = new CompoundTag();
        return e.save(tag) ? tag : null;
    }

    private static void dies(LivingDeathEvent e) {
        LivingEntity who = e.getEntity();
        if (!(who.level() instanceof ServerLevel level) || who instanceof Player || who instanceof NpcEntity || e.isCanceled()) return;
        if (!playing(level, who.getX(), who.getY(), who.getZ())) return;
        boolean itself = who.getType().getCategory() == MobCategory.MONSTER
                && !(who instanceof net.minecraft.world.entity.Mob m && m.isPersistenceRequired());
        if (itself) return; // others come every night
        CompoundTag tag = tag(who);
        if (tag == null) return;
        for (String s : List.of("DeathTime", "HurtTime", "Fire", "FallDistance", "Motion", "active_effects")) tag.remove(s);
        tag.putFloat("Health", who.getMaxHealth());
        first(level.getServer(), who, tag);
    }

    private static void joins(EntityJoinLevelEvent e) {
        if (!(e.getLevel() instanceof ServerLevel level) || e.isCanceled()) return;
        Entity who = e.getEntity();
        Played all = Played.get(level.getServer());
        if (e.loadedFromDisk()) {
            if (all.goes(who)) e.setCanceled(true);
            return;
        }
        if (thing(who) && quiet == 0 && playing(level, who.getX(), who.getY(), who.getZ())) all.made(who);
    }
}
