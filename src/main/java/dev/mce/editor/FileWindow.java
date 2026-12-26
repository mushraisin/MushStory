package dev.mce.editor;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import org.lwjgl.PointerBuffer;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.util.tinyfd.TinyFileDialogs;

/** The file window of the system; the game goes on meanwhile. */
final class FileWindow {
    private FileWindow() {}

    /** @param ends such as {@code *.png}; {@code after} runs also when nothing was chosen */
    static void ask(String title, String what, String[] ends, Consumer<List<Path>> then, Runnable after) {
        String words = I18n.get(title);
        Minecraft mc = Minecraft.getInstance();
        Runnable window = () -> {
            String chosen;
            try (MemoryStack stack = MemoryStack.stackPush()) {
                PointerBuffer only = stack.mallocPointer(ends.length);
                for (String end : ends) only.put(stack.UTF8(end));
                only.flip();
                chosen = TinyFileDialogs.tinyfd_openFileDialog(words, "", only, what, true);
            }
            mc.execute(() -> {
                after.run();
                if (chosen != null)
                    then.accept(Arrays.stream(chosen.split("\\|")).map(Path::of).toList());
            });
        };
        if (Util.getPlatform() == Util.OS.OSX) { // there windows belong to the main thread
            window.run();
            return;
        }
        Thread t = new Thread(window, "mce-file-window");
        t.setDaemon(true);
        t.start();
    }
}
