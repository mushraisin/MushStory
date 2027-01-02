package dev.mce.editor;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** First colours of things, the first clothes of somebody, and a whole look by chance (D260). */
final class WardrobeIdeas {
    private static final int GOLD = 0xD6AC4C;
    private static final Map<String, int[]> FIRST = Map.ofEntries(
            Map.entry("top", new int[] {0xE6DABE, 0xB03A3E, 0x2E3E66}),
            Map.entry("legs", new int[] {0x6B4A34, 0xC9AE82, 0xEFEBE4}),
            Map.entry("shoes", new int[] {0x6E4630, GOLD, 0xB03A3E}),
            Map.entry("skirt", new int[] {0x34543E, GOLD, 0xC9AE82}),
            Map.entry("over", new int[] {0x2F6E74, GOLD, 0xB03A3E}),
            Map.entry("belt", new int[] {0x84583A, GOLD, GOLD}),
            Map.entry("hands", new int[] {0x6B4A34, GOLD, 0x7FE0E8}),
            Map.entry("neck", new int[] {0xB03A3E, GOLD, GOLD}),
            Map.entry("cloak", new int[] {0x8A2A34, GOLD, GOLD}),
            Map.entry("hat", new int[] {0x46342C, 0xB03A3E, GOLD}),
            Map.entry("mask", new int[] {0x3C3B46, GOLD, 0x7AA6CC}));
    /** Cloth that goes together; each row is one wardrobe. */
    private static final int[][] SETS = {
        {0xE6DABE, 0x6B4A34, 0x34543E, GOLD}, {0xEFEBE4, 0x3C3B46, 0x2E3E66, GOLD}, {0x7AA6CC, 0x46342C, 0x6B4A34, 0xC9AE82},
        {0xC9AE82, 0x46342C, 0xA4552E, GOLD}, {0xEFEBE4, 0x2A2732, 0x8A2A34, 0xB8BEC8}, {0xA890C8, 0x3E3A74, 0x6A4E96, GOLD},
        {0x86BCA2, 0x525868, 0x2F6E74, 0xEFEBE4}, {0xE0BC58, 0x465E86, 0xB03A3E, 0xEFEBE4}, {0x7E828C, 0x2A2732, 0x6E6C40, 0x84583A},
        {0xBCD8E4, 0x2E3E66, 0x525868, 0xB8BEC8}
    };
    private static final int[] SKIN = {0xF4D9C6, 0xF2CDB0, 0xEBBE98, 0xD9A478, 0xC79468, 0xA8714A, 0x80543A, 0x5E3E30};
    private static final int[] HAIR = {
        0x2C2633, 0x4A3228, 0x6B4230, 0x845A3C, 0xB07E48, 0xD9B264, 0xE8CC88, 0xB4552B, 0x8E3F2A, 0x8E8480, 0xD0CED6
    };
    private static final int[] EYES = {0x4F9A62, 0x3E86C0, 0x6B432A, 0x77858F, 0xB87C2E, 0x8460B8, 0x3A2A24};

    private WardrobeIdeas() {}

    static Dress first(boolean she) {
        Dress d = new Dress("", she, 0xF2CDB0, 0x6B4230, she ? 0x4F9A62 : 0x3E86C0, List.of());
        for (String p : List.of(she ? "face/woman" : "face/man", she ? "hair/long" : "hair/messy")) d = d.on(new Dress.Worn(p, List.of()), false);
        d = d.on(new Dress.Worn("top/shirt_v", List.of(0xE6DABE)), false);
        d = d.on(new Dress.Worn("legs/trousers", List.of(0x6B4A34)), false);
        return d.on(new Dress.Worn("shoes/boots", List.of(0x6E4630)), false);
    }

    /** What is put on in place of another thing takes its colours. */
    static List<Integer> colours(Dress d, Tailor.Piece p) {
        List<Integer> out = new ArrayList<>();
        int[] first = FIRST.getOrDefault(p.kind(), new int[] {0x808080, GOLD, GOLD});
        for (int i = 0; i < p.paints(); i++) out.add(first[i]);
        if (!Tailor.several(p.kind()))
            d.worn().stream().filter(w -> w.kind().equals(p.kind())).findFirst().ifPresent(w -> {
                for (int i = 0; i < Math.min(out.size(), w.colours().size()); i++) out.set(i, w.colours().get(i));
            });
        return List.copyOf(out);
    }

    /** Somebody new; the skin below, when there is one, stays and only the clothes over it are others. */
    static Dress chance(Dress now, Tailor tailor, boolean she, Random r) {
        int[] set = SETS[r.nextInt(SETS.length)];
        Dress d = now.base().isEmpty()
                ? new Dress("", now.slim(), SKIN[r.nextInt(SKIN.length)], HAIR[r.nextInt(HAIR.length)], EYES[r.nextInt(EYES.length)], List.of())
                : now.with(List.of());
        if (now.base().isEmpty()) {
            d = some(d, tailor, "face", r, set, p -> p.id().startsWith(she ? "face/woman" : "face/man"));
            d = some(d, tailor, "hair", r, set, p -> she || !p.id().matches("hair/(pony.*|twintails|braids|bun|crown_braid|side_braid|bob_bangs|bangs)"));
            if (!she && r.nextInt(3) == 0) d = some(d, tailor, "beard", r, set, p -> true);
            d = some(d, tailor, "top", r, set, p -> !p.id().equals("top/sleeveless"));
            d = some(d, tailor, "legs", r, set, p -> true);
            d = some(d, tailor, "shoes", r, set, p -> true);
            if (she && r.nextInt(5) < 2) d = some(d, tailor, "skirt", r, set, p -> true);
        }
        String[] more = {"over", "belt", "neck", "cloak", "hat", "hands"};
        int[] often = {6, 5, 3, 2, 3, 2};
        for (int i = 0; i < more.length; i++) if (r.nextInt(10) < often[i]) d = some(d, tailor, more[i], r, set, p -> !p.id().matches("neck/(cracks|chest_light)|hands/(crystal_arm|rune_arms|metal_arm)|hat/(ears|horns)|cloak/wings"));
        return d;
    }

    private static Dress some(Dress d, Tailor t, String kind, Random r, int[] set, java.util.function.Predicate<Tailor.Piece> may) {
        List<Tailor.Piece> all = t.of(kind).stream().filter(may).toList();
        if (all.isEmpty()) return d;
        Tailor.Piece p = all.get(r.nextInt(all.size()));
        int main = switch (kind) {
            case "top" -> set[0];
            case "legs" -> set[1];
            case "shoes", "belt", "hands" -> r.nextBoolean() ? 0x6E4630 : 0x3C3B46;
            case "skirt", "over" -> set[2];
            default -> set[r.nextInt(3)];
        };
        int[] all3 = {main, set[3], set[r.nextInt(3)]};
        List<Integer> c = new ArrayList<>();
        for (int i = 0; i < p.paints(); i++) c.add(all3[i]);
        return d.on(new Dress.Worn(p.id(), List.copyOf(c)), false);
    }
}
