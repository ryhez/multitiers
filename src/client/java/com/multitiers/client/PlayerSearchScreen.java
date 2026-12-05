package com.multitiers.client;

import com.mojang.authlib.GameProfile;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import com.mojang.serialization.JsonOps;
import com.multitiers.client.UiTheme.Kind;
import com.multitiers.client.nametag.ModeIcons;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
//? if >=1.21.9
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.player.RemotePlayer;
//? if >=1.21.6 {
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
//?}
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.component.ResolvableProfile;
import net.fabricmc.loader.api.FabricLoader;

import java.util.*;

import static com.multitiers.client.UiTheme.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonArray;

public class PlayerSearchScreen extends Screen {
    private final Screen parent;
    private EditBox nameField;
    private boolean loading = false;
    private String error = "";
    private int searchGeneration = 0;
    private AshfallApi.PlayerData player;
    private int scroll = 0;
    private final Set<String> collapsedTierlists = new HashSet<>();
    private PreviewPlayer previewPlayer;
    private float previewRotation = 45.0F;
    private volatile String skinLoadStatus = "Loading Minecraft profile skin...";
    // NameMC logo rendered as a custom bitmap-font glyph, following PvPTiers/Tiers.
    private static final Component NAMEMC_ICON_TEXT = Component.literal("\uF00A")
            .withStyle(style -> com.multitiers.client.compat.Compat.withFont(style, "namemc"));
    private static final long SKIN_CACHE_TTL_MILLIS = Duration.ofHours(24).toMillis();
    private record CachedSkinProfile(long savedAt, String responseJson) {}
    private static final Map<String, CachedSkinProfile> SKIN_PROFILE_CACHE = new ConcurrentHashMap<>();
    private static volatile boolean skinCacheLoaded = false;
    private static final AtomicLong SKIN_CACHE_GENERATION = new AtomicLong();
    private static final HttpClient SKIN_HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private record ModeStyle(int color, String glyph) {}

    private static final Map<String, ModeStyle> MODE_STYLES = Map.ofEntries(
            Map.entry("VANILLA", new ModeStyle(0xFFF953F9, "✦")),
            Map.entry("OGV", new ModeStyle(0xFFFFCC5D, "★")),
            Map.entry("UHC", new ModeStyle(0xFFF45151, "❤")),
            Map.entry("DPOT", new ModeStyle(0xFFF90000, "⚗")),
            Map.entry("NPOT", new ModeStyle(0xFF7B483E, "☠")),
            Map.entry("NETHERITEPOT", new ModeStyle(0xFF7B483E, "☠")),
            Map.entry("LATEGAME", new ModeStyle(0xFFFFFFFF, "🛡")),
            Map.entry("SMP", new ModeStyle(0xFFE6C743, "⛨")),
            Map.entry("SWORD", new ModeStyle(0xFFA0F7EA, "🗡")),
            Map.entry("AXE", new ModeStyle(0xFF53F953, "🪓")),
            Map.entry("MACE", new ModeStyle(0xFFA6A6A6, "🔨")),
            Map.entry("SPEARMACE", new ModeStyle(0xFF474242, "🔱")),
            Map.entry("OP", new ModeStyle(0xFF379556, "☄")),
            Map.entry("DIAOP", new ModeStyle(0xFF3CE3E9, "☄")),
            Map.entry("CART", new ModeStyle(0xFFDB831C, "☀")),
            Map.entry("DIACRYSTAL", new ModeStyle(0xFFA0F7EA, "✦")),
            Map.entry("DEBUFF", new ModeStyle(0xFFD1BB2F, "🧪")),
            Map.entry("ELYTRA", new ModeStyle(0xFF556A70, "⚡")),
            Map.entry("SPEED", new ModeStyle(0xFF6DC4CD, "⚗")),
            Map.entry("CREEPER", new ModeStyle(0xFF89DF89, "🔥")),
            Map.entry("MANHUNT", new ModeStyle(0xFF7F7F7F, "⌚")),
            Map.entry("DSMP", new ModeStyle(0xFFCDE4E5, "※")),
            Map.entry("DIAMONDSMP", new ModeStyle(0xFFCDE4E5, "※")),
            Map.entry("BOW", new ModeStyle(0xFF92715D, "🏹")),
            Map.entry("BED", new ModeStyle(0xFFBE3737, "🌊")),
            Map.entry("TRIDENT", new ModeStyle(0xFF5A9D93, "🔱")),
            Map.entry("SPLEEF", new ModeStyle(0xFF515151, "⛏")),
            Map.entry("PUFFERFISH", new ModeStyle(0xFFD79C00, "🎣")),
            Map.entry("ELYTRASPEAR", new ModeStyle(0xFF62482A, "🔱"))
    );

    private static final Map<String, Integer> TIER_COLORS = Map.ofEntries(
            Map.entry("LT5", 0xFF655B79), Map.entry("MT5", 0xFF7A6E90), Map.entry("HT5", 0xFF8F82A8),
            Map.entry("LT4", 0xFF655B79), Map.entry("MT4", 0xFF7A6E90), Map.entry("HT4", 0xFF8F82A8),
            Map.entry("LT3", 0xFFC67B43), Map.entry("MT3", 0xFFDF8D4E), Map.entry("HT3", 0xFFF89F5A),
            Map.entry("LT2", 0xFFA0A7B2), Map.entry("MT2", 0xFFB2BDCC), Map.entry("HT2", 0xFFC4D3E7),
            Map.entry("LT1", 0xFFD5B355), Map.entry("MT1", 0xFFDEB648), Map.entry("HT1", 0xFFE8BA3A),
            // Retired tiers: black (as on nametags) is unreadable on the dark panel, so use muted grey.
            Map.entry("RLT2", 0xFF8C929B), Map.entry("RMT2", 0xFF8C929B), Map.entry("RHT2", 0xFF8C929B),
            Map.entry("RLT1", 0xFF8C929B), Map.entry("RMT1", 0xFF8C929B), Map.entry("RHT1", 0xFF8C929B)
    );

    /** Tier colors from the settings; retired tiers stay grey so they read on the dark panel. */
    private static int profileTierColor(String tier) {
        String key = tier == null ? "" : tier.trim().toUpperCase(Locale.ROOT);
        if (TIER_COLORS.containsKey(key) && key.startsWith("R")) return TIER_COLORS.get(key);
        return TierColors.get(key, 0xFFB8C2D1);
    }

