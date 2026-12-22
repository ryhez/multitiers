package com.multitiers.client.compat;

import com.mojang.authlib.GameProfile;
import com.multitiers.client.mixin.FontAccessor;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
//? if >=1.21.9
import net.minecraft.network.chat.FontDescription;

/** Small wrappers around Minecraft APIs that differ between the supported versions. */
public final class Compat {
    private Compat() {}

    /** GameProfile became a record (name()) in 1.21.9; older authlib has getName(). */
    public static String profileName(GameProfile profile) {
        //? if >=1.21.9 {
        return profile.name();
        //?} else
        //return profile.getName();
    }

    /**
     * The account name for a player entity: the TAB entry with the same UUID wins, since servers that
     * draw their own nametags may give the entity a fake name; else the entity's own profile name.
     */
    public static String accountName(net.minecraft.world.entity.player.Player player) {
        var connection = Minecraft.getInstance().getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(player.getUUID());
        String name = info == null || info.getProfile() == null ? null : profileName(info.getProfile());
        return name != null && com.multitiers.client.AshfallApi.isValidNickname(name) ? name : profileName(player.getGameProfile());
    }

    /** Skin to show while the real one loads (default Steve/Alex for the profile). */
    public static Supplier<PlayerSkin> skinLookup(Minecraft client, GameProfile profile) {
        //? if >=1.21.9 {
        return client.getSkinManager().createLookup(profile, false);
        //?} else
        //return client.getSkinManager().lookupInsecure(profile);
    }

    /** Loads the profile's real skin; empty when the account has none. */
    public static CompletableFuture<Optional<PlayerSkin>> loadSkin(Minecraft client, GameProfile profile) {
        //? if >=1.21.9 {
        return client.getSkinManager().get(profile);
        //?} else if >=1.21.4 {
        /*return client.getSkinManager().getOrLoad(profile);
        *///?} else
        //return client.getSkinManager().getOrLoad(profile).thenApply(Optional::ofNullable);
    }

    /** Applies the multitiers:<path> font: a FontDescription since 1.21.9, a font id before. */
    public static Style withFont(Style style, String path) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("multitiers", path);
        //? if >=1.21.9 {
        return style.withFont(new FontDescription.Resource(id));
        //?} else
        //return style.withFont(id);
    }

    private static final int UI_FONT_SCALES = 6; // files font/ui_1.json to ui_6.json

    /**
     * The game's font with its default glyphs taken from multitiers:ui_&lt;scale&gt;; scale 0 keeps the
     * game's own. The scale is asked for every glyph, so one Font follows the GUI scale and the settings.
     */
    public static Font uiFont(IntSupplier scale) {
        //? if >=1.21.9 {
        Font.Provider game = ((FontAccessor) Minecraft.getInstance().font).multitiers$glyphs();
        FontDescription[] fonts = new FontDescription[UI_FONT_SCALES + 1];
        fonts[0] = FontDescription.DEFAULT;
        for (int i = 1; i < fonts.length; i++) {
            fonts[i] = new FontDescription.Resource(ResourceLocation.fromNamespaceAndPath("multitiers", "ui_" + i));
        }
        return new Font(new Font.Provider() {
            @Override public net.minecraft.client.gui.GlyphSource glyphs(FontDescription font) {
                return game.glyphs(FontDescription.DEFAULT.equals(font) ? fonts[Math.min(scale.getAsInt(), UI_FONT_SCALES)] : font);
            }
            @Override public net.minecraft.client.gui.font.glyphs.EffectGlyph effect() { return game.effect(); }
        });
        //?} else {
        /*var game = ((FontAccessor) Minecraft.getInstance().font).multitiers$glyphs();
        ResourceLocation[] fonts = new ResourceLocation[UI_FONT_SCALES + 1];
        fonts[0] = Minecraft.DEFAULT_FONT;
        for (int i = 1; i < fonts.length; i++) fonts[i] = ResourceLocation.fromNamespaceAndPath("multitiers", "ui_" + i);
        return new Font(font -> game.apply(Minecraft.DEFAULT_FONT.equals(font)
                ? fonts[Math.min(scale.getAsInt(), UI_FONT_SCALES)] : font), false);
        *///?}
    }

    /** Chat line (overlay=false) or action-bar text (overlay=true) for the local player. */
    public static void message(net.minecraft.client.player.LocalPlayer player, net.minecraft.network.chat.Component text, boolean overlay) {
        //? if >=26.1 {
        /*if (overlay) player.sendOverlayMessage(text);
        else player.sendSystemMessage(text);
        *///?} else
        player.displayClientMessage(text, overlay);
    }

    /** Opens a web page in the system browser. */
    public static void openUri(String uri) {
        //? if >=26.3 {
        /*com.mojang.blaze3d.Blaze3D.openUri(java.net.URI.create(uri));
        *///?} else
        net.minecraft.Util.getPlatform().openUri(uri);
    }

    /** Hover tooltip: queued for the end of the frame since 1.21.6, drawn immediately before. */
    public static void tooltip(GuiGraphics g, net.minecraft.client.gui.Font font, net.minecraft.network.chat.Component text, int x, int y) {
        //? if >=1.21.6 {
        g.setTooltipForNextFrame(font, text, x, y);
        //?} else
        //g.renderTooltip(font, text, x, y);
    }

    // GUI matrices: a 2D Matrix3x2fStack since 1.21.6, a PoseStack before.
    public static void push(GuiGraphics g) {
        //? if >=1.21.6 {
        g.pose().pushMatrix();
        //?} else
        //g.pose().pushPose();
    }

    public static void pop(GuiGraphics g) {
        //? if >=1.21.6 {
        g.pose().popMatrix();
        //?} else
        //g.pose().popPose();
    }

    public static void translate(GuiGraphics g, float x, float y) {
        //? if >=1.21.6 {
        g.pose().translate(x, y);
        //?} else
        //g.pose().translate(x, y, 0.0F);
    }

    public static void scale(GuiGraphics g, float s) {
        //? if >=1.21.6 {
        g.pose().scale(s, s);
        //?} else
        //g.pose().scale(s, s, 1.0F);
    }
}
