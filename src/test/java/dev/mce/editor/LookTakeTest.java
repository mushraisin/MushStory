package dev.mce.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class LookTakeTest {
    @Test
    void namesFitAResourcePack() {
        assertEquals("night_hills.jpg", LookTake.name(Path.of("Night Hills.jpg")));
        String own = LookTake.name(Path.of("Моє фото.png"));
        assertTrue(own.matches("[a-z0-9_.-]+\\.png"), own);
        assertTrue(!own.equals(LookTake.name(Path.of("Інше фото.png"))), "two pictures under one name");
    }
}
