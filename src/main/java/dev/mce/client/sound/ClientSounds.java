package dev.mce.client.sound;

import dev.mce.runtime.net.SoundPayloads;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.Util;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.minecraft.client.sounds.LoopingAudioStream;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The sounds of the stories on the client (D64). They come one after another in the background as soon
 * as the world is entered, so a voice is there when its line is; one that is asked for comes first.
 */
public final class ClientSounds {
    private static final Logger LOGGER = LoggerFactory.getLogger("MCE/Sounds");
    /** Beyond this only what is really played is fetched. */
    private static final long AHEAD = 96L * 1024 * 1024;

    private final Map<String, Integer> known = new HashMap<>();
    private final Map<String, CompletableFuture<byte[]>> files = new HashMap<>();
    private final Deque<String> wanted = new ArrayDeque<>();
    private final ByteArrayOutputStream got = new ByteArrayOutputStream();
    private String loading;
    private int next;
    private long held;

    public void onTable(SoundPayloads.Table t) {
        known.forEach((id, version) -> {
            if (version.equals(t.sounds().get(id))) return;
            CompletableFuture<byte[]> old = files.remove(id);
            if (old != null && old.isDone()) held -= old.getNow(new byte[0]).length;
            else if (old != null) old.complete(new byte[0]);
            if (id.equals(loading)) loading = null;
        });
        known.clear();
        known.putAll(t.sounds());
        wanted.removeIf(id -> !known.containsKey(id));
        known.keySet().stream().sorted().filter(id -> !files.containsKey(id)).forEach(wanted::addLast);
        more();
    }

    private void more() {
        while (loading == null && !wanted.isEmpty()) {
            String id = wanted.pollFirst();
            CompletableFuture<byte[]> f = files.get(id);
            if (f == null && held > AHEAD || f != null && f.isDone()) continue;
            files.computeIfAbsent(id, k -> new CompletableFuture<>());
            loading = id;
            next = 0;
            got.reset();
            PacketDistributor.sendToServer(new SoundPayloads.Ask(id, 0));
        }
    }

    public void onPiece(SoundPayloads.Piece p) {
        if (!p.id().equals(loading) || p.index() != next && p.count() > 0) return;
        got.writeBytes(p.data());
        if (++next < p.count()) {
            PacketDistributor.sendToServer(new SoundPayloads.Ask(loading, next));
            return;
        }
        byte[] all = got.toByteArray();
        got.reset();
        held += all.length;
        CompletableFuture<byte[]> f = files.get(loading);
        loading = null;
        if (f != null) f.complete(all);
        more();
    }

    private CompletableFuture<byte[]> file(String id) {
        CompletableFuture<byte[]> f = files.computeIfAbsent(id, k -> new CompletableFuture<>());
        if (!f.isDone() && !id.equals(loading)) {
            wanted.remove(id);
            wanted.addFirst(id);
            more();
        }
        return f;
    }

    public void onFind(StorySoundEvent.Find e) {
        if (!known.containsKey(e.id())) return;
        ResourceLocation id = ResourceLocation.parse(e.id());
        e.found = new WeighedSoundEvents(id, null);
        e.found.addSound(new Sound(id, ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false, 16));
    }

    public void onOpen(StorySoundEvent.Open e) {
        if (!known.containsKey(e.id())) return;
        e.stream = file(e.id())
                .thenApplyAsync(
                        b -> {
                            try {
                                return open(b, e.looping);
                            } catch (IOException | RuntimeException x) {
                                LOGGER.warn("Cannot play {}: {}", e.id(), x.toString());
                                throw new CompletionException(x);
                            }
                        },
                        Util.nonCriticalIoPool());
    }

    /** Also tells whether a file can be played at all. */
    public static AudioStream open(byte[] file, boolean looping) throws IOException {
        InputStream in = new ByteArrayInputStream(file);
        boolean wav = file.length > 4 && file[0] == 'R';
        if (looping) return new LoopingAudioStream(wav ? WavStream::new : JOrbisAudioStream::new, in);
        return wav ? new WavStream(in) : new JOrbisAudioStream(in);
    }

    public void reset() {
        files.values().forEach(f -> f.complete(new byte[0]));
        files.clear();
        known.clear();
        wanted.clear();
        loading = null;
        held = 0;
    }
}
