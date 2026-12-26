package dev.mce.editor;

import dev.mce.client.ui.Projection;
import dev.mce.data.model.V3;
import dev.mce.runtime.anim.Touches;
import dev.mce.runtime.timeline.AnchorFrame;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** A body of a scene through the camera of the game (D45). */
record SceneSight(Screen s, Projection screen, AnchorFrame place, Touches.Body body) implements Sight {
    static Vec3 world(AnchorFrame place, V3 local) {
        V3 w = place.toWorld(local);
        return new Vec3(w.x(), w.y(), w.z());
    }

    @Override
    public float[] spot(Vector3f model) {
        Projection.Spot p = screen.of(s.width, s.height, world(place, body.toScene(model)));
        return p.behind() ? null : new float[] {s.width / 2f + p.x(), s.height / 2f + p.y()};
    }

    @Override
    public Vector3f from(double mx, double my) {
        return model(screen.eye());
    }

    @Override
    public Vector3f way(double mx, double my) {
        return model(screen.eye().add(screen.ray(mx / s.width, my / s.height)))
                .sub(model(screen.eye()))
                .normalize();
    }

    private Vector3f model(Vec3 at) {
        return body.toModel(place.toLocal(new V3(at.x, at.y, at.z)));
    }
}
