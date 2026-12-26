package dev.mce.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** Sounds of the mod itself ({@code tools/make_sounds.py}); they need no entry on the server. */
public final class MceSounds {
    private MceSounds() {}

    public static SoundEvent of(String name) {
        return SoundEvent.createVariableRangeEvent(ResourceLocation.fromNamespaceAndPath("mce", name));
    }

    public static void play(String name, float pitch, float loud) {
        play(of(name), pitch, loud);
    }

    public static void play(SoundEvent sound, float pitch, float loud) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, loud));
    }

    /** One that goes on until it is as quiet as nothing; {@link #level} says how loud it is. */
    public static final class Loop extends AbstractTickableSoundInstance {
        private float want;
        private boolean last;

        public Loop(String name, float pitch) {
            super(of(name), SoundSource.AMBIENT, RandomSource.create());
            looping = true;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.01f;
            this.pitch = pitch;
        }

        public void level(float loud) {
            want = loud;
        }

        /** It dies away. */
        public void end() {
            want = 0;
            last = true;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            volume += (want - volume) * 0.2f;
            if (last && volume < 0.01f) stop();
        }
    }
}
