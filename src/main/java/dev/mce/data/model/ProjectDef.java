package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.Expr;
import dev.mce.data.expr.ExprCodec;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;

/**
 * Project manifest, {@code data/<ns>/mce/project.json} (DATA_FORMAT §3).
 *
 * @param rules wounds, hunger, the bag and the like in this story
 * @param style how the windows of the game part look while the story goes on (D92)
 */
public record ProjectDef(
        ResourceLocation id,
        String title,
        String author,
        String version,
        String mce,
        String defaultLocale,
        Optional<StoryRef> start,
        boolean autoStart,
        List<Chapter> chapters,
        List<Ending> endings,
        Map<String, List<Double>> curves,
        Optional<String> style,
        Rules rules,
        Optional<Titles> titles,
        Pause pause,
        Tasks tasks) {

    /** When the box with the quest is on the screen (D261). */
    public enum Tasks {
        /** For some seconds after something in it has changed, and after a look into the journal. */
        SHORT("short"),
        ALWAYS("always"),
        NEVER("never");

        public final String id;

        Tasks(String id) {
            this.id = id;
        }

        static final Codec<Tasks> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /** What waits while the player looks into the bag, the journal or at their wounds (D256). */
    public enum Pause {
        /** Talks, clocks, fights of the story and what comes by itself. */
        STORY("story"),
        /** All that lives, too, as soon as everybody here looks into a window. */
        WORLD("world"),
        OFF("off");

        public final String id;

        Pause(String id) {
            this.id = id;
        }

        static final Codec<Pause> CODEC = Primitives.enumOf(values(), o -> o.id);
    }

    /**
     * How the story shows the names of its chapters and endings, and what was before (D107).
     *
     * @param previously the memories of the player pass by when they come back after so many minutes; 0: never
     * @param last how many of them
     */
    public record Titles(Optional<TitleLook> look, int previously, int last) {
        static final Titles USUAL = new Titles(Optional.empty(), 0, 4);

        static final Codec<Titles> CODEC = StrictCodec.of(RecordCodecBuilder.<Titles>mapCodec(i -> i.group(
                        opt("look", TitleLook.CODEC).forGetter(Titles::look),
                        opt("previously", Primitives.intRange(0, 100_000), 0).forGetter(Titles::previously),
                        opt("last", Primitives.intRange(1, 12), 4).forGetter(Titles::last))
                .apply(i, Titles::new)));
    }

    public Titles shows() {
        return titles.orElse(Titles.USUAL);
    }

    private static final Pattern LOCALE = Pattern.compile("[a-z]{2,3}_[a-z]{2,3}");
    private static final Pattern SEMVER = Pattern.compile("\\d+\\.\\d+\\.\\d+([-+][0-9A-Za-z.-]+)?");

    public record Chapter(
            String id, String title, StoryRef entry, Optional<Expr> unlock, Optional<ResourceLocation> music) {
        public static final Codec<Chapter> CODEC = StrictCodec.of(RecordCodecBuilder.<Chapter>mapCodec(i -> i.group(
                        req("id", Primitives.LOCAL).forGetter(Chapter::id),
                        req("title", Primitives.TEXT_KEY).forGetter(Chapter::title),
                        req("entry", StoryRef.CODEC).forGetter(Chapter::entry),
                        opt("unlock", ExprCodec.CODEC).forGetter(Chapter::unlock),
                        opt("music", Primitives.ID).forGetter(Chapter::music))
                .apply(i, Chapter::new)));
    }

    /** One of the ways the story may end (D54). */
    public record Ending(String id, String title, Optional<String> text) {
        public static final Codec<Ending> CODEC = StrictCodec.of(RecordCodecBuilder.<Ending>mapCodec(i -> i.group(
                        req("id", Primitives.LOCAL).forGetter(Ending::id),
                        req("title", Primitives.TEXT_KEY).forGetter(Ending::title),
                        opt("text", Primitives.TEXT_KEY).forGetter(Ending::text))
                .apply(i, Ending::new)));
    }

    /** custom:<name> easing curves: cubic bezier control points [x1, y1, x2, y2]. */
    private static final Codec<List<Double>> CURVE = IndexedListCodec.of(Codec.DOUBLE, 4, 4);

    public static final Codec<ProjectDef> CODEC = StrictCodec.of(RecordCodecBuilder.<ProjectDef>mapCodec(i -> i.group(
                    req("id", Primitives.ID).forGetter(ProjectDef::id),
                    req("title", Primitives.TEXT_KEY).forGetter(ProjectDef::title),
                    opt("author", Codec.STRING, "").forGetter(ProjectDef::author),
                    req("version", Primitives.pattern(SEMVER, "version (x.y.z)"))
                            .forGetter(ProjectDef::version),
                    opt("mce", Codec.STRING, "*").forGetter(ProjectDef::mce),
                    opt("defaultLocale", Primitives.pattern(LOCALE, "locale"), "en_us")
                            .forGetter(ProjectDef::defaultLocale),
                    opt("start", StoryRef.CODEC).forGetter(ProjectDef::start),
                    opt("autoStart", Codec.BOOL, false).forGetter(ProjectDef::autoStart),
                    opt("chapters", IndexedListCodec.of(Chapter.CODEC), List.<Chapter>of())
                            .forGetter(ProjectDef::chapters),
                    opt("endings", IndexedListCodec.of(Ending.CODEC), List.<Ending>of())
                            .forGetter(ProjectDef::endings),
                    opt("curves", Codec.unboundedMap(Primitives.LOCAL, CURVE), Map.<String, List<Double>>of())
                            .forGetter(ProjectDef::curves),
                    opt("style", Codec.STRING).forGetter(ProjectDef::style),
                    Rules.MAP.forGetter(ProjectDef::rules),
                    opt("titles", Titles.CODEC).forGetter(ProjectDef::titles),
                    opt("pause", Pause.CODEC, Pause.STORY).forGetter(ProjectDef::pause),
                    opt("tasks", Tasks.CODEC, Tasks.SHORT).forGetter(ProjectDef::tasks))
            .apply(i, ProjectDef::new)));
}
