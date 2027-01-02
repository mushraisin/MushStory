package dev.mce.runtime.dialogue;

import dev.mce.data.model.DialogueNode;
import dev.mce.data.model.Enums;
import dev.mce.data.model.Enums.Mood;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** What those who speak do by themselves when the author says nothing (D147): little, and not at every line. */
final class Hands {
    private static final String[] CALM = {"talk_nod", "", "", "talk_shift", "", "talk_nod", ""};

    private final Enums.Hands how;
    private final Map<ResourceLocation, Integer> lines = new HashMap<>();

    Hands(Enums.Hands how) {
        this.how = how;
    }

    /** @param still sits, works or stands in a pose: only the head may move */
    Optional<ResourceLocation> of(ResourceLocation who, DialogueNode.Line l, boolean still) {
        int n = lines.merge(who, 1, Integer::sum) - 1;
        Mood mood = l.mood().or(() -> l.portrait().flatMap(Mood::named)).orElse(Mood.NEUTRAL);
        String name =
                switch (how) {
                    case QUIET -> "";
                    case CALM -> CALM[Math.floorMod(who.hashCode() + n, CALM.length)];
                    case LIVELY ->
                        switch (mood) {
                            case HAPPY, LIVELY, TOUCHED -> "talk_happy";
                            case ANGRY -> "talk_angry";
                            case SAD, TIRED, TEARFUL, CRYING, EXHAUSTED -> "talk_sad";
                            default -> "talk";
                        };
                };
        if (still && !name.isEmpty()) name = how == Enums.Hands.LIVELY ? "" : "talk_nod";
        return name.isEmpty() ? Optional.empty() : Optional.of(ResourceLocation.fromNamespaceAndPath("mce", name));
    }
}
