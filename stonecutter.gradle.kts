stonecutter active "1.21.9"

stonecutter parameters {
    replacements {
        // Mojang renamed ResourceLocation to Identifier in 1.21.11.
        string(current.parsed < "1.21.11") {
            replace("Identifier", "ResourceLocation")
            replace("net.minecraft.util.Util", "net.minecraft.Util")
        }
        // PlayerSkin moved from client.resources to world.entity.player in 1.21.9.
        string(current.parsed < "1.21.9") {
            replace("net.minecraft.world.entity.player.PlayerSkin", "net.minecraft.client.resources.PlayerSkin")
        }
        // 26.1 renamed the GUI drawing API: screens "extract" render state instead of rendering.
        string(current.parsed >= "26.1") {
            replace("GuiGraphics", "GuiGraphicsExtractor")
            replace("public void render(", "public void extractRenderState(")
            replace("super.render(", "super.extractRenderState(")
            replace("void renderBackground(", "void extractBackground(")
            replace("renderPanorama(", "extractPanorama(")
            // Receivers are spelled out: replacements also run backwards, and ".text(" exists elsewhere.
            replace("ctx.drawString(", "ctx.text(")
            replace("context.drawString(", "context.text(")
            replace("context.drawCenteredString(", "context.centeredText(")
            replace("context.submitEntityRenderState(", "context.entity(")
            replace("net.minecraft.client.GuiMessage", "net.minecraft.client.multiplayer.chat.GuiMessage")
            replace("ClientCommandManager", "ClientCommands")
        }
        // 26.2 moved the current screen from Minecraft to Minecraft.gui.
        string(current.parsed >= "26.2") {
            replace("client.screen", "client.gui.screen()")
            replace("minecraft.screen", "minecraft.gui.screen()")
            replace("client.setScreen(", "client.gui.setScreen(")
            replace("minecraft.setScreen(", "minecraft.gui.setScreen(")
        }
        // 26.3 moved input to SDL: keyboard keys are InputConstants.Type.KEYBOARD.
        string(current.parsed >= "26.3") {
            replace("InputConstants.Type.KEYSYM", "InputConstants.Type.KEYBOARD")
        }
        // Fabric API renamed its key binding helper to Mojang names in 26.1.
        string(current.parsed >= "26.1") {
            replace("fabric.api.client.keybinding.v1.KeyBindingHelper", "fabric.api.client.keymapping.v1.KeyMappingHelper")
            replace("KeyBindingHelper.registerKeyBinding", "KeyMappingHelper.registerKeyMapping")
        }
    }
}
