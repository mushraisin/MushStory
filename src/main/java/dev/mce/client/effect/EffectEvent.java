package dev.mce.client.effect;

import dev.mce.data.model.EffectDef;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.Event;

/** Asks the client for an effect of the story; the editor of animations posts it to show what they let out. */
public final class EffectEvent extends Event {
    private final ResourceLocation effect;
    private EffectDef def;

    public EffectEvent(ResourceLocation effect) {
        this.effect = effect;
    }

    public ResourceLocation effect() {
        return effect;
    }

    public void answer(EffectDef def) {
        this.def = def;
    }

    /** Null when there is no such effect. */
    public EffectDef def() {
        return def;
    }
}
