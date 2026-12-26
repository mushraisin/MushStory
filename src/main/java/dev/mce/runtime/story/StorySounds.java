package dev.mce.runtime.story;

import dev.mce.data.model.Enums;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.SoundPayloads;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/**
 * Sounds of the stories themselves (D64): {@code demo:mce/sounds/hello.ogg} is the file
 * {@code data/demo/mce/sounds/hello.ogg}. They need no resource pack: clients get them from here.
 */
public final class StorySounds {
    public static final String DIR = "mce/sounds/";
    private static final Pattern FILE = Pattern.compile("[a-z0-9_.-]+/data/([a-z0-9_.-]+)/(mce/sounds/[a-z0-9_./-]+)");

    private StorySounds() {}

    public static boolean is(String path) {
        return path.startsWith(DIR) && (path.endsWith(".ogg") || path.endsWith(".wav")) && !path.contains("..");
    }

    /** All of them, of the packs and of the workspace. */
    public static TreeSet<String> all(MinecraftServer server) {
        TreeSet<String> ids = new TreeSet<>();
        server.getResourceManager()
                .listResources("mce/sounds", rl -> is(rl.getPath()))
                .keySet()
                .forEach(id -> ids.add(id.toString()));
        Path root = StoryManager.workspaceRoot(server);
        if (!Files.isDirectory(root)) return ids;
        try (Stream<Path> files = Files.walk(root)) {
            for (Path f : files.toList()) {
                Matcher m = FILE.matcher(root.relativize(f).toString().replace('\\', '/'));
                if (m.matches() && is(m.group(2))) ids.add(m.group(1) + ":" + m.group(2));
            }
        } catch (IOException | java.io.UncheckedIOException e) {
            // those of the packs are still there
        }
        return ids;
    }

    /** Reading all of them takes a while, so the server does not wait for it. */
    public static void tell(MinecraftServer server, List<ServerPlayer> players) {
        CompletableFuture.supplyAsync(() -> table(server), Util.ioPool())
                .thenAcceptAsync(t -> players.forEach(p -> MceNetwork.send(p, new SoundPayloads.Table(t))), server);
    }

    private static Map<String, Integer> table(MinecraftServer server) {
        Map<String, Integer> out = new HashMap<>();
        for (String id : all(server)) {
            StoryAssets.read(server, ResourceLocation.parse(id)).ifPresent(b -> {
                CRC32 sum = new CRC32();
                sum.update(b);
                out.put(id, (int) sum.getValue());
            });
        }
        return out;
    }

    public static void onLogin(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) tell(p.server, List.of(p));
    }

    public static void onAsk(ServerPlayer p, SoundPayloads.Ask ask) {
        ResourceLocation id = ResourceLocation.tryParse(ask.id());
        byte[] all = id == null || !is(id.getPath())
                ? new byte[0]
                : StoryAssets.read(p.server, id).orElse(new byte[0]);
        int count = (all.length + SoundPayloads.PIECE - 1) / SoundPayloads.PIECE;
        int from = ask.index() * SoundPayloads.PIECE;
        boolean there = ask.index() >= 0 && ask.index() < count;
        byte[] data =
                there ? Arrays.copyOfRange(all, from, Math.min(all.length, from + SoundPayloads.PIECE)) : new byte[0];
        MceNetwork.send(p, new SoundPayloads.Piece(ask.id(), ask.index(), there ? count : 0, data));
    }

    /** Music has a slider of its own (D188), so the client has to know of it. */
    public static void play(ServerPlayer p, SoundEvent what, Enums.AudioCategory c, float volume) {
        if (c != Enums.AudioCategory.MUSIC) p.playNotifySound(what, source(c), volume, 1);
        else MceNetwork.send(p, new SoundPayloads.Music(Optional.of(what.getLocation().toString()), volume, SoundPayloads.Music.ONCE));
    }

    /** The slider of the game that makes it louder or quieter. */
    public static SoundSource source(Enums.AudioCategory c) {
        return switch (c) {
            case MUSIC -> SoundSource.MUSIC;
            case AMBIENT -> SoundSource.AMBIENT;
            case VOICE -> SoundSource.VOICE;
            case SFX -> SoundSource.NEUTRAL;
        };
    }
}