    /** Ashfall Points per tier, as on ashfall.pw plus MT1/MT2 (mid = average of high and low); retired is 6. */
    static double tierPoints(String raw) {
        if (raw == null) return 0;
        String tier = raw.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "").replaceAll("\\+$", "");
        if (tier.matches("R(HT|MT|LT)[1-5]")) return 6;
        return switch (tier) {
            case "HT1" -> 60; case "MT1" -> 52.5; case "LT1" -> 45;
            case "HT2" -> 30; case "MT2" -> 25; case "LT2" -> 20;
            case "HT3" -> 10; case "MT3" -> 8; case "LT3" -> 6;
            case "HT4" -> 4; case "MT4" -> 3.5; case "LT4" -> 3;
            case "HT5" -> 2; case "MT5" -> 1.5; case "LT5" -> 1;
            default -> 0;
        };
    }

    /** Mode aliases merged by ashfall.pw before scoring, so one mode counts once. */
    private static final Map<String, String> MODE_ALIASES = Map.ofEntries(
            Map.entry("crystal", "vanilla"), Map.entry("cpvp", "vanilla"), Map.entry("ogvanilla", "vanilla"),
            Map.entry("diamondpot", "dpot"), Map.entry("pot", "dpot"), Map.entry("diamondop", "diaop"),
            Map.entry("diamondsmp", "dsmp"), Map.entry("diasmp", "dsmp"), Map.entry("nethop", "npot"),
            Map.entry("netherite", "npot"), Map.entry("netheritepot", "npot"), Map.entry("netherpot", "npot"),
            Map.entry("minecart", "cart"), Map.entry("modernsmp", "modern"));

    /**
     * Ashfall Points: for every mode, the points of its best current tier across all tierlists,
     * summed over modes. A mode ranked on several tierlists counts once, like on ashfall.pw.
     */
    private double totalPoints() {
        if (player == null || player.tierlists() == null) return 0;
        Map<String, Double> best = new java.util.HashMap<>();
        for (AshfallApi.TierlistData data : player.tierlists().values()) {
            if (data == null || data.tiers() == null) continue;
            for (Map.Entry<String, String> mode : data.tiers().entrySet()) {
                String key = mode.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
                key = MODE_ALIASES.getOrDefault(key, key);
                best.merge(key, tierPoints(mode.getValue()), Math::max);
            }
        }
        double total = 0;
        for (double points : best.values()) total += points;
        return total;
    }

    /** "52.5 очка", "1 очко", "60 points": plural form picked like the game language expects. */
    private static String pointsLabel(double points) {
        boolean whole = points == Math.rint(points);
        String number = whole ? String.valueOf((long) points) : String.valueOf(points);
        String form;
        if (!whole) form = "few";
        else if (!"slavic".equals(t("points.rule"))) form = Math.abs(points) == 1 ? "one" : "many";
        else {
            long n = Math.abs((long) points);
            if (n % 10 == 1 && n % 100 != 11) form = "one";
            else if (n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14)) form = "few";
            else form = "many";
        }
        return t("points." + form, number);
    }

    private record DisplayRow(boolean header, String tierlist, String mode, String tier) {
        static DisplayRow header(String name) { return new DisplayRow(true, name, "", ""); }
        static DisplayRow tier(String list, String mode, String tier) { return new DisplayRow(false, list, mode, tier); }
    }
    private record GridEntry(boolean header, String tierlist, String mode, String tier, String peak,
                             int x, int y, int width, int height) {}
    private record BestTierEntry(String tierlist, String mode, String tier, int rank) {}

    // Ashfall tier ordering, from weakest to strongest. Higher index means a better tier.
    private static final List<String> TIER_PRIORITY = List.of(
            "LT6", "MT6", "HT6",
            "LT5", "MT5", "HT5",
            "LT4", "MT4", "HT4",
            "LT3", "MT3", "HT3",
            "RLT2", "LT2", "RMT2", "MT2", "RHT2", "HT2",
            "RLT1", "LT1", "RMT1", "MT1", "RHT1", "HT1"
    );
    private static final Map<String, Integer> TIER_RANKS = createTierRanks();

    private static Map<String, Integer> createTierRanks() {
        Map<String, Integer> ranks = new HashMap<>();
        for (int i = 0; i < TIER_PRIORITY.size(); i++) ranks.put(TIER_PRIORITY.get(i), i);
        return Collections.unmodifiableMap(ranks);
    }

    /**
     * Selects the strongest tier for each distinct game mode across all tierlists,
     * then shows the three strongest distinct modes. Tierlist order is irrelevant.
     * With the peak setting the all-time best counts: peak tiers and retired tiers, shown without
     * the R (RLT2 shows as LT2). Without it only current tiers count; retired ones only when
     * the "retired in profile" setting is on, and then as retired.
     */
    private List<BestTierEntry> getBestModeTiers() {
        if (player == null || player.tierlists() == null) return List.of();

        Map<String, BestTierEntry> bestByMode = new HashMap<>();
        for (Map.Entry<String, AshfallApi.TierlistData> tierlistEntry : player.tierlists().entrySet()) {
            AshfallApi.TierlistData tierlist = tierlistEntry.getValue();
            if (tierlist == null || tierlist.tiers() == null) continue;
            MultiTiersConfig config = MultiTiersConfig.get();
            List<Map.Entry<String, String>> candidates = new ArrayList<>(tierlist.tiers().entrySet());
            if (config.showPeakTierInNametag && tierlist.peakTiers() != null) candidates.addAll(tierlist.peakTiers().entrySet());
            for (Map.Entry<String, String> entry : candidates) {
                String mode = normalizeMode(entry.getKey());
                String tier = entry.getValue() == null ? "" : entry.getValue().trim().toUpperCase(Locale.ROOT);
                boolean retired = tier.length() > 1 && tier.startsWith("R");
                if (retired && config.showPeakTierInNametag) tier = tier.substring(1);
                else if (retired && !config.showRetiredInProfile) continue;
                Integer rank = TIER_RANKS.get(tier);
                if (mode.isBlank() || rank == null) continue;

                String modeKey = mode.toUpperCase(Locale.ROOT);
                BestTierEntry previous = bestByMode.get(modeKey);
                if (previous == null || rank > previous.rank()) {
                    bestByMode.put(modeKey, new BestTierEntry(tierlistEntry.getKey(), mode, tier, rank));
                }
            }
        }

        return bestByMode.values().stream()
                .sorted(Comparator.comparingInt(BestTierEntry::rank).reversed()
                        .thenComparing(entry -> entry.mode().toUpperCase(Locale.ROOT)))
                .limit(3)
                .toList();
    }
    private final List<DisplayRow> rows = new ArrayList<>();

    private static class PreviewPlayer extends RemotePlayer {
        private final Supplier<PlayerSkin> fallbackSkin;
        private volatile PlayerSkin profileSkin;

        PreviewPlayer(Minecraft client, GameProfile profile) {
            super(client.level, profile);
            // 26.3 renders held items by entity id and throws for an entity never added to a world;
            // a fixed negative id cannot collide with ids the server hands out.
            setId(Integer.MIN_VALUE / 2);
            this.fallbackSkin = com.multitiers.client.compat.Compat.skinLookup(client, profile);
        }

        void setProfileSkin(PlayerSkin skin) {
            this.profileSkin = skin;
        }

        @Override public PlayerSkin getSkin() {
            PlayerSkin loaded = profileSkin;
            return loaded != null ? loaded : fallbackSkin.get();
        }

        // Preview entities do not receive the normal client player model-part
        // settings from a server. Enable all skin overlay layers explicitly so
        // the hat, jacket, sleeves and trouser overlays are rendered in the menu.
        @Override public boolean isModelPartShown(PlayerModelPart modelPart) {
            return modelPart != PlayerModelPart.CAPE;
        }
    }

    public PlayerSearchScreen() { this(null); }
    public PlayerSearchScreen(Screen parent) {
        super(Component.literal("MultiTiers"));
        this.parent = parent;
    }

    @Override protected void init() {
        if (player == null) {
            int fieldWidth = Math.min(260, this.width - 80);
            int x = (this.width - fieldWidth) / 2;
            String previous = nameField == null ? "" : nameField.getValue();
            // The field draws no vanilla box; a glass box is drawn behind it in render().
            nameField = new EditBox(font, x + 6, this.height / 2 - 16, fieldWidth - 12, 12,
                    Component.literal("Minecraft username"));
            nameField.setBordered(false);
            nameField.setMaxLength(16);
            nameField.setValue(previous);
            nameField.setHint(Component.literal(t("search.placeholder")));
            addRenderableWidget(nameField);
            setInitialFocus(nameField);
        }
    }

    private int searchButtonX() { return (this.width - Math.min(260, this.width - 80)) / 2; }
    private int searchButtonY() { return this.height / 2 + 4; }
    private int searchButtonW() { return Math.min(260, this.width - 80); }

    //? if >=1.21.9 {
    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent input) {
        int key = input.key();
    //?} else
    //@Override public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (player == null && nameField != null && nameField.isFocused()
                && (key == com.mojang.blaze3d.platform.InputConstants.KEY_RETURN || key == com.mojang.blaze3d.platform.InputConstants.KEY_NUMPADENTER)) {
            search();
            return true;
        }
        //? if >=1.21.9 {
        return super.keyPressed(input);
        //?} else
        //return super.keyPressed(key, scanCode, modifiers);
    }

    private void openNameMcProfile() {
        if (player == null || player.username() == null || player.username().isBlank()) return;
        com.multitiers.client.compat.Compat.openUri("https://namemc.com/profile/" + player.username());
    }

    private void resetToSearch() {
        searchGeneration++;
        player = null; previewPlayer = null; rows.clear(); collapsedTierlists.clear(); scroll = 0; error = ""; loading = false;
        rebuildWidgets();
    }

    private void search() {
        if (loading || nameField == null) return;
        String nickname = nameField.getValue().trim();
        if (nickname.isEmpty()) { error = t("error.empty"); return; }
        if (!AshfallApi.isValidNickname(nickname)) { error = t("error.invalid"); return; }
        loading = true;
        error = "";
        int generation = ++searchGeneration;
        PlayerProfileCache.getOrFetchProgressively(nickname, partial ->
                Minecraft.getInstance().execute(() -> {
                    if (generation == searchGeneration) showPlayer(partial);
                })).whenComplete((result, throwable) -> Minecraft.getInstance().execute(() -> {
            if (generation != searchGeneration) return;
            loading = false;
            if (throwable != null) {
                Throwable cause = throwable.getCause() == null ? throwable : throwable.getCause();
                if (player == null) {
                    error = cause.getMessage() == null
                            ? t("error.reach") : cause.getMessage();
                } else {
                    error = t("error.partial");
                }
            } else {
                showPlayer(result);
            }
        }));
    }

    void setProgressiveLoading(boolean value) { this.loading = value; }

    void showPlayer(AshfallApi.PlayerData result) {
        boolean firstDisplay = this.player == null;
        this.player = result;
        rows.clear();
        // Progressive updates arrive several times per search: keep the user's scroll and collapsed cards.
        if (firstDisplay) {
            this.previewRotation = 45.0F;
            collapsedTierlists.clear();
            scroll = 0;
        }
        for (Map.Entry<String, AshfallApi.TierlistData> tierlist : player.tierlists().entrySet()) {
            if (!tierlist.getValue().tiers().isEmpty()) {
                rows.add(DisplayRow.header(tierlist.getKey()));
                if (!collapsedTierlists.contains(tierlist.getKey())) {
                    for (Map.Entry<String, String> mode : tierlist.getValue().tiers().entrySet()) {
                        rows.add(DisplayRow.tier(tierlist.getKey(), normalizeMode(mode.getKey()), mode.getValue()));
                    }
                }
            }
        }
        if (firstDisplay) {
            createPreviewPlayer();
            rebuildWidgets();
        }
    }

    static void openFromCommand(Minecraft client, String nickname) {
        client.setScreen(new ConnectingToAshfallScreen(nickname));
    }

    private static String normalizeMode(String raw) {
        String key = raw.toUpperCase(Locale.ROOT).replace("_", "").replace("-", "").replace(" ", "");
        if (key.equals("NETHERITEPOT")) return "NPOT";
        if (key.equals("DIAMONDSMP")) return "DSMP";
        return raw;
    }

    private void createPreviewPlayer() {
        previewPlayer = null;
        if (minecraft == null || minecraft.level == null || player == null) return;
        try {
            String nickname = player.username();
            String ashfallUuid = player.uuid();
            UUID initialUuid = parseUuid(ashfallUuid);
            if (initialUuid == null) {
                // Temporary identity only; the real UUID is resolved by current
                // Minecraft username before the skin lookup completes.
                initialUuid = UUID.nameUUIDFromBytes(("OfflinePlayer:" + nickname).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            PreviewPlayer created = new PreviewPlayer(minecraft, new GameProfile(initialUuid, nickname));
            previewPlayer = created;
            skinLoadStatus = "Resolving Minecraft account...";

            CompletableFuture.supplyAsync(() -> resolveMinecraftProfile(nickname, ashfallUuid))
                    .thenCompose(profile -> com.multitiers.client.compat.Compat.loadSkin(minecraft, profile)
                            .thenApply(result -> new AbstractMap.SimpleImmutableEntry<>(profile, result)))
                    .whenComplete((resolved, failure) -> minecraft.execute(() -> {
                        if (failure != null) {
                            Throwable cause = failure.getCause() == null ? failure : failure.getCause();
                            skinLoadStatus = cause.getMessage() == null ? "Could not load Minecraft skin" : cause.getMessage();
                            return;
                        }
                        Optional<PlayerSkin> skin = resolved.getValue();
                        if (skin.isPresent()) {
                            created.setProfileSkin(skin.get());
                            skinLoadStatus = "Skin loaded: " + nickname;
                        } else {
                            skinLoadStatus = "No skin found for this Minecraft account";
                        }
                    }));
        } catch (Exception exception) {
            skinLoadStatus = "Skin preview unavailable";
        }
    }

    private static UUID parseUuid(String value) {
        if (value == null) return null;
        String raw = value.replace("-", "").trim();
        if (!raw.matches("(?i)[0-9a-f]{32}")) return null;
        String formatted = raw.replaceFirst(
                "(?i)^([0-9a-f]{8})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{4})([0-9a-f]{12})$",
                "$1-$2-$3-$4-$5");
        return UUID.fromString(formatted);
    }

    private static GameProfile resolveMinecraftProfile(String nickname, String ashfallUuid) {
        long cacheGeneration = SKIN_CACHE_GENERATION.get();
        try {
            String cacheKey = nickname.toLowerCase(Locale.ROOT);
            CachedSkinProfile cached = getCachedSkinProfile(cacheKey);
            if (cached != null && System.currentTimeMillis() - cached.savedAt() < SKIN_CACHE_TTL_MILLIS) {
                try {
                    return buildGameProfileFromResponse(cached.responseJson());
                } catch (Exception ignored) {
                    SKIN_PROFILE_CACHE.remove(cacheKey);
                }
            }

            UUID uuid = null;
            String canonicalName = nickname;
            Exception usernameLookupFailure = null;

            // Resolve the canonical Java account first. If Mojang's username
            // endpoint is temporarily unavailable, Ashfall's UUID is a useful fallback.
            try {
                HttpRequest nameRequest = HttpRequest.newBuilder()
                        .uri(URI.create("https://api.mojang.com/users/profiles/minecraft/" + nickname))
                        .timeout(Duration.ofSeconds(25)).GET().build();
                HttpResponse<String> nameResponse = SKIN_HTTP.send(nameRequest, HttpResponse.BodyHandlers.ofString());
                if (nameResponse.statusCode() == 200) {
                    JsonObject nameJson = JsonParser.parseString(nameResponse.body()).getAsJsonObject();
                    uuid = parseUuid(nameJson.has("id") ? nameJson.get("id").getAsString() : null);
                    canonicalName = nameJson.has("name") ? nameJson.get("name").getAsString() : nickname;
                } else {
                    usernameLookupFailure = new IllegalStateException("Mojang username lookup returned HTTP " + nameResponse.statusCode());
                }
            } catch (Exception exception) {
                usernameLookupFailure = exception;
            }

            if (uuid == null) {
                uuid = parseUuid(ashfallUuid);
                if (uuid == null) {
                    throw new IllegalStateException("Could not resolve Minecraft UUID for " + nickname,
                            usernameLookupFailure);
                }
                canonicalName = nickname;
            }

            String compactUuid = uuid.toString().replace("-", "");
            HttpRequest profileRequest = HttpRequest.newBuilder()
                    .uri(URI.create("https://sessionserver.mojang.com/session/minecraft/profile/" + compactUuid + "?unsigned=false"))
                    .timeout(Duration.ofSeconds(25)).GET().build();
            HttpResponse<String> profileResponse = SKIN_HTTP.send(profileRequest, HttpResponse.BodyHandlers.ofString());
            if (profileResponse.statusCode() != 200) {
                throw new IllegalStateException("Minecraft texture profile unavailable (HTTP " + profileResponse.statusCode() + ")");
            }

            GameProfile result = buildGameProfileFromResponse(profileResponse.body());
            saveCachedSkinProfile(cacheKey, canonicalName.toLowerCase(Locale.ROOT), profileResponse.body());
            return result;
        } catch (IllegalStateException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalStateException("Could not retrieve Minecraft skin profile: " + exception.getMessage(), exception);
        }
    }

    private static GameProfile buildGameProfileFromResponse(String responseJson) {
        JsonObject profileJson = JsonParser.parseString(responseJson).getAsJsonObject();
        UUID uuid = parseUuid(profileJson.has("id") ? profileJson.get("id").getAsString() : null);
        String canonicalName = profileJson.has("name") ? profileJson.get("name").getAsString() : null;
        if (uuid == null || canonicalName == null || canonicalName.isBlank()) {
            throw new IllegalStateException("Minecraft returned an invalid skin profile identity");
        }
        if (!profileJson.has("properties") || !profileJson.get("properties").isJsonArray()) {
            throw new IllegalStateException("Minecraft profile has no texture properties");
        }

        String textureValue = null;
        String textureSignature = null;
        for (var element : profileJson.getAsJsonArray("properties")) {
            if (!element.isJsonObject()) continue;
            JsonObject property = element.getAsJsonObject();
            if (property.has("name") && "textures".equals(property.get("name").getAsString())) {
                textureValue = property.has("value") ? property.get("value").getAsString() : null;
                textureSignature = property.has("signature") ? property.get("signature").getAsString() : null;
                break;
            }
        }
        if (textureValue == null || textureSignature == null) {
            throw new IllegalStateException("Minecraft profile has no signed textures property");
        }

        JsonObject textureData = JsonParser.parseString(
                new String(Base64.getDecoder().decode(textureValue), java.nio.charset.StandardCharsets.UTF_8)
        ).getAsJsonObject();
        if (!textureData.has("textures") || !textureData.getAsJsonObject("textures").has("SKIN")) {
            throw new IllegalStateException("This Minecraft account has no custom skin (default Alex/Steve)");
        }
        JsonObject skinData = textureData.getAsJsonObject("textures").getAsJsonObject("SKIN");
        if (!skinData.has("url") || skinData.get("url").getAsString().isBlank()) {
            throw new IllegalStateException("Minecraft skin URL is missing");
        }

        JsonArray textureProperties = new JsonArray();
        JsonObject textureProperty = new JsonObject();
        textureProperty.addProperty("name", "textures");
        textureProperty.addProperty("value", textureValue);
        textureProperty.addProperty("signature", textureSignature);
        textureProperties.add(textureProperty);

        JsonObject componentJson = new JsonObject();
        componentJson.addProperty("name", canonicalName);
        JsonArray uuidInts = new JsonArray();
        long most = uuid.getMostSignificantBits();
        long least = uuid.getLeastSignificantBits();
        uuidInts.add((int) (most >>> 32));
        uuidInts.add((int) most);
        uuidInts.add((int) (least >>> 32));
        uuidInts.add((int) least);
        componentJson.add("id", uuidInts);
        componentJson.add("properties", textureProperties);

        var componentResult = ResolvableProfile.CODEC.parse(JsonOps.INSTANCE, componentJson);
        ResolvableProfile component = componentResult.result().orElseThrow(() ->
                new IllegalStateException("Could not build Minecraft profile from texture property: "
                        + componentResult.error().map(error -> error.message()).orElse("unknown codec error")));
        //? if >=1.21.9 {
        return component.partialProfile();
        //?} else
        //return component.gameProfile();
    }

    private static synchronized CachedSkinProfile getCachedSkinProfile(String key) {
        loadSkinCacheIfNeeded();
        CachedSkinProfile cached = SKIN_PROFILE_CACHE.get(key);
        if (cached != null && System.currentTimeMillis() - cached.savedAt() >= SKIN_CACHE_TTL_MILLIS) {
            SKIN_PROFILE_CACHE.remove(key);
            writeSkinCache();
            return null;
        }
        return cached;
    }

    private static synchronized void saveCachedSkinProfile(String requestedName, String canonicalName, String responseJson) {
        loadSkinCacheIfNeeded();
        CachedSkinProfile cached = new CachedSkinProfile(System.currentTimeMillis(), responseJson);
        SKIN_PROFILE_CACHE.put(requestedName, cached);
        SKIN_PROFILE_CACHE.put(canonicalName, cached);
        writeSkinCache();
    }

    private static void loadSkinCacheIfNeeded() {
        if (skinCacheLoaded) return;
        skinCacheLoaded = true;
        Path cacheFile = getSkinCachePath();
        if (!Files.isRegularFile(cacheFile)) return;
        try {
            JsonObject root = JsonParser.parseString(Files.readString(cacheFile)).getAsJsonObject();
            for (Map.Entry<String, com.google.gson.JsonElement> entry : root.entrySet()) {
                if (!entry.getValue().isJsonObject()) continue;
                JsonObject value = entry.getValue().getAsJsonObject();
                if (value.has("savedAt") && value.has("profile")) {
                    SKIN_PROFILE_CACHE.put(entry.getKey(), new CachedSkinProfile(
                            value.get("savedAt").getAsLong(), value.get("profile").getAsString()));
                }
            }
        } catch (Exception ignored) {
            SKIN_PROFILE_CACHE.clear();
        }
    }

    private static void writeSkinCache() {
        JsonObject root = new JsonObject();
        for (Map.Entry<String, CachedSkinProfile> entry : SKIN_PROFILE_CACHE.entrySet()) {
            JsonObject value = new JsonObject();
            value.addProperty("savedAt", entry.getValue().savedAt());
            value.addProperty("profile", entry.getValue().responseJson());
            root.add(entry.getKey(), value);
        }
        Path cacheFile = getSkinCachePath();
        try {
            Files.createDirectories(cacheFile.getParent());
            Files.writeString(cacheFile, new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(root));
        } catch (IOException ignored) {
            // Skin caching is best-effort; a cache write failure must not prevent the preview.
        }
    }

    private static Path getSkinCachePath() {
        return FabricLoader.getInstance().getConfigDir().resolve("multitiers").resolve("skin-cache.json");
    }

    private static int tierlistOrder(String name) {
        String key = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return switch (key) {
            case "mctier", "mctiers" -> 0;
            case "pvptier", "pvptiers" -> 1;
            case "pvphq" -> 2;
            case "mcpvp" -> 3;
            case "subtier", "subtiers" -> 4;
            case "novatier", "novatiers" -> 5;
            case "cistier", "cistiers" -> 6;
            case "atier", "atiers" -> 7;
            case "mytier", "mytiers" -> 8;
            default -> 100;
        };
    }

    private static String displayTierlistName(String name) {
        return switch (tierlistOrder(name)) {
            case 0 -> "MCTiers";
            case 1 -> "PvPTiers";
            case 2 -> "PvPHQ";
            case 3 -> "MCPvP";
            case 4 -> "SubTiers";
            case 5 -> "NovaTiers";
            case 6 -> "CisTiers";
            case 7 -> "ATiers";
            case 8 -> "MyTiers";
            default -> name;
        };
    }

    /** Keeps long status-like tier labels readable inside the compact tier cards. */
    private static String compactTierLabel(String rawTier) {
        if (rawTier == null) return "";
        String tier = rawTier.trim().toUpperCase(Locale.ROOT);
        return switch (tier) {
            case "RECALIBRATING" -> "RECAL";
            case "UNRANKED" -> "UNR";
            case "UNTESTED" -> "UNTEST";
            case "PROVISIONAL" -> "PROV";
            case "PENDING" -> "PEND";
            case "INACTIVE" -> "INACT";
            case "RETIRED" -> "RET";
            case "NOT RANKED", "NOT_RANKED" -> "N/R";
            default -> tier.length() > 7 ? tier.substring(0, 6) + "…" : tier;
        };
    }

    private record ModeDisplay(String mode, String tier, String peak) {}

    /**
     * A peak is shown only above the current tier. PvPHQ's API caps peak_tiers (HT3 peak next to a
     * current LT2), so a peak at or below the current tier is an API error, not a real peak.
     */
    private static boolean peakAbove(String peak, String tier) {
        int peakRank = com.multitiers.client.nametag.TierNametagDecorator.tierRank(peak);
        int tierRank = com.multitiers.client.nametag.TierNametagDecorator.tierRank(tier);
        return peakRank < 0 || tierRank < 0 || peakRank > tierRank;
    }

    private static List<ModeDisplay> visibleModes(String tierlist, AshfallApi.TierlistData data) {
        boolean subTiers = tierlistOrder(tierlist) == 4;
        List<ModeDisplay> visible = new ArrayList<>();
        for (Map.Entry<String, String> mode : data.tiers().entrySet()) {
            String modeName = mode.getKey();
            String tier = mode.getValue();
            if (modeName.equalsIgnoreCase("UNRANKED") || tier == null
                    || tier.trim().equalsIgnoreCase("UNRANKED")) continue;
            if (subTiers && modeName.equalsIgnoreCase("Vanilla")) modeName = "OGV";
            String peak = data.peakTiers().get(mode.getKey());
            if (peak == null) {
                for (Map.Entry<String, String> peakEntry : data.peakTiers().entrySet()) {
                    if (peakEntry.getKey().equalsIgnoreCase(mode.getKey())) {
                        peak = peakEntry.getValue();
                        break;
                    }
                }
            }
            if (peak != null && peak.trim().equalsIgnoreCase(tier.trim())) peak = null;
            if (peak != null && !peakAbove(peak, tier)) peak = null;
            visible.add(new ModeDisplay(modeName, tier, peak));
        }
        return visible;
    }

    private List<GridEntry> buildGridLayout(int tableLeft, int tableRight) {
        List<GridEntry> entries = new ArrayList<>();
        if (player == null) return entries;

        int availableWidth = Math.max(1, tableRight - tableLeft);
        int columns = 3;
        int gapX = 7;
        int gapY = 8;
        int cardWidth = (availableWidth - gapX * (columns - 1)) / columns;
        int[] columnBottoms = new int[columns];
        List<Map.Entry<String, AshfallApi.TierlistData>> tierlists = player.tierlists().entrySet().stream()
                .filter(entry -> !visibleModes(entry.getKey(), entry.getValue()).isEmpty())
                .sorted(Comparator.comparingInt(entry -> tierlistOrder(entry.getKey())))
                .toList();

        for (Map.Entry<String, AshfallApi.TierlistData> tierlist : tierlists) {
            int col = 0;
            for (int candidate = 1; candidate < columns; candidate++) {
                if (columnBottoms[candidate] < columnBottoms[col]) col = candidate;
            }

            int cardX = tableLeft + col * (cardWidth + gapX);
            int cardY = columnBottoms[col];
            List<ModeDisplay> modes = visibleModes(tierlist.getKey(), tierlist.getValue());
            int modeRows = collapsedTierlists.contains(tierlist.getKey()) ? 0
                    : (int) Math.ceil(modes.size() / 3.0);
            int cardHeight = 25 + modeRows * 43 + 5;
            entries.add(new GridEntry(true, tierlist.getKey(), "", "", "", cardX, cardY, cardWidth, cardHeight));

            if (!collapsedTierlists.contains(tierlist.getKey())) {
                int modeIndex = 0;
                int modeCellWidth = Math.max(1, (cardWidth - 8) / 3);
                for (ModeDisplay mode : modes) {
                    int modeCol = modeIndex % 3;
                    int modeRow = modeIndex / 3;
                    int modeX = cardX + 4 + modeCol * modeCellWidth;
                    int modeY = cardY + 27 + modeRow * 43;
                    entries.add(new GridEntry(false, tierlist.getKey(), mode.mode(), mode.tier(), mode.peak(),
                            modeX, modeY, modeCellWidth, 41));
                    modeIndex++;
                }
            }
            columnBottoms[col] = cardY + cardHeight + gapY;
        }
        return entries;
    }

    private int gridContentHeight(int tableLeft, int tableRight) {
        List<GridEntry> entries = buildGridLayout(tableLeft, tableRight);
        int bottom = 0;
        for (GridEntry entry : entries) bottom = Math.max(bottom, entry.y() + entry.height());
        return bottom;
    }

    private static String modeTooltipName(String mode) {
        String key = mode.toUpperCase(Locale.ROOT).replace("_", " ").replace("-", " ");
        return switch (key) {
            case "OGV" -> "OGV";
            case "NPOT", "NETHERITEPOT" -> "Netherite Pot";
            case "DPOT" -> "Diamond Pot";
            case "DSMP", "DIAMONDSMP" -> "Diamond SMP";
            case "SPEARMACE" -> "Spear Mace";
            case "DIACRYSTAL" -> "Diamond Crystal";
            case "LATEGAME" -> "Late Game";
            case "ELYTRASPEAR" -> "Elytra Spear";
            default -> {
                StringBuilder title = new StringBuilder();
                for (String part : key.split("\\s+")) {
                    if (part.isEmpty()) continue;
                    if (!title.isEmpty()) title.append(' ');
                    title.append(part.charAt(0)).append(part.substring(1).toLowerCase(Locale.ROOT));
                }
                yield title.toString();
            }
        };
    }

    /** Draws a mode icon centered on (centerX, centerY) in the style chosen in the settings. */
    private void drawModeIcon(GuiGraphics context, String tierlist, String mode, float centerX, float centerY) {
        Component sprite = ModeIcons.sprite(tierlist, mode);
        com.multitiers.client.compat.Compat.push(context);
        if (sprite != null) {
            // Icons are hard to read at text size: every style is drawn larger, around the same center.
            boolean minimal = ModeIcons.STYLE_CLASSIC.equals(com.multitiers.client.MultiTiersConfig.get().modeIconStyle);
            com.multitiers.client.compat.Compat.translate(context, centerX, centerY - 3.66F);
            // Minimalist icons are solid blocks with a shadow: at full size they touch the tier text
            com.multitiers.client.compat.Compat.scale(context, minimal ? 1.4F : 1.7F);
            // width() counts the 1 px gap after a glyph: centre on the picture itself
            com.multitiers.client.compat.Compat.translate(context, -(font.width(sprite) - 1) / 2.0F, 0);
            // Only Minimalist icons get Minecraft's text shadow here: tierlist icons stay flat (a shadow
            // darkens their edges) and Classic icons already have their own 3D side.
            context.drawString(font, sprite, 0, -4, 0xFFFFFFFF, minimal);
            com.multitiers.client.compat.Compat.pop(context);
            return;
        }
        com.multitiers.client.compat.Compat.translate(context, centerX, centerY);
        com.multitiers.client.compat.Compat.scale(context, 1.22F);
        if (sprite != null) {
            // Only Minimalist icons get Minecraft's text shadow here: tierlist icons stay flat (a shadow
            // darkens their edges) and Classic icons already have their own 3D side.
            boolean shadow = ModeIcons.STYLE_CLASSIC.equals(com.multitiers.client.MultiTiersConfig.get().modeIconStyle);
            context.drawString(font, sprite, -font.width(sprite) / 2, -7, 0xFFFFFFFF, shadow);
        } else {
            ModeStyle style = MODE_STYLES.getOrDefault(normalizeMode(mode).toUpperCase(Locale.ROOT),
                    new ModeStyle(0xFFB8C2D1, "✦"));
            context.drawString(font, Component.literal(style.glyph()),
                    -font.width(style.glyph()) / 2, -7, style.color());
        }
        com.multitiers.client.compat.Compat.pop(context);
    }

    @Override public void renderBackground(GuiGraphics context, int mouseX, int mouseY, float delta) {
        if (minecraft != null && minecraft.level == null) renderPanorama(context, delta);
        context.fill(0, 0, width, height, BACKDROP);
        if (player == null && nameField != null) {
            glass(context, searchButtonX(), height / 2 - 22, searchButtonW(), 20, RADIUS, RAISED,
                    nameField.isFocused() ? LINE_STRONG : LINE);
        }
    }

    @Override public void render(GuiGraphics context, int mouseX, int mouseY, float delta) {
        super.render(context, mouseX, mouseY, delta);
        int center = width / 2;
        if (player == null) {
            textCentered(context, font, t("lookup.title"), center, height / 2 - 56, TEXT);
            textCentered(context, font, t("search.desc"), center, height / 2 - 40, TEXT_2);
            int bx = searchButtonX(), by = searchButtonY(), bw = searchButtonW();
            button(context, font, bx, by, bw, 20, loading ? t("search.searching") : t("search.button"), Kind.SECONDARY,
                    !loading && inside(mouseX, mouseY, bx, by, bw, 20));
            if (!error.isEmpty()) {
                int y = by + 32;
                for (net.minecraft.util.FormattedCharSequence line : font.split(Component.literal(error), Math.max(80, width - 48))) {
                    context.drawCenteredString(font, line, center, y, DANGER);
                    y += 12;
                }
            }
            return;
        }

        int left = Math.max(12, width / 2 - 310);
        int right = Math.min(width - 12, width / 2 + 310);
        int panelTop = 10;
        int panelBottom = height - 42;
        int split = left + Math.min(210, (right - left) / 3);

        panel(context, left, panelTop, split - 8 - left, panelBottom - panelTop);
        panel(context, split, panelTop, right - split, panelBottom - panelTop);
        int previewPanelRight = split - 8;
        int previewPanelCenter = (left + previewPanelRight) / 2;
        textCentered(context, font, player.username(), previewPanelCenter, 24, TEXT);
        if (previewPlayer != null) {
            int previewCenterX = (left + split - 8) / 2;
            // Keep the model fixed-facing and give it a wider/taller drawing area so
            // the head and feet are not clipped by the preview bounds.
            int previewTop = 62;
            int previewBottom = panelBottom - 91;
            int previewHeight = Math.min(190, Math.max(120, previewBottom - previewTop));
            int previewY = previewTop + ((previewBottom - previewTop) - previewHeight) / 2 + 35;
            // Build the render state directly and apply our own Y-axis quaternion.
            // Unlike InventoryScreen's mouse-follow helper, this gives a real 360-degree
            // turn controlled only by dragging over the preview area.
            previewPlayer.setYRot(180.0F);
            previewPlayer.setYBodyRot(180.0F);
            previewPlayer.setYHeadRot(180.0F);
            //? if >=1.21.6 {
            //? if >=1.21.9 {
            EntityRenderState renderState = minecraft.getEntityRenderDispatcher()
                    .extractEntity(previewPlayer, delta);
            // The inventory preview is rendered in a GUI without world lighting.
            // Use full GUI light and the same vertical pivot as vanilla's inventory renderer.
            renderState.lightCoords = 15728880;
            //?} else {
            /*// 1.21.6-1.21.8 GUI entity rendering always uses full light.
            EntityRenderState renderState = minecraft.getEntityRenderDispatcher()
                    .getRenderer(previewPlayer).createRenderState(previewPlayer, delta);
            renderState.hitboxesRenderState = null;
            *///?}
            // No nametag above the preview skin: the name is already shown above the panel.
            renderState.nameTag = null;
            renderState.nameTagAttachment = null;
            if (renderState instanceof LivingEntityRenderState livingState) {
                // Keep the preview in Minecraft's normal standing pose: no walk
                // cycle, no leg movement and no attack animation.
                livingState.walkAnimationPos = 0.0F;
                livingState.walkAnimationSpeed = 0.0F;
                livingState.yRot = 0.0F;
                livingState.xRot = 0.0F;
            }
            Quaternionf modelRotation = new Quaternionf()
                    .rotationZ((float) Math.PI)
                    .rotateY((float) Math.toRadians(previewRotation));
            float verticalPivot = previewPlayer.getBbHeight() * 0.5F;
            context.submitEntityRenderState(renderState, 68.0F, new Vector3f(0.0F, verticalPivot, 0.0F),
                    modelRotation, null, previewCenterX - 62, previewY - 5,
                    previewCenterX + 62, previewY + previewHeight + 5);
            //?} else {
            /*// No GUI entity render states yet: render the entity itself, as InventoryScreen does.
            previewPlayer.setXRot(0.0F);
            // The name tag is only drawn within 64 blocks of the camera; keep the preview far away.
            var camera = minecraft.gameRenderer.getMainCamera().getPosition();
            previewPlayer.setPos(camera.x + 1000.0, camera.y, camera.z);
            Quaternionf modelRotation = new Quaternionf()
                    .rotationZ((float) Math.PI)
                    .rotateY((float) Math.toRadians(previewRotation));
            float verticalPivot = previewPlayer.getBbHeight() * 0.5F;
            int boxLeft = previewCenterX - 62, boxTop = previewY - 5;
            int boxRight = previewCenterX + 62, boxBottom = previewY + previewHeight + 5;
            context.enableScissor(boxLeft, boxTop, boxRight, boxBottom);
            net.minecraft.client.gui.screens.inventory.InventoryScreen.renderEntityInInventory(context,
                    (boxLeft + boxRight) / 2.0F, (boxTop + boxBottom) / 2.0F, 68.0F,
                    new Vector3f(0.0F, verticalPivot, 0.0F), modelRotation, null, previewPlayer);
            context.disableScissor();
            *///?}
            int infoY = panelBottom - 68;
            textCentered(context, font, t("region", player.region()), previewCenterX, infoY, TEXT_2);
            textCentered(context, font, t("country", player.country()), previewCenterX, infoY + 12, TEXT_2);
            textCentered(context, font, pointsLabel(totalPoints()), previewCenterX, infoY + 26, GOLD);

            List<BestTierEntry> bestTiers = getBestModeTiers();
            if (!bestTiers.isEmpty()) {
                int slotWidth = 48;
                int totalWidth = bestTiers.size() * slotWidth;
                int firstCenter = previewCenterX - totalWidth / 2 + slotWidth / 2;
                for (int i = 0; i < bestTiers.size(); i++) {
                    BestTierEntry best = bestTiers.get(i);
                    int itemCenter = firstCenter + i * slotWidth;
                    // Stack the tier directly underneath its mode icon, as in the
                    // profile tierlist cells. Keep the vertical gap tight so the
                    // label stays visually attached to the icon.
                    drawModeIcon(context, best.tierlist(), best.mode(), itemCenter, infoY + 47.0F);

                    int tierColor = profileTierColor(best.tier());
                    context.drawCenteredString(font, Component.literal(best.tier()),
                            itemCenter, infoY + 50, tierColor);
                }
            }
        } else {
            textCentered(context, font, t("skin_unavailable"), (left + split - 8) / 2, panelTop + 100, TEXT_3);
        }
        int tableLeft = split + 10;
        int tableRight = right - 10;
        int viewportTop = 48;
        int viewportBottom = panelBottom - 12;
        text(context, font, t("tierlists"), tableLeft, 20, TEXT);
        String status = !error.isEmpty() ? error : loading ? t("loading_rest") : t("hover_hint");
        text(context, font, font.plainSubstrByWidth(status, Math.max(0, tableRight - tableLeft)), tableLeft, 32,
                !error.isEmpty() ? DANGER : loading ? ACCENT : TEXT_3);

        List<GridEntry> entries = buildGridLayout(tableLeft, tableRight);
        int contentHeight = gridContentHeight(tableLeft, tableRight);
        int maxScroll = Math.max(0, contentHeight - (viewportBottom - viewportTop));
        scroll = Math.max(0, Math.min(scroll, maxScroll));

        context.enableScissor(tableLeft, viewportTop, tableRight, viewportBottom);
        String hoveredModeTooltip = null;
        int tooltipX = mouseX;
        int tooltipY = mouseY;
        for (GridEntry entry : entries) {
            int y = viewportTop + entry.y() - scroll;
            int bottom = y + entry.height();
            if (bottom < viewportTop || y > viewportBottom) continue;

            if (entry.header()) {
                int cardLeft = entry.x();
                int cardRight = entry.x() + entry.width();
                int cardBottom = y + entry.height();
                boolean headerHover = mouseX >= cardLeft && mouseX < cardRight && mouseY >= y && mouseY < y + 22
                        && mouseY >= viewportTop && mouseY < viewportBottom;
                glass(context, cardLeft, y, cardRight - cardLeft, cardBottom - y, RADIUS + 1, RAISED, LINE);
                if (headerHover) hoverFill(context, cardLeft + 2, y + 2, cardRight - cardLeft - 4, 19);
                boolean collapsed = collapsedTierlists.contains(entry.tierlist());
                if (!collapsed) context.fill(cardLeft + 1, y + 22, cardRight - 1, y + 23, LINE);
                text(context, font, font.plainSubstrByWidth(displayTierlistName(entry.tierlist()), entry.width() - 24),
                        cardLeft + 8, y + 7, TEXT);
                textRight(context, font, collapsed ? "+" : "−", cardRight - 8, y + 7, TEXT_3);
            } else {
                boolean hovered = mouseX >= entry.x() && mouseX <= entry.x() + entry.width()
                        && mouseY >= y && mouseY <= bottom
                        && mouseY >= viewportTop && mouseY < viewportBottom;

                drawModeIcon(context, entry.tierlist(), entry.mode(), entry.x() + entry.width() / 2.0F, y + 11.0F);

                String tier = entry.tier().toUpperCase(Locale.ROOT);
                String compactTier = compactTierLabel(tier);
                int tierColor = profileTierColor(tier);
                context.drawCenteredString(font, Component.literal(compactTier),
                        entry.x() + entry.width() / 2, y + 19, tierColor);
                if (entry.peak() != null && !entry.peak().isBlank()) {
                    String compactPeak = compactTierLabel(entry.peak());
                    context.drawCenteredString(font, Component.literal("(" + compactPeak + ")"),
                            entry.x() + entry.width() / 2, y + 30, TEXT_3);
                }

                if (hovered && hoveredModeTooltip == null) {
                    hoveredModeTooltip = modeTooltipName(entry.mode());
                }
            }
        }
        context.disableScissor();
        if (maxScroll > 0) {
            drawTierScrollTrack(context, tableRight, viewportTop, viewportBottom, maxScroll);
        }
        // Footer actions share the graphite palette and subtle outline of the settings UI.
        int actionY = footerY();
        button(context, font, left, actionY, BACK_W, FOOTER_H, t("back"), Kind.SECONDARY,
                inside(mouseX, mouseY, left, actionY, BACK_W, FOOTER_H));
        int nameMcX = left + BACK_W + 4;
        boolean nameMcHovered = inside(mouseX, mouseY, nameMcX, actionY, FOOTER_H, FOOTER_H);
        button(context, font, nameMcX, actionY, FOOTER_H, FOOTER_H, "", Kind.SECONDARY, nameMcHovered);
        // Match PvPTiers/Tiers: render the NameMC mark as a private-use glyph
        // from a dedicated bitmap font instead of drawing a GUI texture directly.
        context.drawCenteredString(font, NAMEMC_ICON_TEXT,
                nameMcX + FOOTER_H / 2, actionY + 8, 0xFFFFFFFF);
        if (nameMcHovered) {
            com.multitiers.client.compat.Compat.tooltip(context, font, Component.literal(t("namemc", player.username())), mouseX, mouseY);
        }
        int playerCacheButtonX = right - CLEAR_W;
        boolean playerCacheHovered = inside(mouseX, mouseY, playerCacheButtonX, actionY, CLEAR_W, FOOTER_H);
        button(context, font, playerCacheButtonX, actionY, CLEAR_W, FOOTER_H, t("clear"), Kind.DANGER,
                playerCacheHovered);
        if (playerCacheHovered) com.multitiers.client.compat.Compat.tooltip(context, font,
                Component.literal(t("clear.tooltip", player.username())), mouseX, mouseY);
        if (hoveredModeTooltip != null) {
            com.multitiers.client.compat.Compat.tooltip(context, font, Component.literal(hoveredModeTooltip), tooltipX, tooltipY);
        }

        if (entries.isEmpty()) {
            textCentered(context, font, loading ? t("loading_tierlists") : t("no_data"),
                    (tableLeft + tableRight) / 2, height / 2, TEXT_2);
        }
    }

    private static final int FOOTER_H = 24;
    private static final int BACK_W = 100;
    private static final int CLEAR_W = 96;
    private int footerY() { return height - 34; }

    private void drawTierScrollTrack(GuiGraphics context, int right, int top, int bottom, int maxScroll) {
        int trackX = right + 4;
        int trackHeight = Math.max(1, bottom - top);
        int thumbHeight = Math.max(16, trackHeight * trackHeight / (trackHeight + maxScroll));
        int thumbY = top + (trackHeight - thumbHeight) * scroll / Math.max(1, maxScroll);
        roundRect(context, trackX, top, 2, bottom - top, 1, LINE);
        roundRect(context, trackX, thumbY, 2, thumbHeight, 1, TEXT_3);
    }

    @Override public void tick() {
        super.tick();
        if (previewPlayer != null) {
            previewPlayer.tick();
            // The preview entity remains stationary; its render state above has
            // the vanilla idle limb pose (zero limb swing).
        }
    }

    //? if >=1.21.9 {
    @Override public boolean mouseDragged(MouseButtonEvent click, double offsetX, double offsetY) {
        double mouseX = click.x(), mouseY = click.y();
        int button = click.button();
    //?} else
    //@Override public boolean mouseDragged(double mouseX, double mouseY, int button, double offsetX, double offsetY) {
        if (player != null && button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && isOverPreview(mouseX, mouseY)) {
            previewRotation = (previewRotation + (float) offsetX * 1.15F) % 360.0F;
            if (previewRotation < 0.0F) previewRotation += 360.0F;
            return true;
        }
        //? if >=1.21.9 {
        return super.mouseDragged(click, offsetX, offsetY);
        //?} else
        //return super.mouseDragged(mouseX, mouseY, button, offsetX, offsetY);
    }

    private boolean isOverPreview(double mouseX, double mouseY) {
        int left = Math.max(12, width / 2 - 310);
        int right = Math.min(width - 12, width / 2 + 310);
        int split = left + Math.min(210, (right - left) / 3);
        return mouseX >= left && mouseX < split - 8 && mouseY >= 55 && mouseY < height - 120;
    }

    //? if >=1.21.9 {
    @Override public boolean mouseClicked(MouseButtonEvent click, boolean doubled) {
        double mouseX = click.x();
        double mouseY = click.y();
        int button = click.button();
    //?} else
    //@Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (player == null && button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && !loading
                && inside(mouseX, mouseY, searchButtonX(), searchButtonY(), searchButtonW(), 20)) {
            search();
            return true;
        }
        if (player != null && button == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            int left = Math.max(12, width / 2 - 310);
            int right = Math.min(width - 12, width / 2 + 310);
            int actionY = footerY();
            if (inside(mouseX, mouseY, left, actionY, BACK_W, FOOTER_H)) { resetToSearch(); return true; }
            if (inside(mouseX, mouseY, left + BACK_W + 4, actionY, FOOTER_H, FOOTER_H)) { openNameMcProfile(); return true; }
            if (inside(mouseX, mouseY, right - CLEAR_W, actionY, CLEAR_W, FOOTER_H)) {
                PlayerProfileCache.clearPlayerCache(player.username());
                return true;
            }
            int split = left + Math.min(210, (right - left) / 3);
            int tableLeft = split + 10;
            int tableRight = right - 10;
            int viewportTop = 48;
            int viewportBottom = height - 54;
            List<GridEntry> entries = buildGridLayout(tableLeft, tableRight);
            for (GridEntry entry : entries) {
                if (!entry.header()) continue;
                int y = viewportTop + entry.y() - scroll;
                if (mouseX >= entry.x() && mouseX <= entry.x() + entry.width()
                        && mouseY >= y && mouseY < y + 22
                        && mouseY >= viewportTop && mouseY < viewportBottom) {
                    String key = entry.tierlist();
                    if (!collapsedTierlists.add(key)) collapsedTierlists.remove(key);
                    int contentHeight = gridContentHeight(tableLeft, tableRight);
                    scroll = Math.min(scroll, Math.max(0, contentHeight - (viewportBottom - viewportTop)));
                    return true;
                }
            }
        }
        //? if >=1.21.9 {
        return super.mouseClicked(click, doubled);
        //?} else
        //return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (player != null) {
            int left = Math.max(12, width / 2 - 310);
            int right = Math.min(width - 12, width / 2 + 310);
            int split = left + Math.min(210, (right - left) / 3);
            int tableLeft = split + 10;
            int tableRight = right - 10;
            int viewportTop = 48;
            int viewportBottom = height - 54;
            int maxScroll = Math.max(0, gridContentHeight(tableLeft, tableRight) - (viewportBottom - viewportTop));
            if (maxScroll > 0 && mouseX >= tableLeft && mouseX <= tableRight
                    && mouseY >= viewportTop && mouseY <= viewportBottom) {
                scroll = Math.max(0, Math.min(maxScroll, scroll - (int) Math.signum(verticalAmount) * 42));
                return true;
            }
        }
        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override public void onClose() { if (minecraft != null) minecraft.setScreen(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
