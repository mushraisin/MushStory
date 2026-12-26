package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** One answer of a choice node (DATA_FORMAT §6, Option table). */
public record ChoiceOption(
        String text,
        String next,
        Optional<ResourceLocation> icon,
        Optional<Expr> require,
        boolean showDisabled,
        Optional<String> disabledReason,
        boolean once,
        List<Action> consequences,
        Optional<Gesture> by) {

    public static final Codec<ChoiceOption> CODEC =
            StrictCodec.of(RecordCodecBuilder.<ChoiceOption>mapCodec(i -> i.group(
                                    opt("text", Primitives.TEXT_KEY, "").forGetter(ChoiceOption::text),
                                    req("next", Primitives.LOCAL).forGetter(ChoiceOption::next),
                                    opt("icon", Primitives.ID).forGetter(ChoiceOption::icon),
                                    opt("require", ExprCodec.CODEC).forGetter(ChoiceOption::require),
                                    opt("showDisabled", Codec.BOOL, false).forGetter(ChoiceOption::showDisabled),
                                    opt("disabledReason", Primitives.TEXT_KEY).forGetter(ChoiceOption::disabledReason),
                                    opt("once", Codec.BOOL, false).forGetter(ChoiceOption::once),
                                    opt("consequences", IndexedListCodec.of(Action.CODEC), List.<Action>of())
                                            .forGetter(ChoiceOption::consequences),
                                    opt("by", Gesture.CODEC).forGetter(ChoiceOption::by))
                            .apply(i, ChoiceOption::new))
                    .validate(o -> o.text.isEmpty() && o.by.isEmpty()
                            ? DataResult.error(() -> "text: an answer needs words or \"by\"")
                            : DataResult.success(o)));

    /** The words of the author, or what the gesture is called. */
    public String words() {
        return text.isEmpty() ? by.map(Gesture::words).orElse("") : text;
    }
}
