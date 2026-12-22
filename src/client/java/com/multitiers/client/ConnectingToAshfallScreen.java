package com.multitiers.client;

import static com.multitiers.client.UiTheme.*;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

/** A dedicated loading screen used by /mtiers <nickname>. */
public final class ConnectingToAshfallScreen extends Screen {
    /** Hides Screen.font, so the screen draws and measures with the interface style's font. */
    private final Font font = uiFont();
    private final String nickname;
    private boolean started;
    private String error = "";
    private int ticks;
    private PlayerSearchScreen profileScreen;
    private int profileLoad;

    public ConnectingToAshfallScreen(String nickname) {
        super(Component.literal("Connecting to Ashfall"));
        this.nickname = nickname;
    }

    @Override protected void init() {
        if (started) return;
        started = true;
        PlayerProfileCache.getOrFetchProgressively(nickname, profile -> Minecraft.getInstance().execute(() -> {
            if (minecraft == null) return;
            if (profileScreen == null) {
                if (minecraft.screen != this) return;
                profileScreen = new PlayerSearchScreen();
                profileLoad = profileScreen.beginLoading();
                minecraft.setScreen(profileScreen);
            }
            profileScreen.showPartial(profileLoad, profile);
        })).whenComplete((profile, failure) -> Minecraft.getInstance().execute(() -> {
            if (minecraft == null) return;
            if (profileScreen != null) profileScreen.finishLoading(profileLoad, profile, failure);
            else if (failure != null && minecraft.screen == this) {
                Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                error = cause.getMessage() == null ? t("error.connect") : cause.getMessage();
            }
        }));
    }

    @Override public void removed() {
        super.removed();
        com.multitiers.client.glass.Glass.release();
    }

    @Override public void tick() {
        super.tick();
        ticks++;
    }

    @Override public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        if (minecraft != null && minecraft.level == null) renderPanorama(context, delta);
        backdrop(context, width, height);
        //? if <1.21.6
        //drawScreen(context, mouseX, mouseY, delta);
    }

    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        // Before 1.21.6 Screen.render() draws the background itself, so the screen is drawn there.
        //? if >=1.21.6
        drawScreen(context, mouseX, mouseY, delta);
        super.render(context, mouseX, mouseY, delta);
    }

    private void drawScreen(GuiGraphics context, int mouseX, int mouseY, float delta) {
        int centerX = width / 2;
        int centerY = height / 2;
        String hint = t(error.isEmpty() ? "connecting.loading" : "connecting.esc");
        List<FormattedCharSequence> lines = error.isEmpty() ? List.of()
                : font.split(Component.literal(error), Math.max(80, width - 48));
        int textW = Math.max(font.width(nickname), font.width(hint));
        for (FormattedCharSequence line : lines) textW = Math.max(textW, font.width(line));
        int paneW = Math.min(width - 8, textW + 48);
        int paneBottom = lines.isEmpty() ? centerY + 34 : centerY + lines.size() * 12 + 30;
        pane(context, centerX - paneW / 2, centerY - 36, paneW, paneBottom - (centerY - 36));
        textCentered(context, font, nickname, centerX, centerY - 20, TEXT);
        if (error.isEmpty()) {
            textCentered(context, font, hint, centerX, centerY - 4, TEXT_2);
            // Three dots; the bright one walks left to right while loading.
            int active = (ticks / 6) % 3;
            for (int i = 0; i < 3; i++) {
                int x = centerX - 10 + i * 8;
                roundRect(context, x, centerY + 16, 4, 4, 2, i == active ? TEXT : TEXT_3);
            }
        } else {
            for (FormattedCharSequence line : lines) {
                context.drawString(font, line, centerX - font.width(line) / 2, centerY, DANGER, true);
                centerY += 12;
            }
            textCentered(context, font, hint, centerX, centerY + 8, TEXT_3);
        }
    }
}
