package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.Optional;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;

/**
 * How a body moves when nothing else is asked of it (D144): an animation for each thing it does. An empty one is as
 * the mod has it, {@code mce:none} is as the game has it.
 *
 * @param on false: everything is as the game has it
 * @param lively shifts the weight, looks about and makes small movements while it only stands (D164)
 * @param mood what is on the face while nothing else is (D253)
 * @param air a jump or a fall; its keys go from flying up to falling down, not with the time
 */
public record Manner(
        boolean on,
        Optional<ResourceLocation> idle,
        Optional<ResourceLocation> walk,
        Optional<ResourceLocation> run,
        Optional<ResourceLocation> sneak,
        Optional<ResourceLocation> air,
        Optional<ResourceLocation> climb,
        Optional<ResourceLocation> water,
        boolean lively,
        Optional<Enums.Mood> mood) {
    private static final Optional<ResourceLocation> NO = Optional.empty();
    public static final Manner USUAL = new Manner(true, NO, NO, NO, NO, NO, NO, NO, true, Optional.empty());

    /** Somebody who only stands like this. */
    public static Manner standing(Optional<ResourceLocation> idle) {
        return of(idle, NO, NO, true);
    }

    public static Manner of(
            Optional<ResourceLocation> idle,
            Optional<ResourceLocation> walk,
            Optional<ResourceLocation> run,
            boolean lively) {
        return of(idle, walk, run, lively, Optional.empty());
    }

    private static Manner of(
            Optional<ResourceLocation> idle,
            Optional<ResourceLocation> walk,
            Optional<ResourceLocation> run,
            boolean lively,
            Optional<Enums.Mood> mood) {
        return new Manner(true, idle, walk, run, NO, NO, NO, NO, lively, mood);
    }

    /** Stands or goes in a way of its own: bent, limping, proud. */
    public boolean own() {
        return idle.isPresent() || walk.isPresent();
    }

    public Stream<ResourceLocation> all() {
        return Stream.of(idle, walk, run, sneak, air, climb, water).flatMap(Optional::stream);
    }

    /** Of a character: fields of the character itself. */
    static final MapCodec<Manner> NPC = RecordCodecBuilder.mapCodec(i -> i.group(
                    opt("idle", Primitives.ID).forGetter(Manner::idle),
                    opt("walk", Primitives.ID).forGetter(Manner::walk),
                    opt("run", Primitives.ID).forGetter(Manner::run),
                    opt("lively", Codec.BOOL, true).forGetter(Manner::lively),
                    opt("mood", Enums.Mood.CODEC).forGetter(Manner::mood))
            .apply(i, Manner::of));

    /** Of the player. */
    public static final Codec<Manner> CODEC = StrictCodec.of(RecordCodecBuilder.<Manner>mapCodec(i -> i.group(
                    opt("on", Codec.BOOL, true).forGetter(Manner::on),
                    opt("idle", Primitives.ID).forGetter(Manner::idle),
                    opt("walk", Primitives.ID).forGetter(Manner::walk),
                    opt("run", Primitives.ID).forGetter(Manner::run),
                    opt("sneak", Primitives.ID).forGetter(Manner::sneak),
                    opt("air", Primitives.ID).forGetter(Manner::air),
                    opt("climb", Primitives.ID).forGetter(Manner::climb),
                    opt("water", Primitives.ID).forGetter(Manner::water),
                    opt("lively", Codec.BOOL, true).forGetter(Manner::lively))
            .apply(
                    i,
                    (on, idle, walk, run, sneak, air, climb, water, lively) ->
                            new Manner(on, idle, walk, run, sneak, air, climb, water, lively, Optional.empty()))));
}
