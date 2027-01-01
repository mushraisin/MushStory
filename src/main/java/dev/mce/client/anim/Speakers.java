package dev.mce.client.anim;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.TrackKey;
import dev.mce.runtime.anim.Bearing;
import dev.mce.runtime.anim.BodyPose;
import dev.mce.runtime.anim.Play;
import dev.mce.runtime.anim.PlayList;
import dev.mce.runtime.anim.Speech;
import dev.mce.runtime.anim.Typing;
import dev.mce.runtime.npc.NpcEntity;
import dev.mce.runtime.npc.NpcFace;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** Who says what right now in dialogues and barks, so their faces can follow (D29). */
public final class Speakers {
    private static final double LEAVE = 6;
    /** The gesture that came with a line may go on for a while; the mouth does not. */
    private static final double QUIET = 60;

    private static final class Talk {
        final String text;
        final Mood mood;
        final double start;
        final double pace;
        /** With remarks the mouth stops where the line stops (D147). */
        final Typing typing;

        double end;

        Talk(String text, Mood mood, double start, double end, double pace) {
            this(text, mood, start, end, pace, null);
        }

        Talk(String text, Mood mood, double start, double end, double pace, Typing typing) {
            this.typing = typing;
            this.text = text;
            this.mood = mood;
            this.start = start;
            this.end = end;
            this.pace = pace;
        }
    }

    private final Reactions reactions = new Reactions();

    /**
     * @param upper only the arms, the head and the back: the legs do something else
     * @param once a movement of a talk: it is over by itself
     */
    public void react(
            int entity,
            ClientAnims anims,
            ResourceLocation anim,
            boolean upper,
            boolean lasts,
            boolean once,
            Mood mood) {
        var part = upper ? AnimDef.Part.UPPER : AnimDef.Part.ALL;
        AnimDef def = anims.def(new TrackKey.Anim(0, anim, lasts, 1, part, false, 0, Optional.empty()));
        reactions.begin(entity, def, lasts, once, mood, anims.now());
    }

    public void calmed(int entity) {
        reactions.end(entity, now);
    }

    private final Map<Object, Talk> talks = new HashMap<>();
    private final Map<Integer, Talk> told = new HashMap<>();
    private long now;

    /**
     * A line of a dialogue: the speaker holds its face until the next line.
     *
     * @param typing how the line comes when it stops on the way, else null
     */
    public void line(String npc, String text, Mood mood, Typing typing) {
        hush();
        double pace = typing == null ? Speech.PACE : typing.pace();
        talks.put(npc, new Talk(text, mood, now, Double.POSITIVE_INFINITY, pace, typing));
    }

    /** The line goes on after something it waited for. */
    public void goOn(int mark) {
        for (Talk t : talks.values()) if (t.typing != null) t.typing.goOn(mark, now - t.start);
    }

    private final Map<Integer, String> looks = new HashMap<>();
    private final Map<Integer, PlayList> masks = new HashMap<>();

    /** What a character has on its face, also between the lines (D253). */
    void looks(NpcEntity npc, ClientAnims anims) {
        int entity = npc.getId();
        String look = npc.looks();
        String was = look.isEmpty() ? looks.remove(entity) : looks.put(entity, look);
        if (look.equals(was == null ? "" : was)) return;
        boolean anim = look.startsWith(NpcFace.ANIM);
        PlayList mask = anim ? masks.computeIfAbsent(entity, k -> new PlayList()) : masks.get(entity);
        if (anim) mask.start(new Play(anims.def(ResourceLocation.tryParse(look.substring(NpcFace.ANIM.length()))), now, true, 1));
        else if (mask != null) mask.start(new Play(PlayList.NOTHING, now));
        Mood mood = anim || look.isEmpty() ? null : Mood.named(look).orElse(Mood.NEUTRAL);
        if (mood != null) told.put(entity, new Talk("", mood, now, Double.POSITIVE_INFINITY, Speech.PACE));
        else if (told.containsKey(entity)) told.get(entity).end = now;
    }

    /** Says something, or has said it a moment ago, or does something about what it heard. */
    boolean busy(NpcEntity npc) {
        return talks.containsKey(npc.getId())
                || npc.npcId().map(id -> talks.containsKey(id.toString())).orElse(false)
                || reactions.busy(npc.getId());
    }

    /** The dialogue is over or somebody else speaks. */
    public void hush() {
        talks.forEach((who, t) -> {
            if (who instanceof String) t.end = Math.min(t.end, now);
        });
    }

    /** One body says something for {@code ticks}. */
    public void bark(int entity, String text, int ticks) {
        talks.put(entity, new Talk(text, reactions.mood(entity, now), now, now + (double) ticks, Speech.pace(text, ticks)));
    }

    /** A body has this look on its face until it is calm again. */
    public void face(int entity, Mood mood) {
        talks.put(entity, new Talk("", mood, now, Double.POSITIVE_INFINITY, Speech.PACE));
    }

    public void calm(int entity) {
        Talk t = talks.get(entity);
        if (t != null) t.end = Math.min(t.end, now);
    }

    /** A subtitle of a scene, said in its own time. */
    public static void subtitle(BodyPose out, TrackKey.Subtitle k, String text, double time) {
        double at = time - k.t();
        float leave = (float) Math.min(1, (k.ticks() - at) / LEAVE);
        Speech.apply(out, text, k.mood().orElse(Mood.NEUTRAL), at, Speech.pace(text, k.ticks()), leave);
    }

    void tick(long ticks) {
        now = ticks;
        reactions.tick(ticks);
        talks.values().removeIf(t -> t.end + QUIET < now);
        told.values().removeIf(t -> t.end + QUIET < now);
        masks.values().removeIf(m -> m.over(now));
    }

    void clear() {
        talks.clear();
        told.clear();
        looks.clear();
        masks.clear();
        reactions.clear();
    }

    /** {@code time}: the clock of {@link ClientAnims#now()} with the part of a tick. */
    public void apply(BodyPose out, NpcEntity npc, double time) {
        Bearing was = out.bearing(Bearing.GESTURE);
        reactions.apply(out, npc.getId(), time);
        out.bearing(was);
        PlayList mask = masks.get(npc.getId());
        if (mask != null) mask.pose(out, time);
        Talk has = told.get(npc.getId());
        if (has != null) say(out, has, has.mood, time);
        if (talks.isEmpty()) return;
        Talk t = talks.get(npc.getId());
        if (t == null && npc.npcId().isPresent())
            t = talks.get(npc.npcId().get().toString());
        if (t == null) return;
        if (time > t.end) Speech.close(out);
        boolean own = has != null && time < has.end && t.mood == Mood.NEUTRAL;
        say(out, t, own ? has.mood : t.mood, time);
    }

    private static void say(BodyPose out, Talk t, Mood mood, double time) {
        float weight = (float) Math.clamp(1 - (time - t.end) / LEAVE, 0, 1);
        double at = time - t.start;
        Speech.apply(out, t.text, mood, t.typing == null ? at : t.typing.voice(at), t.pace, weight);
        if (t.typing != null && t.typing.silent(at)) Speech.close(out);
    }
}
