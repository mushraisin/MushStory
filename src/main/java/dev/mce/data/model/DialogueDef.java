package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.google.gson.JsonElement;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.ExtraCodecs;

/** A dialogue graph file (DATA_FORMAT §6). The "editor" blob is kept verbatim for the editor. */
public record DialogueDef(
        String entry,
        List<ResourceLocation> participants,
        Settings settings,
        List<DialogueNode> nodes,
        Optional<JsonElement> editor) {

    /**
     * @param presentation {@code screen}: modal dialogue box; {@code hud}: lines and choices over
     *     the HUD while the player keeps moving (lines auto-advance, choices by number keys)
     * @param hands how much those who speak move by themselves, without a remark (D147)
     * @param meanwhile what those who speak do when the player walks about ({@code hud}, D148)
     * @param away what happens when the player goes more than {@code far} blocks from who speaks
     * @param calls what is called after them then, one after another
     * @param letters what is heard while the letters of a line without a voice come (D216)
     * @param film the camera shows the talk by itself: both, from the shoulder, the face (D63)
     */
    public record Settings(
            int typewriterCps,
            boolean autoAdvance,
            boolean skippable,
            Enums.Presentation presentation,
            boolean film,
            Enums.Hands hands,
            Enums.Meanwhile meanwhile,
            Enums.Away away,
            double far,
            List<String> calls,
            LetterSound letters) {
        public static final Settings DEFAULT = new Settings(
                40,
                false,
                true,
                Enums.Presentation.SCREEN,
                false,
                Enums.Hands.CALM,
                Enums.Meanwhile.OWN,
                Enums.Away.WAIT,
                14,
                List.of(),
                LetterSound.SOFT);

        /** The player is free meanwhile. */
        public boolean alive() {
            return presentation == Enums.Presentation.HUD;
        }

        public static final Codec<Settings> CODEC = StrictCodec.of(RecordCodecBuilder.<Settings>mapCodec(i -> i.group(
                        opt("typewriterCps", Primitives.intRange(1, 1000), 40).forGetter(Settings::typewriterCps),
                        opt("autoAdvance", Codec.BOOL, false).forGetter(Settings::autoAdvance),
                        opt("skippable", Codec.BOOL, true).forGetter(Settings::skippable),
                        opt("presentation", Enums.Presentation.CODEC, Enums.Presentation.SCREEN)
                                .forGetter(Settings::presentation),
                        opt("film", Codec.BOOL, false).forGetter(Settings::film),
                        opt("hands", Enums.Hands.CODEC, Enums.Hands.CALM).forGetter(Settings::hands),
                        opt("meanwhile", Enums.Meanwhile.CODEC, Enums.Meanwhile.OWN)
                                .forGetter(Settings::meanwhile),
                        opt("away", Enums.Away.CODEC, Enums.Away.WAIT).forGetter(Settings::away),
                        opt("far", Primitives.doubleRange(3, 256), 14.0).forGetter(Settings::far),
                        opt("calls", IndexedListCodec.of(Primitives.TEXT_KEY), List.<String>of())
                                .forGetter(Settings::calls),
                        opt("letters", LetterSound.CODEC, LetterSound.SOFT).forGetter(Settings::letters))
                .apply(i, Settings::new)));
    }

    public static final Codec<DialogueDef> CODEC = StrictCodec.of(RecordCodecBuilder.<DialogueDef>mapCodec(i -> i.group(
                    req("entry", Primitives.LOCAL).forGetter(DialogueDef::entry),
                    opt("participants", IndexedListCodec.of(Primitives.ID), List.<ResourceLocation>of())
                            .forGetter(DialogueDef::participants),
                    opt("settings", Settings.CODEC, Settings.DEFAULT).forGetter(DialogueDef::settings),
                    req("nodes", IndexedListCodec.of(DialogueCodecs.NODE_CODEC, 1, 10_000))
                            .forGetter(DialogueDef::nodes),
                    opt("editor", ExtraCodecs.JSON).forGetter(DialogueDef::editor))
            .apply(i, DialogueDef::new)));
}
