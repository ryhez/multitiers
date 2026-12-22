package com.multitiers.client.glass;

import net.minecraft.client.gui.navigation.ScreenRectangle;
//? if >=26.1 {
/*import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
*///?} else if >=1.21.6 {
import net.minecraft.client.gui.render.state.GuiElementRenderState;
//?}

/** The parts of GuiGraphics that vanilla keeps private; implemented by GlassCanvasMixin. */
public interface GlassCanvas {
    //? if >=1.21.6
    void glass$submit(GuiElementRenderState element);

    /** The clip set by enableScissor, or null. */
    ScreenRectangle glass$scissor();
}
