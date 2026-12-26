package dev.mce.client.look;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ClipTest {
    private static byte[] chunk(String name, byte[]... parts) {
        int size = 0;
        for (byte[] p : parts) size += p.length;
        ByteBuffer b = ByteBuffer.allocate(8 + size + (size & 1)).order(ByteOrder.LITTLE_ENDIAN);
        b.put(name.getBytes(StandardCharsets.ISO_8859_1)).putInt(size);
        for (byte[] p : parts) b.put(p);
        return b.array();
    }

    private static byte[] word(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    @Test
    void findsThePicturesAndTheirPace(@TempDir Path dir) throws IOException {
        byte[] micros = ByteBuffer.allocate(56)
                .order(ByteOrder.LITTLE_ENDIAN)
                .putInt(40000)
                .array();
        byte[] head = chunk("LIST", word("hdrl"), chunk("avih", micros));
        // an odd length is padded, sound and an empty picture are left out
        byte[] film = chunk(
                "LIST",
                word("movi"),
                chunk("00dc", new byte[5]),
                chunk("01wb", new byte[4]),
                chunk("00dc", new byte[0]),
                chunk("LIST", word("rec "), chunk("00dc", new byte[6])));
        byte[] first = chunk("RIFF", word("AVI "), head, film);
        byte[] more = chunk("RIFF", word("AVIX"), chunk("LIST", word("movi"), chunk("00dc", new byte[7])));
        Path file = dir.resolve("a.avi");
        Files.write(file, first);
        Files.write(file, more, java.nio.file.StandardOpenOption.APPEND);
        // cut off in the middle of a picture
        Files.write(file, new byte[] {'0', '0', 'd', 'c', 99, 0, 0, 0, 1}, java.nio.file.StandardOpenOption.APPEND);
        try (RandomAccessFile f = new RandomAccessFile(file.toFile(), "r")) {
            Clip.Index i = Clip.index(f);
            assertEquals(25, i.fps(), 1e-9);
            assertEquals(
                    java.util.List.of(5L, 6L, 7L),
                    i.frames().stream().map(x -> x[1]).toList());
        }
    }

    @Test
    void readsColours() {
        assertEquals(0xEE102030, Looks.color("#102030", 0xEE000000));
        assertEquals(0x80102030, Looks.color("#80102030", 0xEE000000));
        assertEquals(0xEE000000, Looks.color("nonsense", 0xEE000000));
    }
}
