package com.multitiers.client.mixin;

import com.multitiers.client.nametag.TierNametagDecorator;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
//? if >=1.21.2 {
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//?} else {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
*///?}

/** Adds the selected Ashfall tiers to vanilla player nameplates. */
@Mixin(targets = "net.minecraft.client.renderer.entity.EntityRenderer")
public abstract class PlayerNametagMixin {
    //? if >=1.21.2 {
    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
    private void multitiers$decoratePlayerNametag(Entity entity, CallbackInfoReturnable<Component> cir) {
        if (!(entity instanceof Player)) return;
        Component original = cir.getReturnValue();
        if (original == null) return;
        cir.setReturnValue(TierNametagDecorator.decorateForPlayer(entity.getName().getString(), original));
    }
    //?} else {
    /*// Before render states, render() passes entity.getDisplayName() straight to renderNameTag.
    @WrapOperation(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/Entity;getDisplayName()Lnet/minecraft/network/chat/Component;"))
    private Component multitiers$decoratePlayerNametag(Entity entity, Operation<Component> getDisplayName) {
        Component original = getDisplayName.call(entity);
        if (!(entity instanceof Player) || original == null) return original;
        return TierNametagDecorator.decorateForPlayer(entity.getName().getString(), original);
    }
    *///?}
}
