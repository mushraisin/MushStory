package dev.mce.runtime.story;

import com.google.gson.JsonObject;
import dev.mce.data.model.ScreenText;
import dev.mce.data.model.Action;
import com.mojang.serialization.JsonOps;
import dev.mce.MceServices;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.Reel;
import dev.mce.data.model.TitleLook;
import dev.mce.runtime.net.KitPayloads;
import dev.mce.runtime.net.MceNetwork;
import dev.mce.runtime.net.PlayPayloads;
import dev.mce.runtime.play.MomentRun;
import java.util.List;
import java.util.Optional;
import net.minecraft.server.level.ServerPlayer;

/** Shows large words in one of the ways of {@link TitleLook} (D107). */
public final class Titles {
    private static final int CHAPTER = 90, ENDING = 160, WALL = 120;
    /** The words of a chapter are read; what covers the world goes away last. */
    private static final int READ = 70, COVER = 12;

    private Titles() {}

    /** @return in how many ticks what the chapter begins with may begin */
    static int chapter(ServerPlayer p, ProjectDef story, ProjectDef.Chapter c) {
        TitleLook l = story.shows().look().orElse(TitleLook.USUAL);
        boolean band = l.as() == TitleLook.As.BAND;
        boolean covers = show(p, c.title(), Optional.of(story.title()), band ? CHAPTER : WALL, Optional.of(l));
        int begins = covers ? WALL - COVER : READ;
        MomentRun.keep(p, c.title(), begins + 60, story.id().toString());
        return begins;
    }

    static void ending(ServerPlayer p, ProjectDef story, ProjectDef.Ending e) {
        show(p, e.title(), e.text(), ENDING, Optional.of(story.shows().look().orElse(TitleLook.USUAL)));
        MomentRun.keep(p, e.title(), 0, story.id().toString());
    }

    // --- coming back ---

    private static final String LEFT = "mce_left";

    public static void left(ServerPlayer p) {
        p.getPersistentData().putLong(LEFT, System.currentTimeMillis());
    }

    /** The memories pass by when the player was away long enough. */
    static void back(ServerPlayer p, ProjectDef story) {
        int minutes = story.shows().previously();
        long left = p.getPersistentData().getLong(LEFT);
        if (minutes == 0 || left == 0 || System.currentTimeMillis() - left < minutes * 60_000L) return;
        var what = new Reel.Previously(
                Optional.empty(), story.shows().last(), story.shows().look(), List.of());
        MceServices.get().progress().own(p, what, story.id().toString());
    }

    static void words(ServerPlayer p, Action.Words w) {
        JsonObject o = ScreenText.MAP.codec().encodeStart(JsonOps.INSTANCE, w.look()).getOrThrow().getAsJsonObject();
        o.addProperty("text", w.text());
        o.addProperty("ticks", w.ticks());
        MceNetwork.send(p, new PlayPayloads.Told("words", true, o.toString()));
    }

    /** @return whether nothing of the world is seen meanwhile */
    static boolean show(ServerPlayer p, String text, Optional<String> sub, int ticks, Optional<TitleLook> look) {
        TitleLook l = look.orElse(TitleLook.BAND);
        if (l.as() == TitleLook.As.BAND) {
            MceNetwork.send(p, new KitPayloads.Title(text, sub, ticks));
            return false;
        }
        JsonObject o = new JsonObject();
        o.addProperty("text", text);
        sub.ifPresent(s -> o.addProperty("sub", s));
        o.addProperty("ticks", ticks);
        o.addProperty("as", l.as().id);
        l.wall().ifPresent(w -> o.addProperty("wall", w.toString())); // else what suits the style
        l.letters().ifPresent(w -> o.addProperty("letters", w.toString()));
        MceNetwork.send(p, new PlayPayloads.Told("title", true, o.toString()));
        return l.as() != TitleLook.As.WORLD;
    }
}
