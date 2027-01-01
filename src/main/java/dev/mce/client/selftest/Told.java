package dev.mce.client.selftest;

import java.util.Optional;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** A window that draws its own buttons knows where the one with these words is, so that a script presses it as well. */
public interface Told {
    Optional<ScreenRectangle> told(String words);
}
