package dev.mce.runtime.variables;

import dev.mce.data.StoryRegistry;
import dev.mce.data.expr.ExprType;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Enums;
import dev.mce.data.model.VariableDecl;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;

/**
 * Typed variable values for the scopes global / world / player / quest (DATA_FORMAT §4).
 * Server thread only. Unset variables read as their declared default, so a declaration change
 * after /reload takes effect without touching saved values. Values are checked and clamped on
 * every write; a write that does not fit is refused, never coerced silently.
 */
public final class VariableStore {

    public enum SetResult {
        OK,
        UNKNOWN_VARIABLE,
        NO_PLAYER,
        TYPE_MISMATCH,
        INVALID_ENUM_VALUE
    }

    /** Called after a value changed; {@code player} is null for non-player scopes. */
    public interface Listener {
        void changed(ResourceLocation id, UUID player, Value oldValue, Value newValue);
    }

    private final Supplier<StoryRegistry> registry;
    private final Map<ResourceLocation, Value> global = new HashMap<>();
    private final Map<ResourceLocation, Value> world = new HashMap<>();
    private final Map<UUID, Map<ResourceLocation, Value>> players = new HashMap<>();
    private final Map<ResourceLocation, Map<ResourceLocation, Value>> quests = new HashMap<>();
    private final List<Listener> listeners = new ArrayList<>();
    private final Set<VariableDecl.Scope> dirty = EnumSet.noneOf(VariableDecl.Scope.class);

    public VariableStore(Supplier<StoryRegistry> registry) {
        this.registry = registry;
    }

    public void addListener(Listener listener) {
        listeners.add(listener);
    }

    /** Current value or the declared default; empty if the variable is not declared. */
    public Optional<Value> get(ResourceLocation id, UUID player) {
        Optional<VariableDecl> decl = registry.get().variable(id);
        if (decl.isEmpty()) return Optional.empty();
        Map<ResourceLocation, Value> table = table(decl.get(), player, false);
        Value v = table != null ? table.get(id) : null;
        return Optional.of(v != null ? v : decl.get().defaultValue());
    }

    public SetResult set(ResourceLocation id, UUID player, Value value) {
        Optional<VariableDecl> decl = registry.get().variable(id);
        if (decl.isEmpty()) return SetResult.UNKNOWN_VARIABLE;
        VariableDecl d = decl.get();
        if (d.scope() == VariableDecl.Scope.PLAYER && player == null) return SetResult.NO_PLAYER;
        Optional<Value> fitted = fit(d, value);
        if (fitted.isEmpty()) {
            return d.type() == VariableDecl.Type.ENUM && value instanceof Value.Str
                    ? SetResult.INVALID_ENUM_VALUE
                    : SetResult.TYPE_MISMATCH;
        }
        Map<ResourceLocation, Value> table = table(d, player, true);
        Value old = table.getOrDefault(id, d.defaultValue());
        table.put(id, fitted.get());
        dirty.add(d.scope());
        if (!old.equals(fitted.get())) {
            UUID who = d.scope() == VariableDecl.Scope.PLAYER ? player : null;
            for (Listener l : listeners) l.changed(id, who, old, fitted.get());
        }
        return SetResult.OK;
    }

    /** Applies "=", "+=", "-=" or "toggle" with an already evaluated operand. */
    public SetResult apply(ResourceLocation id, UUID player, Enums.SetOp op, Value operand) {
        if (op == Enums.SetOp.ASSIGN) return set(id, player, operand);
        Optional<Value> current = get(id, player);
        if (current.isEmpty()) return SetResult.UNKNOWN_VARIABLE;
        Value cur = current.get();
        if (op == Enums.SetOp.TOGGLE) {
            return cur instanceof Value.Bool b ? set(id, player, Value.of(!b.value())) : SetResult.TYPE_MISMATCH;
        }
        if (!cur.type().numeric() || !operand.type().numeric()) return SetResult.TYPE_MISMATCH;
        double sign = op == Enums.SetOp.ADD ? 1 : -1;
        if (cur instanceof Value.Int a && operand instanceof Value.Int b) {
            return set(id, player, new Value.Int(a.value() + (long) sign * b.value()));
        }
        return set(id, player, new Value.Flt(cur.asDouble() + sign * operand.asDouble()));
    }

