package com.multitiers.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Persistent client-side settings for MultiTiers. */
public final class MultiTiersConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static volatile MultiTiersConfig INSTANCE;
    private static final ExecutorService SAVE_EXECUTOR = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "MultiTiers-config-save");
        thread.setDaemon(true);
        return thread;
    });

    /** Interface style of the mod's screens: true is Modern (glass), false is Minecraft (flat, square). */
    public boolean modernUi = true;
    public boolean tierTaggerEnabled = true;
    public boolean showModeIcon = true;
    /** Mode icons in the TAB list. */
    public boolean showModeIconInTab = true;
    /** classic: original Unicode glyphs (Minimalist), tierlist: each tierlist's own icon, vanilla: Minecraft items (Classic). */
    public String modeIconStyle = "tierlist";
    /** 2: tierlist icons became the default; older files saved "classic" without the user choosing it. */
    public int configVersion = 0; // 0 when missing from an old file; normalize() migrates and sets 2
    /** Tiers on nametags, in the TAB list and in chat: icon (tier and mode icon), tier (no icon) or off. */
    public String nametagDisplay = "icon";
    public String tabDisplay = "icon";
    public String chatDisplay = "icon";
    /** Before config 4; read only to migrate into tabDisplay / chatDisplay. */
    public boolean showTierInTab = true;
    public boolean showTierInChat = true;
    public boolean dynamicTierSeparator = true;
    /** Show each selected mode's peak tier next to player names instead of its current tier. */
    public boolean showPeakTierInNametag = false;
    /** Retired tiers count as current ones in the profile's best tiers when the peak setting is off. */
    public boolean showRetiredInProfile = false;
    /** The right side never repeats the left side's tier (same mode and tier); it takes its next choice. */
    public boolean hideDuplicateTier = false;
    /** selected, adaptive_highest, absolute_highest */
    public String displayedTier = "adaptive_highest";
    /** classic: RLT1, modern: (R) LT1 */
    public String retiredVisual = "classic";
    public String leftTierlist = "MCTiers";
    public String rightTierlist = "PvPTiers";
    public String leftMode = "";
    public String rightMode = "";
    /** Independent priority orders for the left and right sides of the nametag. */
    public List<String> leftPriorityOrder = defaultTierlists();
    public List<String> rightPriorityOrder = defaultTierlists();
    /** Selected mode for each tierlist, independently on each side. */
    public Map<String, String> leftModes = new LinkedHashMap<>();
    public Map<String, String> rightModes = new LinkedHashMap<>();
    /** Per-side visibility switches for tierlists in nametag priority selection. */
    public Map<String, Boolean> leftTierlistsEnabled = new LinkedHashMap<>();
    public Map<String, Boolean> rightTierlistsEnabled = new LinkedHashMap<>();
    /** User tier colors (ARGB) keyed by tier, e.g. "HT1"; tiers not listed use the defaults. */
    public Map<String, Integer> tierColors = new LinkedHashMap<>();

    public static List<String> defaultTierlists() {
        return new ArrayList<>(List.of("MCTiers", "PvPTiers", "PvPHQ", "MCPvP", "SubTiers", "NovaTiers", "CISTiers", "ATiers", "MyTiers"));
    }

    public void normalize() {
        List<String> defaults = defaultTierlists();
        if (leftPriorityOrder == null || leftPriorityOrder.isEmpty()) leftPriorityOrder = new ArrayList<>(defaults);
        if (rightPriorityOrder == null || rightPriorityOrder.isEmpty()) rightPriorityOrder = new ArrayList<>(defaults);
        leftPriorityOrder = normalizeOrder(leftPriorityOrder, defaults);
        rightPriorityOrder = normalizeOrder(rightPriorityOrder, defaults);
        if (leftModes == null) leftModes = new LinkedHashMap<>();
        if (rightModes == null) rightModes = new LinkedHashMap<>();
        if (leftTierlistsEnabled == null) leftTierlistsEnabled = new LinkedHashMap<>();
        if (rightTierlistsEnabled == null) rightTierlistsEnabled = new LinkedHashMap<>();
        if (tierColors == null) tierColors = new LinkedHashMap<>();
        // CisTiers became CISTiers: move saved per-tierlist choices to the new name.
        for (Map<String, ?> map : List.of(leftModes, rightModes, leftTierlistsEnabled, rightTierlistsEnabled)) renameKey(map, "CisTiers", "CISTiers");
        if (configVersion < 2) {
            modeIconStyle = "tierlist";
            configVersion = 2;
        }
        if (configVersion < 3) {
            // 3: TAB icons were briefly off by default while they left a shadow; the font fix restores them.
            showModeIconInTab = true;
            configVersion = 3;
        }
        if (configVersion < 4) {
            // 4: TAB and chat got their own display choice (tier and icon, tier, off).
            tabDisplay = !showTierInTab ? "off" : showModeIconInTab ? "icon" : "tier";
            chatDisplay = showTierInChat ? "icon" : "off"; // showModeIcon still hides icons everywhere
            configVersion = 4;
        }
        if (!"tier".equals(nametagDisplay) && !"off".equals(nametagDisplay)) nametagDisplay = "icon";
        if (!"tier".equals(tabDisplay) && !"off".equals(tabDisplay)) tabDisplay = "icon";
        if (!"tier".equals(chatDisplay) && !"off".equals(chatDisplay)) chatDisplay = "icon";
        if (!"selected".equals(displayedTier) && !"absolute_highest".equals(displayedTier)) displayedTier = "adaptive_highest";
        if (!"modern".equals(retiredVisual)) retiredVisual = "classic";
        if (!"classic".equals(modeIconStyle) && !"vanilla".equals(modeIconStyle)) modeIconStyle = "tierlist";
        // Migrate the previous single-tierlist settings without discarding the user's choice.
        // Once only: normalize() runs on every save, and AUTO is stored as a missing entry.
        if (leftMode != null && !leftMode.isBlank()) leftModes.putIfAbsent(leftTierlist, leftMode);
        if (rightMode != null && !rightMode.isBlank()) rightModes.putIfAbsent(rightTierlist, rightMode);
        leftMode = "";
        rightMode = "";
    }

    private static <V> void renameKey(Map<String, V> map, String from, String to) {
        if (map.containsKey(from)) {
            V value = map.remove(from);
            map.putIfAbsent(to, value);
        }
    }

    private static List<String> normalizeOrder(List<String> existing, List<String> defaults) {
        List<String> result = new ArrayList<>();
        for (String item : existing) {
            for (String valid : defaults) if (valid.equalsIgnoreCase(item) && !result.contains(valid)) result.add(valid);
        }
        for (String item : defaults) if (!result.contains(item)) result.add(item);
        return result;
    }

    private MultiTiersConfig() {}

    /** Not a constant, so unit tests can use this class without a running Fabric Loader. */
    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("multitiers.json");
    }

    public static MultiTiersConfig get() {
        MultiTiersConfig current = INSTANCE;
        if (current == null) {
            synchronized (MultiTiersConfig.class) {
                current = INSTANCE;
                if (current == null) {
                    load();
                    current = INSTANCE;
                }
            }
        }
        return current;
    }

    public static synchronized void load() {
        try {
            if (Files.exists(file())) {
                MultiTiersConfig loaded = GSON.fromJson(Files.readString(file()), MultiTiersConfig.class);
                INSTANCE = loaded == null ? new MultiTiersConfig() : loaded;
            } else INSTANCE = new MultiTiersConfig();
            INSTANCE.normalize();
        } catch (Exception exception) {
            // Keep the unreadable file for the user instead of overwriting it with defaults on the next save.
            com.multitiers.MultiTiers.LOGGER.error("Could not read the config, using defaults", exception);
            try {
                Files.move(file(), file().resolveSibling("multitiers.json.broken"), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException ignored) {
            }
            INSTANCE = new MultiTiersConfig();
            INSTANCE.normalize();
        }
    }

    public synchronized void save() {
        normalize();
        // Serialize on the client thread to capture a consistent snapshot, but do disk I/O
        // on a dedicated worker so a UI click never waits for the filesystem.
        String snapshot = GSON.toJson(this);
        SAVE_EXECUTOR.execute(() -> {
            try {
                Files.createDirectories(file().getParent());
                // Write a temp file and swap it in, so a crash mid-write cannot leave a cut-off config.
                Path temp = file().resolveSibling("multitiers.json.tmp");
                Files.writeString(temp, snapshot);
                try {
                    Files.move(temp, file(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
                } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                    Files.move(temp, file(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                }
            } catch (IOException exception) {
                com.multitiers.MultiTiers.LOGGER.error("Could not save the config", exception);
            }
        });
    }
}
