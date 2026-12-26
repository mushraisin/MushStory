package dev.mce.client.play;

import com.google.gson.JsonArray;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

/** Values of the story an author plays or draws instead of writing them (D86). */
public final class ByHand {
    private ByHand() {}

    /** @return false when this field is not made by hand */
    public static boolean open(String field, Consumer<JsonArray> made) {
        Minecraft mc = Minecraft.getInstance();
        Screen back = mc.screen;
        switch (field) {
            case "notes" -> mc.setScreen(new MelodyScreen(back, made));
            case "drawing" -> mc.setScreen(new RuneScreen(back, made));
            default -> {
                return false;
            }
        }
        return true;
    }
}
