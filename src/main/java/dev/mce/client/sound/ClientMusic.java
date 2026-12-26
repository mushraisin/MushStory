package dev.mce.client.sound;

import dev.mce.client.SoundLevelEvent;
import dev.mce.runtime.net.SoundPayloads;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.client.event.SelectMusicEvent;

/** The music of the story (D64): plays over and over, one piece goes into the next softly. */
public final class ClientMusic {
    private final List<Tune> tunes = new ArrayList<>();
    private final BooleanSupplier scene; // a scene plays its own music
    private final DoubleSupplier slider;
    private Tune now;
    private int silent;
    private boolean muted;

    /** @param slider how loud the player wants the music of stories, 0..1 */
    public ClientMusic(BooleanSupplier scene, DoubleSupplier slider) {
        this.scene = scene;
        this.slider = slider;
    }

    public void onLevel(SoundLevelEvent e) {
        if (StoryTone.is(e.sound())) e.slider((float) slider.getAsDouble());
    }

    /** The slider was moved. */
    public static void slid() {
        Minecraft.getInstance().getSoundManager().updateSourceVolume(SoundSource.MUSIC, 1); // counts every sound anew
    }

    public void onMusic(SoundPayloads.Music m) {
        ResourceLocation id = m.sound().map(ResourceLocation::tryParse).orElse(null);
        if (m.fade() == SoundPayloads.Music.ONCE) {
            if (id != null) Minecraft.getInstance().getSoundManager().play(new Once(id, m.volume()));
            return;
        }
        if (now != null && id != null && now.getLocation().equals(id)) {
            now.want = m.volume();
            now.step = m.fade() <= 0 ? 1 : 1f / m.fade();
            return;
        }
        if (now != null) now.leave(m.fade());
        now = null;
        if (id == null) return;
        play(new Tune(id, m.volume(), m.fade()));
        Minecraft mc = Minecraft.getInstance();
        // an author who plays with the music off would look for a mistake in the story
        if (slider.getAsDouble() <= 0 && mc.player != null && mc.player.hasPermissions(2))
            mc.player.displayClientMessage(Component.translatable("mce.music.off"), true);
    }

    private void play(Tune t) {
        now = t;
        silent = 0;
        tunes.add(t);
        Minecraft.getInstance().getSoundManager().play(t);
    }

    public void tick() {
        Minecraft mc = Minecraft.getInstance();
        tunes.removeIf(Tune::isStopped);
        if (now == null || mc.isPaused()) return;
        // turned down to nothing in the options, the game lets go of the sound but still calls it active
        boolean mute = slider.getAsDouble() <= 0
                || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0;
        if (!mute && muted) {
            now.leave(0);
            mc.getSoundManager().stop(now);
            play(new Tune(now.getLocation(), now.want, 20));
        }
        muted = mute;
        if (mute) return;
        // F3+T, another device for sound: the game has forgotten everything that played
        silent = mc.getSoundManager().isActive(now) ? 0 : silent + 1;
        if (silent > 40) play(new Tune(now.getLocation(), now.want, 20));
    }

    /** The game keeps its own music to itself meanwhile. */
    public void onSelect(SelectMusicEvent e) {
        if (now != null || !tunes.isEmpty()) e.overrideMusic(null);
    }

    public void reset() {
        tunes.forEach(t -> t.leave(0));
        tunes.clear();
        now = null;
    }

    private static final class Once extends AbstractSoundInstance implements StoryTone {
        Once(ResourceLocation id, float volume) {
            super(id, SoundSource.MASTER, RandomSource.create());
            this.volume = volume;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        @Override
        public boolean tone() {
            return true;
        }
    }

    private final class Tune extends AbstractTickableSoundInstance implements StoryTone {
        private float want;
        private float step;
        private boolean leaving;

        Tune(ResourceLocation id, float volume, int fade) {
            super(SoundEvent.createVariableRangeEvent(id), SoundSource.MASTER, RandomSource.create());
            this.want = volume;
            this.step = fade <= 0 ? 1 : 1f / fade;
            this.volume = fade <= 0 ? volume : 0;
            this.looping = true;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
        }

        void leave(int fade) {
            leaving = true;
            step = fade <= 0 ? 1 : Math.max(volume, 0.01f) / fade;
            if (fade <= 0) stop();
        }

        @Override
        public boolean tone() {
            return true;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            float to = leaving || scene.getAsBoolean() ? 0 : want;
            float by = leaving ? step : step * Math.max(want, 0.01f);
            volume = volume < to ? Math.min(to, volume + by) : Math.max(to, volume - by);
            if (leaving && volume <= 0) stop();
        }
    }
}
