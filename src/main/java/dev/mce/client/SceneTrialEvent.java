package dev.mce.client;

import net.neoforged.bus.api.Event;

/** The editor starts a scene to try it out (D191): only such a scene can be wound, or all of them with the switch. */
public final class SceneTrialEvent extends Event {
    private final String scene;

    public SceneTrialEvent(String scene) {
        this.scene = scene;
    }

    public String scene() {
        return scene;
    }

    /** The switch of the editor: scenes that the story starts can be wound too. */
    public static final class Always extends Event {
        private final boolean change;
        private boolean on;

        private Always(boolean change, boolean on) {
            this.change = change;
            this.on = on;
        }

        /** Asks how it stands. */
        public static Always ask() {
            return new Always(false, false);
        }

        public static Always set(boolean on) {
            return new Always(true, on);
        }

        public boolean change() {
            return change;
        }

        public boolean on() {
            return on;
        }

        public void answer(boolean on) {
            this.on = on;
        }
    }
}
