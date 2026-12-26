package dev.mce.runtime.play;

/** Something of a player that conditions can ask about: {@link dev.mce.data.expr.Expr.Level}. */
public interface Measured {
    /** @param what a part of it, or empty */
    int level(String what);
}
