package dev.mce.data.model;

import com.mojang.serialization.Codec;
import dev.mce.data.codec.Primitives;

/** Small closed vocabularies used across schemas, each with its JSON spelling. */
public final class Enums {
    private Enums() {}

    public enum SetOp {
        ASSIGN("="),
        ADD("+="),
        SUBTRACT("-="),
        TOGGLE("toggle");

        public final String id;

        SetOp(String id) {
            this.id = id;
        }

        public static final Codec<SetOp> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum QuestOp {
        START("start"),
        ADVANCE("advance"),
        COMPLETE("complete"),
        FAIL("fail");

        public final String id;

        QuestOp(String id) {
            this.id = id;
        }

        public static final Codec<QuestOp> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum AudioCategory {
        MUSIC("music"),
        AMBIENT("ambient"),
        VOICE("voice"),
        SFX("sfx");

        public final String id;

        AudioCategory(String id) {
            this.id = id;
        }

        public static final Codec<AudioCategory> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum Perspective {
        FIRST("first"),
        THIRD("third");

        public final String id;

        Perspective(String id) {
            this.id = id;
        }

        public static final Codec<Perspective> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** How a scene shows the players who take no part in it: blue glass, as they are, not at all (D151). */
    public enum Others {
        GHOST("ghost"),
        SHOW("show"),
        HIDE("hide"),
        /** Not even the one who watches: the scene is about characters or a place only. */
        NOBODY("nobody");

        public final String id;

        Others(String id) {
            this.id = id;
        }

        public static final Codec<Others> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** Ready looks for the picture; the shader scene_grade knows them by their order. */
    public enum Look {
        GREY("grey"),
        SEPIA("sepia"),
        COLD("cold"),
        WARM("warm"),
        NOIR("noir"),
        DREAM("dream"),
        DANGER("danger"),
        FADED("faded"),
        VIVID("vivid"),
        NIGHT("night"),
        HORROR("horror"),
        TINT("tint"),
        NEGATIVE("negative"),
        NIGHT_VISION("night_vision"),
        OLD_FILM("old_film"),
        VHS("vhs"),
        PIXELS("pixels"),
        DRUNK("drunk"),
        UNDERWATER("underwater"),
        SKETCH("sketch"),
        COMIC("comic"),
        TUNNEL("tunnel"),
        HEAT("heat");

        public final String id;

        Look(String id) {
            this.id = id;
        }

        public static final Codec<Look> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** How a dialogue is shown: a modal box, or an overlay while the player keeps moving. */
    public enum Presentation {
        SCREEN("screen"),
        HUD("hud");

        public final String id;

        Presentation(String id) {
            this.id = id;
        }

        public static final Codec<Presentation> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What the camera of a dialogue shows (D63). */
    /** What those who speak do meanwhile when the player is free to go (D148). */
    public enum Meanwhile {
        /** Goes on with its patrol, its work, its day. */
        OWN("own"),
        STAY("stay"),
        FOLLOW("follow");

        public final String id;

        Meanwhile(String id) {
            this.id = id;
        }

        public static final Codec<Meanwhile> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What becomes of the talk when the player goes too far away (D148). */
    public enum Away {
        WAIT("wait"),
        GO_ON("go_on"),
        END("end");

        public final String id;

        Away(String id) {
            this.id = id;
        }

        public static final Codec<Away> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What the hands of one who speaks do when the author says nothing about it (D147). */
    public enum Hands {
        QUIET("quiet"),
        CALM("calm"),
        LIVELY("lively");

        public final String id;

        Hands(String id) {
            this.id = id;
        }

        public static final Codec<Hands> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum TalkView {
        FACE("face"),
        SHOULDER("shoulder"),
        BOTH("both"),
        WIDE("wide"),
        ME("me"),
        EYES("eyes");

        public final String id;

        TalkView(String id) {
            this.id = id;
        }

        public static final Codec<TalkView> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What shows how strong an enemy still is (D160). */
    public enum BossLook {
        BLADE("blade"),
        HORNS("horns"),
        BANNER("banner"),
        LINE("line");

        public final String id;

        BossLook(String id) {
            this.id = id;
        }

        public static final Codec<BossLook> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** Where a duel seems to be (D161). */
    public enum DuelLook {
        MOON("moon"),
        PLAIN("plain");

        public final String id;

        DuelLook(String id) {
            this.id = id;
        }

        public static final Codec<DuelLook> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What a code is entered with (D158). */
    public enum LockLook {
        RINGS("rings"),
        TYPEWRITER("typewriter"),
        ABACUS("abacus");

        public final String id;

        LockLook(String id) {
            this.id = id;
        }

        public static final Codec<LockLook> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** A side of a thing that is looked at closely (D66). */
    public enum ItemSide {
        FRONT("front"),
        BACK("back"),
        LEFT("left"),
        RIGHT("right"),
        TOP("top"),
        BOTTOM("bottom");

        public final String id;

        ItemSide(String id) {
            this.id = id;
        }

        public static final Codec<ItemSide> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum SceneMode {
        GLOBAL("global"),
        PER_PLAYER("per_player"),
        /** In the open world, while everybody goes on walking about (D200). */
        LIVE("live");

        public final String id;

        SceneMode(String id) {
            this.id = id;
        }

        public static final Codec<SceneMode> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** D1: a scene is placed at an anchor, optionally shipping its own set as a structure. */
    public enum Weather {
        CLEAR("clear"),
        RAIN("rain"),
        THUNDER("thunder");

        public final String id;

        Weather(String id) {
            this.id = id;
        }

        public static final Codec<Weather> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum Nameplate {
        ALWAYS("always"),
        NEAR("near"),
        NEVER("never");

        public final String id;

        Nameplate(String id) {
            this.id = id;
        }

        public static final Codec<Nameplate> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum QuestScope {
        PLAYER("player"),
        WORLD("world");

        public final String id;

        QuestScope(String id) {
            this.id = id;
        }

        public static final Codec<QuestScope> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    public enum TriggerWhen {
        ENTER("enter"),
        EXIT("exit"),
        INSIDE("inside"),
        /** A right click on a block in the shape. */
        USE("use"),
        /** Looks at the shape from afar. */
        LOOK("look"),
        /** Comes into the world. */
        JOIN("join"),
        /** Does something so many times, see {@link Deed.Does}. */
        DOES("does"),
        /** Carries something. */
        HAS("has"),
        /** An hour of the day comes. */
        HOUR("hour"),
        /** The condition of the trigger has become true. */
        FACT("fact"),
        /** Writes one of these words in the chat (D178). */
        SAYS("says"),
        /** The story gives a signal, see {@link Journey.Signal}. */
        SIGNAL("signal"),
        /** Presses the key {@code of} (D236). */
        KEY("key");

        /** Those that happen at a place. */
        public boolean placed() {
            return ordinal() <= LOOK.ordinal();
        }

        public final String id;

        TriggerWhen(String id) {
            this.id = id;
        }

        public static final Codec<TriggerWhen> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** How a line is said. Asking and lively are also heard from the last sign of the text. */
    public enum Mood {
        NEUTRAL,
        HAPPY,
        SAD,
        ANGRY,
        AFRAID,
        SURPRISED,
        SLY,
        TIRED,
        ASKING,
        LIVELY,
        /** Those with something on the face (D264). */
        TEARFUL,
        CRYING,
        TOUCHED,
        EMBARRASSED,
        NERVOUS,
        HORRIFIED,
        EXHAUSTED;

        public final String id = name().toLowerCase(java.util.Locale.ROOT);

        public static final Codec<Mood> CODEC = Primitives.enumOf(values(), o -> o.id);

        /** The mood a portrait is named after, if it is. */
        public static java.util.Optional<Mood> named(String name) {
            return java.util.Arrays.stream(values())
                    .filter(m -> name.contains(m.id))
                    .findFirst();
        }
    }

    public enum TriggerRepeat {
        ONCE("once"),
        ONCE_PER_PLAYER("once_per_player"),
        COOLDOWN("cooldown"),
        ALWAYS("always");

        public final String id;

        TriggerRepeat(String id) {
            this.id = id;
        }

        public static final Codec<TriggerRepeat> CODEC = Primitives.enumOf(values(), o -> o.id);
    }
}
