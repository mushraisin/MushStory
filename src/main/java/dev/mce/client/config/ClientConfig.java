package dev.mce.client.config;

import dev.mce.client.anim.FaceLook;
import dev.mce.data.model.Mien;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Per-player presentation and accessibility settings (APPENDIX A: accessibility is P0, so it is
 * part of the skeleton). Read by the dialogue UI in M3 and the scene player in M4.
 */
public final class ClientConfig {
    private final ModConfigSpec spec;
    private final ModConfigSpec.DoubleValue textScale;
    private final ModConfigSpec.DoubleValue typewriterSpeed;
    private final ModConfigSpec.BooleanValue holdToSkip;
    private final ModConfigSpec.BooleanValue showSubtitles;
    private final ModConfigSpec.BooleanValue npcNames;
    private final ModConfigSpec.EnumValue<NpcSpeech> npcSpeech;
    private final ModConfigSpec.BooleanValue faces;
    private final ModConfigSpec.BooleanValue mouths;
    private final ModConfigSpec.DoubleValue storyMusic;
    private final ModConfigSpec.DoubleValue letterSounds;
    private final ModConfigSpec.BooleanValue ownEyes;
    private final ModConfigSpec.BooleanValue ownMouth;
    private final ModConfigSpec.BooleanValue sceneEffects;
    private final ModConfigSpec.BooleanValue rewind;
    private final ModConfigSpec.BooleanValue questMarkers;
    private final ModConfigSpec.BooleanValue belt;
    private final ModConfigSpec.BooleanValue sky;
    private final ModConfigSpec.BooleanValue lamps;

    public ClientConfig() {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("accessibility");
        textScale = b.comment("Scale of dialogue and subtitle text.")
                .translation("mce.config.textScale")
                .defineInRange("textScale", 1.0, 0.5, 3.0);
        typewriterSpeed = b.comment("Typewriter speed multiplier. Use a large value to show lines instantly.")
                .translation("mce.config.typewriterSpeed")
                .defineInRange("typewriterSpeed", 1.0, 0.25, 100.0);
        holdToSkip = b.comment("Require holding the key to skip a cutscene instead of a single press.")
                .translation("mce.config.holdToSkip")
                .define("holdToSkip", true);
        showSubtitles = b.comment("Show subtitles for voiced lines and cutscenes.")
                .translation("mce.config.showSubtitles")
                .define("showSubtitles", true);
        b.pop();
        b.push("npcs");
        npcNames = b.comment("Show names over NPC heads (if the story allows it for that NPC).")
                .translation("mce.config.npcNames")
                .define("npcNames", true);
        npcSpeech = b.comment("Where short NPC lines appear: OVERHEAD, HOTBAR or OFF.")
                .translation("mce.config.npcSpeech")
                .defineEnum("npcSpeech", NpcSpeech.OVERHEAD);
        faces = b.comment("Eyes, eyelids and brows move in all faces on this computer.")
                .translation("mce.config.faces")
                .define("faces", true);
        mouths = b.comment("Mouths move in all faces on this computer.")
                .translation("mce.config.mouths")
                .define("mouths", true);
        storyMusic = b.comment("How loud the music of stories is, 0 to 1. It does not hang on the music of the game.")
                .translation("mce.config.storyMusic")
                .defineInRange("storyMusic", 1.0, 0, 1);
        letterSounds = b.comment("How loud the letters of lines without a voice are, 0 to 1.")
                .translation("mce.config.letterSounds")
                .defineInRange("letterSounds", 1.0, 0, 1);
        ownEyes = b.comment("Eyes and brows move in the face of your own player. Everybody sees it so.")
                .translation("mce.config.ownEyes")
                .define("ownEyes", true);
        ownMouth = b.comment("The mouth moves in the face of your own player. Everybody sees it so.")
                .translation("mce.config.ownMouth")
                .define("ownMouth", true);
        sceneEffects = b.comment("Colour filters and blurred backgrounds in cutscenes.")
                .translation("mce.config.sceneEffects")
                .define("sceneEffects", true);
        rewind = b.comment("Every cutscene can be wound with the arrow keys, not only one started from the editor. For authors.")
                .translation("mce.config.rewind")
                .define("windEveryScene", false);
        questMarkers = b.comment("Show the place of the current quest in the world.")
                .translation("mce.config.questMarkers")
                .define("questMarkers", true);
        sky = b.comment("Sky, clouds and shadows of the sun as the story wants. Off leaves them as the game has them.")
                .translation("mce.config.sky")
                .define("sky", true);
        lamps = b.comment("Torches, lanterns and lava give coloured light with shadows.")
                .translation("mce.config.lamps")
                .define("lamps", true);
        belt = b.comment("Health, food and items look as the story wants. Off leaves them as the game has them.")
                .translation("mce.config.belt")
                .define("belt", true);
        b.pop();
        spec = b.build();
    }

