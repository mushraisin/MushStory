package dev.mce.runtime.anim;

import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.Contact;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.Place;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Where a thing tied to a spot of a body is and how it is turned (D35). Pure math. */
public final class Grip {
    private static final float ELBOW = 4;
    /** From the model of a body (pixels, y down, forward is -z) to forward, up, right. */
    private static final Quaternionf OUT = new Quaternionf(new org.joml.AxisAngle4f((float) Math.PI, axis()));
    /** From the axes of an item picture (right, up, to the viewer) to forward, up, right. */
    public static final Quaternionf ITEM = new Quaternionf().rotateY((float) (Math.PI / 2));

    private Grip() {}

    private static Vector3f axis() { // x and z change places and all signs turn
        return new Vector3f(1, 0, -1).normalize();
    }

    /** In a hand: where held items sit, turned like them. Elsewhere: the spot, turned with that part. */
    public static Place of(Touches.Body body, Contact at) {
        Quaternionf yaw = Place.turn(new V3(0, body.yaw(), 0));
        if (at.hand()) {
            boolean right = at == Contact.RIGHT_HAND;
            Vector3f angles = new Vector3f(), bend = body.pose().bend(right ? Bone.RIGHT_FOREARM : Bone.LEFT_FOREARM);
            body.pose().rotation(right ? Bone.RIGHT_ARM : Bone.LEFT_ARM, angles);
            Quaternionf arm = new Quaternionf().rotationZYX(angles.z, angles.y, angles.x),
                    elbow = bend == null ? new Quaternionf() : new Quaternionf().rotationZYX(bend.z, bend.y, bend.x);
            float middle = right ? -1 : 1;
            Vector3f joint = new Vector3f(middle, ELBOW, 0);
            Vector3f spot =
                    elbow.transform(new Vector3f(middle, 10, -2).sub(joint)).add(joint);
            arm.transform(spot).add(Reach.shoulder(body.pose(), right));
            Quaternionf held = new Quaternionf(yaw)
                    .mul(OUT)
                    .mul(arm)
                    .mul(elbow)
                    .rotateX((float) (-Math.PI / 2))
                    .rotateY((float) Math.PI)
                    .mul(new Quaternionf(ITEM).conjugate());
            return new Place(body.toScene(spot), held);
        }
        boolean head = at == Contact.HEAD || at == Contact.RIGHT_CHEEK || at == Contact.LEFT_CHEEK;
        Vector3f angles = head
                ? new Vector3f((float) Math.toRadians(body.lookPitch()), (float) Math.toRadians(body.lookYaw()), 0)
                : new Vector3f();
        body.pose().rotation(head ? Bone.HEAD : Bone.BODY, angles);
        Quaternionf part = new Quaternionf().rotationZYX(angles.z, angles.y, angles.x);
        Vector3f spot = Reach.point(body.pose(), at, false, body.lookPitch(), body.lookYaw());
        if (at == Contact.BACK || at == Contact.CHEST) { // the middle, not one side
            spot.add(Reach.point(body.pose(), at, true, 0, 0)).mul(0.5f);
        }
        return new Place(
                body.toScene(spot), new Quaternionf(yaw).mul(OUT).mul(part).mul(new Quaternionf(OUT).conjugate()));
    }
}
