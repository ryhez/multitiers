package com.multitiers.client.mixin;

import net.minecraft.client.gui.Font;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Where the game's font takes its glyphs from. */
@Mixin(Font.class)
public interface FontAccessor {
    //? if >=1.21.9 {
    @Accessor("provider") Font.Provider multitiers$glyphs();
    //?} else
    //@Accessor("fonts") java.util.function.Function<net.minecraft.resources.ResourceLocation, net.minecraft.client.gui.font.FontSet> multitiers$glyphs();
}
