package dev.mce.data.expr;

import dev.mce.data.model.Hour;
import java.util.List;

/**
 * Pure interpreter for {@link Expr}. Expressions are type-checked at load, so type mismatches
 * here mean a bug or a hot-swapped pack: we warn once and fall back to false/0 instead of
 * throwing, because a story condition must never crash the server (pillar 6).
 */
public final class Evaluator {
    private Evaluator() {}

    public static boolean test(Expr e, EvalContext ctx) {
        return eval(e, ctx).asBool();
    }

    public static Value eval(Expr e, EvalContext ctx) {
        return switch (e) {
            case Expr.Literal l -> l.value();
            case Expr.Var v -> {
                Value value = ctx.variable(v.id());
                if (value == null) {
                    ctx.warnOnce("unknown_variable", v.id().toString());
                    yield Value.FALSE;
                }
                yield value;
            }
            case Expr.Flag f -> Value.of(ctx.variable(f.id()) instanceof Value.Bool b && b.value());
            case Expr.HasItem h -> Value.of(ctx.hasItem(h.item(), h.count(), h.tag()));
            case Expr.QuestState q -> new Value.Str(ctx.questState(q.quest()));
            case Expr.ObjectiveDone d -> Value.of(ctx.objectiveDone(d.quest(), d.objective()));
            case Expr.DistanceTo d -> new Value.Flt(ctx.distanceTo(d.target()));
            case Expr.PlayerCount c -> new Value.Int(ctx.playerCount(c.range()));
            case Expr.Knows k -> Value.of(ctx.knows(k.npc()));
            case Expr.HasNote n -> Value.of(ctx.hasNote(n.note()));
            case Expr.Reached r -> Value.of(ctx.reached(r.id()));
            case Expr.Seen s -> Value.of(ctx.seen(s.npc()));
            case Expr.Hours h -> Value.of(Hour.between(ctx.hour(), h.from(), h.to()));
            case Expr.Plays h -> Value.of(ctx.hero().equals(h.hero()));
            case Expr.Looped l -> Value.of(ctx.loops() >= l.times());
            case Expr.Level l -> new Value.Int(ctx.level(l.of(), l.what()));
            case Expr.Who w -> Value.of(ctx.who(w));
            case Expr.Now n -> Value.of(ctx.now(n.of(), n.what()));
            case Expr.There t -> Value.of(ctx.there(t));
            case Expr.HasClue c -> Value.of(ctx.hasClue(c.clue()));
            case Expr.With w -> Value.of(ctx.together(w.npc(), w.how()));
            case Expr.Not n -> Value.of(!test(n.arg(), ctx));
            case Expr.All a -> Value.of(all(a.args(), ctx));
            case Expr.Any a -> Value.of(any(a.args(), ctx));
            case Expr.Op op -> op(op, ctx);
        };
    }

    private static boolean all(List<Expr> args, EvalContext ctx) {
        for (Expr x : args) if (!test(x, ctx)) return false;
        return true;
    }

    private static boolean any(List<Expr> args, EvalContext ctx) {
        for (Expr x : args) if (test(x, ctx)) return true;
        return false;
    }

    private static Value op(Expr.Op op, EvalContext ctx) {
        List<Expr> args = op.args();
        switch (op.op()) {
            case AND:
                return Value.of(all(args, ctx));
            case OR:
                return Value.of(any(args, ctx));
            case NOT:
                return Value.of(!test(args.get(0), ctx));
            default:
                break;
        }
        Value a = eval(args.get(0), ctx);
        Value b = eval(args.get(1), ctx);
        boolean numeric = a.type().numeric() && b.type().numeric();
        return switch (op.op().kind) {
            case EQUALITY -> {
                boolean eq = numeric ? a.asDouble() == b.asDouble() : a.equals(b);
                yield Value.of(op.op() == Operator.EQ ? eq : !eq);
            }
            case COMPARE -> {
                if (!numeric) yield mismatch(op, ctx, Value.FALSE);
                int c = Double.compare(a.asDouble(), b.asDouble());
                yield Value.of(
                        switch (op.op()) {
                            case GT -> c > 0;
                            case GE -> c >= 0;
                            case LT -> c < 0;
                            default -> c <= 0;
                        });
            }
            case ARITH -> numeric ? arith(op.op(), a, b, ctx) : mismatch(op, ctx, new Value.Int(0));
            case LOGIC -> throw new IllegalStateException("handled above");
        };
    }

    private static Value arith(Operator op, Value a, Value b, EvalContext ctx) {
        if (a instanceof Value.Int x && b instanceof Value.Int y) {
            long l = x.value();
            long r = y.value();
            if ((op == Operator.DIV || op == Operator.MOD) && r == 0) {
                ctx.warnOnce("division_by_zero", op.symbol);
                return new Value.Int(0);
            }
            return new Value.Int(
                    switch (op) {
                        case ADD -> l + r;
                        case SUB -> l - r;
                        case MUL -> l * r;
                        case DIV -> l / r; // truncates toward zero, as DATA_FORMAT §5.1 says
                        default -> l % r;
                    });
        }
        double l = a.asDouble();
        double r = b.asDouble();
        if ((op == Operator.DIV || op == Operator.MOD) && r == 0) {
            ctx.warnOnce("division_by_zero", op.symbol);
            return new Value.Flt(0);
        }
        return new Value.Flt(
                switch (op) {
                    case ADD -> l + r;
                    case SUB -> l - r;
                    case MUL -> l * r;
                    case DIV -> l / r;
                    default -> l % r;
                });
    }

    private static Value mismatch(Expr.Op op, EvalContext ctx, Value fallback) {
        ctx.warnOnce("type_mismatch", op.op().symbol);
        return fallback;
    }
}
