package dev.mce.editor;

import com.google.gson.JsonObject;
import dev.mce.core.Look.Tone;
import java.util.List;

/** Colours to begin with (D70). */
final class ReadyLooks {
    static final List<String> NAMES = List.of("night", "parchment", "forest", "ruby", "sea", "ash");

    private static final Tone[] ORDER = {
        Tone.GOLD,
        Tone.TEXT,
        Tone.SOFT,
        Tone.MUTED,
        Tone.OFF,
        Tone.PANEL,
        Tone.PANEL_LOW,
        Tone.INSET,
        Tone.BUTTON,
        Tone.BUTTON_LOW,
        Tone.LINE,
        Tone.RIM,
        Tone.BAND,
        Tone.PICKED
    };

    private static final int[][] COLORS = {
        {},
        {
            0xF2C46D, 0xFFF3DC, 0xE3CFA9, 0xB59B72, 0x7D6A4C, 0x4A3521, 0x2E2013, 0x1D140B, 0x5C4329, 0x45311D,
            0x7A5C38, 0x93713F, 0x2E2013, 0xF2C46D
        },
        {
            0xC7E27A, 0xF1F6E6, 0xC5D3BB, 0x8CA085, 0x5F7060, 0x1C3326, 0x0F1D16, 0x08110C, 0x26442F, 0x193022,
            0x3B5E45, 0x567A52, 0x10201A, 0xC7E27A
        },
        {
            0xF08A7A, 0xFBECEA, 0xDDBFBF, 0xA67F84, 0x75575C, 0x3A1620, 0x1F0B12, 0x12060A, 0x4C1D29, 0x33131C,
            0x6A2F3C, 0x8A4650, 0x240D15, 0xF08A7A
        },
        {
            0x7FD8E8, 0xEAF7FA, 0xB9D3DC, 0x7E9EAD, 0x577180, 0x11303F, 0x0A1B26, 0x061017, 0x174256, 0x0F2D3C,
            0x2C5B70, 0x437C90, 0x0B202C, 0x7FD8E8
        },
        {
            0xF2F2F2, 0xFFFFFF, 0xC9C9C9, 0x929292, 0x666666, 0x2A2A2C, 0x161617, 0x0C0C0D, 0x37373A, 0x262628,
            0x4C4C50, 0x68686C, 0x19191B, 0xFFFFFF
        }
    };

    private ReadyLooks() {}

    static JsonObject colors(int i) {
        JsonObject o = new JsonObject();
        for (int k = 0; k < COLORS[i].length; k++) o.addProperty(ORDER[k].id(), LookTake.hex(COLORS[i][k]));
        return o;
    }
}
