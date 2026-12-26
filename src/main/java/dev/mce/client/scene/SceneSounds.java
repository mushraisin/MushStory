package dev.mce.client.scene;

import dev.mce.client.SoundLevelEvent;
import dev.mce.client.sound.StoryTone;
import dev.mce.data.model.Enums;
import dev.mce.data.model.TrackKey;
import dev.mce.data.model.V3;
import dev.mce.runtime.timeline.AnchorFrame;
import dev.mce.runtime.timeline.Loudness;
import dev.mce.runtime.timeline.SceneTimeline;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/** The sounds one scene has started, so they can fade out with it. */
public final class SceneSounds {
    private final List<SceneSound> sounds = new ArrayList<>();

    private float level = 1;

    /** Music and the sounds of the place give way to a voice and come back after it. */
    public void tick() {
        SoundManager all = Minecraft.getInstance().getSoundManager();
        float to = 1;
        for (SceneSound s : sounds) if (s.duck < to && all.isActive(s)) to = s.duck;
        if (level == to) return;
        level = level > to ? Math.max(to, level - 0.12f) : Math.min(to, level + 0.05f);
        all.updateSourceVolume(SoundSource.MUSIC, 1); // counts every sound anew, the number is not used
    }

    /** A scene plays music of its own. */
    public boolean music() {
        SoundManager all = Minecraft.getInstance().getSoundManager();
        return sounds.stream().anyMatch(s -> s.tone() && all.isActive(s));
    }

    public void onLevel(SoundLevelEvent e) {
        SoundSource s = e.sound().getSource();
        boolean gives = StoryTone.is(e.sound()) || s == SoundSource.MUSIC || s == SoundSource.AMBIENT || s == SoundSource.RECORDS;
        if (gives && !(e.sound() instanceof SceneSound mine && mine.duck < 1)) e.quieter(level);
    }

    /**
     * What a scene plays when it is entered at {@code tick}: the sounds of this tick from their beginning, and
     * those that have begun before it and still go on.
     */
    void enter(SceneTimeline scene, int tick, AnchorFrame frame) {
        for (SceneTimeline.Fired f : scene.crossed(-1, tick))
            if (f.key() instanceof TrackKey.Audio a && a.ticks().orElse(Integer.MAX_VALUE) > tick - a.t())
                if (a.t() == tick || a.ticks().isPresent() || goesOn(a)) play(a, frame, tick - a.t());
    }

    /** Music and long voices, not a knock that is over since long. */
    private static boolean goesOn(TrackKey.Audio a) {
        var found = Minecraft.getInstance().getSoundManager().getSoundEvent(a.sound());
        return found != null && found.getSound(RandomSource.create()).shouldStream();
    }

    void play(TrackKey.Audio a, AnchorFrame frame) {
        play(a, frame, 0);
    }

    private void play(TrackKey.Audio a, AnchorFrame frame, int late) {
        SoundSource source = switch (a.category()) {
            case MUSIC, SFX -> SoundSource.MASTER;
            case AMBIENT -> SoundSource.AMBIENT;
            case VOICE -> SoundSource.VOICE;
        };
        V3 w = a.pos().map(frame::toWorld).orElse(new V3(0, 0, 0));
        SceneSound sound = new SceneSound(
                SoundEvent.createVariableRangeEvent(a.sound()),
                source,
                a.category() == Enums.AudioCategory.MUSIC,
                Loudness.of(a),
                a.pitch(),
                a.duck().orElse(1f),
                a.pos().isPresent(),
                w.x(),
                w.y(),
                w.z(),
                (a.from() + late * a.pitch()) / 20.0,
                late,
                a.ticks().orElse(-1));
        sounds.removeIf(SceneSound::isStopped);
        sounds.add(sound);
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    /** The scene stands still; and it was wound meanwhile. */
    private boolean still, wound;

    /** The scene stands still or goes on; true when its sounds have to begin anew. */
    boolean hold(boolean on) {
        if (on == still) return false;
        still = on;
        sounds.forEach(s -> s.still = on);
        SoundManager all = Minecraft.getInstance().getSoundManager();
        if (on) all.pause();
        else all.resume();
        boolean anew = wound;
        wound = false;
        return anew;
    }

    /** It goes on from somewhere else; true when they wait until it no longer stands still. */
    boolean anew() {
        cut();
        wound = still;
        return still;
    }

    /** At once, without fading. */
    void cut() {
        sounds.forEach(Minecraft.getInstance().getSoundManager()::stop);
        sounds.clear();
    }

    void release() {
        sounds.forEach(SceneSound::release);
        sounds.clear();
    }
}
