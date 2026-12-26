package dev.mce.runtime.story;

import dev.mce.data.model.ProjectDef;
import dev.mce.runtime.net.KitPayloads;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;

/** What a player sees of the stories in the journal: names only of what was reached (D54). */
final class StoryMarks {
    private StoryMarks() {}

    static List<KitPayloads.Story> of(
            Collection<ProjectDef> stories, Set<ResourceLocation> begun, Set<ResourceLocation> reached) {
        List<KitPayloads.Story> all = new ArrayList<>();
        for (ProjectDef s : stories) {
            String ns = s.id().getNamespace();
            if (!begun.contains(s.id())
                    && reached.stream().noneMatch(id -> id.getNamespace().equals(ns))) continue;
            List<KitPayloads.Mark> chapters = new ArrayList<>(), endings = new ArrayList<>();
            for (ProjectDef.Chapter c : s.chapters())
                chapters.add(mark(reached, ns, c.id(), c.title(), Optional.empty()));
            for (ProjectDef.Ending e : s.endings()) endings.add(mark(reached, ns, e.id(), e.title(), e.text()));
            all.add(new KitPayloads.Story(s.title(), chapters, endings));
        }
        return all;
    }

    private static KitPayloads.Mark mark(
            Set<ResourceLocation> reached, String ns, String id, String title, Optional<String> text) {
        return reached.contains(ResourceLocation.fromNamespaceAndPath(ns, id))
                ? new KitPayloads.Mark(title, text)
                : new KitPayloads.Mark("", Optional.empty());
    }
}
