package dev.mce.data;

import dev.mce.data.load.DirectorySource;
import dev.mce.data.load.JsonMigrator;
import dev.mce.data.load.RawFile;
import dev.mce.data.load.StoryLoader;
import dev.mce.data.validate.Issue;
import dev.mce.data.validate.KnownIds;
import dev.mce.data.validate.Severity;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/** Loads test packs from {@code src/test/resources/packs/<name>}. */
public final class TestPacks {
    private TestPacks() {}

    public static Path root(String name) {
        return Path.of("src/test/resources/packs", name).toAbsolutePath();
    }

    public static List<RawFile> files(String name) {
        return new DirectorySource(root(name), RawFile.Origin.DATAPACK, name).read();
    }

    public static StoryRegistry load(String name) {
        return new StoryLoader(JsonMigrator.standard(), KnownIds.ANY).load(files(name), 1);
    }

    public static List<Issue> errors(StoryRegistry r) {
        return r.report().issues().stream()
                .filter(i -> i.severity() == Severity.ERROR)
                .toList();
    }

    public static String describe(List<Issue> issues) {
        return issues.stream().map(Issue::describe).collect(Collectors.joining("\n"));
    }
}
