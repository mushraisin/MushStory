package dev.mce.client.look;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import net.minecraft.resources.ResourceLocation;

/**
 * Colours of the mechanics that are in no picture (D197). A pack or the author may have others:
 * {@code assets/mce/look/tints.json}, {@code {"duel.low": "#3a2436"}}. How see-through one is stays as it was.
 */
public enum Tint {
    BOARD_INK("board", "ink", 0xFF33241E),
    BOARD_THREAD("board", "thread", 0xB52A25),
    BOARD_LIGHT("board", "light", 0xFFC54A),
    CAMP_STAR("camp", "star", 0x5A9CFF),
    CAMP_STAR_CORE("camp", "star_core", 0xEAF7FF),
    CAMP_FRESH("camp", "fresh", 0xFFB65A),
    CAMP_FRESH_CORE("camp", "fresh_core", 0xFFF0CC),
    CAMP_FAR("camp", "far", 0x8FA2D8),
    CAMP_LOW("camp", "low", 0x1E4C8C),
    CAMP_HIGH("camp", "high", 0x0A1C46),
    PHONE_WORDS_EDGE("phone_words", "edge", 0xFF060A16),
    CODE_WORDS("code", "words", 0xFFF4E6CC),
    CODE_CALM("code", "calm", 0xFFB4A698),
    CODE_BAD("code", "bad", 0xFFFF8A78),
    CODE_INK("code", "ink", 0xE6241A2C),
    CODE_PALE("code", "pale", 0xB4433848),
    CODE_RED("code", "red", 0xE0A02430),
    EXAMINE_WORDS("examine", "words", 0xFFF0E2C4),
    EXAMINE_CALM("examine", "calm", 0xFFA8998A),
    HANDLIGHT_WEAK("handlight", "weak", 0xFF8A3A),
    HIDE_DARK("hide", "dark", 0x5A5660),
    INQUIRY_CALM("inquiry", "calm", 0xFFB4A698),
    INQUIRY_INK("inquiry", "ink", 0xE6241A34),
    INQUIRY_OLD("inquiry", "old", 0x9A3A3044),
    INQUIRY_TRUTH("inquiry", "truth", 0xF01E5A3C),
    INQUIRY_ANGRY("inquiry", "angry", 0xF0902028),
    INQUIRY_STRUCK("inquiry", "struck", 0xD0A02430),
    LENS_DARK("lens", "dark", 0xFF030406),
    TITLES_LIGHT("titles", "light", 0x5794FF),
    MURMUR_WORDS("murmur", "words", 0xFFC3CCDC),
    NIGHT_MENU_DARK("night_menu", "dark", 0x03060F),
    PHONE_THEIRS("phone", "theirs", 0xFF1A2C54),
    PHONE_THEIR_EDGE("phone", "their_edge", 0xFF4670B4),
    PHONE_MINE("phone", "mine", 0xFF583A1E),
    PHONE_MY_EDGE("phone", "my_edge", 0xFFDCA050),
    PHONE_WORDS("phone", "words", 0xFFE2ECFF),
    PHONE_WARM("phone", "warm", 0xFFFFEBC8),
    PHONE_SOFT("phone", "soft", 0xFF8CA0C8),
    REEL_DARK("reel", "dark", 0xFF02040A),
    RUNE_LIGHT("rune", "light", 0xFF8FE6FF),
    TWIN_GOLD("twin", "gold", 0xFFD890),
    TWIN_PURPLE("twin", "purple", 0xB98CFF),
    VISION_LIGHT("vision", "light", 0x8FE6FF),
    SIGNS_DARK("signs", "dark", 0x04070F),
    SIGNS_WARM("signs", "warm", 0xFFCE78),
    SIGNS_LIT("signs", "lit", 0xFFFFE3AE),
    SKY_DAY_LOW("sky", "day_low", 0xC4DCF2),
    SKY_DAY_MIDDLE("sky", "day_middle", 0x86B6EE),
    SKY_DAY_HIGH("sky", "day_high", 0x3F7ACF),
    SKY_DAY_CLOUD("sky", "day_cloud", 0xFFFFFF),
    SKY_DAY_SHADE("sky", "day_shade", 0xA9BCDA),
    SKY_SUN("sky", "sun", 0xFFE2AE),
    SKY_DAWN_LOW("sky", "dawn_low", 0xDDA08E),
    SKY_DAWN_MIDDLE("sky", "dawn_middle", 0x8E86B8),
    SKY_DAWN_HIGH("sky", "dawn_high", 0x3C4F90),
    SKY_DAWN_CLOUD("sky", "dawn_cloud", 0xF7BFA2),
    SKY_DAWN_SHADE("sky", "dawn_shade", 0x776A9C),
    SKY_DAWN_GLOW("sky", "dawn_glow", 0xFF8636),
    SKY_NIGHT_LOW("sky", "night_low", 0x1B2944),
    SKY_NIGHT_MIDDLE("sky", "night_middle", 0x0E1832),
    SKY_NIGHT_HIGH("sky", "night_high", 0x060A1A),
    SKY_NIGHT_CLOUD("sky", "night_cloud", 0x30405F),
    SKY_NIGHT_SHADE("sky", "night_shade", 0x141D33),
    SKY_RAIN_LOW("sky", "rain_low", 0x929DAA),
    SKY_RAIN_MIDDLE("sky", "rain_middle", 0x74808F),
    SKY_RAIN_HIGH("sky", "rain_high", 0x5A6675),
    SKY_RAIN_CLOUD("sky", "rain_cloud", 0x8D97A5),
    SKY_RAIN_SHADE("sky", "rain_shade", 0x5B6573),
    LAMPS_FIRE("lamps", "fire", 0xFFC07C),
    LAMPS_LAVA("lamps", "lava", 0xFF7428),
    LAMPS_SOUL("lamps", "soul", 0x5FD6F2),
    LAMPS_RED("lamps", "red", 0xFF4A34),
    LAMPS_COLD("lamps", "cold", 0xA4E6E4),
    LAMPS_MAGIC("lamps", "magic", 0xB088FF),
    DUEL_LOW("duel", "low", 0xFF3A2436),
    DUEL_MIDDLE("duel", "middle", 0xFF1A1836),
    DUEL_HIGH("duel", "high", 0xFF070816),
    DUEL_GROUND("duel", "ground", 0xFF5766A8),
    DREAM_DREAM_LOW("dream", "dream_low", 0xFF5E5FA8),
    DREAM_DREAM_MIDDLE("dream", "dream_middle", 0xFF2E2C6E),
    DREAM_DREAM_HIGH("dream", "dream_high", 0xFF0C0D2C),
    DREAM_MEMORY_LOW("dream", "memory_low", 0xFFEADBBB),
    DREAM_MEMORY_MIDDLE("dream", "memory_middle", 0xFFDCC59A),
    DREAM_MEMORY_HIGH("dream", "memory_high", 0xFFB99A6C),
    DREAM_NIGHTMARE_LOW("dream", "nightmare_low", 0xFF5A1814),
    DREAM_NIGHTMARE_MIDDLE("dream", "nightmare_middle", 0xFF2C0B10),
    DREAM_NIGHTMARE_HIGH("dream", "nightmare_high", 0xFF0A0407);

    public static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath("mce", "look/tints.json");

    public final String group, name;
    public final int usual;
    private volatile int now;

    Tint(String group, String name, int usual) {
        this.group = group;
        this.name = name;
        this.usual = usual;
        now = usual;
    }

    public String id() {
        return group + "." + name;
    }

    public int now() {
        return now;
    }

    /** Red (16), green (8) or blue (0), from 0 to 1. */
    public float part(int shift) {
        return (now >> shift & 255) / 255f;
    }

    /** When the game starts, after F3+T and after a change. */
    public static void load() {
        JsonObject o = new JsonObject();
        try {
            byte[] b = Layer.now(FILE);
            if (b != null) o = JsonParser.parseString(new String(b, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().warn("{} cannot be read", FILE, e);
        }
        of(o);
    }

    public static void of(JsonObject o) {
        for (Tint t : values()) t.now = o.has(t.id()) ? Looks.color(o.get(t.id()).getAsString(), t.usual) : t.usual;
    }
}
