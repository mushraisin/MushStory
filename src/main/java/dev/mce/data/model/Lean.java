package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * What the picture does while the cursor is near an answer (D36, DATA_FORMAT §7.6): a body plays an
 * animation or moves a hand, a thing shifts. The nearer the cursor, the more of it is seen.
 *
 * @param who an actor, {@code player} or a prop
 * @param to a character or a prop the hand goes to; {@code pos} is a place instead
 * @param move for a prop: how far it shifts, {@code rot} how far it turns
 * @param power how much of the way at most; below zero the hand goes away from there
 */
public record Lean(
        String who,
        Optional<ResourceLocation> anim,
        AnimDef.Part part,
        boolean mirror,
        Contact.Hand hand,
        Optional<String> to,
        Contact at,
        Optional<V3> pos,
        V3 offset,
        Optional<V3> move,
        Optional<V3> rot,
        float power) {

    public static final Codec<Lean> CODEC = StrictCodec.of(RecordCodecBuilder.<Lean>mapCodec(i -> i.group(
                    opt("who", Primitives.LOCAL, "player").forGetter(Lean::who),
                    opt("anim", Primitives.ID).forGetter(Lean::anim),
                    opt("part", AnimDef.Part.CODEC, AnimDef.Part.ALL).forGetter(Lean::part),
                    opt("mirror", Codec.BOOL, false).forGetter(Lean::mirror),
                    opt("hand", Contact.Hand.CODEC, Contact.Hand.RIGHT).forGetter(Lean::hand),
                    opt("to", Primitives.LOCAL).forGetter(Lean::to),
                    opt("at", Contact.CODEC, Contact.RIGHT_SHOULDER).forGetter(Lean::at),
                    opt("pos", V3.CODEC).forGetter(Lean::pos),
                    opt("offset", V3.CODEC, V3.ZERO).forGetter(Lean::offset),
                    opt("move", V3.CODEC).forGetter(Lean::move),
                    opt("rot", V3.CODEC).forGetter(Lean::rot),
                    opt("power", Primitives.floatRange(-1f, 1f), 1f).forGetter(Lean::power))
            .apply(i, Lean::new)));

    public boolean reaches() {
        return to.isPresent() || pos.isPresent();
    }
}
