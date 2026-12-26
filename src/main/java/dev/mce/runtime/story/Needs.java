package dev.mce.runtime.story;

import dev.mce.MceServices;
import dev.mce.data.expr.EvalContext;
import dev.mce.data.expr.Evaluator;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.Operator;
import dev.mce.data.expr.Value;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.Ties;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;

/** Says in short why something is closed, as a text key; {@code key|another} puts one text into the other (D176). */
public final class Needs {
    private Needs() {}

    /** The first thing that is missing; nothing when it cannot be said in a word or two. */
    public static Optional<String> of(Expr e, EvalContext facts) {
        if (Evaluator.test(e, facts)) return Optional.empty();
        return switch (e) {
            case Expr.All a -> first(a.args(), facts);
            case Expr.Any a -> first(a.args(), facts);
            case Expr.HasItem h when !h.tag() ->
                BuiltInRegistries.ITEM.getOptional(h.item()).map(i -> "mce.need.item|" + i.getDescriptionId());
            case Expr.Op o when o.args().size() == 2 -> compared(o.op(), o.args().get(0), o.args().get(1));
            case Expr.Hours h -> Optional.of("mce.need.hours|" + clock(h.from()) + "|" + clock(h.to()));
            case Expr.Now n when n.of().equals("weather") -> Optional.of("mce.need.weather." + n.what());
            case Expr.Now n when n.of().matches("holds|wears") && !n.what().startsWith("#") ->
                BuiltInRegistries.ITEM
                        .getOptional(ResourceLocation.tryParse(n.what()))
                        .map(i -> "mce.need." + n.of() + "|" + i.getDescriptionId());
            default -> Optional.empty();
        };
    }

    private static Optional<String> first(List<Expr> all, EvalContext facts) {
        return all.stream().flatMap(x -> of(x, facts).stream()).findFirst();
    }

    private static String clock(double hour) {
        int minutes = (int) Math.round(hour * 60);
        return String.format(Locale.ROOT, "%d:%02d", minutes / 60, minutes % 60);
    }

    /** Closer to somebody than now: the name of the step where it begins. */
    private static Optional<String> compared(Operator op, Expr what, Expr to) {
        if (!(what instanceof Expr.Level l) || !l.of().equals("bond")) return Optional.empty();
        if (op != Operator.GE && op != Operator.GT) return Optional.of("mce.need.farther");
        double much = to instanceof Expr.Literal(Value v)
                ? v instanceof Value.Int i ? i.value() : v instanceof Value.Flt f ? f.value() : 0
                : 0;
        return Optional.of("mce.need.bond|" + ties(ResourceLocation.parse(l.what())).called(much));
    }

    public static Ties ties(ResourceLocation npc) {
        return MceServices.get().npcs().def(npc).map(NpcDef::ties).orElse(Ties.NONE);
    }
}
