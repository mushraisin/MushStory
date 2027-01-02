package dev.mce.runtime.story;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.data.expr.Expr;
import dev.mce.data.model.Deed;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcNow;
import dev.mce.runtime.play.Fragments;
import dev.mce.runtime.scene.AnchorStore;
import java.util.Map;
import java.util.OptionalInt;
import java.util.function.ToIntFunction;
import java.util.stream.StreamSupport;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** What conditions can ask about the world around a player and about the player (D178). */
final class Around {
    private Around() {}

    private static final long DAY = 24000;
    /** How far a look goes, how near a monster is near, how deep it is no cellar any more. */
    private static final int SIGHT = 20, NEAR = 16, DEEP = 12;

    private static final Map<String, ToIntFunction<ServerPlayer>> NUMBERS = Map.ofEntries(
            Map.entry("health", p -> Math.round(100 * p.getHealth() / p.getMaxHealth())),
            Map.entry("armor", ServerPlayer::getArmorValue),
            Map.entry("light", p -> p.serverLevel().getMaxLocalRawBrightness(eyes(p))),
            Map.entry("height", ServerPlayer::getBlockY),
            Map.entry("xp", p -> p.experienceLevel),
            Map.entry("still", p -> dev.mce.MceServices.get().triggers().still(p)),
            Map.entry("mobs", Around::mobs),
            Map.entry("day", p -> (int) (p.level().getDayTime() / DAY) + 1),
            Map.entry("awake", p -> p.getStats().getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_REST)) / 1000),
            Map.entry("deaths", p -> p.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS))),
            Map.entry(
                    "purse",
                    p -> Fragments.in(p) + p.getInventory().countItem(Fragments.item())),
            Map.entry("luck", Around::luck));

    static OptionalInt number(ServerPlayer p, String of) {
        var f = NUMBERS.get(of);
        return f == null ? OptionalInt.empty() : OptionalInt.of(f.applyAsInt(p));
    }

    private static BlockPos eyes(ServerPlayer p) {
        return BlockPos.containing(p.getEyePosition());
    }

    private static int mobs(ServerPlayer p) {
        return p.serverLevel()
                .getEntities(p, p.getBoundingBox().inflate(NEAR), e -> e instanceof Enemy && e.isAlive())
                .size();
    }

    /** Thrown once a day, 1 to 100: asked twice it is the same, so an answer that was open stays open. */
    private static int luck(ServerPlayer p) {
        long seed = p.getUUID().getMostSignificantBits() ^ p.level().getDayTime() / DAY * 0x9E3779B97F4A7C15L;
        return 1 + new java.util.Random(seed).nextInt(100);
    }

    /** Points of the player in a list of the game; other mods and data packs count with them (D202). */
    static int score(ServerPlayer p, String board) {
        var all = p.getScoreboard();
        var list = all.getObjective(board);
        var mine = list == null ? null : all.getPlayerScoreInfo(p, list);
        return mine == null ? 0 : mine.value();
    }

    static boolean now(ServerPlayer p, String of, String what) {
        ServerLevel level = p.serverLevel();
        return switch (of) {
            case "weather" -> weather(level, p.blockPosition()).equals(what);
            case "moon" -> moon(level.getMoonPhase()).equals(what);
            case "spot" -> spot(p, what);
            case "doing" -> doing(p, what);
            case "biome" -> Deed.fits(level.getBiome(p.blockPosition()), what);
            case "advancement" -> {
                ResourceLocation id = ResourceLocation.tryParse(what);
                var one = id == null ? null : p.server.getAdvancements().get(id);
                yield one != null && p.getAdvancements().getOrStartProgress(one).isDone();
            }
            case "mod" -> net.neoforged.fml.ModList.get().isLoaded(what);
            case "dimension" -> level.dimension().location().toString().equals(what);
            case "holds" -> fits(p.getMainHandItem(), what) || fits(p.getOffhandItem(), what);
            case "wears" ->
                StreamSupport.stream(p.getArmorSlots().spliterator(), false).anyMatch(s -> fits(s, what));
            case "stands_on" -> p.onGround() && Deed.fits(level.getBlockState(p.getOnPos()).getBlockHolder(), what);
            case "looks_at" ->
                p.pick(SIGHT, 1, false) instanceof BlockHitResult hit
                        && hit.getType() == HitResult.Type.BLOCK
                        && Deed.fits(level.getBlockState(hit.getBlockPos()).getBlockHolder(), what);
            case "folk_news" -> dev.mce.MceServices.get().progress().folks().news(p.getUUID(), ResourceLocation.parse(what));
            case "role_open" -> dev.mce.runtime.play.RoleBook.open(p, ResourceLocation.parse(what));
            case "realm_open" -> dev.mce.runtime.play.Realms.open(p, ResourceLocation.parse(what));
            case "realm_seen" -> dev.mce.runtime.play.Realms.seen(p.getUUID(), ResourceLocation.parse(what));
            case "dead" -> dev.mce.runtime.npc.NpcPlaces.dead(p.server, ResourceLocation.parse(what));
            case "happened" -> dev.mce.MceServices.get().triggers().happened(p, ResourceLocation.parse(what));
            default -> StoryTold.of().is(p.getUUID(), of, what);
        };
    }

    /** About the nearest character of this kind; one whose land is not loaded does nothing. */
    static boolean who(ServerPlayer p, Expr.Who w) {
        NpcEntity npc = NpcNow.nearest(p, w.npc()).orElse(null);
        if (npc == null) return false;
        return w.of().equals("npc_holds")
                ? fits(npc.getMainHandItem(), w.what()) || fits(npc.getOffhandItem(), w.what())
                : NpcNow.does(npc, w.what());
    }

    private static boolean fits(ItemStack s, String what) {
        return !s.isEmpty() && Deed.fits(s.getItemHolder(), what);
    }

    private static String weather(ServerLevel level, BlockPos at) {
        if (!level.isRaining()) return "clear";
        if (level.getBiome(at).value().getPrecipitationAt(at) == Biome.Precipitation.SNOW) return "snow";
        return level.isThundering() ? "thunder" : "rain";
    }

    private static String moon(int phase) {
        return phase == 0 ? "full" : phase < 4 ? "waning" : phase == 4 ? "new" : "growing";
    }

    private static boolean spot(ServerPlayer p, String what) {
        ServerLevel level = p.serverLevel();
        BlockPos eyes = eyes(p);
        boolean sky = level.canSeeSky(eyes);
        return switch (what) {
            case "outside" -> sky;
            case "roof" -> !sky;
            case "underground" ->
                !sky
                        && level.getBrightness(net.minecraft.world.level.LightLayer.SKY, eyes) == 0
                        && level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, eyes.getX(), eyes.getZ())
                                        - eyes.getY()
                                >= DEEP;
            case "dark" -> level.getMaxLocalRawBrightness(eyes) <= 4;
            case "bright" -> level.getMaxLocalRawBrightness(eyes) >= 10;
            case "water" -> p.isInWater();
            default -> p.isUnderWater();
        };
    }

    private static boolean doing(ServerPlayer p, String what) {
        return switch (what) {
            case "sneaks" -> p.isShiftKeyDown();
            case "runs" -> p.isSprinting();
            case "swims" -> p.isSwimming() || p.isInWater() && !p.onGround();
            case "climbs" -> p.onClimbable() && !p.onGround();
            case "glides" -> p.isFallFlying();
            case "rides" -> p.isPassenger();
            case "sleeps" -> p.isSleeping();
            case "burns" -> p.isOnFire();
            default -> p.isBlocking();
        };
    }

    // --- a place ---

    static boolean there(ServerPlayer p, Expr.There t) {
        ServerLevel level = p.serverLevel();
        V3 to = t.pos();
        if (t.anchor().isPresent()) {
            var anchor = AnchorStore.get(p.server).find(t.anchor().get());
            if (anchor.isEmpty()) return false;
            level = p.server.getLevel(anchor.get().dimension());
            to = anchor.get().frame().toWorld(to);
        }
        BlockPos at = BlockPos.containing(to.x(), to.y() + 0.01, to.z());
        if (level == null || !level.isLoaded(at)) return false; // nobody knows what is there now
        BlockState state = level.getBlockState(at);
        Vec3 middle = new Vec3(to.x(), to.y(), to.z());
        return switch (t.of()) {
            case "block_at" -> matches(level, state, t.what());
            case "powered" -> on(state, BlockStateProperties.POWERED) || level.hasNeighborSignal(at);
            case "open_at" -> on(state, BlockStateProperties.OPEN);
            case "lit_at" -> on(state, BlockStateProperties.LIT) || state.is(net.minecraft.tags.BlockTags.FIRE);
            case "chest_has" -> inside(level, at, state, t.what()) >= t.count();
            case "lies" ->
                level.getEntitiesOfClass(ItemEntity.class, around(middle, t.range()), e -> fits(e.getItem(), t.what()))
                                .stream()
                                .mapToInt(e -> e.getItem().getCount())
                                .sum()
                        >= t.count();
            case "npc_at" -> {
                ResourceLocation who = ResourceLocation.tryParse(t.what());
                yield !level.getEntitiesOfClass(
                                NpcEntity.class,
                                around(middle, t.range()),
                                n -> !n.sceneActor()
                                        && n.npcId().filter(id -> id.equals(who)).isPresent()
                                        && n.position().distanceTo(middle) <= t.range())
                        .isEmpty();
            }
            case "player_at" -> p.level() == level && p.position().distanceTo(middle) <= t.range();
            default -> {
                ServerLevel in = level;
                yield p.server.getPlayerList().getPlayers().stream()
                        .filter(o -> !o.isSpectator())
                        .allMatch(o -> o.level() == in && o.position().distanceTo(middle) <= t.range());
            }
        };
    }

    private static AABB around(Vec3 at, double range) {
        return new AABB(at, at).inflate(range);
    }

    private static boolean on(BlockState s, BooleanProperty what) {
        return s.hasProperty(what) && s.getValue(what);
    }

    private static int inside(ServerLevel level, BlockPos at, BlockState state, String what) {
        Container c = state.getBlock() instanceof ChestBlock chest
                ? ChestBlock.getContainer(chest, state, level, at, true)
                : level.getBlockEntity(at) instanceof Container one ? one : null;
        if (c == null) return 0;
        int n = 0;
        for (int i = 0; i < c.getContainerSize(); i++)
            if (fits(c.getItem(i), what)) n += c.getItem(i).getCount();
        return n;
    }

    /** {@code minecraft:lever[powered=true]} or {@code #minecraft:logs}: what is not said may be anything. */
    private static boolean matches(ServerLevel level, BlockState state, String wanted) {
        try {
            return BlockStateParser.parseForTesting(
                            level.registryAccess().lookupOrThrow(Registries.BLOCK), wanted, false)
                    .map(
                            one -> state.is(one.blockState().getBlock())
                                    && one.properties().entrySet().stream()
                                            .allMatch(e -> state.getValue(e.getKey()).equals(e.getValue())),
                            tag -> state.is(tag.tag())
                                    && tag.vagueProperties().entrySet().stream()
                                            .allMatch(e -> {
                                                var is = state.getBlock().getStateDefinition().getProperty(e.getKey());
                                                return is != null
                                                        && state.getValue(is).toString().equals(e.getValue());
                                            }));
        } catch (CommandSyntaxException e) {
            return false;
        }
    }
}
