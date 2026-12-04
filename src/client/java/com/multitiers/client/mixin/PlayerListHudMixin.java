package com.multitiers.client.mixin;

import com.multitiers.client.nametag.TierNametagDecorator;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds cached tier labels to names rendered in the vanilla TAB player list. */
@Mixin(PlayerTabOverlay.class)
public abstract class PlayerListHudMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void multitiers$decorateTabName(PlayerInfo entry, CallbackInfoReturnable<Component> cir) {
        if (entry == null || entry.getProfile() == null) return;
        Component original = cir.getReturnValue();
        if (original == null) return;
        cir.setReturnValue(TierNametagDecorator.decorateForTab(com.multitiers.client.compat.Compat.profileName(entry.getProfile()), original));
    }
}
