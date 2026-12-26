package dev.mce.client.ui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.mce.client.ui.Bounds.Box;
import java.util.List;
import org.junit.jupiter.api.Test;

class BoundsTest {
    private static final Box RIBBON = new Box("ribbon", null, 100, 20, 300, 56);

    private static Box words(String s, float x, float y) {
        return new Box("", s, x, y, x + s.length() * 6, y + Bounds.high(s));
    }

    private static int wrong(Box... all) {
        return Bounds.wrong(List.of(all), 640, 360).size();
    }

    @Test
    void wordsKeepAwayFromTheEdge() {
        assertEquals(0, wrong(RIBBON, words("Нова записка", 150, 31), words("Журнал станції", 145, 42)));
        assertEquals(1, wrong(RIBBON, words("Журнал станції", 145, 46)), "on the lower line");
        assertEquals(1, wrong(RIBBON, words("Журнал", 98, 36)), "over the left end");
    }

    @Test
    void nothingLeavesTheScreen() {
        assertEquals(0, wrong(new Box("ring", null, 200, 328, 229, 357)));
        assertEquals(1, wrong(new Box("ring", null, 200, 334, 229, 363)));
    }

    @Test
    void wordsDoNotLieOverWords() {
        assertEquals(1, wrong(words("один", 100, 100), words("два", 110, 104)));
        assertEquals(0, wrong(words("один", 100, 100), words("два", 110, 110)));
        Box over = new Box("window", null, 90, 80, 300, 200);
        assertEquals(0, wrong(words("один", 100, 100), over, words("два", 110, 104)), "a window hides the first");
    }

    @Test
    void nothingLiesOnWhatSitsOnTheWindow() {
        Box moth = new Box(Bounds.CREST, null, 240, 62, 268, 80);
        assertEquals(1, wrong(moth, words("Пробіл - далі", 180, 66)));
        assertEquals(0, wrong(moth, words("Пробіл - далі", 150, 66)));
    }
}
