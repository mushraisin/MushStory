package dev.mce.runtime.play;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import dev.mce.MceServices;
import dev.mce.data.model.Deed;
import dev.mce.data.model.Deed.Does;
import dev.mce.data.model.Grow;
import dev.mce.data.model.Reel;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerDestroyItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** What the player does in the game becomes memories (D130). */
final class GrowDeeds {
    /** So much more a deed takes each time it has been done lately, and after how many ticks once of it is forgotten. */
    private static final double MORE = 0.5, MOST = 4;

    private static final int FORGETS = 40 * 60 * 20, PLACES = 16;
    /** A moth on the way flies on so many times. */
    private static final int HOPS = 2;

    private static final float LARGE = 40;

    private final Grow.Skills whole;
    private final Map<String, Double> done = new HashMap<>(), tired = new HashMap<>();
    /** Where they have been lately. */
    private final Deque<String> places = new ArrayDeque<>();

    /** Minutes on the way since the last moth, and how much of its time the next one takes. */
    private double way, next = 1;

    private Vec3 stood;

    GrowDeeds(Grow.Skills whole) {
        this.whole = whole;
    }

    void take(GrowDeeds was) {
        done.putAll(was.done);
        tired.putAll(was.tired);
        places.addAll(was.places);
        way = was.way;
    }

    /** Whether a memory with this text comes from here. */
    boolean mine(String text) {
        return whole.deeds().stream().anyMatch(d -> d.name().equals(text));
    }

    private int needs(Deed d) {
        return (int) Math.ceil(d.count() * (1 + MORE * Math.floor(tired.getOrDefault(d.id(), 0.0) + 0.001)));
    }

    /** How far each of them is, for the window. */
    JsonArray told() {
        JsonArray all = new JsonArray();
        for (Deed d : whole.deeds()) {
            if (d.does() == Does.WANDER) continue; // nobody knows when
            JsonObject o = new JsonObject();
            o.addProperty("name", d.name());
            o.addProperty("kind", d.kind());
            o.addProperty("done", (int) Math.floor(done.getOrDefault(d.id(), 0.0)));
            o.addProperty("of", needs(d));
            all.add(o);
        }
        return all;
    }

    private void add(ServerPlayer p, Does does, Holder<?> of, double much) {
        add(p, does, of, much, false);
    }

    /** @param named only for deeds that say whom they are about: a peaceful animal is no monster */
    void add(ServerPlayer p, Does does, Holder<?> of, double much, boolean named) {
        for (Deed d : whole.deeds()) {
            if (d.does() != does
                    || does == Does.WANDER
                    || named && d.of().isEmpty()
                    || d.of().isPresent() && (of == null || !Deed.fits(of, d.of().get()))) continue;
            double now = done.merge(d.id(), much, Double::sum);
            if (now < needs(d)) continue;
            done.put(d.id(), 0.0);
            tired.merge(d.id(), 1.0, (a, b) -> Math.min(MOST, a + b));
            MceServices.get()
                    .progress()
                    .own(
                            p,
                            new Reel.Moment(d.name(), Optional.empty(), 6, Optional.of(d.kind()), Optional.empty()),
                            Always.WORLD);
        }
    }

    /** @param passed ticks since the last time */
    void tick(ServerPlayer p, int passed) {
        tired.replaceAll((id, much) -> Math.max(0, much - (double) passed / FORGETS));
        Vec3 at = p.position();
        double went = stood == null ? 0 : at.subtract(stood).multiply(1, 0, 1).length();
        if (went < passed * 0.5 && !p.isPassenger() && went > 0.5) {
            add(p, Does.WALK, null, went);
            wander(p, passed / 1200.0);
        }
        stood = at;
        var biome = p.level().getBiome(p.blockPosition());
        String name = biome.unwrapKey().map(k -> k.location().toString()).orElse("");
        if (places.contains(name)) return;
        boolean first = places.isEmpty();
        places.addLast(name);
        if (places.size() > PLACES) places.removeFirst();
        if (!first) add(p, Does.PLACE, biome, 1);
    }

