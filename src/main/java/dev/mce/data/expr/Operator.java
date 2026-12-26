package dev.mce.data.expr;

import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Whitelisted operators (DATA_FORMAT §5.1). Nothing outside this list can be evaluated. */
public enum Operator {
    EQ("==", Kind.EQUALITY, 2, 2),
    NE("!=", Kind.EQUALITY, 2, 2),
    GT(">", Kind.COMPARE, 2, 2),
    GE(">=", Kind.COMPARE, 2, 2),
    LT("<", Kind.COMPARE, 2, 2),
    LE("<=", Kind.COMPARE, 2, 2),
    AND("and", Kind.LOGIC, 1, Integer.MAX_VALUE),
    OR("or", Kind.LOGIC, 1, Integer.MAX_VALUE),
    NOT("not", Kind.LOGIC, 1, 1),
    ADD("+", Kind.ARITH, 2, 2),
    SUB("-", Kind.ARITH, 2, 2),
    MUL("*", Kind.ARITH, 2, 2),
    DIV("/", Kind.ARITH, 2, 2),
    MOD("%", Kind.ARITH, 2, 2);

    public enum Kind {
        EQUALITY,
        COMPARE,
        LOGIC,
        ARITH
    }

    private static final Map<String, Operator> BY_SYMBOL =
            Arrays.stream(values()).collect(Collectors.toMap(o -> o.symbol, Function.identity()));

    public final String symbol;
    public final Kind kind;
    public final int minArgs;
    public final int maxArgs;

    Operator(String symbol, Kind kind, int minArgs, int maxArgs) {
        this.symbol = symbol;
        this.kind = kind;
        this.minArgs = minArgs;
        this.maxArgs = maxArgs;
    }

    public static Optional<Operator> bySymbol(String symbol) {
        return Optional.ofNullable(BY_SYMBOL.get(symbol));
    }
}
