package com.multitiers.client.mixin;

import com.multitiers.client.nametag.ChatMessageDecorator;
import net.minecraft.client.GuiMessage;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Applies tier tags only to the rendered copy of a chat line, never to stored history. */
@Mixin(GuiMessage.Line.class)
public abstract class ChatHudLineVisibleMixin {
    @Inject(method = "content()Lnet/minecraft/util/FormattedCharSequence;", at = @At("RETURN"), cancellable = true)
    private void multitiers$decorateVisibleChatLine(CallbackInfoReturnable<FormattedCharSequence> cir) {
        FormattedCharSequence original = cir.getReturnValue();
        if (original == null) return;
        FormattedCharSequence decorated = ChatMessageDecorator.decorate(original);
        if (decorated != original) cir.setReturnValue(decorated);
    }
}
