package dev.mce.runtime.variables;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.mce.data.StoryRegistry;
import dev.mce.data.TestPacks;
import dev.mce.data.expr.Value;
import dev.mce.data.model.Enums.SetOp;
import dev.mce.data.model.VariableDecl;
import dev.mce.runtime.variables.VariableStore.SetResult;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class VariableStoreTest {
    private static final StoryRegistry DEMO = TestPacks.load("demo");
    private static final ResourceLocation REP = ResourceLocation.parse("demo:reputation/lyra");
    private static final ResourceLocation MET = ResourceLocation.parse("demo:met_lyra");
    private static final ResourceLocation MOOD = ResourceLocation.parse("demo:weather_mood");
    private static final ResourceLocation CLUES = ResourceLocation.parse("demo:clues");
    private static final UUID ALICE = UUID.randomUUID();
    private static final UUID BOB = UUID.randomUUID();

    private final VariableStore store = new VariableStore(() -> DEMO);

    @Test
    void defaultsAndPerPlayerValues() {
        assertEquals(Optional.of(new Value.Int(0)), store.get(REP, ALICE));
        assertEquals(SetResult.OK, store.set(REP, ALICE, new Value.Int(4)));
        assertEquals(Optional.of(new Value.Int(4)), store.get(REP, ALICE));
        assertEquals(Optional.of(new Value.Int(0)), store.get(REP, BOB));
        assertEquals(SetResult.NO_PLAYER, store.set(REP, null, new Value.Int(1)));
        assertEquals(Optional.empty(), store.get(ResourceLocation.parse("demo:nope"), ALICE));
        assertTrue(store.isDirty(VariableDecl.Scope.PLAYER));
    }

    @Test
    void clampAndArithmetic() {
        assertEquals(SetResult.OK, store.set(REP, ALICE, new Value.Int(50)));
        assertEquals(Optional.of(new Value.Int(10)), store.get(REP, ALICE));
        store.apply(REP, ALICE, SetOp.SUBTRACT, new Value.Int(25));
        assertEquals(Optional.of(new Value.Int(-10)), store.get(REP, ALICE));
        store.apply(REP, ALICE, SetOp.ADD, new Value.Int(3));
        assertEquals(Optional.of(new Value.Int(-7)), store.get(REP, ALICE));
    }

    @Test
    void toggleEnumAndTypes() {
        assertEquals(SetResult.OK, store.apply(MET, ALICE, SetOp.TOGGLE, Value.TRUE));
        assertEquals(Optional.of(Value.TRUE), store.get(MET, ALICE));
        assertEquals(SetResult.TYPE_MISMATCH, store.apply(REP, ALICE, SetOp.TOGGLE, Value.TRUE));
        assertEquals(SetResult.OK, store.set(MOOD, null, new Value.Str("storm")));
        assertEquals(SetResult.INVALID_ENUM_VALUE, store.set(MOOD, null, new Value.Str("sunny")));
        assertEquals(SetResult.TYPE_MISMATCH, store.set(MET, ALICE, new Value.Int(1)));
    }

    @Test
    void intWidensToFloatAndQuestReset() {
        assertEquals(SetResult.OK, store.set(CLUES, null, new Value.Int(2)));
        assertEquals(Optional.of(new Value.Flt(2.0)), store.get(CLUES, null));
        store.resetQuest(ResourceLocation.parse("demo:find_lyra"));
        assertEquals(Optional.of(new Value.Flt(0.5)), store.get(CLUES, null));
    }

    @Test
    void listenersSeeOnlyRealChanges() {
        List<String> seen = new ArrayList<>();
        store.addListener((id, player, oldV, newV) -> seen.add(id.getPath() + ":" + newV));
        store.set(MOOD, null, new Value.Str("calm"));
        store.set(MOOD, null, new Value.Str("storm"));
        assertEquals(1, seen.size());
    }
}