    /** Quest-scoped variables reset when their quest restarts (DATA_FORMAT §4). */
    public void resetQuest(ResourceLocation quest) {
        if (quests.remove(quest) != null) dirty.add(VariableDecl.Scope.QUEST);
    }

    /**
     * Drops world, player and quest values when a world closes; global values stay (DATA_FORMAT
     * §4: global survives a world switch in single-player).
     */
    public void onServerStopped(net.neoforged.neoforge.event.server.ServerStoppedEvent event) {
        world.clear();
        players.clear();
        quests.clear();
    }

    /** World, player and quest values as JSON (global values are not part of a world). */
    public com.google.gson.JsonObject save() {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        o.add("world", table(world));
        com.google.gson.JsonObject p = new com.google.gson.JsonObject();
        players.forEach((u, t) -> p.add(u.toString(), table(t)));
        o.add("player", p);
        com.google.gson.JsonObject q = new com.google.gson.JsonObject();
        quests.forEach((id, t) -> q.add(id.toString(), table(t)));
        o.add("quest", q);
        return o;
    }

    public void load(com.google.gson.JsonObject o) {
        world.clear();
        players.clear();
        quests.clear();
        if (o.has("world")) read(o.getAsJsonObject("world"), world);
        if (o.has("player")) {
            o.getAsJsonObject("player").entrySet().forEach(e -> {
                try {
                    read(
                            e.getValue().getAsJsonObject(),
                            players.computeIfAbsent(UUID.fromString(e.getKey()), k -> new HashMap<>()));
                } catch (IllegalArgumentException ignored) {
                    // skip a broken player key
                }
            });
        }
        if (o.has("quest")) {
            o.getAsJsonObject("quest").entrySet().forEach(e -> {
                ResourceLocation id = ResourceLocation.tryParse(e.getKey());
                if (id != null) read(e.getValue().getAsJsonObject(), quests.computeIfAbsent(id, k -> new HashMap<>()));
            });
        }
    }

    private static com.google.gson.JsonObject table(Map<ResourceLocation, Value> t) {
        com.google.gson.JsonObject o = new com.google.gson.JsonObject();
        t.forEach((id, v) -> o.add(id.toString(), Value.toJson(v)));
        return o;
    }

    private static void read(com.google.gson.JsonObject o, Map<ResourceLocation, Value> into) {
        o.entrySet().forEach(e -> {
            ResourceLocation id = ResourceLocation.tryParse(e.getKey());
            if (id != null) Value.fromJson(e.getValue()).result().ifPresent(v -> into.put(id, v));
        });
    }

    public boolean isDirty(VariableDecl.Scope scope) {
        return dirty.contains(scope);
    }

    public void clearDirty() {
        dirty.clear();
    }

    private Map<ResourceLocation, Value> table(VariableDecl d, UUID player, boolean create) {
        return switch (d.scope()) {
            case GLOBAL -> global;
            case WORLD -> world;
            case PLAYER ->
                player == null
                        ? null
                        : create ? players.computeIfAbsent(player, k -> new HashMap<>()) : players.get(player);
            case QUEST -> {
                ResourceLocation q = d.quest().orElse(d.id());
                yield create ? quests.computeIfAbsent(q, k -> new HashMap<>()) : quests.get(q);
            }
        };
    }

    /** Converts to the declared type (int → float allowed), clamps numbers, checks enum values. */
    static Optional<Value> fit(VariableDecl d, Value v) {
        ExprType t = d.type().exprType;
        Value out;
        if (t == ExprType.FLOAT && v instanceof Value.Int i) {
            out = new Value.Flt(i.value());
        } else if (v.type() != t) {
            return Optional.empty();
        } else {
            out = v;
        }
        if (d.type() == VariableDecl.Type.ENUM && !d.values().contains(((Value.Str) out).value()))
            return Optional.empty();
        if (out instanceof Value.Int i) {
            long x = i.value();
            if (d.min().isPresent()) x = Math.max(x, (long) Math.ceil(d.min().get()));
            if (d.max().isPresent()) x = Math.min(x, (long) Math.floor(d.max().get()));
            out = new Value.Int(x);
        } else if (out instanceof Value.Flt f) {
            double x = f.value();
            if (d.min().isPresent()) x = Math.max(x, d.min().get());
            if (d.max().isPresent()) x = Math.min(x, d.max().get());
            out = new Value.Flt(x);
        }
        return Optional.of(out);
    }
}
