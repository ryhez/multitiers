package com.multitiers.client;

import static com.multitiers.client.UiTheme.*;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** A dedicated loading screen used by /mtiers <nickname>. */
public final class ConnectingToAshfallScreen extends Screen {
    private final String nickname;
    private boolean started;
    private String error = "";
    private int ticks;
    private PlayerSearchScreen profileScreen;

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
                profileScreen.setProgressiveLoading(true);
                minecraft.setScreen(profileScreen);
            }
            if (minecraft.screen == profileScreen) profileScreen.showPlayer(profile);
        })).whenComplete((profile, failure) -> Minecraft.getInstance().execute(() -> {
            if (minecraft == null) return;
            if (profileScreen != null && minecraft.screen == profileScreen) {
                profileScreen.setProgressiveLoading(false);
            }
            if (failure != null && profileScreen == null && minecraft.screen == this) {
                Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                error = cause.getMessage() == null ? t("error.connect") : cause.getMessage();
            }
        }));
    }

    @Override public void tick() {
        super.tick();
        ticks++;
    }

    @Override public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        if (minecraft != null && minecraft.level == null) renderPanorama(context, delta);
        context.fill(0, 0, width, height, BACKDROP);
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
        textCentered(context, font, nickname, centerX, centerY - 20, TEXT);
        if (error.isEmpty()) {
            textCentered(context, font, t("connecting.loading"), centerX, centerY - 4, TEXT_2);
            // Three dots; the bright one walks left to right while loading.
            int active = (ticks / 6) % 3;
            for (int i = 0; i < 3; i++) {
                int x = centerX - 10 + i * 8;
                roundRect(context, x, centerY + 16, 4, 4, 2, i == active ? TEXT : TEXT_3);
            }
        } else {
            for (net.minecraft.util.FormattedCharSequence line : font.split(Component.literal(error), Math.max(80, width - 48))) {
                context.drawCenteredString(font, line, centerX, centerY, DANGER);
                centerY += 12;
            }
            textCentered(context, font, t("connecting.esc"), centerX, centerY + 8, TEXT_3);
        }
    }
}
