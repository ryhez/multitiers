package com.multitiers.client.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
//? if >=1.21.6 {
import com.multitiers.client.glass.GlassRenderer;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//?}

/** Copies the frame for the glass at the moment the game would blur it. */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
    //? if >=1.21.6 {
    @Inject(method = "processBlurEffect", at = @At("HEAD"), cancellable = true)
    private void multitiers$captureForGlass(CallbackInfo ci) {
        // Only the glass is frosted: the picture around the window stays sharp.
        if (GlassRenderer.capture()) ci.cancel();
    }
    //?}
}
