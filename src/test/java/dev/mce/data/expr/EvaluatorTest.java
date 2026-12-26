package dev.mce.data.expr;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EvaluatorTest {
    static Expr parse(String json) {
        return ExprCodec.parse(JsonParser.parseString(json), "").getOrThrow();
    }

    static Value eval(String json, FakeContext ctx) {
        return Evaluator.eval(parse(json), ctx);
    }

    @ParameterizedTest(name = "{0} {1} {2} = {3}")
    @CsvSource({
        "==, 2, 2, true", "==, 2, 3, false", "!=, 2, 3, true", "!=, 2, 2, false",
        ">, 3, 2, true", ">, 2, 2, false", ">=, 2, 2, true", ">=, 1, 2, false",
        "<, 1, 2, true", "<, 2, 2, false", "<=, 2, 2, true", "<=, 3, 2, false",
        "==, 2, 2.0, true", "<, 1.5, 2, true"
    })
    void comparisons(String op, String a, String b, boolean expected) {
        String json = "{\"op\":\"" + op + "\",\"args\":[" + a + "," + b + "]}";
        assertEquals(Value.of(expected), eval(json, new FakeContext()));
    }

    @ParameterizedTest(name = "{0} {1} {2} = {3}")
    @CsvSource({
        "+, 2, 3, 5",
        "-, 2, 3, -1",
        "*, 4, 3, 12",
        "/, 7, 2, 3",
        "%, 7, 3, 1",
        "+, 1.5, 1, 2.5",
        "/, 7.0, 2, 3.5",
        "*, 0.5, 4, 2.0"
    })
    void arithmetic(String op, String a, String b, String expected) {
        Value v = eval("{\"op\":\"" + op + "\",\"args\":[" + a + "," + b + "]}", new FakeContext());
        assertEquals(Double.parseDouble(expected), v.asDouble(), 1e-9);
        assertEquals(expected.contains(".") ? ExprType.FLOAT : ExprType.INT, v.type());
    }

    @Test
    void divisionByZeroIsZeroAndWarnsOnce() {
        FakeContext ctx = new FakeContext();
        assertEquals(0.0, eval("{\"op\":\"/\",\"args\":[5,0]}", ctx).asDouble());
        assertEquals(0.0, eval("{\"op\":\"%\",\"args\":[5,0]}", ctx).asDouble());
        assertFalse(ctx.warnings.isEmpty());
    }

    @Test
    void logic() {
        FakeContext ctx = new FakeContext();
        assertTrue(eval("{\"all\":[]}", ctx).asBool());
        assertFalse(eval("{\"any\":[]}", ctx).asBool());
        assertTrue(eval("{\"all\":[true,{\"not\":false}]}", ctx).asBool());
        assertFalse(eval("{\"all\":[true,false]}", ctx).asBool());
        assertTrue(eval("{\"any\":[false,true]}", ctx).asBool());
        assertTrue(eval("{\"op\":\"and\",\"args\":[true,true]}", ctx).asBool());
        assertTrue(eval("{\"op\":\"or\",\"args\":[false,true]}", ctx).asBool());
        assertFalse(eval("{\"op\":\"not\",\"args\":[true]}", ctx).asBool());
    }

    @Test
    void allShortCircuits() {
        FakeContext ctx = new FakeContext();
        // second arg divides by zero; it must not be evaluated
        assertFalse(eval("{\"all\":[false,{\"op\":\"==\",\"args\":[{\"op\":\"/\",\"args\":[1,0]},0]}]}", ctx)
                .asBool());
        assertTrue(ctx.warnings.isEmpty());
    }

    @Test
    void shorthandEqualsLongForm() {
        Expr shorthand = parse("{\"var\":\"demo:rep\",\"op\":\">=\",\"value\":2}");
        Expr longForm = parse("{\"op\":\">=\",\"args\":[{\"var\":\"demo:rep\"},2]}");
        assertEquals(longForm, shorthand);
        FakeContext ctx = new FakeContext().var("demo:rep", new Value.Int(3));
        assertTrue(Evaluator.test(shorthand, ctx));
        // canonical writer uses the shorthand
        assertEquals(
                JsonParser.parseString("{\"var\":\"demo:rep\",\"op\":\">=\",\"value\":2}"), ExprCodec.write(longForm));
    }

    @Test
    void functions() {
        FakeContext ctx = new FakeContext();
        ctx.items.put(ResourceLocation.parse("minecraft:bread"), 3);
        ctx.quests.put(ResourceLocation.parse("demo:q"), "active");
        ctx.var("demo:flag", Value.TRUE);
        assertTrue(eval("{\"fn\":\"has_item\",\"item\":\"minecraft:bread\",\"count\":3}", ctx)
                .asBool());
        assertFalse(eval("{\"fn\":\"has_item\",\"item\":\"minecraft:bread\",\"count\":4}", ctx)
                .asBool());
        assertTrue(eval("{\"fn\":\"flag\",\"id\":\"demo:flag\"}", ctx).asBool());
        assertEquals(new Value.Str("active"), eval("{\"fn\":\"quest_state\",\"id\":\"demo:q\"}", ctx));
        assertTrue(eval("{\"fn\":\"objective_done\",\"quest\":\"demo:q\",\"objective\":\"done\"}", ctx)
                .asBool());
        assertEquals(
                5.0,
                eval("{\"fn\":\"distance_to\",\"target\":\"anchor:camp\"}", ctx).asDouble());
        assertEquals(3.0, eval("{\"fn\":\"player_count\"}", ctx).asDouble());
        assertEquals(Value.TRUE, eval("{\"fn\":\"var\",\"id\":\"demo:flag\"}", ctx));
        assertTrue(eval("{\"fn\":\"knows\",\"npc\":\"demo:friend\"}", ctx).asBool());
        assertFalse(eval("{\"fn\":\"knows\",\"npc\":\"demo:other\"}", ctx).asBool());
    }

    @Test
    void typeMismatchAtRuntimeWarnsAndDoesNotThrow() {
        FakeContext ctx = new FakeContext();
        Value v = eval("{\"op\":\">\",\"args\":[\"a\",1]}", ctx);
        assertEquals(ExprType.BOOL, v.type());
        assertFalse(ctx.warnings.isEmpty());
    }

    @Test
    void unknownFunctionAndUnknownKeysAreErrors() {
        assertTrue(
                ExprCodec.parse(JsonParser.parseString("{\"fn\":\"nope\"}"), "").isError());
        assertTrue(ExprCodec.parse(JsonParser.parseString("{\"var\":\"demo:x\",\"extra\":1}"), "")
                .isError());
        assertTrue(ExprCodec.parse(JsonParser.parseString("{\"op\":\"not\",\"args\":[true,false]}"), "")
                .isError());
    }
}
