package dev.mce.client.mixin;

import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Self-tests run in a window nobody sees (MCE_HIDDEN=1): it takes neither the screen, the focus nor the cursor. */
@Mixin(Window.class)
abstract class WindowMixin {
    @Inject(
            method = "<init>",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lorg/lwjgl/glfw/GLFW;glfwDefaultWindowHints()V",
                            remap = false,
                            shift = At.Shift.AFTER))
    private void mce$hide(CallbackInfo ci) {
        if (System.getenv("MCE_HIDDEN") == null) return;
        GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
    }
}
