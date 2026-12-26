package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.client.sound.ClientSounds;
import dev.mce.runtime.story.StoryAssets;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;

/** A sound from a file on the author's computer, and the list where sounds are chosen by ear (D64). */
record SoundPick(String name, byte[] file) {
    private static final String FILE = "file";

    static boolean is(List<Path> files) {
        return !files.isEmpty()
                && files.get(0)
                        .getFileName()
                        .toString()
                        .toLowerCase(Locale.ROOT)
                        .matches(".*\\.(ogg|wav|mp3|m4a|flac|opus)");
    }

    /** The name of the file, without the rest of the id. */
    static String words(String id) {
        return id.substring(id.lastIndexOf('/') + 1).replaceAll("\\.[^.]*$", "").replace('_', ' ');
    }

    /** Reads a dropped or chosen file; the message of the exception is a translation key. */
    static SoundPick read(Path file) throws IOException {
        if (!Files.isRegularFile(file)) throw new IOException("mce.editor.sound.bad");
        if (Files.size(file) > StoryAssets.LARGEST) throw new IOException("mce.editor.sound.heavy");
        byte[] all = Files.readAllBytes(file);
        try (var stream = ClientSounds.open(all, false)) {
            if (stream.getFormat().getChannels() > 2) throw new IOException("mce.editor.sound.bad");
        } catch (IOException | RuntimeException e) {
            throw new IOException("mce.editor.sound.bad", e);
        }
        return new SoundPick(name(file), all);
    }

    /** Puts a file into the story; {@code then} gets its id. Returns what to tell meanwhile. */
    static String bring(EditorSession session, List<Path> files, Consumer<String> then) {
        Path file = files.get(0);
        if (Files.isRegularFile(file) && other(file)) {
            turn(session, file, then);
            return I18n.get("mce.editor.sound.turning");
        }
        try {
            session.sound(read(file), then);
            return I18n.get("mce.editor.saving");
        } catch (IOException e) {
            return "! " + I18n.get(e.getMessage());
        }
    }

    /** The game itself plays OGG and WAV that are not too heavy; the rest is made into an OGG first. */
    private static boolean other(Path file) {
        try {
            return !file.getFileName().toString().toLowerCase(Locale.ROOT).matches(".*\\.(ogg|wav)")
                    || Files.size(file) > StoryAssets.LARGEST;
        } catch (IOException e) {
            return false;
        }
    }

    private static void turn(EditorSession session, Path file, Consumer<String> then) {
        Thread t = new Thread(
                () -> {
                    byte[] all = Film.tone(file);
                    Minecraft.getInstance().execute(() -> {
                        if (all == null) session.tell("! " + I18n.get("mce.editor.sound.no_ffmpeg"));
                        else if (all.length > StoryAssets.LARGEST)
                            session.tell("! " + I18n.get("mce.editor.sound.heavy"));
                        else session.sound(new SoundPick(name(file), all), then);
                    });
                },
                "mce-sound");
        t.setDaemon(true);
        t.start();
    }

    /** What a file is called in a story. */
    private static String name(Path file) {
        String called = file.getFileName().toString().replaceAll("\\.[^.]*$", "");
        String id = NewVariable.id(called, "story");
        String name = id == null ? "sound" : id.substring(id.indexOf(':') + 1);
        return name.length() > 40 ? name.substring(0, 40) : name;
    }

    /** A sound pulled onto a dialogue is the voice of the picked line, or what a sound node plays. */
    static String voice(EditorSession session, List<Path> files, JsonObject node, Consumer<Runnable> change) {
        String type = DialogueGraph.text(node, "type");
        return bring(session, files, id -> {
            if (type.equals("line")) change.accept(() -> node.addProperty("voice", id));
            else if (type.equals("sound")) change.accept(() -> node.addProperty("sound", id));
        });
    }

    /** A list of sounds: a file first, then the story's own; what is pointed at is heard. */
    static void offer(SuggestBox box, EditorSession session, List<Suggest.Option> all, Consumer<String> then) {
        List<Suggest.Option> list = new ArrayList<>(all);
        list.add(0, new Suggest.Option(FILE, I18n.get("mce.editor.sound.from_file")));
        box.open(list, o -> {
            if (!o.value().equals(FILE)) {
                then.accept(o.value());
                return;
            }
            FileWindow.ask(
                    "mce.editor.sound.pick",
                    "OGG, WAV, MP3, M4A, FLAC",
                    new String[] {"*.ogg", "*.wav", "*.mp3", "*.m4a", "*.flac", "*.opus"},
                    files -> {
                        String told = bring(session, files, then);
                        if (told.startsWith("!")) session.tell(told);
                    },
                    () -> {});
        });
        box.free(true);
        Ear ear = new Ear();
        box.hears(o -> ear.hear(o == null || o.value().equals(FILE) ? null : o.value()));
    }

    /** Plays one sound at a time. */
    static final class Ear {
        private SoundInstance now;

        void hear(String id) {
            var all = Minecraft.getInstance().getSoundManager();
            if (now != null) all.stop(now);
            now = null;
            ResourceLocation sound = id == null ? null : ResourceLocation.tryParse(id);
            if (sound == null) return;
            now = SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(sound), 1, 1);
            all.play(now);
        }
    }
}
