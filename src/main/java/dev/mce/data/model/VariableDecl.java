package dev.mce.data.model;

import static dev.mce.data.codec.Fields.opt;
import static dev.mce.data.codec.Fields.req;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.mce.data.codec.IndexedListCodec;
import dev.mce.data.codec.Primitives;
import dev.mce.data.codec.StrictCodec;
import dev.mce.data.expr.ExprType;
import dev.mce.data.expr.Value;
import java.util.List;
import java.util.Optional;
import net.minecraft.resources.ResourceLocation;

/** One variable declaration from {@code variables.json} (DATA_FORMAT §4). */
public record VariableDecl(
        ResourceLocation id,
        Type type,
        Scope scope,
        Optional<ResourceLocation> quest,
        Value defaultValue,
        List<String> values,
        Optional<Double> min,
        Optional<Double> max,
        boolean flag) {

    public enum Type {
        BOOL("bool", ExprType.BOOL),
        INT("int", ExprType.INT),
        FLOAT("float", ExprType.FLOAT),
        STRING("string", ExprType.STRING),
        ENUM("enum", ExprType.STRING);

        public final String id;
        public final ExprType exprType;

        Type(String id, ExprType exprType) {
            this.id = id;
            this.exprType = exprType;
        }

        public static final Codec<Type> CODEC = Primitives.enumOf(values(), t -> t.id);
    }

    public enum Scope {
        GLOBAL("global"),
        WORLD("world"),
        PLAYER("player"),
        QUEST("quest");

        public final String id;

        Scope(String id) {
            this.id = id;
        }

        public static final Codec<Scope> CODEC = Primitives.enumOf(values(), s -> s.id);
    }

    public static final Codec<VariableDecl> CODEC =
            StrictCodec.of(RecordCodecBuilder.<VariableDecl>mapCodec(i -> i.group(
                            req("id", Primitives.ID).forGetter(VariableDecl::id),
                            req("type", Type.CODEC).forGetter(VariableDecl::type),
                            req("scope", Scope.CODEC).forGetter(VariableDecl::scope),
                            opt("quest", Primitives.ID).forGetter(VariableDecl::quest),
                            req("default", Value.CODEC).forGetter(VariableDecl::defaultValue),
                            opt("values", IndexedListCodec.of(Primitives.LOCAL), List.<String>of())
                                    .forGetter(VariableDecl::values),
                            opt("min", Codec.DOUBLE).forGetter(VariableDecl::min),
                            opt("max", Codec.DOUBLE).forGetter(VariableDecl::max),
                            opt("flag", Codec.BOOL, false).forGetter(VariableDecl::flag))
                    .apply(i, VariableDecl::new)));

    /** {@code variables.json}: {"variables": [...]}. */
    public record File(List<VariableDecl> variables) {
        public static final Codec<File> CODEC = StrictCodec.of(RecordCodecBuilder.<File>mapCodec(i -> i.group(
                        req("variables", IndexedListCodec.of(VariableDecl.CODEC))
                                .forGetter(File::variables))
                .apply(i, File::new)));
    }
}
