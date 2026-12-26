package dev.mce.editor;

import static dev.mce.editor.Step.Need.*;

import dev.mce.client.ui.Icon;
import dev.mce.data.model.V3;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * One step of a scene in plain words (D120): who does what, to whom, with what. {@link StepMaker} makes tracks and keys
 * of it.
 *
 * @param to a body, a thing of the scene, or empty
 * @param at a place shown in the world, in the space of the scene, or null
 * @param with an item or a gesture, or empty
 */
record Step(Does does, String who, String to, Spot at, String with, String words) {
    /** What has to be said about a step. {@code BODY}: another one; {@code ANY}: a body, a thing or a place. */
    enum Need {
        WHO,
        BODY,
        ANY,
        THING,
        PLACE,
        ITEM,
        GESTURE,
        WORDS
    }

    /** A place shown by the author; {@code front}: from where one sits down there, or null; {@code yaw} of who sits. */
    record Spot(V3 pos, V3 front, double yaw) {}

    enum Does {
        SAY(Icon.TALK, WHO, WORDS),
        GO(Icon.WALK, WHO, ANY),
        RUN(Icon.ANIMATION, WHO, ANY),
        LOOK(Icon.EYE, WHO, ANY),
        SHOW(Icon.WAVE, WHO, GESTURE),
        TAKE(Icon.COLLECT, WHO, THING),
        PUT(Icon.PUT, WHO, PLACE),
        GIVE(Icon.GIVE, WHO, BODY, ITEM),
        SHAKE(Icon.SHAKE, WHO, BODY),
        HUG(Icon.HUG, WHO, BODY),
        PAT(Icon.PAT, WHO, BODY),
        PUSH(Icon.PUSH, WHO, BODY),
        SIT(Icon.SIT, WHO),
        STAND(Icon.UP, WHO),
        LEAVE(Icon.LEAVE, WHO),
        PAUSE(Icon.WAIT),
        FADE(Icon.END),
        /** Several at once, with empty words. */
        MEETING(Icon.STAR, WHO, BODY),
        TALK(Icon.STAR, WHO, BODY),
        GIFT(Icon.STAR, WHO, BODY, ITEM),
        QUARREL(Icon.STAR, WHO, BODY),
        PARTING(Icon.STAR, WHO, BODY);

        final Icon icon;
        final Set<Need> needs;

        Does(Icon icon, Need... needs) {
            this.icon = icon;
            this.needs = needs.length == 0 ? EnumSet.noneOf(Need.class) : EnumSet.copyOf(List.of(needs));
        }

        String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        boolean needs(Need n) {
            return needs.contains(n);
        }

        /** Whom a line or a gesture is for can be said, a seat can be shown, but it goes without. */
        boolean may(Need n) {
            return needs(n)
                    || switch (this) {
                        case SAY -> n == BODY;
                        case SIT -> n == PLACE;
                        default -> false;
                    };
        }
    }

    /** A movement for {@link Does#SHOW}: how long it takes; {@code stays}: until something else is done. */
    record Gesture(String id, int ticks, boolean stays) {
        /** One of the list, or any other movement written as {@code id|ticks|stays}. */
        static Gesture of(String with) {
            for (Gesture g : GESTURES) if (g.id.equals(with)) return g;
            String[] p = with.split("\\|");
            return p.length < 3 ? new Gesture(p[0], 40, false) : new Gesture(p[0], Integer.parseInt(p[1]), p[2].equals("true"));
        }

        String with() {
            return GESTURES.contains(this) ? id : id + "|" + ticks + "|" + stays;
        }

        /** The id of the animation. */
        String anim() {
            return id.contains(":") ? id : "mce:" + id;
        }
    }

    static final List<Gesture> GESTURES = List.of(
            new Gesture("nod", 24, false),
            new Gesture("shake_head", 32, false),
            new Gesture("wave", 48, false),
            new Gesture("point", 44, false),
            new Gesture("surprised", 34, false),
            new Gesture("angry", 48, false),
            new Gesture("think", 60, false),
            new Gesture("cry", 80, false),
            new Gesture("clap", 40, false),
            new Gesture("cheer", 40, false),
            new Gesture("look_around", 110, false),
            new Gesture("look_hands", 90, false),
            new Gesture("salute", 44, false),
            new Gesture("cross_arms", 20, true),
            new Gesture("kneel", 24, true),
            new Gesture("hands_up", 20, true),
            new Gesture("cower", 20, true));

    Step with(Does does, boolean back) {
        return new Step(does, back ? to : who, back ? who : to, null, with, "");
    }

    /** What a ready one is made of. */
    List<Step> parts() {
        return switch (does) {
            case MEETING ->
                List.of(with(Does.GO, false), with(Does.SHAKE, false), with(Does.SAY, false), with(Does.SAY, true));
            case TALK ->
                List.of(with(Does.SAY, false), with(Does.SAY, true), with(Does.SAY, false), with(Does.SAY, true));
            case GIFT ->
                List.of(with(Does.GO, false), with(Does.SAY, false), with(Does.GIVE, false), with(Does.SAY, true));
            case QUARREL ->
                List.of(
                        with(Does.SAY, false),
                        with(Does.SAY, true),
                        with(Does.PUSH, false),
                        with(Does.SAY, true),
                        with(Does.LEAVE, true));
            case PARTING -> List.of(with(Does.SAY, false), with(Does.HUG, false), with(Does.LEAVE, false));
            default -> List.of();
        };
    }

    /** Whether all that is needed is there. */
    boolean ready() {
        return does != null
                && (!does.needs(WHO) || !who.isEmpty())
                && (!does.needs(BODY) || !to.isEmpty() && !to.equals(who))
                && (!does.needs(ANY) || !to.isEmpty() && !to.equals(who) || at != null)
                && (!does.needs(THING) || !to.isEmpty())
                && (!does.needs(PLACE) || at != null)
                && (!does.needs(GESTURE) || !with.isEmpty());
    }
}
