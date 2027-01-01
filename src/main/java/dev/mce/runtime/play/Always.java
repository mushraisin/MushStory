package dev.mce.runtime.play;

import dev.mce.core.Ready;
import dev.mce.data.model.Bag;
import dev.mce.data.model.Hunger;
import dev.mce.data.model.Money;
import dev.mce.data.model.Own;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.Rules;
import dev.mce.data.model.Show;
import dev.mce.data.model.Wounds;
import dev.mce.runtime.story.StoryProgress;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.GameRules;

/**
 * What belongs to the game itself (D99, D100): it goes on for everybody without any action of a story. A story says in
 * its settings how; an action of it goes before that, and a game rule turns it off for a world.
 */
public final class Always {
    static final String WORLD = "mce:world";

    /**
     * @param rule turns it off for a world, null: nothing does
     * @param usual the rules by the settings of a story, or without one
     */
    private record Kept(String part, GameRules.Key<GameRules.BooleanValue> rule, Function<ProjectDef, Own> usual) {}

    /** Made with the first look at it, which has to be before a world is. */
    private static final class All {
        private static final List<Kept> KEPT = List.of(
                kept("wounds", "mceWounds", Rules::wounds, Wounds.Level.USUAL, Wounds.Level::rules),
                kept("hunger", "mceHunger", Rules::hunger, Hunger.Level.USUAL, Hunger.Level::rules),
                kept("bag", "mceBag", Rules::bag, Bag.Level.USUAL, Bag.Level::rules),
                kept("focus", "mceFocus", Rules::focus, Rules.Focus.USUAL, Rules.Focus::rules),
                kept("map", "mceMap", Rules::map, Rules.Map.MIST, Rules.Map::rules),
                kept("growth", "mceGrowth", Rules::growth, Rules.Growth.USUAL, Rules.Growth::rules),
                kept("purse", "mceFragments", Rules::fragments, Money.Level.USUAL, Money.Level::rules),
                kept("belt", "mceBelt", Rules::belt, Show.Kind.GLASS, Show.Kind::rules),
                kept("outdoors", "mceSky", Rules::sky, Show.Weather.USUAL, Show.Weather::rules));

        private static final GameRules.Key<GameRules.BooleanValue> TRADE = rule("mceTrade");

        private static <L> Kept kept(
                String part, String rule, Function<Rules, Optional<L>> of, L usual, Function<L, Own> rules) {
            return new Kept(
                    part,
                    rule(rule),
                    s -> s == null || !Ready.here() && s.rules().fine().stream().noneMatch(a -> a.type().equals(part)) && of.apply(s.rules()).isEmpty()
                            ? Ready.here() ? rules.apply(usual) : null
                            : s.rules().fine().stream()
                                    .filter(a -> a.type().equals(part))
                                    .findFirst()
                                    .map(a -> (Own) a)
                                    .orElseGet(() -> rules.apply(of.apply(s.rules()).orElse(usual))));
        }

        private static GameRules.Key<GameRules.BooleanValue> rule(String name) {
            return GameRules.register(name, GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));
        }
    }

    private Always() {}

    public static void register() {
        All.KEPT.size();
    }

    /** Villagers trade in the window of the mod in this world (D205). */
    public static boolean trades(ServerPlayer p) {
        return p.serverLevel().getGameRules().getBoolean(All.TRADE);
    }

    public static void tick(MinecraftServer server, StoryProgress progress) {
        progress.shops().villagers().tick();
        if (server.getTickCount() % 20 != 7) return;
        for (ServerPlayer p : server.getPlayerList().getPlayers()) for (Kept k : All.KEPT) keep(p, k, progress);
    }

    /** The keys of what is always there are only told to somebody new. */
    static boolean known(ServerPlayer p, String where) {
        return where.equals(WORLD) && p.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) > 20 * 60 * 5;
    }

    private static void keep(ServerPlayer p, Kept k, StoryProgress progress) {
        OwnRun<?>[] mine = {null, null}; // that of the world, one of a story
        progress.own(k.part).each(p.getUUID(), r -> mine[r.from(WORLD) ? 0 : 1] = r);
        OwnRun<?> run = mine[0];
        if (mine[1] != null) { // the story has its own rules
            if (run != null && !run.goesOn()) progress.own(k.part).stop(p, run.what.name());
            return;
        }
        if (!Ready.action(k.part)) return;
        Own want = k.rule == null || p.serverLevel().getGameRules().getBoolean(k.rule)
                ? k.usual.apply(progress.plays(p.getUUID()).orElse(null))
                : null;
        if (want == null || !want.on()) {
            if (run != null) progress.own(k.part).stop(p, run.what.name());
        } else if (run == null || !run.what.equals(want)) progress.own(p, want, WORLD);
    }
}
