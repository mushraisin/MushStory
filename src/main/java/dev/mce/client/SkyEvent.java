package dev.mce.client;

import dev.mce.runtime.timeline.Heavens;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Vector3f;

/** What the sky of a scene changes in the world as it is drawn (D186). */
public abstract class SkyEvent extends Event {
    /** Asks for the colour of the light that comes from the sky; {@code much} 0 leaves it alone. */
    public static final class Light extends SkyEvent {
        public final Vector3f color = new Vector3f(1);
        public float much;
        /** How much of the flat light around torches and the like goes away: lamps with shadows stand in for it (D235). */
        public float soft;
    }

    /** Skies are painted now, on what is bound; {@code view} says how the world is seen. */
    public static final class Paint extends SkyEvent {
        public final RenderLevelStageEvent view;

        public Paint(RenderLevelStageEvent view) {
            this.view = view;
        }
    }

    /** The world is drawn, light can be laid over it; the last passes of a shader pack are still to come. */
    public static final class Done extends SkyEvent {
        public final RenderLevelStageEvent view;

        public Done(RenderLevelStageEvent view) {
            this.view = view;
        }
    }

    /** Asks for the air of a scene, for the haze over what stands far away; null for the usual one. */
    public static final class Haze extends SkyEvent {
        public Heavens.Air air;
        public float much;
        /** Where straight ahead is in the scene. */
        public float yaw;
    }

    /** Asks whether the clouds of the game are left out. */
    public static final class Clouds extends SkyEvent {
        public boolean hidden;
        /** Something else is in the place of the sky: nothing of the usual one is painted. */
        public boolean other;
    }
}
