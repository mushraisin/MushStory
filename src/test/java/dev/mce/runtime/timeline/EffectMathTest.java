package dev.mce.runtime.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.V3;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class EffectMathTest {
    private static EffectDef of(String layer) {
        var json = JsonParser.parseString("{'ticks':40,'layers':[" + layer + "]}");
        return EffectDef.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
    }

    private static List<EffectMath.Dot> at(EffectDef def, double time) {
        List<EffectMath.Dot> out = new ArrayList<>();
        EffectMath.dots(
                new EffectMath.Run(def, def.ticks(), 5, 1, t -> new Place(new V3(t, 0, 0), Place.HERE.turn())),
                time,
                out);
        return out;
    }

    @Test
    void theReadyOnesCanBeRead() throws java.io.IOException {
        int n = 0;
        try (var files = java.nio.file.Files.list(java.nio.file.Path.of("src/main/resources/data/mce/mce/effects"))) {
            for (var f : files.filter(x -> x.toString().endsWith(".json")).toList()) {
                var json = JsonParser.parseString(java.nio.file.Files.readString(f))
                        .getAsJsonObject();
                json.remove("schemaVersion");
                EffectDef def = EffectDef.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
                assertTrue(at(def, 4).size() + at(def, 30).size() > 0, f.toString());
                n++;
            }
        }
        assertTrue(n >= 20, "only " + n);
    }

    @Test
    void theSameMomentIsAlwaysTheSame() {
        EffectDef fire = of("{'count':40,'life':20,'way':[0,1,0],'wild':0.5,'swirl':0.4,'sway':0.1,'spin':90}");
        assertEquals(at(fire, 33.5), at(fire, 33.5));
        assertTrue(at(fire, 33.5).size() > 25);
    }

    @Test
    void nothingIsLeftAfterTheEnd() {
        EffectDef fire = of("{'count':40,'life':20,'delay':10}");
        assertTrue(at(fire, 5).isEmpty());
        assertTrue(!at(fire, 50).isEmpty());
        assertTrue(at(fire, fire.over(40)).isEmpty());
    }

    @Test
    void aBurstComesOnceOrAgain() {
        assertEquals(30, at(of("{'count':30,'burst':true,'life':20}"), 1).size());
        assertTrue(at(of("{'count':30,'burst':true,'life':20}"), 30).isEmpty());
        assertEquals(
                30, at(of("{'count':30,'burst':true,'life':10,'every':30}"), 31).size());
    }

    @Test
    void theyStayBehindOrFollow() {
        // the place moves one block forward each tick
        for (var d : at(of("{'count':20,'life':40}"), 20)) assertTrue(d.at().x() <= 20 && d.at().x() >= 0);
        assertTrue(at(of("{'count':20,'life':40}"), 20).stream().anyMatch(d -> d.at().x() < 10));
        for (var d : at(of("{'count':20,'life':40,'follow':true}"), 20)) assertEquals(20, d.at().x(), 1e-6);
    }

    @Test
    void whatGoesInwardsStopsInTheMiddle() {
        EffectDef in = of("{'count':50,'burst':true,'life':200,'area':[4,4,4],'out':-2}");
        for (var d : at(in, 100)) assertEquals(0, d.at().y(), 1e-3);
    }
}
