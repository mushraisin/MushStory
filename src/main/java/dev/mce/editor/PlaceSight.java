package dev.mce.editor;

import dev.mce.client.ui.Projection;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** The space of a scene itself through the camera of the game (D52): for handles of things and characters. */
record PlaceSight(Screen s, Projection screen, AnchorFrame place) implements Sight {
    @Override
    public float[] spot(Vector3f at) {
        V3 w = place.toWorld(new V3(at.x, at.y, at.z));
        Projection.Spot p = screen.of(s.width, s.height, new Vec3(w.x(), w.y(), w.z()));
        return p.behind() ? null : new float[] {s.width / 2f + p.x(), s.height / 2f + p.y()};
    }

    @Override
    public Vector3f from(double mx, double my) {
        return local(screen.eye());
    }

    @Override
    public Vector3f way(double mx, double my) {
        return local(screen.eye().add(screen.ray(mx / s.width, my / s.height)))
                .sub(local(screen.eye()))
                .normalize();
    }

    private Vector3f local(Vec3 at) {
        V3 v = place.toLocal(new V3(at.x, at.y, at.z));
        return new Vector3f((float) v.x(), (float) v.y(), (float) v.z());
    }
}
