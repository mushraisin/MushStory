package dev.mce.runtime.anim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.AnimDef.Bone;
import dev.mce.data.model.AnimDef.Part;
import java.util.Optional;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

class BindsTest {
    private static AnimDef anim(String binds) {
        String s = "{'length':20,'keys':[{'t':0,'rot':{'root':[0,0,0]}},"
                + "{'t':20,'ease':'linear','rot':{'head':[20,30,0],'body':[25,0,0]},'pos':{'root':[0,-5,1]}}],'binds':["
                + binds + "]}";
        return AnimDef.CODEC
                .parse(JsonOps.INSTANCE, JsonParser.parseString(s.replace('\'', '"')))
                .getOrThrow();
    }

    private static BodyPose at(AnimDef a, double t) {
        BodyPose out = new BodyPose();
        out.add(a, t, 1);
        return out;
    }

    private static Vector3f end(BodyPose p, Pull.Grip g) {
        return new Pull(p, g, new Vector3f()).end();
    }

    @Test
    void aFootStaysWhereItIsWhenTheBodyGoesDown() {
        Vector3f stands = end(new BodyPose(), Pull.Grip.RIGHT_FOOT);
        var at = Binds.spot(new BodyPose(), Optional.empty(), stands);
        String bind = "{'part':'right_foot','to':'ground','at':[" + at.x() + "," + at.y() + "," + at.z() + "]}";
        for (double t : new double[] {0, 7, 20}) {
            assertTrue(end(at(anim(bind), t), Pull.Grip.RIGHT_FOOT).distance(stands) < 0.2, "at " + t);
        }
        assertTrue(end(at(anim(""), 20), Pull.Grip.RIGHT_FOOT).distance(stands) > 4, "without a tie it goes down too");
        AnimDef mirror = AnimVariants.of(anim(bind), Part.ALL, true, Optional.empty());
        Vector3f other = new Vector3f(-stands.x, stands.y, stands.z);
        assertTrue(end(at(mirror, 20), Pull.Grip.LEFT_FOOT).distance(other) < 0.2);
        assertEquals(
                0,
                AnimVariants.of(anim(bind), Part.UPPER, false, Optional.empty())
                        .binds()
                        .size());
    }

    @Test
    void aHandGoesWithTheHeadAndLetsGo() {
        AnimDef a = anim("{'part':'left_hand','to':'head','at':[-4,3,2],'from':4,'until':16,'blend':2}");
        BodyPose p = at(a, 10);
        Vector3f spot = Binds.place(p, Optional.of(Bone.HEAD), a.binds().get(0).at());
        assertTrue(end(p, Pull.Grip.LEFT_HAND).distance(spot) < 0.3);
        assertEquals(0, Binds.weight(a, a.binds().get(0), 4));
        assertEquals(0.5, Binds.weight(a, a.binds().get(0), 15), 1e-6);
        assertTrue(end(at(a, 20), Pull.Grip.LEFT_HAND).distance(spot) > 5);
    }
}
