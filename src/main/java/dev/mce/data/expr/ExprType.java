package dev.mce.data.expr;

/** Static types of the expression language. Enum variables are STRING with a value set. */
public enum ExprType {
    BOOL,
    INT,
    FLOAT,
    STRING;

    public boolean numeric() {
        return this == INT || this == FLOAT;
    }
}
