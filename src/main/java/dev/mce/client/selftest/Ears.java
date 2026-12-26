package dev.mce.client.selftest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;

/** What is heard now, for a test nobody listens to (D64). */
final class Ears implements SoundEventListener {
    private static final int MANY = 40;

    private final List<SoundInstance> heard = new ArrayList<>();

    @Override
    public void onPlaySound(SoundInstance sound, WeighedSoundEvents what, float range) {
        heard.add(sound);
    }

    String now(Minecraft mc) {
        var all = mc.getSoundManager();
        StringBuilder out = new StringBuilder(all.getDebugString());
        for (SoundInstance s : heard)
            if (all.isActive(s) && (s.getLocation().getPath().contains("/") || s.isLooping()))
                out.append("\n    ")
                        .append(heard.stream()
                                .filter(o -> o.getLocation().equals(s.getLocation()))
                                .count())
                        .append("x ")
                        .append(s.getLocation())
                        .append(" ")
                        .append(String.format("%.2f", s.getVolume()));
        Map<ResourceLocation, Integer> often = new TreeMap<>();
        for (SoundInstance s : heard) often.merge(s.getLocation(), 1, Integer::sum);
        often.forEach((what, times) -> {
            if (times >= MANY)
                out.append("\n    often: ").append(times).append("x ").append(what);
        });
        return out.toString();
    }

    /** How often sounds of such a name were heard since the last question, and how high. */
    String of(String name) {
        var all = heard.stream()
                .filter(s -> s.getLocation().getPath().startsWith(name))
                .toList();
        heard.removeAll(all);
        var high = all.stream().mapToDouble(SoundInstance::getPitch).summaryStatistics();
        return all.isEmpty()
                ? "none"
                : String.format(
                        "%dx %s, height %.2f-%.2f",
                        all.size(), all.get(0).getLocation(), high.getMin(), high.getMax());
    }

    void music(Minecraft mc, double loud) {
        mc.options
                .getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC)
                .set(loud);
    }
}
