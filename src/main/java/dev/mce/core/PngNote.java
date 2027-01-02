package dev.mce.core;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Optional;
import java.util.zip.CRC32;

/** A few words inside a PNG (a tEXt chunk), so that a skin put together in the editor knows what it is made of (D260). */
public final class PngNote {
    private static final int HEAD = 33; // the signature and the first chunk

    private PngNote() {}

    /** The same picture with {@code text} under {@code key}; only for pictures that have no such note yet. */
    public static byte[] put(byte[] png, String key, String text) {
        byte[] body = ("tEXt" + key + "\0" + text).getBytes(StandardCharsets.ISO_8859_1);
        CRC32 sum = new CRC32();
        sum.update(body);
        ByteArrayOutputStream out = new ByteArrayOutputStream(png.length + body.length + 8);
        out.write(png, 0, HEAD);
        out.writeBytes(ByteBuffer.allocate(4).putInt(body.length - 4).array());
        out.writeBytes(body);
        out.writeBytes(ByteBuffer.allocate(4).putInt((int) sum.getValue()).array());
        out.write(png, HEAD, png.length - HEAD);
        return out.toByteArray();
    }

    public static Optional<String> read(byte[] png, String key) {
        byte[] begin = ("tEXt" + key + "\0").getBytes(StandardCharsets.ISO_8859_1);
        for (int at = 8; at + 12 <= png.length; ) {
            int long_ = ByteBuffer.wrap(png).getInt(at);
            if (long_ < 0 || long_ > png.length - at - 12) return Optional.empty();
            int from = at + 4, to = from + 4 + long_;
            if (to - from >= begin.length && Arrays.equals(begin, Arrays.copyOfRange(png, from, from + begin.length)))
                return Optional.of(new String(png, from + begin.length, to - from - begin.length, StandardCharsets.ISO_8859_1));
            at = to + 4;
        }
        return Optional.empty();
    }
}
