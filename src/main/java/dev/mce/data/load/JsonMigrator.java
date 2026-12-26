package dev.mce.data.load;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.DataResult;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.UnaryOperator;

/**
 * Migration chain per file kind (DATA_FORMAT §12): pure {@code vN → vN+1} steps on raw JSON,
 * applied before decoding. Steps never read other files or the world, so they are unit-testable
 * with golden files.
 */
public final class JsonMigrator {
    /** Current schema version per kind. Bump together with a new {@link Step}. */
    public static final Map<FileKind, Integer> CURRENT = currentVersions();

    /** Registered steps. */
    public static final List<Step> STEPS = List.of(new Step(FileKind.NPC, 1, dev.mce.data.model.FaceDef::fromVersion1));

    public record Step(FileKind kind, int from, UnaryOperator<JsonObject> apply) {}

    private final Map<FileKind, Integer> current;
    private final Map<FileKind, Map<Integer, Step>> steps = new EnumMap<>(FileKind.class);

    public JsonMigrator(Map<FileKind, Integer> current, List<Step> steps) {
        this.current = Map.copyOf(current);
        for (Step s : steps) {
            Step old = this.steps
                    .computeIfAbsent(s.kind(), k -> new java.util.HashMap<>())
                    .put(s.from(), s);
            if (old != null) throw new IllegalArgumentException("two steps from v" + s.from() + " for " + s.kind());
        }
    }

    public static JsonMigrator standard() {
        return new JsonMigrator(CURRENT, STEPS);
    }

    public int currentVersion(FileKind kind) {
        return current.getOrDefault(kind, 1);
    }

    /** Result of a successful migration and the versions it went through (for the log). */
    public record Migrated(JsonObject json, int fromVersion, List<Integer> applied) {}

    public DataResult<Migrated> migrate(FileKind kind, JsonObject input) {
        JsonElement v = input.get("schemaVersion");
        if (!(v instanceof JsonPrimitive p) || !p.isNumber() || !p.getAsString().matches("\\d+")) {
            return DataResult.error(() -> "missing or invalid schemaVersion (expected a whole number)");
        }
        int version = p.getAsInt();
        int target = currentVersion(kind);
        if (version > target) {
            return DataResult.error(
                    () -> "schemaVersion " + version + " needs a newer MCE (this one reads up to " + target + ")");
        }
        if (version < 1) return DataResult.error(() -> "schemaVersion must be at least 1");
        JsonObject json = input.deepCopy();
        List<Integer> applied = new ArrayList<>();
        Map<Integer, Step> chain = steps.getOrDefault(kind, Map.of());
        for (int at = version; at < target; at++) {
            Step step = chain.get(at);
            if (step == null) {
                int missing = at;
                return DataResult.error(() -> "no migration from v" + missing + " for " + kind.label);
            }
            json = step.apply().apply(json);
            json.addProperty("schemaVersion", at + 1);
            applied.add(at);
        }
        return DataResult.success(new Migrated(json, version, applied));
    }

    private static Map<FileKind, Integer> currentVersions() {
        Map<FileKind, Integer> m = new EnumMap<>(FileKind.class);
        for (FileKind k : FileKind.values()) if (k.versioned()) m.put(k, 1);
        m.put(FileKind.NPC, 2); // a face with marks (D57)
        return Map.copyOf(m);
    }
}
