package dev.mce.client.sound;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.sounds.AudioStream;
import org.junit.jupiter.api.Test;

class OwnSoundsTest {
    private static byte[] file(String name) throws IOException {
        return Files.readAllBytes(Path.of("selftest").resolve(name));
    }

    /** Seconds until the stream ends, at most {@code most}. */
    private static double length(AudioStream s, double most) throws IOException {
        double second = s.getFormat().getFrameRate() * s.getFormat().getFrameSize(), all = 0;
        while (all / second < most) {
            int n = s.read(16384).remaining();
            if (n == 0) break;
            all += n;
        }
        return all / second;
    }

    @Test
    void vorbisPlaysAndRepeats() throws IOException {
        assertEquals(3, length(ClientSounds.open(file("files/Hello there.ogg"), false), 60), 0.1);
        byte[] theme = file("pack/data/gallery/mce/sounds/theme.ogg");
        assertEquals(4, length(ClientSounds.open(theme, false), 60), 0.1);
        assertTrue(length(ClientSounds.open(theme, true), 20) >= 20);
    }

    @Test
    void wavOfTwentyFourBitsBecomesSixteen() throws IOException {
        AudioStream s = ClientSounds.open(file("files/bell.wav"), false);
        assertEquals(16, s.getFormat().getSampleSizeInBits());
        assertEquals(2, s.getFormat().getChannels());
        assertEquals(4, length(s, 60), 0.1);
        assertTrue(length(ClientSounds.open(file("files/bell.wav"), true), 20) >= 20);
    }

    @Test
    void othersAreRefused() {
        assertThrows(Exception.class, () -> ClientSounds.open(file("files/wrong.mp3"), false));
        assertThrows(Exception.class, () -> ClientSounds.open(file("files/big_eyes.png"), false));
        assertThrows(Exception.class, () -> ClientSounds.open(new byte[0], true));
    }
}
