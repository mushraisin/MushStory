package dev.mce.core;

import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/** How the windows look (D70): the colours, and pictures that stand in for what is drawn in code. */
public final class Look {
    public enum Tone {
        GOLD(0xFFF0C27B),
        TEXT(0xFFF4F0E8),
        SOFT(0xFFC9CBD6),
        MUTED(0xFF8D93A8),
        OFF(0xFF666C80),
        PANEL(0xEE1D2233),
        PANEL_LOW(0xEE11141E),
        INSET(0xC00B0D14),
        BUTTON(0xF0262C40),
        BUTTON_LOW(0xF01A1F2E),
        LINE(0xFF3B435C),
        RIM(0xFF57536A),
        BAND(0xC8121622),
        PICKED(0x38F0C27B),
        GREEN(0xFF8FD6A0),
        RED(0xFFEF7D7D),
        BLUE(0xFF93BCF5);

        public final int usual;

        Tone(int usual) {
            this.usual = usual;
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * A picture whose corners keep their size while the middle stretches.
     *
     * @param corner of the picture, in its pixels
     * @param size of the corner on the screen
     */
    public record Slice(ResourceLocation texture, int width, int height, int corner, int size) {}

    public static final Look USUAL = new Look(Map.of(), Map.of(), true, Style.NONE);

    private final int[] tones = new int[Tone.values().length];
    private final Map<String, Slice> slices;
    private final boolean ornaments;
    private final Map<Tone, Integer> colors;
    private final Style style;

    /** @param colors what is not here stays as usual */
    public Look(Map<Tone, Integer> colors, Map<String, Slice> slices, boolean ornaments, Style style) {
        for (Tone t : Tone.values()) tones[t.ordinal()] = colors.getOrDefault(t, t.usual);
        this.slices = Map.copyOf(slices);
        this.ornaments = ornaments;
        this.colors = Map.copyOf(colors);
        this.style = style;
    }

    /** The same with other windows in the game part. */
    public Look with(Style other) {
        return new Look(colors, slices, ornaments, other);
    }

    public Style style() {
        return style;
    }

    /** What the look says itself goes first, then the style. */
    public int onPanel(Tone t) {
        return colors.getOrDefault(t, style.colors().getOrDefault(t, t.usual));
    }

    /** For words right over the world. */
    public int overWorld(Tone t) {
        Integer own = colors.containsKey(t) ? colors.get(t) : style.world().get(t);
        return own != null ? own : style.colors().getOrDefault(t, t.usual);
    }

    public int tone(Tone t) {
        return tones[t.ordinal()];
    }

    /** Null when it is drawn in code. */
    public Slice slice(String piece) {
        return slices.get(piece);
    }

    public boolean ornaments() {
        return ornaments;
    }
}
