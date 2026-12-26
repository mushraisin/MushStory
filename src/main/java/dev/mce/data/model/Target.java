package dev.mce.data.model;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import dev.mce.data.codec.ErrorPaths;
import java.util.regex.Pattern;

/** Something a camera, marker or expression can point at: "player", "actor:x", "anchor:x" or [x,y,z]. */
public sealed interface Target {
    Pattern NAME = Pattern.compile("[a-z0-9_]+");

    record Player() implements Target {}

    record Actor(String name) implements Target {}

    record Anchor(String name) implements Target {}

    record Pos(V3 pos) implements Target {}

    Codec<Target> CODEC = new Codec<>() {
        @Override
        public <T> DataResult<Pair<Target, T>> decode(DynamicOps<T> ops, T input) {
            DataResult<String> str = ops.getStringValue(input);
            if (str.isSuccess()) return Target.parse(str.getOrThrow()).map(t -> Pair.of(t, input));
            return V3.CODEC.decode(ops, input).map(p -> Pair.of(new Pos(p.getFirst()), input));
        }

        @Override
        public <T> DataResult<T> encode(Target input, DynamicOps<T> ops, T prefix) {
            return switch (input) {
                case Player p -> DataResult.success(ops.createString("player"));
                case Actor a -> DataResult.success(ops.createString("actor:" + a.name()));
                case Anchor a -> DataResult.success(ops.createString("anchor:" + a.name()));
                case Pos p -> V3.CODEC.encode(p.pos(), ops, prefix);
            };
        }
    };

    static DataResult<Target> parse(String s) {
        if (s.equals("player")) return DataResult.success(new Player());
        int colon = s.indexOf(':');
        if (colon > 0) {
            String kind = s.substring(0, colon);
            String name = s.substring(colon + 1);
            if (NAME.matcher(name).matches()) {
                if (kind.equals("actor")) return DataResult.success(new Actor(name));
                if (kind.equals("anchor")) return DataResult.success(new Anchor(name));
            }
        }
        return DataResult.error(() ->
                ErrorPaths.line("", "invalid target '" + s + "', expected player, actor:<id>, anchor:<id> or [x,y,z]"));
    }
}
