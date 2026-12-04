package com.multitiers.client;

import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

/** Keeps Ashfall profiles warm while players are present in the loaded client world. */
public final class PlayerProfileCache {
    /** Shown profiles older than this are re-fetched in the background. */
    private static final long CACHE_TTL_MILLIS = 10 * 60 * 1000L;
    /** Profiles saved before the last server join count as stale, so joining refreshes everyone shown. */
    private static volatile long refreshSavedBefore = 0;
    private static final Map<String, CachedProfile> CACHE = new ConcurrentHashMap<>();
    private static final AtomicLong CACHE_GENERATION = new AtomicLong();
    private static final Map<String, AtomicLong> PLAYER_CACHE_GENERATIONS = new ConcurrentHashMap<>();

    private static long playerCacheGeneration(String key) {
        return PLAYER_CACHE_GENERATIONS.computeIfAbsent(key, ignored -> new AtomicLong()).get();
    }

    private static boolean cacheGenerationMatches(String key, long globalGeneration, long playerGeneration) {
        return globalGeneration == CACHE_GENERATION.get() && playerGeneration == playerCacheGeneration(key);
    }

    /** Atomically verifies the clear-generation and persists a profile. */
    private static synchronized void saveIfCurrent(String key, AshfallApi.PlayerData data,
                                                   long globalGeneration, long playerGeneration) {
        if (!cacheGenerationMatches(key, globalGeneration, playerGeneration) || data == null) return;
        CachedProfile saved = new CachedProfile(data, System.currentTimeMillis());
        CACHE.put(key, saved);
        NOT_FOUND_UNTIL.remove(key);
        writeDiskCache(key, saved);
    }
    private static final Map<String, CompletableFuture<AshfallApi.PlayerData>> IN_FLIGHT = new ConcurrentHashMap<>();
    private static final Map<String, CompletableFuture<AshfallApi.PlayerData>> SEARCH_IN_FLIGHT = new ConcurrentHashMap<>();
    private static final Map<String, Long> LAST_REFRESH_ATTEMPT = new ConcurrentHashMap<>();
    private static final java.util.Set<String> DISK_CHECKED = ConcurrentHashMap.newKeySet();
    private static final java.util.Set<String> DISK_PENDING = ConcurrentHashMap.newKeySet();
    private static final long RETRY_COOLDOWN_MILLIS = 30 * 1000L;
    // Keep background nameplate prefetches away from the common ForkJoinPool. A large
    // number of nearby players must never starve a manual search opened by the user.
    // A ThreadPoolExecutor (not ExecutorService) so queued lookups can be dropped on disconnect.
    private static final java.util.concurrent.ThreadPoolExecutor PREFETCH_EXECUTOR =
            (java.util.concurrent.ThreadPoolExecutor) Executors.newFixedThreadPool(2, r -> {
        Thread thread = new Thread(r, "MultiTiers-profile-prefetch");
        thread.setDaemon(true);
        return thread;
    });
    private static final ExecutorService SEARCH_EXECUTOR = Executors.newFixedThreadPool(6, r -> {
        Thread thread = new Thread(r, "MultiTiers-profile-search");
        thread.setDaemon(true);
        return thread;
    });
    private static final ExecutorService DISK_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "MultiTiers-profile-disk");
        thread.setDaemon(true);
        return thread;
    });
    private static final Gson GSON = new Gson();
    private static final Path CACHE_DIRECTORY = FabricLoader.getInstance().getGameDir()
            .resolve("cache").resolve("MultiTiers").resolve("players");

    private record CachedProfile(AshfallApi.PlayerData data, long savedAt) {}

    private PlayerProfileCache() {}

    public static AshfallApi.PlayerData getCachedProfile(String nickname) {
        if (nickname == null) return null;
        String key = nickname.toLowerCase(Locale.ROOT);
        CachedProfile cached = CACHE.get(key);
        if (cached == null) {
            cached = readDiskCache(key);
            if (cached != null) CACHE.put(key, cached);
        }
        if (cached == null) return null;
        // Keep the last successful profile visible indefinitely. A stale entry is refreshed
        // in the background instead of disappearing while the API is slow or unavailable.
        if (isStale(cached)) scheduleRefresh(key, nickname, true);
        return cached.data();
    }

    /**
     * Fast render-only cache read. It never starts network work, so changing a display
     * option can only recompute the selected tier from already available profile data.
     * Background refreshes remain the responsibility of the periodic prefetch scan.
     */
    public static AshfallApi.PlayerData getCachedProfileForDisplay(String nickname) {
        if (nickname == null) return null;
        CachedProfile cached = CACHE.get(nickname.toLowerCase(Locale.ROOT));
        return cached == null ? null : cached.data();
    }

    /** Complete Ashfall API mode catalog. This must not depend on cached player profiles. */
    private static final Map<String, java.util.List<String>> TIERLIST_MODES = Map.ofEntries(
            Map.entry("cistiers", java.util.List.of("axe", "dpot", "mace", "npot", "op", "smp", "spearmace", "sword", "uhc", "vanilla")),
            Map.entry("atiers", java.util.List.of("axe", "creeper", "dsmp", "mace", "npot", "op", "spearmace", "smp", "suhc", "sword", "uhc", "vanilla")),
            Map.entry("mytiers", java.util.List.of("sword", "op", "npot", "dpot", "vanilla", "uhc", "mace", "diaop", "axe", "smp")),
            Map.entry("mctiers", java.util.List.of("axe", "smp", "dpot", "mace", "uhc", "vanilla", "npot", "spearmace", "sword")),
            Map.entry("mcpvp", java.util.List.of("vanilla", "crystal", "sword", "mace", "spearmace", "axe", "uhc", "smp", "diamondsmp", "dpot", "netheritepot", "lategame", "creeper", "cart", "bow")),
            Map.entry("pvptiers", java.util.List.of("axe", "mace", "smp", "sword", "uhc", "vanilla", "dpot", "npot")),
            Map.entry("pvphq", java.util.List.of("sword", "axe", "mace", "spearmace", "uhc", "npot", "dpot", "smp", "dsmp", "vanilla", "cart", "creeper")),
            Map.entry("subtiers", java.util.List.of("trident", "creeper", "elytra", "cart", "bed", "bow", "vanilla", "speed", "diacrystal", "dsmp", "debuff", "manhunt")),
            Map.entry("novatiers", java.util.List.of("uhc", "spleef", "pufferfish", "smp", "axe", "spearmace", "vanilla", "elytraspear", "elytra", "diaop", "diamondcart"))
    );

    public static java.util.List<String> getAvailableModes(String tierlistName) {
        java.util.List<String> apiModes = TIERLIST_MODES.get(canonicalTierlist(tierlistName).toLowerCase(Locale.ROOT));
        if (apiModes == null) return java.util.List.of();
        java.util.List<String> result = new java.util.ArrayList<>();
        for (String apiMode : apiModes) result.add(displayModeName(apiMode, tierlistName));
        // AUTO is an explicit final choice in the selector, not an API mode.
        result.add("AUTO");
        return result;
    }

    private static String displayModeName(String mode, String tierlistName) {
        String key = mode.toLowerCase(Locale.ROOT);
        if (key.equals("dsmp") || key.equals("diamondsmp")) return "DSMP";
        if (key.equals("dpot") || key.equals("diamondpot")) return "DPOT";
        if (key.equals("npot") || key.equals("nethpot") || key.equals("netheritepot")) return "NPOT";
        if (key.equals("vanilla") && canonicalTierlist(tierlistName).equals("SubTiers")) return "OGV";
        return mode.toUpperCase(Locale.ROOT);
    }

    private static String canonicalTierlist(String value) {
        if (value == null) return "";
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "subtiers" -> "SubTiers";
            case "cistiers" -> "CisTiers";
            case "atiers" -> "ATiers";
            case "mytiers" -> "MyTiers";
            case "pvphq" -> "PvPHQ";
            case "pvptiers" -> "PvPTiers";
            case "mcpvp" -> "MCPvP";
            case "novatiers" -> "NovaTiers";
            case "mctiers" -> "MCTiers";
            default -> value;
        };
    }

    /** Called on joining a world/server: re-check every shown player once, without retry waits. */
    public static void onJoin() {
        refreshSavedBefore = System.currentTimeMillis();
        LAST_REFRESH_ATTEMPT.clear();
        DISK_CHECKED.clear();
    }

    /** Names seen while rendering (chat senders, tab, labels): looked up on the next tick scan. */
    private static final java.util.Set<String> SEEN = ConcurrentHashMap.newKeySet();
    private static final int SEEN_LIMIT = 256;

    /** Render-safe: only remembers the name; no disk or network work happens here. */
    public static void noteSeen(String nickname) {
        if (nickname == null || SEEN.size() >= SEEN_LIMIT) return;
        String key = nickname.toLowerCase(Locale.ROOT);
        CachedProfile cached = CACHE.get(key);
        if (cached == null || isStale(cached)) SEEN.add(nickname);
    }

    /** Called from the client tick: starts lookups for names noted by rendering. */
    public static void prefetchSeen() {
        for (String nickname : SEEN.toArray(String[]::new)) {
            SEEN.remove(nickname);
            prefetch(nickname);
        }
    }

    /**
     * Called on leaving a server: drops queued background lookups so no stale work piles up.
     * A lookup already running finishes and still saves to disk; nothing here touches the world.
     */
    public static void onDisconnect() {
        PREFETCH_EXECUTOR.getQueue().clear();
        for (var entry : IN_FLIGHT.entrySet()) {
            entry.getValue().completeExceptionally(new java.util.concurrent.CancellationException("Disconnected."));
            IN_FLIGHT.remove(entry.getKey(), entry.getValue());
        }
        LAST_REFRESH_ATTEMPT.clear();
        DISK_CHECKED.clear();
        SEEN.clear();
    }

    public static void prefetch(String nickname) {
        if (!AshfallApi.isValidNickname(nickname)) return;
        String cleanName = nickname.trim();
        String key = cleanName.toLowerCase(Locale.ROOT);
        CachedProfile cached = CACHE.get(key);
        // First sight of a player: read the disk cache off the game thread (hundreds of tab entries
        // on join would otherwise stall a tick), then fetch only if nothing fresh was saved.
        if (cached == null && DISK_CHECKED.add(key)) {
            DISK_PENDING.add(key);
            try {
                DISK_EXECUTOR.execute(() -> {
                    try {
                        CachedProfile saved = readDiskCache(key);
                        if (saved != null) CACHE.putIfAbsent(key, saved);
                        CachedProfile now = CACHE.get(key);
                        if (now == null || isStale(now)) scheduleRefresh(key, cleanName, true);
                    } finally {
                        DISK_PENDING.remove(key);
                    }
                });
            } catch (java.util.concurrent.RejectedExecutionException ignored) {
                DISK_PENDING.remove(key);
                DISK_CHECKED.remove(key);
            }
            return;
        }
        if (DISK_PENDING.contains(key)) return; // the disk task decides whether to fetch
        if (cached == null || isStale(cached)) {
            // Background nameplate warming respects the retry cooldown. Explicit searches
            // below do not, so a user can retry immediately after a failed lookup.
            scheduleRefresh(key, cleanName, true);
        }
    }

    public static CompletableFuture<AshfallApi.PlayerData> getOrFetch(String nickname) {
        if (!AshfallApi.isValidNickname(nickname == null ? null : nickname.trim())) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Player does not exist: invalid username."));
        }
        String cleanName = nickname.trim();
        String key = cleanName.toLowerCase(Locale.ROOT);
        CachedProfile cached = CACHE.get(key);
        if (cached == null) {
            cached = readDiskCache(key);
            if (cached != null) CACHE.put(key, cached);
        }
        if (cached != null) {
            // Show a saved profile immediately; refresh stale data in the background.
            if (isStale(cached)) scheduleRefresh(key, cleanName, true);
            return CompletableFuture.completedFuture(cached.data());
        }

        // Coalesce duplicate manual searches, but never let a manual search wait behind
        // the background prefetch queue. The dedicated executor also avoids starvation
        // when many background tasks are waiting for network responses.
        CompletableFuture<AshfallApi.PlayerData> existing = SEARCH_IN_FLIGHT.get(key);
        if (existing != null) return existing;

        CompletableFuture<AshfallApi.PlayerData> result = new CompletableFuture<>();
        long cacheGeneration = CACHE_GENERATION.get();
        long playerGeneration = playerCacheGeneration(key);
        existing = SEARCH_IN_FLIGHT.putIfAbsent(key, result);
        if (existing != null) return existing;

        result.orTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                .whenComplete((data, failure) -> SEARCH_IN_FLIGHT.remove(key, result));
        try {
            SEARCH_EXECUTOR.execute(() -> {
                try {
                    AshfallApi.PlayerData data = AshfallApi.fetchPlayer(cleanName);
                    saveIfCurrent(key, data, cacheGeneration, playerGeneration);
                    result.complete(data);
                } catch (Exception exception) {
                    result.completeExceptionally(exception);
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException exception) {
            result.completeExceptionally(exception);
        }
        return result;
    }


    /**
     * Loads each Ashfall tierlist independently and publishes every successful result
     * immediately. A full-profile request runs alongside these requests only to provide
     * profile metadata and a fallback for tierlists whose dedicated endpoint is unavailable.
     */
    public static CompletableFuture<AshfallApi.PlayerData> getOrFetchProgressively(
            String nickname, java.util.function.Consumer<AshfallApi.PlayerData> onPartial) {
        if (!AshfallApi.isValidNickname(nickname == null ? null : nickname.trim())) {
            return CompletableFuture.failedFuture(new IllegalArgumentException("Invalid Minecraft username."));
        }
        String cleanName = nickname.trim();
        String key = cleanName.toLowerCase(Locale.ROOT);
        CachedProfile cached = CACHE.get(key);
        if (cached == null) {
            cached = readDiskCache(key);
            if (cached != null) CACHE.put(key, cached);
        }
        if (cached != null && !isStale(cached)) {
            onPartial.accept(cached.data());
            return CompletableFuture.completedFuture(cached.data());
        }

        final AshfallApi.PlayerData[] current = { cached == null ? new AshfallApi.PlayerData(
                cleanName, "Unknown", "Hidden", "Hidden", "-", new ConcurrentHashMap<>()) : cached.data() };
        final Object lock = new Object();
        final long cacheGeneration = CACHE_GENERATION.get();
        final long playerGeneration = playerCacheGeneration(key);
        CompletableFuture<AshfallApi.PlayerData> completion = new CompletableFuture<>();

        if (cached != null) onPartial.accept(cached.data());

        String[][] sources = {
                {"cistiers", "CISTiers"}, {"atiers", "ATiers"}, {"mytiers", "MyTiers"},
                {"pvphq", "PvPHQ"}, {"pvptiers", "PvPTiers"}, {"mcpvp", "MCPvP"},
                {"subtiers", "Subtiers"}, {"novatiers", "NovaTiers"}, {"mctiers", "MCTiers"}
        };

        java.util.List<CompletableFuture<Void>> tasks = new java.util.ArrayList<>();
        for (String[] source : sources) {
            CompletableFuture<Void> task = CompletableFuture.runAsync(() -> {
                try {
                    AshfallApi.TierlistResult result = AshfallApi.fetchTierlist(cleanName, source[0], source[1]);
                    if (result == null) return;
                    synchronized (lock) {
                        Map<String, AshfallApi.TierlistData> one = new java.util.LinkedHashMap<>();
                        one.put(result.name(), result.data());
                        AshfallApi.PlayerData update = new AshfallApi.PlayerData(
                                cleanName, "Unknown", "Hidden", "Hidden", "-", one);
                        current[0] = AshfallApi.mergeProfiles(current[0], update);
                        saveIfCurrent(key, current[0], cacheGeneration, playerGeneration);
                        onPartial.accept(current[0]);
                    }
                } catch (Exception ignored) {
                    // One unavailable tierlist must not discard successful results from others.
                }
            }, SEARCH_EXECUTOR);
            tasks.add(task);
        }

        CompletableFuture<Void> metadata = CompletableFuture.runAsync(() -> {
            try {
                AshfallApi.PlayerData full = AshfallApi.fetchPlayer(cleanName);
                synchronized (lock) {
                    current[0] = AshfallApi.mergeProfiles(current[0], full);
                    saveIfCurrent(key, current[0], cacheGeneration, playerGeneration);
                    onPartial.accept(current[0]);
                }
            } catch (Exception ignored) {
                // Dedicated tierlist endpoints can still complete the profile without metadata.
            }
        }, SEARCH_EXECUTOR);
        tasks.add(metadata);

        CompletableFuture.allOf(tasks.toArray(CompletableFuture[]::new)).whenComplete((unused, failure) -> {
            synchronized (lock) {
                if (current[0].tierlists().isEmpty()) {
                    completion.completeExceptionally(new IllegalStateException(
                            "Ashfall did not return any tierlists for this player."));
                } else {
                    saveIfCurrent(key, current[0], cacheGeneration, playerGeneration);
                    completion.complete(current[0]);
                }
            }
        });
        return completion.orTimeout(35, java.util.concurrent.TimeUnit.SECONDS);
    }

    /** Players Ashfall reported as not found: no background lookups until this time. */
    private static final Map<String, Long> NOT_FOUND_UNTIL = new ConcurrentHashMap<>();
    private static final long NOT_FOUND_MILLIS = 10 * 60 * 1000L;
    /** Found but on no tierlist yet: checked less often than players with tiers. */
    private static final long NO_TIERS_TTL_MILLIS = 10 * 60 * 1000L;

    private static boolean isStale(CachedProfile cached) {
        long ttl = cached.data().tierlists() == null || cached.data().tierlists().isEmpty()
                ? NO_TIERS_TTL_MILLIS : CACHE_TTL_MILLIS;
        return cached.savedAt() < refreshSavedBefore
                || System.currentTimeMillis() - cached.savedAt() >= ttl;
    }

    private static CompletableFuture<AshfallApi.PlayerData> scheduleRefresh(
            String key, String nickname, boolean respectRetryCooldown) {
        CompletableFuture<AshfallApi.PlayerData> running = IN_FLIGHT.get(key);
        if (running != null) return running;
        long now = System.currentTimeMillis();
        Long notFoundUntil = NOT_FOUND_UNTIL.get(key);
        if (respectRetryCooldown && notFoundUntil != null && now < notFoundUntil) {
            return CompletableFuture.failedFuture(new java.util.NoSuchElementException("Player not found."));
        }
        Long lastAttempt = LAST_REFRESH_ATTEMPT.get(key);
        if (respectRetryCooldown && lastAttempt != null && now - lastAttempt < RETRY_COOLDOWN_MILLIS) {
            CachedProfile previous = CACHE.get(key);
            return previous != null ? CompletableFuture.completedFuture(previous.data())
                    : CompletableFuture.failedFuture(new IllegalStateException("Profile lookup is waiting for retry."));
        }
        LAST_REFRESH_ATTEMPT.put(key, now);
        return IN_FLIGHT.computeIfAbsent(key, ignored -> {
            CompletableFuture<AshfallApi.PlayerData> refresh = new CompletableFuture<>();
            long cacheGeneration = CACHE_GENERATION.get();
            long playerGeneration = playerCacheGeneration(key);
            try {
                PREFETCH_EXECUTOR.execute(() -> {
                    try {
                        AshfallApi.PlayerData data = AshfallApi.fetchPlayer(nickname);
                        saveIfCurrent(key, data, cacheGeneration, playerGeneration);
                        refresh.complete(data);
                    } catch (Exception exception) {
                        // Do not erase the last known-good profile on temporary API/network failures.
                        if (exception instanceof java.util.NoSuchElementException) {
                            NOT_FOUND_UNTIL.put(key, System.currentTimeMillis() + NOT_FOUND_MILLIS);
                        }
                        refresh.completeExceptionally(exception);
                    } finally {
                        IN_FLIGHT.remove(key, refresh);
                    }
                });
            } catch (java.util.concurrent.RejectedExecutionException exception) {
                IN_FLIGHT.remove(key, refresh);
                refresh.completeExceptionally(exception);
            }
            return refresh;
        });
    }

    private static void loadDiskCacheIntoMemory() {
        try {
            if (!Files.isDirectory(CACHE_DIRECTORY)) return;
            try (var files = Files.list(CACHE_DIRECTORY)) {
                files.filter(path -> path.getFileName().toString().endsWith(".json"))
                        .forEach(path -> {
                            String filename = path.getFileName().toString();
                            String key = filename.substring(0, filename.length() - 5);
                            if (key.matches("[a-z0-9_]{1,16}")) {
                                CachedProfile cached = readDiskCache(key);
                                if (cached != null) CACHE.putIfAbsent(key, cached);
                            }
                        });
            }
        } catch (IOException ignored) {
            // A missing/unreadable cache directory must not prevent profile lookup.
        }
    }

    private static CachedProfile readDiskCache(String key) {
        try {
            Path file = cacheFile(key);
            if (!Files.isRegularFile(file)) return null;
            CachedProfile cached = GSON.fromJson(Files.readString(file), CachedProfile.class);
            if (cached == null || cached.data() == null) return null;
            return cached;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static synchronized void writeDiskCache(String key, CachedProfile cached) {
        try {
            Files.createDirectories(CACHE_DIRECTORY);
            Path target = cacheFile(key);
            Path temporary = CACHE_DIRECTORY.resolve(key + ".json.tmp");
            Files.writeString(temporary, GSON.toJson(cached));
            try {
                Files.move(temporary, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ignored) {
            // The in-memory cache remains available if disk caching is unavailable.
        }
    }

    /** Removes one player's cached tier profile and prevents in-flight requests from restoring it. */
    public static synchronized void clearPlayerCache(String nickname) {
        if (nickname == null || nickname.isBlank()) return;
        String key = nickname.trim().toLowerCase(Locale.ROOT);
        PLAYER_CACHE_GENERATIONS.computeIfAbsent(key, ignored -> new AtomicLong()).incrementAndGet();
        CACHE.remove(key);
        IN_FLIGHT.remove(key);
        SEARCH_IN_FLIGHT.remove(key);
        LAST_REFRESH_ATTEMPT.remove(key);
        try {
            Files.deleteIfExists(cacheFile(key));
            Files.deleteIfExists(CACHE_DIRECTORY.resolve(key + ".json.tmp"));
        } catch (IOException ignored) {
            // A missing/unavailable cache file does not affect the in-memory clear.
        }
    }

    /** Removes all cached Ashfall player profiles from memory and disk. */
    public static synchronized void clearCache() {
        CACHE_GENERATION.incrementAndGet();
        CACHE.clear();
        IN_FLIGHT.clear();
        SEARCH_IN_FLIGHT.clear();
        LAST_REFRESH_ATTEMPT.clear();
        try {
            if (Files.isDirectory(CACHE_DIRECTORY)) {
                try (var files = Files.list(CACHE_DIRECTORY)) {
                    files.filter(Files::isRegularFile).forEach(path -> {
                        try { Files.deleteIfExists(path); } catch (IOException ignored) {}
                    });
                }
            }
        } catch (IOException ignored) {
            // Cache clearing is best-effort if the game directory is temporarily unavailable.
        }
    }

    private static Path cacheFile(String key) {
        return CACHE_DIRECTORY.resolve(key + ".json");
    }
}
