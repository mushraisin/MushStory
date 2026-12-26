package dev.mce.client;

import dev.mce.data.model.SceneDef;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.Pose;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.neoforged.bus.api.Event;

/**
 * Posted by the editor to show a scene draft on this client only (D21): the camera and screen
 * effects at one tick, or running from it. An empty scene ends the preview.
 */
public final class ScenePreviewEvent extends Event {
    /** What to show: {@code running} plays on from {@code tick}, otherwise the picture stands still. */
    public record Shot(
            SceneDef scene,
            AnchorFrame frame,
            Map<String, V3> places,
            int tick,
            boolean running,
            Consumer<Map<String, Touches.Body>> watch,
            int pointed,
            Map<String, String> texts,
            Supplier<Pose> from,
            String id) {
        public Shot(SceneDef scene, AnchorFrame frame, Map<String, V3> places, int tick, boolean running) {
            this(scene, frame, places, tick, running, b -> {}, -1, Map.of(), null, "");
        }

        /** The same, telling {@code watch} in every frame how the bodies are posed; the map changes later. */
        public Shot watched(Consumer<Map<String, Touches.Body>> watch) {
            return new Shot(scene, frame, places, tick, running, watch, pointed, texts, from, id);
        }

        /** The same, with the cursor on an answer of the choice at this moment; -1 for none. */
        public Shot pointed(int answer) {
            return new Shot(scene, frame, places, tick, running, watch, answer, texts, from, id);
        }

        /** The same, with words that are not saved yet. */
        public Shot worded(Map<String, String> texts) {
            return new Shot(scene, frame, places, tick, running, watch, pointed, texts, from, id);
        }

        /** The same, known as the scene it is a draft of: one that stands in the world is not there twice then. */
        public Shot named(String id) {
            return new Shot(scene, frame, places, tick, running, watch, pointed, texts, from, id);
        }

        /** The same, looked at from another place than the camera of the scene; without bars and effects (D184). */
        public Shot from(Supplier<Pose> eye) {
            return new Shot(scene, frame, places, tick, running, watch, pointed, texts, eye, id);
        }
    }

    private final Optional<Shot> shot;

    public ScenePreviewEvent(Optional<Shot> shot) {
        this.shot = shot;
    }

    public Optional<Shot> shot() {
        return shot;
    }
}
