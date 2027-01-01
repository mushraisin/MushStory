package dev.mce.data.model;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.MapLike;
import com.mojang.serialization.RecordBuilder;
import dev.mce.data.codec.ErrorPaths;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A timeline track. The key codec depends on the track type, so this codec is hand-written.
 * The legacy spelling {@code "type": "actor:lyra"} is accepted and written
 * back as {@code "type": "actor", "target": "lyra"} (DATA_FORMAT §1.1).
 */
public record Track(Type type, Optional<String> target, boolean muted, List<TrackKey> keys) {

    public enum Type {
        CAMERA("camera", false, TrackKeyCodecs.CAMERA),
        ACTOR("actor", true, TrackKeyCodecs.ACTOR),
        PROP("prop", true, TrackKeyCodecs.PROP),
        ANIM("anim", true, TrackKeyCodecs.ANIM),
        POSE("pose", true, TrackKeyCodecs.POSE),
        AUDIO("audio", false, TrackKeyCodecs.AUDIO),
        SUBTITLE("subtitle", false, TrackKeyCodecs.SUBTITLE),
        TEXT("text", false, TrackKeyCodecs.TEXT),
        EVENT("event", false, TrackKeyCodecs.EVENT),
        WORLD("world", false, TrackKeyCodecs.WORLD),
        SKY("sky", false, TrackKeyCodecs.SKY),
        PLANET("planet", true, TrackKeyCodecs.PLANET);

        public final String id;
        public final boolean needsTarget;
        final Codec<List<TrackKey>> keys;

        Type(String id, boolean needsTarget, Codec<TrackKey> key) {
            this.id = id;
            this.needsTarget = needsTarget;
            this.keys = IndexedListCodec.of(key);
        }

        static Optional<Type> byId(String id) {
            for (Type t : values()) if (t.id.equals(id)) return Optional.of(t);
            return Optional.empty();
        }
    }

    private static final Set<String> FIELDS = Set.of("type", "target", "muted", "keys");

    public static final Codec<Track> CODEC = new Codec<>() {
        @Override
        public <T> DataResult<Pair<Track, T>> decode(DynamicOps<T> ops, T input) {
            DataResult<MapLike<T>> map = ops.getMap(input).mapError(m -> ErrorPaths.line("", "expected an object"));
            return map.flatMap(m -> decodeMap(ops, m)).map(t -> Pair.of(t, input));
        }

        private <T> DataResult<Track> decodeMap(DynamicOps<T> ops, MapLike<T> map) {
            StringBuilder unknown = new StringBuilder();
            map.entries().forEach(e -> {
                String k = ops.getStringValue(e.getFirst()).result().orElse("?");
                if (!FIELDS.contains(k))
                    unknown.append(unknown.isEmpty() ? "" : "; ").append(ErrorPaths.line(k, "unknown field"));
            });
            if (!unknown.isEmpty()) return DataResult.error(unknown::toString);
            T rawType = map.get("type");
            if (rawType == null) return DataResult.error(() -> ErrorPaths.line("type", "missing required field"));
            String typeStr = ops.getStringValue(rawType).result().orElse("");
            Optional<String> target = Optional.empty();
            int colon = typeStr.indexOf(':');
            if (colon > 0) {
                target = Optional.of(typeStr.substring(colon + 1));
                typeStr = typeStr.substring(0, colon);
            }
            String typeName = typeStr;
            Optional<Type> type = Type.byId(typeName);
            if (type.isEmpty())
                return DataResult.error(() -> ErrorPaths.line("type", "unknown track type '" + typeName + "'"));
            if (map.get("target") != null) {
                if (target.isPresent()) return DataResult.error(() -> ErrorPaths.line("target", "target given twice"));
                DataResult<String> t =
                        Primitives.LOCAL.parse(ops, map.get("target")).mapError(m -> ErrorPaths.prefix("target", m));
                if (t.isError()) return t.map(x -> null);
                target = Optional.of(t.getOrThrow());
            }
            if (type.get().needsTarget && target.isEmpty()) {
                return DataResult.error(() -> ErrorPaths.line("target", "track type " + typeName + " needs a target"));
            }
            if (!type.get().needsTarget && target.isPresent()) {
                return DataResult.error(() -> ErrorPaths.line("target", "track type " + typeName + " takes no target"));
            }
            boolean muted = false;
            if (map.get("muted") != null) {
                DataResult<Boolean> m = Codec.BOOL
                        .parse(ops, map.get("muted"))
                        .mapError(x -> ErrorPaths.line("muted", "expected true or false"));
                if (m.isError()) return m.map(x -> null);
                muted = m.getOrThrow();
            }
            T rawKeys = map.get("keys");
            if (rawKeys == null) return DataResult.error(() -> ErrorPaths.line("keys", "missing required field"));
            Optional<String> finalTarget = target;
            boolean finalMuted = muted;
            return type.get()
                    .keys
                    .parse(ops, rawKeys)
                    .mapError(m -> ErrorPaths.prefix("keys", m))
                    .map(keys -> new Track(type.get(), finalTarget, finalMuted, keys));
        }

        @Override
        public <T> DataResult<T> encode(Track track, DynamicOps<T> ops, T prefix) {
            RecordBuilder<T> b = ops.mapBuilder();
            b.add("type", ops.createString(track.type.id));
            track.target.ifPresent(t -> b.add("target", ops.createString(t)));
            if (track.muted) b.add("muted", ops.createBoolean(true));
            b.add("keys", track.type.keys.encodeStart(ops, track.keys));
            return b.build(prefix);
        }
    };
}
