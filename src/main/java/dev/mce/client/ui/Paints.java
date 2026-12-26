package dev.mce.client.ui;

import net.minecraft.resources.ResourceLocation;

/** Other colours for what a window of the game or of another mod draws (D103). A {@code GuiGraphics} can be given one. */
public interface Paints {
    /** The same picture in the colours of the style. */
    ResourceLocation picture(ResourceLocation of);

    int words(int color);

    /** What a {@code GuiGraphics} can do besides. */
    interface Painted {
        /** @param p null: as they are */
        void mce$paint(Paints p);
    }
}
