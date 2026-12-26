package dev.mce.client.sound;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;
import net.minecraft.client.sounds.AudioStream;
import org.lwjgl.BufferUtils;

/** A WAV file as the game wants to hear it: 16 bits, one or two channels (D64). */
public final class WavStream implements AudioStream {
    private final AudioInputStream in;

    public WavStream(InputStream file) throws IOException {
        try {
            AudioInputStream raw = AudioSystem.getAudioInputStream(new BufferedInputStream(file));
            AudioFormat f = raw.getFormat();
            int channels = Math.min(2, f.getChannels());
            AudioFormat want = new AudioFormat(f.getSampleRate(), 16, channels, true, false);
            in = f.matches(want) ? raw : AudioSystem.getAudioInputStream(want, raw);
        } catch (UnsupportedAudioFileException | IllegalArgumentException e) {
            throw new IOException(e);
        }
    }

    @Override
    public AudioFormat getFormat() {
        return in.getFormat();
    }

    @Override
    public ByteBuffer read(int size) throws IOException {
        byte[] bytes = in.readNBytes(size - size % in.getFormat().getFrameSize());
        ByteBuffer out = BufferUtils.createByteBuffer(bytes.length);
        return out.put(bytes).flip();
    }

    @Override
    public void close() throws IOException {
        in.close();
    }
}
