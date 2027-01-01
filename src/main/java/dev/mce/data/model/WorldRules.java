package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;

/**
 * What holds for a player as long as they are in a world (D254). They stand among the fields of a {@link RealmDef} for that
 * world, and among those of the project for all others. What is not said is asked there, and then it is as in the game.
 *
 * @param spawn where one comes back to after a death; without it where one arrives
 * @param comes where one arrives
 * @param death whether one comes back in this world
 * @param beds a bed slept in here, or a place the story has chosen here, goes before
 * @param keeps what happens to the things of somebody who dies
 * @param xp whether the experience stays; without it as the things do
 * @param abyss what the void does
 * @param below from this height down is the void; without it: where there is no ground at all
 * @param hurt so many half hearts it costs to be brought back from there
 * @param starve whether one gets hungry here
 * @param builds whether blocks can be broken and placed
 * @param revived happens after a death, when the player is back
 */
public record WorldRules(
        Optional<String> spawn,
        Optional<Comes> comes,
        Optional<Death> death,
        Optional<Boolean> beds,
        Optional<Keeps> keeps,
        Optional<Boolean> xp,
        Optional<Abyss> abyss,
        Optional<Integer> below,
        Optional<Integer> hurt,
        Optional<Boolean> fall,
        Optional<Boolean> pvp,
        Optional<Boolean> starve,
        Optional<Boolean> monsters,
        Optional<Boolean> builds,
        Optional<Mode> mode,
        List<Action> revived) {

    public enum Comes {
        /** Always at the same place. */
        SPAWN("spawn"),
        /** Where they left it. */
        LAST("last");

        public final String id;

        Comes(String id) {
            this.id = id;
        }
    }

    public enum Death {
        HERE("here"),
        /** At the last bed, else where the usual world begins. */
        GAME("game");

        public final String id;

        Death(String id) {
            this.id = id;
        }
    }

    public enum Keeps {
        DROP("drop"),
        ALL("all"),
        /** What is at hand and worn. */
        WORN("worn"),
        /** Nothing is left of them. */
        LOSE("lose");

        public final String id;

        Keeps(String id) {
            this.id = id;
        }
    }

    public enum Abyss {
        DEATH("death"),
        SPAWN("spawn"),
        /** To the ground they have left. */
        BACK("back");

        public final String id;

        Abyss(String id) {
            this.id = id;
        }
    }

    public enum Mode {
        SURVIVAL("survival"),
        ADVENTURE("adventure");

        public final String id;

        Mode(String id) {
            this.id = id;
        }
    }

    public static final WorldRules NONE = new WorldRules(
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
            Optional.empty(), Optional.empty(), Optional.empty(), List.of());

    /** @param all what holds where nothing else is said; a place to come back to is not taken from there */
    public WorldRules over(WorldRules all) {
        return new WorldRules(
                spawn,
                comes.or(all::comes),
                death.or(all::death),
                beds.or(all::beds),
                keeps.or(all::keeps),
                xp.or(() -> keeps.isPresent() ? Optional.empty() : all.xp),
                abyss.or(all::abyss),
                below.or(() -> abyss.isPresent() ? Optional.empty() : all.below),
                hurt.or(() -> abyss.isPresent() ? Optional.empty() : all.hurt),
                fall.or(all::fall),
                pvp.or(all::pvp),
                starve.or(all::starve),
                monsters.or(all::monsters),
                builds.or(all::builds),
                mode.or(all::mode),
                revived.isEmpty() ? all.revived : revived);
    }

    static final MapCodec<WorldRules> MAP = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("spawn", Primitives.ANCHOR).forGetter(WorldRules::spawn),
                    opt("comes", Primitives.enumOf(Comes.values(), o -> o.id)).forGetter(WorldRules::comes),
                    opt("death", Primitives.enumOf(Death.values(), o -> o.id)).forGetter(WorldRules::death),
                    opt("beds", Codec.BOOL).forGetter(WorldRules::beds),
                    opt("keeps", Primitives.enumOf(Keeps.values(), o -> o.id)).forGetter(WorldRules::keeps),
                    opt("xp", Codec.BOOL).forGetter(WorldRules::xp),
                    opt("abyss", Primitives.enumOf(Abyss.values(), o -> o.id)).forGetter(WorldRules::abyss),
                    opt("below", Primitives.intRange(-2032, 2032)).forGetter(WorldRules::below),
                    opt("hurt", Primitives.intRange(0, 1000)).forGetter(WorldRules::hurt),
                    opt("fall", Codec.BOOL).forGetter(WorldRules::fall),
                    opt("pvp", Codec.BOOL).forGetter(WorldRules::pvp),
                    opt("starve", Codec.BOOL).forGetter(WorldRules::starve),
                    opt("monsters", Codec.BOOL).forGetter(WorldRules::monsters),
                    opt("builds", Codec.BOOL).forGetter(WorldRules::builds),
                    opt("mode", Primitives.enumOf(Mode.values(), o -> o.id)).forGetter(WorldRules::mode),
                    opt("revived", Codec.lazyInitialized(() -> KitCodecs.NESTED), List.<Action>of()).forGetter(WorldRules::revived))
            .apply(i, WorldRules::new));
}
