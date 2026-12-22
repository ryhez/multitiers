package com.multitiers.client.mixin;

import com.multitiers.client.glass.GlassCanvas;
import java.util.ArrayDeque;
import java.util.Deque;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
//? if >=26.1 {
/*import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
*///?} else if >=1.21.6 {
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.gui.render.state.GuiRenderState;
//?}
import net.minecraft.util.Mth;
import org.joml.Vector2f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Gives the glass renderer the current clip and, since 1.21.6, a way to add its own GUI elements. */
@Mixin(GuiGraphics.class)
public abstract class GlassCanvasMixin implements GlassCanvas {
    // The game's own scissor stack has a package-private class, so the same clips are kept here.
    @Unique private final Deque<ScreenRectangle> multitiers$clips = new ArrayDeque<>();

    @Inject(method = "enableScissor", at = @At("HEAD"))
    private void multitiers$pushClip(int left, int top, int right, int bottom, CallbackInfo ci) {
        ScreenRectangle clip = new ScreenRectangle(left, top, right - left, bottom - top);
        //? if >=1.21.6 {
        // Not ScreenRectangle.transformAxisAligned: its parameter type changed between 1.21.9 and 1.21.11.
        Vector2f from = ((GuiGraphics) (Object) this).pose().transformPosition(new Vector2f(left, top));
        Vector2f to = ((GuiGraphics) (Object) this).pose().transformPosition(new Vector2f(right, bottom));
        clip = new ScreenRectangle(Mth.floor(from.x), Mth.floor(from.y), Mth.floor(to.x - from.x), Mth.floor(to.y - from.y));
        //?} else if >=1.21.4
        //clip = clip.transformAxisAligned(((GuiGraphics) (Object) this).pose().last().pose());
        ScreenRectangle outer = multitiers$clips.peekLast();
        if (outer != null) clip = clip.intersection(outer);
        multitiers$clips.addLast(clip == null ? ScreenRectangle.empty() : clip);
    }

    @Inject(method = "disableScissor", at = @At("HEAD"))
    private void multitiers$popClip(CallbackInfo ci) { multitiers$clips.pollLast(); }

    @Override public ScreenRectangle glass$scissor() { return multitiers$clips.peekLast(); }

    //? if >=1.21.6 {
    @Shadow @Final private GuiRenderState guiRenderState;

    @Override public void glass$submit(GuiElementRenderState element) {
        //? if <26.1 {
        guiRenderState.submitGuiElement(element);
        //?} else
        //guiRenderState.addGuiElement(element);
    }
    //?}
}
