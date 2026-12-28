package com.skd.desertdrifters.clienttest.mixin;

import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Keeps the test window from stealing focus from whatever the user is doing.
 * Applied right after the vanilla default window hints inside the Window constructor.
 *
 * <p>Note: a Mixin {@code @Redirect} handler must be static when the target instruction
 * is a static call ({@code GLFW.glfwDefaultWindowHints()}), so this handler is static.
 */
@Mixin(Window.class)
public class WindowMixin {

    @Redirect(
        method = "<init>",
        at = @At(
            value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwDefaultWindowHints()V",
            remap = false
        )
    )
    private static void clienttest$unfocusedWindowHints() {
        GLFW.glfwDefaultWindowHints();
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUSED, GLFW.GLFW_FALSE);
        GLFW.glfwWindowHint(GLFW.GLFW_FOCUS_ON_SHOW, GLFW.GLFW_FALSE);
    }
}
