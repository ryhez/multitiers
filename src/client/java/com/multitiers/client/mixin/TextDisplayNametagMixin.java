package com.multitiers.client.mixin;

import com.multitiers.client.nametag.NametagTextDecorator;
//? if >=1.21.2 {
import net.minecraft.client.renderer.entity.state.TextDisplayEntityRenderState;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//?} else {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
*///?}
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Refreshes tier decorations for server-created Text Display nametags while
 * their render state is updated. Unlike changing the entity's source text,
 * this keeps the server-provided component untouched and rebuilds only the
 * client-side wrapped lines from that original text.
 */
@Mixin(targets = "net.minecraft.client.renderer.entity.DisplayRenderer$TextDisplayRenderer")
public abstract class TextDisplayNametagMixin {
    //? if >=1.21.2 {

    @Inject(
            method = "extractRenderState(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;F)V",
            at = @At("TAIL")
    )
    private void multitiers$refreshTierDecoration(
            Display.TextDisplay entity,
            TextDisplayEntityRenderState state,
            float tickProgress,
            CallbackInfo ci
    ) {
        if (state == null || state.textRenderState == null || state.cachedInfo == null) return;

        try {
            // Always start from the raw server-supplied text stored in render data.
            // This prevents tier fragments from stacking across successive frames.
            Component original = state.textRenderState.text();
            Component decorated = NametagTextDecorator.decorate(original);
            if (decorated == original) {
                // Servers often hide the vanilla nametag and seat a text display on the player instead,
                // sometimes showing a nickname rather than the account name. Use the player it rides.
                net.minecraft.world.entity.Entity vehicle = entity.getVehicle();
                for (int depth = 0; vehicle != null && depth < 4; depth++) {
                    if (vehicle instanceof net.minecraft.world.entity.player.Player player) {
                        decorated = NametagTextDecorator.decorateAsPlayer(original, com.multitiers.client.compat.Compat.profileName(player.getGameProfile()));
                        break;
                    }
                    vehicle = vehicle.getVehicle();
                }
            }
            if (decorated != original) {
                // Widen the wrap limit by exactly what the tiers add, so a longer fragment such as
                // "(R) LT3" never pushes the name onto a second line (which lifts the whole label).
                var tr = net.minecraft.client.Minecraft.getInstance().font;
                int extra = Math.max(0, tr.width(decorated) - tr.width(original));
                state.cachedInfo = multitiers$invokeGetLines(decorated, state.textRenderState.lineWidth() + extra);
            }
        } catch (Throwable ignored) {
            // A custom label must never break entity rendering if decoration fails.
        }
    }

    @Invoker("splitLines")
    protected abstract Display.TextDisplay.CachedInfo multitiers$invokeGetLines(Component text, int width);
    //?} else {
    /*// Before render states, renderInner() wraps the text through entity.cacheDisplay(this::splitLines).
    @WrapOperation(
            method = "renderInner(Lnet/minecraft/world/entity/Display$TextDisplay;Lnet/minecraft/world/entity/Display$TextDisplay$TextRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IF)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/Display$TextDisplay;cacheDisplay(Lnet/minecraft/world/entity/Display$TextDisplay$LineSplitter;)Lnet/minecraft/world/entity/Display$TextDisplay$CachedInfo;")
    )
    private Display.TextDisplay.CachedInfo multitiers$refreshTierDecoration(
            Display.TextDisplay entity,
            Display.TextDisplay.LineSplitter splitter,
            Operation<Display.TextDisplay.CachedInfo> cacheDisplay
    ) {
        Display.TextDisplay.CachedInfo cached = cacheDisplay.call(entity, splitter);
        try {
            Display.TextDisplay.TextRenderState data = entity.textRenderState();
            if (data == null) return cached;
            // The entity cache keeps the raw server text; decorate a per-frame copy only.
            Component original = data.text();
            Component decorated = NametagTextDecorator.decorate(original);
            if (decorated == original) {
                // Servers often hide the vanilla nametag and seat a text display on the player instead,
                // sometimes showing a nickname rather than the account name. Use the player it rides.
                net.minecraft.world.entity.Entity vehicle = entity.getVehicle();
                for (int depth = 0; vehicle != null && depth < 4; depth++) {
                    if (vehicle instanceof net.minecraft.world.entity.player.Player player) {
                        decorated = NametagTextDecorator.decorateAsPlayer(original, com.multitiers.client.compat.Compat.profileName(player.getGameProfile()));
                        break;
                    }
                    vehicle = vehicle.getVehicle();
                }
            }
            if (decorated != original) {
                var tr = net.minecraft.client.Minecraft.getInstance().font;
                int extra = Math.max(0, tr.width(decorated) - tr.width(original));
                return splitter.split(decorated, data.lineWidth() + extra);
            }
        } catch (Throwable ignored) {
            // A custom label must never break entity rendering if decoration fails.
        }
        return cached;
    }
    *///?}
}
