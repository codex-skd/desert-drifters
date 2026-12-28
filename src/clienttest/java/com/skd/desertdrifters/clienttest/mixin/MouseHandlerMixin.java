package com.skd.desertdrifters.clienttest.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Stops the test client from capturing the user's real cursor. No test in this harness
 * needs a grabbed pointer because it drives the game through code only.
 */
@Mixin(MouseHandler.class)
public class MouseHandlerMixin {

    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private void clienttest$cancelGrabMouse(CallbackInfo callbackInfo) {
        callbackInfo.cancel();
    }
}
