package dev.mce.runtime.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.AnimDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TrackKey;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Effects that animations of a scene let out (D62). */
class AnimEffectsTest {
    private static final AnimDef WAVE =
            AnimDef.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString("""
                    {"length":20,"keys":[{"t":0,"rot":{"head":[0,0,0]}}],
                     "events":[{"t":10,"effect":"mce:magic","at":"right_hand"},{"t":12,"shake":0.5}]}""")).getOrThrow();

    private static List<Integer> times(String keys) {
        SceneDef scene = SceneDef.CODEC
                .parse(
                        JsonOps.INSTANCE,
                        JsonParser.parseString(
                                "{\"duration\":100,\"tracks\":[{\"type\":\"anim\",\"target\":\"player\",\"keys\":["
                                        + keys + "]}]}"))
                .getOrThrow();
        return AnimEffects.of(scene, k -> WAVE).stream().map(TrackKey.Effect::t).toList();
    }

    @Test
    void anEventBecomesAnEffectOfTheScene() {
        assertEquals(List.of(40), times("{\"t\":30,\"anim\":\"a:a\"}"));
        assertEquals(List.of(35), times("{\"t\":30,\"anim\":\"a:a\",\"speed\":2}"));
        assertEquals(List.of(34), times("{\"t\":30,\"anim\":\"a:a\",\"from\":6}"));
    }

    @Test
    void aLoopGivesOneEachRoundUntilTheNextAnimation() {
        assertEquals(
                List.of(10, 30, 50),
                times("{\"t\":0,\"anim\":\"a:a\",\"loop\":true},{\"t\":60,\"anim\":\"a:a\",\"from\":11}"));
    }

    @Test
    void nothingFromAnAnimationThatWasCutShort() {
        assertEquals(List.of(), times("{\"t\":95,\"anim\":\"a:a\"}"));
    }
}
