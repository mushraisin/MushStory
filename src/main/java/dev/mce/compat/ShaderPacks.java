package dev.mce.compat;

import com.mojang.logging.LogUtils;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.event.lifecycle.FMLLoadCompleteEvent;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.opengl.GL30;

/** Whether Iris paints the world with a shader pack now (D192). It is asked by name: the mod runs without it too. */
public final class ShaderPacks {
    private static final MethodHandle USED = find(), NAME = name(), PACK = pack(), BIND = call("bindDefault"), MAIN = call("setIsMainBound", boolean.class);
    /** Packs keep the colours of the world in their own way until their last passes; this is the one of BSL. */
    private static final Tone BSL = new Tone(4, 2, 1.14f);

    /**
     * How a pack keeps its picture before its last passes: the light to the power {@code 1 / power}, and the pack makes it
     * {@code bright} times as bright before it bends it down to what a screen can show. With so much rain as {@code still}
     * says its last passes show nothing of the sun any more.
     */
    public record Tone(float bright, float power, float still) {}

    private ShaderPacks() {}

    private static MethodHandle find() {
        if (!ModList.get().isLoaded("iris")) return null;
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            return MethodHandles.publicLookup()
                    .findVirtual(api, "isShaderPackInUse", MethodType.methodType(boolean.class))
                    .bindTo(iris);
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().warn("Iris is there but does not say whether a shader pack is on", e);
            return null;
        }
    }

    /**
     * Iris switches packs with K and loads them anew with R: with our keys on them every opening of the editor would do that.
     * As long as nobody has chosen others, its keys work together with Ctrl.
     */
    public static void keys(IEventBus modBus) {
        if (!ModList.get().isLoaded("iris")) return;
        modBus.addListener(FMLLoadCompleteEvent.class, e -> e.enqueueWork(() -> {
            KeyMapping[] all = Minecraft.getInstance().options.keyMappings;
            for (KeyMapping k : all) {
                if (!k.getName().startsWith("iris.keybind.") || k.isUnbound() || !k.isDefault()) continue;
                if (Arrays.stream(all).anyMatch(o -> o.getName().startsWith("key.mce.") && o.getKey().equals(k.getKey())))
                    k.setKeyModifierAndCode(KeyModifier.CONTROL, k.getKey());
            }
            KeyMapping.resetMapping();
        }));
    }

    private static MethodHandle name() {
        if (USED == null) return null;
        try {
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris", false, ShaderPacks.class.getClassLoader());
            return MethodHandles.publicLookup()
                    .findStatic(iris, "getCurrentPackName", MethodType.methodType(String.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    /** Gives the pack that paints now. */
    private static MethodHandle pack() {
        if (USED == null) return null;
        try {
            ClassLoader from = ShaderPacks.class.getClassLoader();
            Class<?> iris = Class.forName("net.irisshaders.iris.Iris", false, from),
                    all = Class.forName("net.irisshaders.iris.pipeline.PipelineManager", false, from),
                    one = Class.forName("net.irisshaders.iris.pipeline.WorldRenderingPipeline", false, from);
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            return MethodHandles.filterReturnValue(
                            l.findStatic(iris, "getPipelineManager", MethodType.methodType(all)),
                            l.findVirtual(all, "getPipelineNullable", MethodType.methodType(one)))
                    .asType(MethodType.methodType(Object.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    private static MethodHandle call(String name, Class<?>... with) {
        if (USED == null) return null;
        try {
            Class<?> pack = Class.forName(
                    "net.irisshaders.iris.pipeline.IrisRenderingPipeline", false, ShaderPacks.class.getClassLoader());
            return MethodHandles.publicLookup()
                    .findVirtual(pack, name, MethodType.methodType(void.class, with))
                    .asType(MethodType.methodType(void.class, with).insertParameterTypes(0, Object.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            LogUtils.getLogger().info("This Iris does not let other mods paint inside a pack: {}", e.toString());
            return null;
        }
    }

    /** Null when nothing can be painted inside the pack that is on, or when it is not known how it keeps its colours. */
    public static Tone tone() {
        if (BIND == null || NAME == null || PACK == null || MAIN == null) return null;
        try {
            String name = (String) NAME.invokeExact();
            return name != null && name.toLowerCase(Locale.ROOT).contains("bsl") ? BSL : null;
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * Binds the picture of the world of the pack that is on, with its depth, and lets shaders draw that it does not know.
     * Binding the main picture of the game ends that.
     *
     * @return the texture of it, 0 when that did not work
     */
    public static int bind() {
        try {
            Object pack = (Object) PACK.invokeExact();
            if (pack == null) return 0;
            BIND.invokeExact(pack);
            MAIN.invokeExact(pack, false);
            return GL30.glGetFramebufferAttachmentParameteri(
                    GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        } catch (Throwable e) {
            return 0;
        }
    }

    public static boolean on() {
        if (USED == null) return false;
        try {
            return (boolean) USED.invokeExact();
        } catch (Throwable e) {
            return false;
        }
    }
}
