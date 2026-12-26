package dev.mce.data.expr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class TypeCheckerTest {
    private static final TypeChecker.Vars VARS = new TypeChecker.Vars() {
        final Map<String, ExprType> types = Map.of("demo:rep", ExprType.INT, "demo:mood", ExprType.STRING);

        @Override
        public Optional<ExprType> typeOf(ResourceLocation id) {
            return Optional.ofNullable(types.get(id.toString()));
        }

        @Override
        public Set<String> enumValues(ResourceLocation id) {
            return id.toString().equals("demo:mood") ? Set.of("calm", "storm") : Set.of();
        }
    };

    static java.util.List<TypeChecker.Problem> check(String json) {
        return TypeChecker.check(EvaluatorTest.parse(json), VARS, ExprType.BOOL);
    }

    @Test
    void wellTypedHasNoProblems() {
        assertEquals(java.util.List.of(), check("{\"var\":\"demo:rep\",\"op\":\">=\",\"value\":2}"));
        assertEquals(java.util.List.of(), check("{\"var\":\"demo:mood\",\"op\":\"==\",\"value\":\"storm\"}"));
        assertEquals(
                java.util.List.of(), check("{\"all\":[true,{\"op\":\"<\",\"args\":[1.5,{\"var\":\"demo:rep\"}]}]}"));
    }

    @Test
    void problems() {
        assertTrue(
                !check("{\"var\":\"demo:missing\",\"op\":\"==\",\"value\":1}").isEmpty(), "unknown var");
        assertTrue(
                !check("{\"var\":\"demo:rep\",\"op\":\"==\",\"value\":\"x\"}").isEmpty(), "int vs string");
        assertTrue(
                !check("{\"var\":\"demo:mood\",\"op\":\"==\",\"value\":\"sunny\"}")
                        .isEmpty(),
                "enum value");
        assertTrue(!check("{\"op\":\"and\",\"args\":[1,true]}").isEmpty(), "and on int");
        assertTrue(!check("{\"op\":\"+\",\"args\":[true,1]}").isEmpty(), "+ on bool");
    }
}
