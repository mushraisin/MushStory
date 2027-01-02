package dev.mce.runtime.story;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.mce.MceServices;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.model.Action;
import dev.mce.data.model.StepDone;
import dev.mce.data.model.Camp;
import dev.mce.data.model.Journey;
import dev.mce.data.model.Own;
import dev.mce.data.model.Play;
import dev.mce.data.model.V3;
import dev.mce.runtime.npc.Leaning;
import dev.mce.runtime.npc.NpcPlaces;
import dev.mce.runtime.npc.Stands;
import java.util.List;
import java.util.Optional;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Runs {@link Action.Kit}: notes, titles, locks, doors, blocks, sounds and functions (D42). */
final class KitActions {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Actions");

    private KitActions() {}

    private static void play(ServerPlayer p, Play action, String where) {
        var story = MceServices.get().progress();
        switch (action) {
            case Camp.Bond b -> {
                // the same words said once more change nothing
                if (story.once().take(p, StoryOnce.key(where, b), b.often().orElseGet(() -> StoryOnce.usual(where))))
                    story.own(p, b, where);
            }
            case dev.mce.data.model.Standing s -> {
                if (story.once().take(p, StoryOnce.key(where, s), s.often().orElseGet(() -> StoryOnce.usual(where)))) story.folks().run(p, s);
            }
            case Own o -> story.own(p, o, where);
            case dev.mce.data.model.Mover m -> dev.mce.runtime.scene.Movers.run(p, m, where);
            case Play.Companion c -> story.companions().start(p, c, where);
            case Play.CompanionStop c -> story.companions().stop(p, c.npc());
            case Play.Duel d -> story.duels().start(p, d, where);
            case Play.Skills s -> story.defence().set(p, s, where);
            case Play.Run r -> story.chases().start(p, r, where);
            case Play.Boss b -> story.fights().start(p, b, where);
        }
    }

    static void run(ServerPlayer p, Action.Kit action, String where) {
        switch (action) {
            case Action.Note n -> {
                if (!MceServices.get().notes().give(p, n.note(), n.open()))
                    LOGGER.warn("Unknown note {} in {}", n.note(), where);
            }
            case Action.Chapter c -> {
                if (!MceServices.get().progress().chapter(p, c.chapter()))
                    LOGGER.warn("Chapter {} is unknown or still closed in {}", c.chapter(), where);
            }
            case Action.Ending e -> {
                if (!MceServices.get().progress().ending(p, e.ending()))
                    LOGGER.warn("Unknown ending {} in {}", e.ending(), where);
            }
            case Action.Later l -> MceServices.get().progress().later(p, l, where);
            case Action.Random r -> Actions.run(p, pick(r.chances(), p.getRandom()), where);
            case Action.Timer t -> MceServices.get().progress().timer(p, t, where);
            case Action.Move m -> MceServices.get().progress().moves().start(p, m, where);
            case Action.MoveFree m -> MceServices.get().progress().moves().stop(p, m.blend());
            case Action.Heart h -> MceServices.get().progress().heart(p, h);
            case Play x -> play(p, x, where);
            case StepDone d -> Steps.done(p, d);
            case Action.HeartStop h -> MceServices.get().progress().heartStop(p, h.blend());
            case Action.TimerStop t -> MceServices.get().progress().timerStop(p, t.name(), where);
            case Action.Shop s -> MceServices.get().progress().shops().open(p, s, where);
            case Action.Check c -> {
                boolean yes =
                        Evaluator.test(c.condition(), MceServices.get().npcs().context(p));
                Actions.run(p, yes ? c.then() : c.otherwise(), where);
            }
            case Action.Once o -> {
                boolean yes = MceServices.get().progress().once().take(p, StoryOnce.key(where, o), o.often());
                Actions.run(p, yes ? o.actions() : o.otherwise(), where);
            }
            case Action.Act a -> act(p, a, where);
            case Action.Walk w ->
                at(p, w.pos(), w.anchor(), where).ifPresent(at -> {
                    Runnable then = () -> {
                        if (!p.hasDisconnected()) Actions.run(p, w.then(), where);
                    };
                    if (MceServices.get().npcs().walk(p, w.npc(), at.pos(), w.speed(), then)) return;
                    // too far away for anybody to see the way
                    if (NpcPlaces.far(p, w.npc()).isPresent()) Stands.run(p, Journey.Stand.at(w), where, then);
                    else LOGGER.warn("Nobody like {} is there in {}", w.npc(), where);
                });
            case Journey.Stand s -> Stands.run(p, s, where);
            case Journey.Word w -> MceServices.get().locks().ask(p, w, where);
            case Journey.Wear w ->
                MceServices.get()
                        .npcs()
                        .find(p, w.npc(), 128)
                        .ifPresentOrElse(
                                n -> n.wears(w.wears()), () -> LOGGER.warn("Nobody like {} is near in {}", w.npc(), where));
            case Journey.Face f ->
                MceServices.get()
                        .npcs()
                        .find(p, f.npc(), 128)
                        .ifPresentOrElse(
                                n -> n.face.tells(f), () -> LOGGER.warn("Nobody like {} is near in {}", f.npc(), where));
            case Journey.Dress d -> MceServices.get().progress().clothes().change(p, d, where);
            case Journey.Signal s -> MceServices.get().triggers().signal(p, s);
            case Action.Words w -> Titles.words(p, w);
            case Action.Title t -> Titles.show(p, t.text(), t.sub(), t.ticks(), t.look());
            case Action.Effect e -> effect(p, e, where);
            case Action.Music m -> MceServices.get().progress().music(p, m);
            case Action.Filter f -> MceServices.get().progress().picture(p, f);
            case Action.Examine e -> MceServices.get().locks().show(p, e, where);
            case Action.Code c -> MceServices.get().locks().ask(p, c, where);
            case Action.Door d ->
                at(p, d.pos(), d.anchor(), where)
                        .ifPresent(at -> world().change(
                                        at.level(),
                                        BlockPos.containing(at.pos()),
                                        where,
                                        () -> door(p, at, d.open(), where)));
            case Action.Block b ->
                at(p, b.pos(), b.anchor(), where)
                        .ifPresent(at -> world().change(
                                        at.level(),
                                        BlockPos.containing(at.pos()),
                                        where,
                                        () -> block(at, b.block(), where)));
            case Action.Sound s ->
                p.playNotifySound(
                        SoundEvent.createVariableRangeEvent(s.sound()), SoundSource.NEUTRAL, s.volume(), s.pitch());
            case Action.Function f -> function(p, f, where);
        }
    }

