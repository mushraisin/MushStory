package dev.mce.data;

import dev.mce.data.model.AnimDef;
import dev.mce.data.model.DialogueDef;
import dev.mce.data.model.EffectDef;
import dev.mce.data.model.NoteDef;
import dev.mce.data.model.NpcDef;
import dev.mce.data.model.ProjectDef;
import dev.mce.data.model.QuestDef;
import dev.mce.data.model.RealmDef;
import dev.mce.data.model.SceneDef;
import dev.mce.data.model.TriggerDef;
import dev.mce.data.model.VariableDecl;
import dev.mce.data.validate.ValidationReport;
import java.util.Map;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/**
 * Immutable snapshot of all loaded story data (ARCHITECTURE §4.1). A reload builds a new one and
 * swaps the reference; running scenes keep the snapshot they started with.
 *
 * @param projects keyed by the manifest's own id
 * @param lang locale → key → text, merged across namespaces (D2)
 * @param revision increases with every successful build; clients use it to refresh text (D2)
 */
public record StoryRegistry(
        Map<ResourceLocation, ProjectDef> projects,
        Map<ResourceLocation, VariableDecl> variables,
        Map<ResourceLocation, DialogueDef> dialogues,
        Map<ResourceLocation, SceneDef> scenes,
        Map<ResourceLocation, NpcDef> npcs,
        Map<ResourceLocation, QuestDef> quests,
        Map<ResourceLocation, TriggerDef> triggers,
        Map<ResourceLocation, AnimDef> animations,
        Map<ResourceLocation, NoteDef> notes,
        Map<ResourceLocation, RealmDef> realms,
        Map<ResourceLocation, dev.mce.data.model.RoleDef> roles,
        Map<ResourceLocation, dev.mce.data.model.FolkDef> folks,
        Map<ResourceLocation, dev.mce.data.model.PanelDef> panels,
        Map<ResourceLocation, EffectDef> effects,
        Map<String, Map<String, String>> lang,
        ValidationReport report,
        int revision) {

    public static final StoryRegistry EMPTY = new StoryRegistry(
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            Map.of(),
            ValidationReport.EMPTY,
            0);

    public StoryRegistry {
        projects = Map.copyOf(projects);
        variables = Map.copyOf(variables);
        dialogues = Map.copyOf(dialogues);
        scenes = Map.copyOf(scenes);
        npcs = Map.copyOf(npcs);
        quests = Map.copyOf(quests);
        triggers = Map.copyOf(triggers);
        animations = Map.copyOf(animations);
        notes = Map.copyOf(notes);
        realms = Map.copyOf(realms);
        roles = Map.copyOf(roles);
        folks = Map.copyOf(folks);
        panels = Map.copyOf(panels);
        effects = Map.copyOf(effects);
        // Deep copy: the loader builds per-locale tables in mutable maps.
        lang = lang.entrySet().stream()
                .collect(java.util.stream.Collectors.toUnmodifiableMap(
                        Map.Entry::getKey, e -> Map.copyOf(e.getValue())));
    }

    /** Text lookup with the D2 fallback chain: locale → en_us → key itself. */
    public String text(String locale, String key) {
        String v = lang.getOrDefault(locale, Map.of()).get(key);
        if (v == null) v = lang.getOrDefault("en_us", Map.of()).get(key);
        return v != null ? v : key;
    }

    public Optional<VariableDecl> variable(ResourceLocation id) {
        return Optional.ofNullable(variables.get(id));
    }

    public int fileCount() {
        return projects.size()
                + dialogues.size()
                + scenes.size()
                + npcs.size()
                + quests.size()
                + triggers.size()
                + animations.size()
                + notes.size()
                + realms.size()
                + panels.size()
                + effects.size();
    }
}
