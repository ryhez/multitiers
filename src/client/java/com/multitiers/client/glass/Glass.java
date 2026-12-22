package com.multitiers.client.glass;

import net.minecraft.client.gui.GuiGraphics;

/**
 * Liquid glass shapes for screens. Depends on nothing else in the mod, so the package, its shaders and
 * its two mixins can be copied to another mod.
 *
 * <p>A screen calls {@link #begin} from renderBackground, draws shapes with {@link #draw} while
 * {@link #active} is true, and calls {@link #release} when it closes. When {@link #active} is false
 * (no begin this frame, broken shader) the screen draws its own flat fill.
 */
public final class Glass {
    private Glass() {}

    /**
     * How a shape treats the picture behind it.
     *
     * @param frost      0 clear to 1 fully blurred, or negative for a plain translucent fill that samples nothing
     * @param refraction 0 to 1, how strongly the edge bends the background
     * @param rim        0 to 1, brightness of the edge highlight
     * @param shadow     size of the soft shadow in GUI pixels, 0 for none
     */
    public record Style(float frost, float refraction, float rim, int shadow) {}

    /** Captures what is on screen so far (world, HUD, panorama, earlier fills) as the background for this frame's glass. */
    public static void begin(GuiGraphics ctx) {
        //? if >=1.21.6 {
        GlassRenderer.begin(ctx);
        //?} else
        //GlassGl.begin(ctx);
    }

    public static boolean active() {
        //? if >=1.21.6 {
        return GlassRenderer.active();
        //?} else
        //return GlassGl.active();
    }

    /** Rounded rectangle; a radius of half the height makes a capsule. Call only while {@link #active}. */
    public static void draw(GuiGraphics ctx, float x, float y, float w, float h, float radius, int tint, Style style) {
        //? if >=1.21.6 {
        GlassRenderer.draw(ctx, x, y, w, h, radius, tint, style);
        //?} else
        //GlassGl.draw(ctx, x, y, w, h, radius, tint, style);
    }

    /** Frees the textures; the next {@link #begin} makes new ones. */
    public static void release() {
        //? if >=1.21.6 {
        GlassRenderer.release();
        //?} else
        //GlassGl.release();
    }
}
