package dev.mce.runtime.timeline;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.mce.data.model.Enums.Look;
import java.util.List;
import org.junit.jupiter.api.Test;

class PictureLayerTest {
    private static PictureLayer of(Look look, double weight) {
        return new PictureLayer(look, weight, PictureLayer.WHITE);
    }

    @Test
    void theSameLookCountsOnceByItsStrongerPart() {
        var out = PictureLayer.together(List.of(of(Look.WARM, 0.3), of(Look.GREY, 0), of(Look.WARM, 0.8)));
        assertEquals(List.of(of(Look.WARM, 0.8)), out);
    }

    @Test
    void ofTooManyTheWeakestGoAndTheOrderStays() {
        var out = PictureLayer.together(List.of(
                of(Look.WARM, 0.5), of(Look.GREY, 0.1), of(Look.COLD, 0.6), of(Look.VHS, 0.7), of(Look.HEAT, 0.2)));
        assertEquals(
                List.of(Look.WARM, Look.COLD, Look.VHS, Look.HEAT),
                out.stream().map(PictureLayer::look).toList());
    }
}