    /** Now and then a moth comes to somebody who goes through the world. */
    private void wander(ServerPlayer p, double minutes) {
        way += minutes;
        List<Deed> all = new ArrayList<>(
                whole.deeds().stream().filter(d -> d.does() == Does.WANDER).toList());
        if (all.isEmpty() || !p.serverLevel().canSeeSky(p.blockPosition()) || OwnRun.busy(p)) return;
        var has = MomentRun.of(p.getUUID()).stream().map(m -> m.what.text()).toList();
        if (all.stream().anyMatch(d -> !has.contains(d.name()))) all.removeIf(d -> has.contains(d.name()));
        Deed d = all.get(p.getRandom().nextInt(all.size()));
        if (way < d.count() * next) return;
        way = 0;
        next = 0.7 + p.getRandom().nextDouble() * 0.6;
        var moth = new Grow.Find(d.name(), d.kind(), Optional.empty(), HOPS, Optional.empty(), List.of());
        MceServices.get().progress().own(p, moth, Always.WORLD);
    }

    void save(JsonObject o) {
        o.add("done", numbers(done));
        o.add("tired", numbers(tired));
        o.addProperty("way", way);
        JsonArray a = new JsonArray();
        places.forEach(a::add);
        o.add("places", a);
    }

    private static JsonObject numbers(Map<String, Double> of) {
        JsonObject o = new JsonObject();
        of.forEach(o::addProperty);
        return o;
    }

    void load(JsonObject o) {
        if (!o.has("done")) return; // from before there were deeds
        o.getAsJsonObject("done")
                .entrySet()
                .forEach(e -> done.put(e.getKey(), e.getValue().getAsDouble()));
        o.getAsJsonObject("tired")
                .entrySet()
                .forEach(e -> tired.put(e.getKey(), e.getValue().getAsDouble()));
        way = o.has("way") ? o.get("way").getAsDouble() : 0;
        o.getAsJsonArray("places").forEach(e -> places.add(e.getAsString()));
    }

    // --- what the game tells ---

    private static boolean lives(ServerPlayer p) {
        return p.gameMode.getGameModeForPlayer().isSurvival();
    }

    static void did(Object who, Does does, Holder<?> of, double much) {
        if (!(who instanceof ServerPlayer p)) return;
        MceServices.get().triggers().did(p, does, of, much, false);
        if (!lives(p)) return;
        GrowRun.of(p.getUUID()).filter(r -> !r.rests(p)).ifPresent(r -> r.deeds.add(p, does, of, much));
    }

