package dev.mce.gametest;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestGenerator;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestFunction;
import net.minecraft.world.level.block.Rotation;
import net.neoforged.neoforge.gametest.GameTestHolder;

/**
 * Only the tests one asks for, as often as one likes: {@code gradlew runGameTestServer -Ponly=Errand.takesItBack:20}. What
 * fails once in ten times is found this way.
 * Their pieces of land lie in a namespace of their own, else the game would leave these tests out.
 */
@GameTestHolder(ChosenGameTests.NAMESPACE)
public final class ChosenGameTests {
    static final String NAMESPACE = "mcechosen";

    private ChosenGameTests() {}

    @GameTestGenerator
    public static List<TestFunction> chosen() {
        List<TestFunction> out = new ArrayList<>();
        for (String one : System.getProperty("mce.only", "").split(",")) {
            if (one.isBlank()) continue;
            String[] said = one.split("[.:]");
            Method m;
            try {
                m = Class.forName("dev.mce.gametest." + said[0] + "GameTests").getMethod(said[1], GameTestHelper.class);
            } catch (ReflectiveOperationException e) { // thrown from here the game runs nothing and says all is well
                out.add(new TestFunction("unknown", "unknown", NAMESPACE + ":empty", Rotation.NONE, 20, 0, true, false, 1, 1, false, h -> h.fail("no test " + one)));
                continue;
            }
            GameTest how = m.getAnnotation(GameTest.class);
            int times = said.length > 2 ? Integer.parseInt(said[2]) : 1;
            for (int i = 0; i < times; i++) // one batch each: they share players and names
                out.add(new TestFunction(
                        said[1] + i,
                        said[1].toLowerCase(java.util.Locale.ROOT) + i,
                        NAMESPACE + ":" + how.template(),
                        Rotation.NONE,
                        how.timeoutTicks(),
                        how.setupTicks(),
                        true,
                        false,
                        1,
                        1,
                        how.skyAccess(),
                        h -> run(m, h)));
        }
        return out;
    }

    private static void run(Method m, GameTestHelper h) {
        try {
            m.invoke(null, h);
        } catch (java.lang.reflect.InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
