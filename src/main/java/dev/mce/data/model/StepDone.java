package dev.mce.data.model;

/** The game tells a script that the player is through with one of its steps (D215); nobody writes it by hand. */
public record StepDone(String step, boolean lost) implements Action.Kit {
    public String type() {
        return "step_done";
    }
}