    static void listen(IEventBus bus) {
        bus.addListener(
                EventPriority.LOWEST,
                LivingDeathEvent.class,
                e -> died(e.getEntity(), e.getSource().getEntity()));
        bus.addListener(LivingDamageEvent.Post.class, e -> did(e.getEntity(), Does.HURT, null, e.getNewDamage()));
        bus.addListener(BabyEntitySpawnEvent.class, e -> {
            if (e.getChild() != null) did(e.getCausedByPlayer(), Does.BREED, kind(e.getChild()), 1);
        });
        bus.addListener(AnimalTameEvent.class, e -> did(e.getTamer(), Does.TAME, kind(e.getAnimal()), 1));
        bus.addListener(TradeWithVillagerEvent.class, e -> did(e.getEntity(), Does.TRADE, null, 1));
        bus.addListener(PlayerDestroyItemEvent.class, e -> {
            if (e.getOriginal().isDamageableItem())
                did(e.getEntity(), Does.BREAK, e.getOriginal().getItemHolder(), 1);
        });
        bus.addListener(PlayerEvent.PlayerChangedDimensionEvent.class, e -> did(e.getEntity(), Does.WORLD, null, 1));
        bus.addListener(
                PlayerEvent.ItemCraftedEvent.class,
                e -> did(e.getEntity(), Does.CRAFT, e.getCrafting().getItemHolder(), 1));
        bus.addListener(PlayerInteractEvent.RightClickItem.class, e -> {
            if (!e.getItemStack().isEmpty()) did(e.getEntity(), Does.USE, e.getItemStack().getItemHolder(), 1);
        });
        bus.addListener(net.neoforged.neoforge.event.entity.item.ItemTossEvent.class, e -> {
            var s = e.getEntity().getItem();
            did(e.getPlayer(), Does.DROP, s.getItemHolder(), s.getCount());
        });
        bus.addListener(
                PlayerEvent.ItemSmeltedEvent.class,
                e -> did(e.getEntity(), Does.SMELT, e.getSmelting().getItemHolder(), e.getSmelting().getCount()));
        bus.addListener(
                net.neoforged.neoforge.event.entity.player.AttackEntityEvent.class,
                e -> did(e.getEntity(), Does.HIT, kind(e.getTarget()), 1));
        bus.addListener(net.neoforged.neoforge.event.entity.EntityMountEvent.class, e -> {
            if (e.isMounting()) did(e.getEntityMounting(), Does.RIDE, kind(e.getEntityBeingMounted()), 1);
        });
        bus.addListener(PlayerWakeUpEvent.class, e -> {
            if (!e.wakeImmediately() && !e.updateLevel()) did(e.getEntity(), Does.SLEEP, null, 1);
        });
        bus.addListener(LivingEntityUseItemEvent.Finish.class, e -> {
            if (e.getItem().getFoodProperties(e.getEntity()) != null)
                did(e.getEntity(), Does.EAT, e.getItem().getItemHolder(), 1);
        });
        bus.addListener(ItemEntityPickupEvent.Post.class, e -> {
            int took = e.getOriginalStack().getCount() - e.getCurrentStack().getCount();
            if (took > 0) did(e.getPlayer(), Does.GET, e.getOriginalStack().getItemHolder(), took);
        });
        bus.addListener(ItemFishedEvent.class, e -> {
            if (!e.getDrops().isEmpty())
                did(e.getEntity(), Does.FISH, e.getDrops().getFirst().getItemHolder(), 1);
        });
        bus.addListener(
                BlockEvent.EntityPlaceEvent.class,
                e -> did(e.getEntity(), Does.BUILD, e.getPlacedBlock().getBlockHolder(), 1));
        bus.addListener(EventPriority.LOWEST, BlockEvent.BreakEvent.class, e -> {
            if (!e.getPlayer().hasCorrectToolForDrops(e.getState())) return;
            did(e.getPlayer(), Does.MINE, e.getState().getBlockHolder(), 1);
            if (ripe(e.getState()))
                did(e.getPlayer(), Does.HARVEST, e.getState().getBlockHolder(), 1);
        });
        bus.addListener(PlayerInteractEvent.RightClickBlock.class, e -> {
            if (!e.getLevel().isClientSide
                    && e.getLevel().getBlockEntity(e.getPos()) instanceof RandomizableContainer c
                    && c.getLootTable() != null) did(e.getEntity(), Does.CHEST, null, 1);
        });
    }

    static boolean ripe(BlockState s) {
        return s.getBlock() instanceof CropBlock c && c.isMaxAge(s)
                || s.getBlock() instanceof NetherWartBlock
                        && s.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
    }

    private static Holder<?> kind(net.minecraft.world.entity.Entity e) {
        return e.getType().builtInRegistryHolder();
    }

    private static void died(LivingEntity who, Object by) {
        if (who.level().isClientSide) return;
        did(who, Does.DIE, null, 1);
        if (who instanceof OwnableEntity o && o.getOwner() != null) did(o.getOwner(), Does.LOSE, kind(who), 1);
        if (!(by instanceof ServerPlayer p) || by == who) return;
        boolean enemy = who instanceof Enemy;
        MceServices.get().triggers().did(p, Does.KILL, kind(who), 1, !enemy);
        if (lives(p)) GrowRun.of(p.getUUID()).filter(r -> !r.rests(p)).ifPresent(r -> r.deeds.add(p, Does.KILL, kind(who), 1, !enemy));
        if (enemy && p.getHealth() <= p.getMaxHealth() * 0.3f) did(p, Does.EDGE, kind(who), 1);
        if (enemy && who.getMaxHealth() >= LARGE) did(p, Does.GIANT, kind(who), 1);
    }
}
