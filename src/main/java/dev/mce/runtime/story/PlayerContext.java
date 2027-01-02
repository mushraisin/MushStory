package dev.mce.runtime.story;

import dev.mce.MceServices;
import dev.mce.data.expr.EvalContext;
import dev.mce.data.expr.Value;
import dev.mce.data.model.IdOrTag;
import dev.mce.data.model.Target;
import dev.mce.data.model.Together;
import dev.mce.runtime.npc.Acquaintances;
import dev.mce.runtime.scene.AnchorStore;
import dev.mce.runtime.variables.VariableStore;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

/**
 * {@link EvalContext} for one player on the server, shared by dialogues, scenes and (later)
 * quests and triggers. Looks the player up on every call, so it survives a reconnect.
 */
public class PlayerContext implements EvalContext {
    protected final UUID player;
    private final Supplier<Optional<ServerPlayer>> online;
    private final VariableStore variables;
    private final Acquaintances acquaintances;
    private final BiConsumer<String, String> warn;

    public PlayerContext(
            UUID player,
            Supplier<Optional<ServerPlayer>> online,
            VariableStore variables,
            Acquaintances acquaintances,
            BiConsumer<String, String> warn) {
        this.player = player;
        this.online = online;
        this.variables = variables;
        this.acquaintances = acquaintances;
        this.warn = warn;
    }

    protected Optional<ServerPlayer> online() {
        return online.get();
    }

    @Override
    public Value variable(ResourceLocation id) {
        return variables.get(id, player).orElse(null);
    }

    @Override
    public boolean hasItem(ResourceLocation id, int count, boolean tag) {
        Optional<ServerPlayer> p = online();
        if (p.isEmpty()) return false;
        return Inventories.count(p.get(), new IdOrTag(id, tag)) >= count;
    }

    @Override
    public String questState(ResourceLocation quest) {
        return dev.mce.MceServices.get().quests().state(player, quest);
    }

    @Override
    public boolean objectiveDone(ResourceLocation quest, String objective) {
        return dev.mce.MceServices.get().quests().objectiveDone(player, quest, objective);
    }

    @Override
    public double distanceTo(Target target) {
        Optional<ServerPlayer> p = online();
        if (p.isEmpty()) return Double.MAX_VALUE;
        return switch (target) {
            case Target.Player me -> 0;
            case Target.Anchor a ->
                AnchorStore.get(p.get().server)
                        .find(a.name())
                        .filter(an -> an.dimension().equals(p.get().level().dimension()))
                        .map(an -> Math.sqrt(p.get().distanceToSqr(an.x(), an.y(), an.z())))
                        .orElse(Double.MAX_VALUE);
            default -> {
                warnOnce("distance_not_ready", "distance_to " + target + " works with NPC actors (M5)");
                yield Double.MAX_VALUE;
            }
        };
    }

    @Override
    public int playerCount(double range) {
        Optional<ServerPlayer> p = online();
        if (p.isEmpty()) return 0;
        if (range < 0) return p.get().server.getPlayerCount();
        double r2 = range * range;
        return (int) p.get().serverLevel().players().stream()
                .filter(o -> o.distanceToSqr(p.get()) <= r2)
                .count();
    }

    @Override
    public boolean knows(ResourceLocation npc) {
        return acquaintances.knows(player, npc);
    }

    @Override
    public boolean hasNote(ResourceLocation note) {
        return MceServices.get().notes().has(player, note);
    }

    @Override
    public boolean reached(ResourceLocation id) {
        return MceServices.get().progress().reached(player, id);
    }

    @Override
    public boolean seen(Optional<ResourceLocation> npc) {
        return online().filter(p -> MceServices.get().npcs().seen(p, npc)).isPresent();
    }

    @Override
    public double hour() {
        return online().map(p -> dev.mce.data.model.Hour.of(p.level().getDayTime()))
                .orElse(12.0);
    }

    @Override
    public String hero() {
        return hero(player);
    }

    private static String hero(java.util.UUID player) {
        return MceServices.get().progress().own("heroes").of(player, "") instanceof dev.mce.runtime.play.HeroesRun r
                ? r.who()
                : dev.mce.data.model.Hero.ME;
    }

    /** Which character of the story the player is now, empty when they are themselves. */
    public static java.util.Optional<net.minecraft.resources.ResourceLocation> played(java.util.UUID player) {
        return java.util.Optional.of(hero(player))
                .filter(h -> !h.equals(dev.mce.data.model.Hero.ME))
                .map(net.minecraft.resources.ResourceLocation::tryParse);
    }

    /** To somebody who is not near at all. */
    private static final int FAR = 9999;

    @Override
    public boolean now(String of, String what) {
        return online().filter(p -> Around.now(p, of, what)).isPresent();
    }

    @Override
    public boolean who(dev.mce.data.expr.Expr.Who w) {
        return online().filter(p -> Around.who(p, w)).isPresent();
    }

    @Override
    public boolean there(dev.mce.data.expr.Expr.There t) {
        return online().filter(p -> Around.there(p, t)).isPresent();
    }

    @Override
    public int level(String of, String what) {
        var number = online().map(p -> Around.number(p, of)).orElse(java.util.OptionalInt.empty());
        if (number.isPresent()) return number.getAsInt();
        if (of.equals("talked")) return StoryTold.of().talked(player, what);
        if (of.equals("away"))
            return online().map(p -> StoryTold.of().away(p, what)).orElse(StoryTold.NEVER);
        if (of.equals("score")) return online().map(p -> Around.score(p, what)).orElse(0);
        if (of.equals("since"))
            return online().map(p -> MceServices.get().triggers().since(p, ResourceLocation.parse(what)))
                    .orElse(FAR);
        if (of.equals("far_from"))
            return online().map(p -> MceServices.get()
                            .npcs()
                            .find(p, ResourceLocation.parse(what), 128)
                            .map(n -> Math.round(n.distanceTo(p)))
                            .orElse(FAR))
                    .orElse(FAR);
        if (of.equals("lens")) return dev.mce.runtime.play.Lenses.looks(player) ? 1 : 0;
        if (of.equals("lit")) return dev.mce.runtime.play.Handlights.shines(player) ? 1 : 0;
        if (of.equals("hidden") || of.equals("hunted")) return dev.mce.runtime.play.Hunts.level(of, player);
        if (of.startsWith("role_")) return online().map(p -> dev.mce.runtime.play.RoleBook.level(p, of, what)).orElse(0);
        if (of.equals("standing"))
            return (int) Math.round(MceServices.get().progress().folks().much(player, ResourceLocation.parse(what)));
        if (of.equals("bond"))
            return (int) Math.round(dev.mce.runtime.play.BondRun.of(player, ResourceLocation.parse(what)));
        return MceServices.get().progress().own(of).of(player, "")
                        instanceof dev.mce.runtime.play.Measured m
                ? m.level(what)
                : 0;
    }

    @Override
    public int loops() {
        int[] most = {0};
        MceServices.get()
                .progress()
                .own("loop")
                .each(player, r -> most[0] = Math.max(most[0], ((dev.mce.runtime.play.LoopRun) r).times()));
        return most[0];
    }

    @Override
    public boolean hasClue(String clue) {
        return MceServices.get().progress().own("clue").of(player, clue) != null;
    }

    @Override
    public boolean together(Optional<ResourceLocation> npc, Optional<Together> how) {
        return MceServices.get().npcs().pairs().is(player, npc, how)
                || how.isEmpty() && MceServices.get().progress().companions().goes(player, npc);
    }

    @Override
    public void warnOnce(String code, String detail) {
        warn.accept(code, detail);
    }
}
