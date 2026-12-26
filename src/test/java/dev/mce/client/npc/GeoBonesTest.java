package dev.mce.client.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.mce.data.model.AnimDef.Bone;
import org.junit.jupiter.api.Test;

class GeoBonesTest {
    @Test
    void namesOfDifferentAuthorsAreUnderstood() {
        for (String n :
                new String[] {"right_arm", "RightArm", "arm_right", "armRight", "arm_r", "R_Arm", "bipedRightArm"})
            assertEquals(Bone.RIGHT_ARM, GeoBones.named(n), n);
        assertEquals(Bone.LEFT_SHIN, GeoBones.named("left_lower_leg"));
        assertEquals(Bone.HEAD, GeoBones.named("Head"));
        for (String n : new String[] {"tail", "leg_front_right", "bar", "ear_l", "collar"})
            assertNull(GeoBones.named(n), n);
    }
}