    public ModConfigSpec spec() {
        return spec;
    }

    public double textScale() {
        return textScale.get();
    }

    public double typewriterSpeed() {
        return typewriterSpeed.get();
    }

    public boolean holdToSkip() {
        return holdToSkip.get();
    }

    public boolean npcNames() {
        return npcNames.get();
    }

    public NpcSpeech npcSpeech() {
        return npcSpeech.get();
    }

    public boolean questMarkers() {
        return questMarkers.get();
    }

    public boolean belt() {
        return belt.get();
    }

    public boolean sceneEffects() {
        return sceneEffects.get();
    }

    public boolean sky() {
        return sky.get();
    }

    public boolean lamps() {
        return lamps.get();
    }

    public boolean rewind() {
        return rewind.get();
    }

    public void rewind(boolean to) {
        rewind.set(to);
        rewind.save();
    }

    public double storyMusic() {
        return storyMusic.get();
    }

    public void storyMusic(double to) {
        storyMusic.set(to);
        storyMusic.save();
    }

    public double letterSounds() {
        return letterSounds.get();
    }

    public void letterSounds(double to) {
        letterSounds.set(to);
        letterSounds.save();
    }

    /** What a face may do with these settings. */
    public FaceLook faces() {
        return new FaceLook(
                faces.get(),
                faces.get(),
                mouths.get(),
                dev.mce.data.model.FaceDef.Marks.NONE,
                dev.mce.data.model.FaceDef.Colors.NONE);
    }

    /** What the player wants for their own face. */
    public Mien ownFace() {
        return new Mien(ownEyes.get(), ownEyes.get(), ownMouth.get());
    }

    /** Changes a setting by name for this run only (self-test). */
    public boolean override(String name, String value) {
        switch (name) {
            case "npcNames" -> npcNames.set(Boolean.parseBoolean(value));
            case "sceneEffects" -> sceneEffects.set(Boolean.parseBoolean(value));
            case "questMarkers" -> questMarkers.set(Boolean.parseBoolean(value));
            case "sky" -> sky.set(Boolean.parseBoolean(value));
            case "lamps" -> lamps.set(Boolean.parseBoolean(value));
            case "belt" -> belt.set(Boolean.parseBoolean(value));
            case "faces" -> faces.set(Boolean.parseBoolean(value));
            case "mouths" -> mouths.set(Boolean.parseBoolean(value));
            case "storyMusic" -> storyMusic.set(Double.parseDouble(value));
            case "ownEyes" -> ownEyes.set(Boolean.parseBoolean(value));
            case "ownMouth" -> ownMouth.set(Boolean.parseBoolean(value));
            case "rewind" -> rewind.set(Boolean.parseBoolean(value));
            case "npcSpeech" -> npcSpeech.set(NpcSpeech.valueOf(value));
            case "far" -> // a setting of the game itself, for measuring
                net.minecraft.client.Minecraft.getInstance().options.renderDistance().set(Integer.parseInt(value));
            default -> {
                return false;
            }
        }
        return true;
    }

    public boolean showSubtitles() {
        return showSubtitles.get();
    }
}
