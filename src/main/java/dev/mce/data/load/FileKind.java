package dev.mce.data.load;

import java.util.Optional;

/** Story file types and where they live under {@code data/<ns>/mce/} (DATA_FORMAT §2). */
public enum FileKind {
    PROJECT("project", "project.json", true),
    VARIABLES("variables", "variables.json", true),
    SCENE("scene", "scenes/", false),
    DIALOGUE("dialogue", "dialogues/", false),
    NPC("npc", "npcs/", false),
    QUEST("quest", "quests/", false),
    NOTE("note", "notes/", false),
    REALM("realm", "realms/", false),
    ROLE("role", "roles/", false),
    FOLK("folk", "folks/", false),
    PANEL("panel", "panels/", false),
    ANIMATION("animation", "animations/", false),
    EFFECT("effect", "effects/", false),
    TRIGGER("trigger", "triggers/", false),
    LANG("lang", "lang/", false);

    public final String label;
    private final String location;
    private final boolean singleFile;

    FileKind(String label, String location, boolean singleFile) {
        this.label = label;
        this.location = location;
        this.singleFile = singleFile;
    }

    /** Whether files of this kind carry {@code schemaVersion}; lang files are flat key maps. */
    public boolean versioned() {
        return this != LANG;
    }

    /**
     * Classifies a path relative to {@code data/<ns>/mce/}, e.g. "scenes/prologue/crash.json".
     * Returns the kind and the id path ("prologue/crash"); single files use their kind label.
     */
    public static Optional<Classified> classify(String relative) {
        if (!relative.endsWith(".json")) return Optional.empty();
        for (FileKind k : values()) {
            if (k.singleFile) {
                if (relative.equals(k.location)) return Optional.of(new Classified(k, k.label));
            } else if (relative.startsWith(k.location)) {
                String path = relative.substring(k.location.length(), relative.length() - ".json".length());
                if (!path.isEmpty()) return Optional.of(new Classified(k, path));
            }
        }
        return Optional.empty();
    }

    public record Classified(FileKind kind, String path) {}
}
