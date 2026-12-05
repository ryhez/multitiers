package com.multitiers.client;

import com.multitiers.MultiTiers;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.ResourceLocation;

public class MultiTiersClient implements ClientModInitializer {
    private static KeyMapping openSearchKey;
    private static KeyMapping openNearestPlayerKey;
    private static int nearbyScanTicks = 0;
    //? if >=1.21.9 {
    private static final KeyMapping.Category MULTITIERS_CATEGORY =
            KeyMapping.Category.register(ResourceLocation.fromNamespaceAndPath("multitiers", "general"));
    //?} else
    //private static final String MULTITIERS_CATEGORY = "key.category.multitiers.general";

    @Override
    public void onInitializeClient() {
        openSearchKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.multitiers.open_search",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_O,
                MULTITIERS_CATEGORY
        ));

        openNearestPlayerKey = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.multitiers.open_nearest_profile",
                InputConstants.Type.KEYSYM,
                InputConstants.KEY_G,
                MULTITIERS_CATEGORY
        ));

        // The same command under three names: /mt, /mtiers and /multitiers.
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            for (String commandName : new String[] {"mt", "mtiers", "multitiers"}) {
                dispatcher.register(ClientCommandManager.literal(commandName)
                        // The bare command switches TierTagger (tiers next to names) off, or back on.
                        .executes(context -> {
                            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
                            client.execute(() -> {
                                MultiTiersConfig config = MultiTiersConfig.get();
                                config.tierTaggerEnabled = !config.tierTaggerEnabled;
                                config.save();
                                if (client.player != null) com.multitiers.client.compat.Compat.message(client.player,
                                        net.minecraft.network.chat.Component.translatable(config.tierTaggerEnabled
                                                ? "multitiers.ui.chat.tiertagger_on" : "multitiers.ui.chat.tiertagger_off"), true);
                            });
                            return 1;
                        })
                        .then(ClientCommandManager.literal("-config")
                                .executes(context -> {
                                    net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
                                    client.execute(() -> client.setScreen(new MultiTiersMenuScreen(client.screen)));
                                    return 1;
                                }))
                        .then(ClientCommandManager.argument("nickname", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
                                    if (client.getConnection() == null) return builder.buildFuture();
                                    // Vanilla's filter: only names matching what is typed (case-insensitive), so Tab completes them.
                                    return net.minecraft.commands.SharedSuggestionProvider.suggest(
                                            client.getConnection().getOnlinePlayers().stream()
                                                    .map(entry -> com.multitiers.client.compat.Compat.profileName(entry.getProfile()))
                                                    .filter(name -> name != null && AshfallApi.isValidNickname(name))
                                                    .sorted(String.CASE_INSENSITIVE_ORDER),
                                            builder);
                                })
                                .executes(context -> {
                                    String nickname = StringArgumentType.getString(context, "nickname");
                                    if (!AshfallApi.isValidNickname(nickname)) {
                                        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
                                        client.execute(() -> { if (client.player != null) com.multitiers.client.compat.Compat.message(client.player, net.minecraft.network.chat.Component.translatable("multitiers.ui.chat.invalid"), false); });
                                        return 0;
                                    }
                                    MinecraftClientHolder.open(nickname);
                                    return 1;
                                })));
            }
        });

        // Joining a server re-checks every shown player's tiers once instead of trusting old cache.
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register(
                (handler, sender, client) -> PlayerProfileCache.onJoin());
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> PlayerProfileCache.onDisconnect());


        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openSearchKey.consumeClick()) {
                if (client.screen == null) {
                    client.setScreen(new PlayerSearchScreen());
                }
            }

            if (client.player == null || client.level == null) return;

            // Warm the profile cache once a second: players tracked in the loaded world within
            // render distance first, then the tab list and names seen in chat or labels.
            // prefetch skips fresh, in-flight and recently failed players, so no request repeats.
            if (++nearbyScanTicks >= 20) {
                nearbyScanTicks = 0;
                double range = client.options.renderDistance().get() * 16.0;
                double rangeSquared = range * range;
                for (net.minecraft.client.player.AbstractClientPlayer other : client.level.players()) {
                    if (other == client.player || client.player.distanceToSqr(other) > rangeSquared) continue;
                    PlayerProfileCache.prefetch(com.multitiers.client.compat.Compat.accountName(other));
                }
                if (client.getConnection() != null) {
                    for (net.minecraft.client.multiplayer.PlayerInfo entry : client.getConnection().getOnlinePlayers()) {
                        if (entry.getProfile() != null) PlayerProfileCache.prefetch(com.multitiers.client.compat.Compat.profileName(entry.getProfile()));
                    }
                }
                PlayerProfileCache.prefetchSeen();
                // Also warm the local profile so the mode selectors can discover the API's mode names.
                PlayerProfileCache.prefetch(client.player.getName().getString());
            }

            while (openNearestPlayerKey.consumeClick()) {
                net.minecraft.client.player.AbstractClientPlayer nearest = null;
                double nearestDistance = Double.MAX_VALUE;
                double range = client.options.renderDistance().get() * 16.0;
                double rangeSquared = range * range;
                for (net.minecraft.client.player.AbstractClientPlayer other : client.level.players()) {
                    if (other == client.player) continue;
                    double distance = client.player.distanceToSqr(other);
                    if (distance <= rangeSquared && distance < nearestDistance) {
                        nearest = other;
                        nearestDistance = distance;
                    }
                }
                if (nearest != null) {
                    String nearestName = com.multitiers.client.compat.Compat.accountName(nearest);
                    if (!AshfallApi.isValidNickname(nearestName)) {
                        com.multitiers.client.compat.Compat.message(client.player, net.minecraft.network.chat.Component.translatable("multitiers.ui.chat.invalid"), true);
                    } else {
                        PlayerSearchScreen.openFromCommand(client, nearestName);
                    }
                } else {
                    com.multitiers.client.compat.Compat.message(client.player, net.minecraft.network.chat.Component.translatable("multitiers.ui.chat.no_players"), true);
                }
            }
        });
        MultiTiers.LOGGER.info("MultiTiers client initialized");
    }

    private static final class MinecraftClientHolder {
        private static void open(String nickname) {
            net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
            client.execute(() -> PlayerSearchScreen.openFromCommand(client, nickname));
        }
    }
}
