package dev.mce.data.expr;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** Load-time type checking against variable declarations. Errors carry paths relative to the expression. */
public final class TypeChecker {

    /** Declared variables as the checker needs them. */
    public interface Vars {
        Optional<ExprType> typeOf(ResourceLocation id);

        /** Allowed values for enum variables, empty for other types. */
        Set<String> enumValues(ResourceLocation id);
    }

    public record Problem(String path, String message) {}

    private final Vars vars;
    private final List<Problem> problems = new ArrayList<>();

    private TypeChecker(Vars vars) {
        this.vars = vars;
    }

    /** Checks {@code e}; problems are returned, the expected type (BOOL for conditions) is enforced by the caller. */
    public static List<Problem> check(Expr e, Vars vars, ExprType expected) {
        TypeChecker c = new TypeChecker(vars);
        Optional<ExprType> t = c.type(e, "");
        if (t.isPresent()
                && expected != null
                && t.get() != expected
                && !(expected.numeric() && t.get().numeric())) {
            c.problem("", "expected " + name(expected) + " but expression is " + name(t.get()));
        }
        return List.copyOf(c.problems);
    }

    private Optional<ExprType> type(Expr e, String path) {
        return switch (e) {
            case Expr.Literal l -> Optional.of(l.value().type());
            case Expr.Var v -> varType(v.id(), path);
            case Expr.Flag f -> {
                Optional<ExprType> t = varType(f.id(), join(path, "id"));
                t.filter(x -> x != ExprType.BOOL)
                        .ifPresent(x -> problem(join(path, "id"), "flag() needs a bool variable"));
                yield Optional.of(ExprType.BOOL);
            }
            case Expr.HasItem h -> Optional.of(ExprType.BOOL);
            case Expr.ObjectiveDone d -> Optional.of(ExprType.BOOL);
            case Expr.QuestState q -> Optional.of(ExprType.STRING);
            case Expr.DistanceTo d -> Optional.of(ExprType.FLOAT);
            case Expr.PlayerCount c -> Optional.of(ExprType.INT);
            case Expr.Knows k -> Optional.of(ExprType.BOOL);
            case Expr.HasNote n -> Optional.of(ExprType.BOOL);
            case Expr.Hours h -> Optional.of(ExprType.BOOL);
            case Expr.Plays h -> Optional.of(ExprType.BOOL);
            case Expr.Looped l -> Optional.of(ExprType.BOOL);
            case Expr.Level l -> Optional.of(ExprType.INT);
            case Expr.Who w -> Optional.of(ExprType.BOOL);
            case Expr.Now n -> Optional.of(ExprType.BOOL);
            case Expr.There t -> Optional.of(ExprType.BOOL);
            case Expr.HasClue c -> Optional.of(ExprType.BOOL);
            case Expr.Reached r -> Optional.of(ExprType.BOOL);
            case Expr.Seen s -> Optional.of(ExprType.BOOL);
            case Expr.With w -> Optional.of(ExprType.BOOL);
            case Expr.Not n -> {
                expectBool(n.arg(), join(path, "not"));
                yield Optional.of(ExprType.BOOL);
            }
            case Expr.All a -> {
                for (int i = 0; i < a.args().size(); i++)
                    expectBool(a.args().get(i), join(path, "all") + "[" + i + "]");
                yield Optional.of(ExprType.BOOL);
            }
            case Expr.Any a -> {
                for (int i = 0; i < a.args().size(); i++)
                    expectBool(a.args().get(i), join(path, "any") + "[" + i + "]");
                yield Optional.of(ExprType.BOOL);
            }
            case Expr.Op op -> opType(op, path);
        };
    }

    private Optional<ExprType> opType(Expr.Op op, String path) {
        String argsPath = join(path, "args");
        List<Optional<ExprType>> types = new ArrayList<>();
        for (int i = 0; i < op.args().size(); i++) types.add(type(op.args().get(i), argsPath + "[" + i + "]"));
        if (types.stream().anyMatch(Optional::isEmpty)) {
            return op.op().kind == Operator.Kind.ARITH ? Optional.empty() : Optional.of(ExprType.BOOL);
        }
        List<ExprType> t = types.stream().map(Optional::get).toList();
        switch (op.op().kind) {
            case LOGIC -> {
                for (int i = 0; i < t.size(); i++) {
                    if (t.get(i) != ExprType.BOOL)
                        problem(argsPath + "[" + i + "]", op.op().symbol + " needs bool, got " + name(t.get(i)));
                }
                return Optional.of(ExprType.BOOL);
            }
            case EQUALITY -> {
                if (t.get(0) != t.get(1) && !(t.get(0).numeric() && t.get(1).numeric())) {
                    problem(path, "cannot compare " + name(t.get(0)) + " with " + name(t.get(1)));
                }
                checkEnumLiteral(op, path);
                return Optional.of(ExprType.BOOL);
            }
            case COMPARE -> {
                if (!t.get(0).numeric() || !t.get(1).numeric()) {
                    problem(path, op.op().symbol + " needs numbers, got " + name(t.get(0)) + " and " + name(t.get(1)));
                }
                return Optional.of(ExprType.BOOL);
            }
            case ARITH -> {
                if (!t.get(0).numeric() || !t.get(1).numeric()) {
                    problem(path, op.op().symbol + " needs numbers, got " + name(t.get(0)) + " and " + name(t.get(1)));
                    return Optional.empty();
                }
                return Optional.of(
                        t.get(0) == ExprType.INT && t.get(1) == ExprType.INT ? ExprType.INT : ExprType.FLOAT);
            }
        }
        return Optional.empty();
    }

    // "weather_mood" == "stromy" type-checks as string == string; catch the typo against the enum.
    private void checkEnumLiteral(Expr.Op op, String path) {
        Expr a = op.args().get(0);
        Expr b = op.args().get(1);
        if (b instanceof Expr.Var) {
            Expr tmp = a;
            a = b;
            b = tmp;
        }
        if (a instanceof Expr.Var v && b instanceof Expr.Literal l && l.value() instanceof Value.Str s) {
            Set<String> allowed = vars.enumValues(v.id());
            if (!allowed.isEmpty() && !allowed.contains(s.value())) {
                problem(path, "'" + s.value() + "' is not a value of " + v.id() + " " + allowed);
            }
        }
    }

    private void expectBool(Expr e, String path) {
        type(e, path).filter(t -> t != ExprType.BOOL).ifPresent(t -> problem(path, "expected bool, got " + name(t)));
    }

    private Optional<ExprType> varType(ResourceLocation id, String path) {
        Optional<ExprType> t = vars.typeOf(id);
        if (t.isEmpty()) problem(path, "unknown variable " + id);
        return t;
    }

    private void problem(String path, String message) {
        problems.add(new Problem(path, message));
    }

    private static String join(String path, String seg) {
        return path.isEmpty() ? seg : path + "." + seg;
    }

    private static String name(ExprType t) {
        return t.name().toLowerCase(java.util.Locale.ROOT);
    }
}
