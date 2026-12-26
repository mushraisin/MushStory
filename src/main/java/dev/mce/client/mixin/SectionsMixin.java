package dev.mce.client.mixin;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.ViewArea;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The meshes of the world: a corridor that changes has to be drawn anew within the same frame (D114). */
@Mixin(LevelRenderer.class)
public interface SectionsMixin {
    @Accessor("viewArea")
    ViewArea mce$sections();
}
