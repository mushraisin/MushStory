package dev.mce.runtime.npc;

import dev.mce.data.model.Enums.Mood;
import dev.mce.data.model.Journey;
import dev.mce.data.model.NpcDef;
import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;

/**
 * What is on the face of a character (D253). Two things are kept apart: a look for a while, for some seconds or as long as a
 * talk lasts, and under it the one that stays until the story changes it. Without both it is the usual look of the character.
 * The value is a mood or, with {@link #ANIM} before it, an animation of the face.
 */
public final class NpcFace {
    public static final String ANIM = "anim ";

    private final NpcEntity npc;
    private String stays = "", brief = "";
    /** Ticks until the brief one is over; below zero: whoever put it there takes it away. */
    private int left;

    NpcFace(NpcEntity npc) {
        this.npc = npc;
    }

    public static String of(Mood mood, Optional<ResourceLocation> anim) {
        return anim.map(a -> ANIM + a).orElse(mood == Mood.NEUTRAL ? "" : mood.id);
    }

    /** From now on, until something else is told. Nothing: the usual look again. */
    public void stays(String look) {
        stays = look;
        brief = "";
        show();
    }

    /**
     * For a while; also a calm face is one.
     *
     * @param ticks 0: until {@link #over()}
     */
    public void brief(String look, int ticks) {
        brief = look.isEmpty() ? Mood.NEUTRAL.id : look;
        left = ticks > 0 ? ticks : -1;
        show();
    }

    /** What an action of a story says. */
    public void tells(Journey.Face f) {
        String look = of(f.mood().orElse(Mood.NEUTRAL), f.anim());
        if (look.isEmpty() && f.mood().isPresent()) look = Mood.NEUTRAL.id; // calm, whatever is usual
        if (f.seconds().isPresent()) brief(look, (int) Math.round(f.seconds().get() * 20));
        else stays(look);
    }

    /** Whoever asked for a look without a time has gone. */
    public void over() {
        if (left >= 0) return;
        brief = "";
        show();
    }

    /** The story begins anew. */
    void forget() {
        stays = brief = "";
        show();
    }

    void tick() {
        if (!brief.isEmpty() && left >= 0 && --left < 0) {
            left = 0;
            brief = "";
            show();
        } else if (npc.tickCount % 20 == 3) show();
    }

    private void show() {
        String usual = npc.def().map(NpcDef::manner).flatMap(m -> m.mood()).map(m -> m.id).orElse("");
        npc.shows(!brief.isEmpty() ? brief : !stays.isEmpty() ? stays : usual);
    }

    void save(CompoundTag tag) {
        if (!stays.isEmpty()) tag.putString("mce_face", stays);
    }

    void load(CompoundTag tag) {
        stays = tag.getString("mce_face");
    }
}