    static List<Action> pick(List<Action.Chance> all, RandomSource random) {
        int at = random.nextInt(all.stream().mapToInt(Action.Chance::chance).sum());
        for (Action.Chance c : all) if ((at -= c.chance()) < 0) return c.actions();
        return List.of();
    }

    private static StoryWorld world() {
        return MceServices.get().progress().world();
    }

    private static void act(ServerPlayer p, Action.Act a, String where) {
        if (a.npc().isEmpty()) {
            var all = MceServices.get().animations();
            a.anim().ifPresentOrElse(anim -> all.play(p, anim, a.loop(), 1), () -> all.stop(p));
            return;
        }
        var npc = MceServices.get().npcs().find(p, a.npc().get(), 128);
        if (npc.isEmpty()) LOGGER.warn("Nobody like {} is near in {}", a.npc().get(), where);
        npc.ifPresent(n -> {
            if (n.directed instanceof Leaning l && a.anim().isEmpty()) l.stop();
            a.anim().ifPresentOrElse(x -> Leaning.show(n, x, a.loop()), n::stopAnimation);
        });
    }

    private static Optional<Travel.Spot> at(ServerPlayer p, V3 pos, Optional<String> anchor, String where) {
        Optional<Travel.Spot> spot = Travel.spot(p, pos, anchor);
        if (spot.isEmpty()) LOGGER.warn("Unset anchor {} in {}", anchor.orElse(""), where);
        return spot;
    }

    private static void effect(ServerPlayer p, Action.Effect e, String where) {
        var effects = MceServices.get().effects();
        if (!effects.exists(e.effect())) {
            LOGGER.warn("Unknown effect {} in {}", e.effect(), where);
            return;
        }
        int ticks = e.ticks().orElse(0);
        V3 pos = e.pos().orElse(V3.ZERO);
        if (e.npc().isPresent() || e.anchor().isEmpty() && e.pos().isEmpty()) {
            Optional<? extends Entity> who = e.npc().isEmpty()
                    ? Optional.of(p)
                    : MceServices.get().npcs().find(p, e.npc().get(), 64);
            if (who.isEmpty())
                LOGGER.warn("Nobody like {} is near in {}", e.npc().get(), where);
            who.ifPresent(
                    w -> effects.on(w, e.effect(), e.at(), new Vec3(pos.x(), pos.y(), pos.z()), ticks, e.scale()));
            return;
        }
        if (e.anchor().isEmpty()) { // before the eyes of the player: forward, up, right
            Vec3 ahead = Vec3.directionFromRotation(0, p.getYRot());
            Vec3 at = p.position().add(ahead.scale(pos.x())).add(-ahead.z * pos.z(), pos.y(), ahead.x * pos.z());
            effects.at(p.serverLevel(), e.effect(), at, p.getYRot(), ticks, e.scale());
            return;
        }
        at(p, pos, e.anchor(), where)
                .ifPresent(at -> effects.at(at.level(), e.effect(), at.pos(), p.getYRot(), ticks, e.scale()));
    }

    private static void door(ServerPlayer p, Travel.Spot at, boolean open, String where) {
        BlockPos pos = BlockPos.containing(at.pos());
        BlockState state = at.level().getBlockState(pos);
        if (!state.hasProperty(BlockStateProperties.OPEN)) {
            LOGGER.warn("No door at {} in {}", pos.toShortString(), where);
            return;
        }
        if (state.getValue(BlockStateProperties.OPEN) == open) return;
        if (state.getBlock() instanceof DoorBlock door) {
            door.setOpen(p, at.level(), state, pos, open); // both halves
        } else {
            at.level().setBlock(pos, state.setValue(BlockStateProperties.OPEN, open), Block.UPDATE_ALL);
        }
        SoundEvent sound = open ? SoundEvents.IRON_DOOR_OPEN : SoundEvents.IRON_DOOR_CLOSE;
        at.level().playSound(null, pos, sound, SoundSource.BLOCKS, 1, 1);
    }

    private static void block(Travel.Spot at, String block, String where) {
        try {
            BlockState state = BlockStateParser.parseForBlock(at.level().holderLookup(Registries.BLOCK), block, false)
                    .blockState()
                    .rotate(at.turn());
            at.level().setBlock(BlockPos.containing(at.pos()), state, Block.UPDATE_ALL);
        } catch (CommandSyntaxException e) {
            LOGGER.warn("Bad block {} in {}: {}", block, where, e.getMessage());
        }
    }

    private static void function(ServerPlayer p, Action.Function f, String where) {
        var functions = p.server.getFunctions();
        functions
                .get(f.function())
                .ifPresentOrElse(
                        fn -> functions.execute(
                                fn,
                                p.createCommandSourceStack().withPermission(2).withSuppressedOutput()),
                        () -> LOGGER.warn("Unknown function {} in {}", f.function(), where));
    }
}
