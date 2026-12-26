package dev.mce.editor;

import java.util.List;
import java.util.stream.Stream;

/** The skins the mod brings along, painted by tools/make_skins.py (D222). */
final class OurSkins {
    /** Women have slim arms, men wide ones. */
    static final List<String> WOMEN = of(
                    "slim",
                    "mira daryna ivy rosa farmer_f baker_f florist healer_f teacher_f student_f scholar_f doctor_f "
                    + "hunter_f ranger_f knight_f guard_f mage_f witch priestess queen noble_f maid bard_f sailor_f "
                    + "pirate_f smith_f engineer_f alchemist_f traveller_f villager_f wreath_f elder_f city_f sport_f "
                    + "hoodie_f sweater_f rock_f soldier_f survivor_f north_f desert_f dancer assassin_f reader_f"),
            MEN = of(
                    "wide",
                    "farmer_m baker_m healer_m teacher_m student_m scholar_m doctor_m hunter_m ranger_m knight_m "
                    + "blackknight guard_m mage_m necromancer monk priest king noble_m bard_m sailor_m captain "
                    + "pirate_m smith_m engineer_m alchemist_m traveller_m merchant cossack villager_m elder_m city_m "
                    + "suit_m sport_m hoodie_m sweater_m soldier_m survivor_m north_m desert_m assassin_m prisoner");

    private OurSkins() {}

    private static List<String> of(String arms, String names) {
        return Stream.of(names.split(" "))
                .map(n -> EditorKnown.OURS + arms + "/" + n + ".png")
                .toList();
    }
}
