package com.multitiers.client;

import com.google.gson.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;

public final class AshfallApi {
    private static final String BASE_URL = "https://ashfall.pw/api/player/";
    private static final HttpClient CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private AshfallApi() {}

    public record TierlistData(Map<String, String> tiers, Map<String, String> peakTiers) {
        boolean isEmpty() { return tiers.isEmpty() && peakTiers.isEmpty(); }
    }
    public record PlayerData(String username, String uuid, String region, String country, String points,
                             Map<String, TierlistData> tierlists) {}

    /** A parsed profile, plus the tierlists Ashfall could not load this time (unknown, not absent). */
    public record FetchedPlayer(PlayerData data, Set<String> unavailable) {}

    /** Thrown for HTTP 429 and, without sending anything, until the wait it asked for is over. */
    public static final class RateLimitedException extends RuntimeException {
        RateLimitedException(long waitMillis) {
            super("Ashfall is limiting requests. Try again in " + Math.max(1, (waitMillis + 999) / 1000) + " s.");
        }
    }

    // Ashfall allows 30 requests a minute and reports what is left in the Ratelimit-* headers.
    // Background lookups stop while this many are left, so a manual search still gets through.
    private static final int SEARCH_RESERVE = 5;
    private static final long DEFAULT_PAUSE_SECONDS = 60;
    private static volatile long pausedUntil;
    private static volatile long backgroundPausedUntil;

    /** True while background lookups must wait; one shared pause instead of a wait per player. */
    public static boolean isBackgroundPaused() {
        return System.currentTimeMillis() < Math.max(pausedUntil, backgroundPausedUntil);
    }

    private static HttpResponse<String> send(String path, int timeoutSeconds) throws Exception {
        long wait = pausedUntil - System.currentTimeMillis();
        if (wait > 0) throw new RateLimitedException(wait);
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + path))
                .timeout(Duration.ofSeconds(timeoutSeconds))
                .header("Accept", "application/json")
                .GET().build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        long reset = headerSeconds(response, "Ratelimit-Reset", DEFAULT_PAUSE_SECONDS);
        if (response.statusCode() == 429) {
            long pause = headerSeconds(response, "Retry-After", reset) * 1000;
            pausedUntil = System.currentTimeMillis() + pause;
            throw new RateLimitedException(pause);
        }
        if (headerSeconds(response, "Ratelimit-Remaining", Long.MAX_VALUE) <= SEARCH_RESERVE) {
            backgroundPausedUntil = System.currentTimeMillis() + reset * 1000;
        }
        return response;
    }

    /** A whole number of 0 to 300 from a header, or the fallback when it is missing or not a number. */
    private static long headerSeconds(HttpResponse<?> response, String name, long fallback) {
        try {
            return response.headers().firstValue(name)
                    .map(value -> Math.clamp(Long.parseLong(value.trim()), 0L, 300L)).orElse(fallback);
        } catch (NumberFormatException exception) {
            return fallback;
        }
    }

    /** Fetches one tierlist independently. Null means the player is not on it. */
    public static TierlistData fetchTierlist(String nickname, String displayName) throws Exception {
        if (!isValidNickname(nickname)) throw new IllegalArgumentException("Invalid Minecraft username.");
        HttpResponse<String> response = send(displayName.toLowerCase(Locale.ROOT) + "/" + nickname, 18);
        if (response.statusCode() == 404) return null;
        if (response.statusCode() < 200 || response.statusCode() >= 300)
            throw new IllegalStateException(displayName + " API returned HTTP " + response.statusCode() + ".");
        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
        JsonElement data = root.has("data") ? root.get("data") : root;
        if (!data.isJsonObject()) return null;
        TierlistData tierlist = readTierlist(data.getAsJsonObject());
        return tierlist == null || tierlist.isEmpty() ? null : tierlist;
    }

    /** The tiers in one tierlist section, or null when the object is not a tierlist section. */
    private static TierlistData readTierlist(JsonObject section) {
        // "tiers" has every tier, retired ones (RLT2) included; "active_tiers" leaves them out.
        JsonElement tiersElement = firstObjectField(section, "tiers", "active_tiers");
        if (tiersElement == null) return null;
        Map<String, String> tiers = readStringMap(tiersElement.getAsJsonObject());
        // Subtiers is the exception: its retired tiers are only in "retired_tiers".
        JsonElement retired = firstObjectField(section, "retired_tiers");
        if (retired != null) readStringMap(retired.getAsJsonObject()).forEach(tiers::putIfAbsent);
        JsonElement peaks = firstObjectField(section, "peak_tiers", "peakTiers", "peak_rating", "peakRating", "peaks");
        return new TierlistData(tiers, peaks == null ? new LinkedHashMap<>() : readStringMap(peaks.getAsJsonObject()));
    }

    /**
     * The fetched profile, with only the tierlists Ashfall could not load taken from the old one.
     * A tierlist or mode that is gone from a successful answer is gone from the result too.
     */
    static PlayerData mergeProfiles(PlayerData old, FetchedPlayer fetched) {
        PlayerData fresh = fetched.data();
        if (old == null) return fresh;
        Map<String, TierlistData> merged = new LinkedHashMap<>(fresh.tierlists());
        for (String name : fetched.unavailable()) {
            TierlistData kept = old.tierlists().get(name);
            if (kept != null) merged.putIfAbsent(name, kept);
        }
        return new PlayerData(fresh.username(),
                !"Unknown".equals(fresh.uuid()) ? fresh.uuid() : old.uuid(),
                !"Hidden".equals(fresh.region()) ? fresh.region() : old.region(),
                !"Hidden".equals(fresh.country()) ? fresh.country() : old.country(),
                !"-".equals(fresh.points()) ? fresh.points() : old.points(),
                merged);
    }

    /** Replaces one tierlist; null data means the player is not on it. */
    static PlayerData withTierlist(PlayerData player, String name, TierlistData data) {
        Map<String, TierlistData> tierlists = new LinkedHashMap<>(player.tierlists());
        if (data == null) tierlists.remove(name);
        else tierlists.put(name, data);
        return new PlayerData(player.username(), player.uuid(), player.region(), player.country(),
                player.points(), tierlists);
    }

    static PlayerData emptyPlayer(String nickname) {
        return new PlayerData(nickname, "Unknown", "Hidden", "Hidden", "-", new LinkedHashMap<>());
    }

    /** A profile read from disk with missing parts filled in and old tierlist names (CisTiers) renamed. */
    static PlayerData sanitize(PlayerData saved, String nickname) {
        Map<String, TierlistData> tierlists = new LinkedHashMap<>();
        if (saved.tierlists() != null) saved.tierlists().forEach((name, data) -> {
            if (name == null || data == null) return;
            TierlistData clean = new TierlistData(withoutNulls(data.tiers()), withoutNulls(data.peakTiers()));
            String pretty = prettyName(name);
            // If a file has both spellings, the current one wins.
            if (name.equals(pretty)) tierlists.put(pretty, clean);
            else tierlists.putIfAbsent(pretty, clean);
        });
        return new PlayerData(Objects.requireNonNullElse(saved.username(), nickname),
                Objects.requireNonNullElse(saved.uuid(), "Unknown"),
                Objects.requireNonNullElse(saved.region(), "Hidden"),
                Objects.requireNonNullElse(saved.country(), "Hidden"),
                Objects.requireNonNullElse(saved.points(), "-"), tierlists);
    }

    private static Map<String, String> withoutNulls(Map<String, String> values) {
        Map<String, String> result = new LinkedHashMap<>();
        if (values != null) values.forEach((key, value) -> { if (key != null && value != null) result.put(key, value); });
        return result;
    }

    public static boolean isValidNickname(String nickname) {
        // Runs for every nametag every frame: a plain loop instead of a regex matcher.
        if (nickname == null || nickname.isEmpty() || nickname.length() > 16) return false;
        for (int i = 0; i < nickname.length(); i++) {
            char c = nickname.charAt(i);
            if (!(c == '_' || (c >= '0' && c <= '9') || (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'))) return false;
        }
        return true;
    }

    /** The whole profile in one request. A player on no tierlist is a normal, empty result. */
    public static FetchedPlayer fetchPlayer(String nickname) throws Exception {
        if (!isValidNickname(nickname)) {
            throw new IllegalArgumentException("Player does not exist: usernames may contain only letters, numbers, and underscores (1–16 characters).");
        }
        HttpResponse<String> response = send(nickname, 15);
        if (response.statusCode() == 404) return new FetchedPlayer(emptyPlayer(nickname), Set.of());
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Ashfall API returned HTTP " + response.statusCode() + ".");
        }
        return parsePlayer(response.body(), nickname);
    }

    static FetchedPlayer parsePlayer(String body, String nickname) {
        JsonObject root = JsonParser.parseString(body).getAsJsonObject();
        if (root.has("success") && root.get("success").isJsonPrimitive() && !root.get("success").getAsBoolean()) {
            if (isNotFound(root, "message")) return new FetchedPlayer(emptyPlayer(nickname), Set.of());
            throw new IllegalStateException("Ashfall could not load this player.");
        }
        String username = root.has("username") && !root.get("username").isJsonNull()
                ? root.get("username").getAsString() : nickname;
        String uuid = root.has("uuid") && !root.get("uuid").isJsonNull()
                ? root.get("uuid").getAsString() : "Unknown";

        Map<String, TierlistData> tierlists = new LinkedHashMap<>();
        Set<String> absent = new HashSet<>();
        Set<String> unavailable = new HashSet<>();
        // Ashfall's response may wrap tierlists in one or more objects (for example
        // data.tierlists.MCTiers), so the full JSON tree is walked.
        collectTierlists(root, tierlists, absent, unavailable);
        if (tierlists.isEmpty() && absent.isEmpty() && unavailable.isEmpty()) {
            throw new IllegalStateException("Ashfall returned a player profile, but no supported tierlist objects were found.");
        }
        tierlists.values().removeIf(TierlistData::isEmpty);

        // Ashfall has returned these profile fields at different nesting levels over time.
        return new FetchedPlayer(new PlayerData(username, uuid, readNestedText(root, "region", "Hidden"),
                readNestedText(root, "country", "Hidden"), readTotalPoints(root), tierlists), unavailable);
    }

    /** "Player not found in ..." means the player is not on that tierlist; other errors mean it failed to load. */
    private static boolean isNotFound(JsonObject section, String messageField) {
        JsonElement code = section.get("error_code");
        if (code != null && code.isJsonPrimitive() && code.getAsString().equals("404")) return true;
        JsonElement message = section.get(messageField);
        return message != null && message.isJsonPrimitive()
                && message.getAsString().toLowerCase(Locale.ROOT).contains("not found");
    }

    private static void collectTierlists(JsonElement element, Map<String, TierlistData> tierlists,
                                         Set<String> absent, Set<String> unavailable) {
        if (element == null) return;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) collectTierlists(child, tierlists, absent, unavailable);
            return;
        }
        if (!element.isJsonObject()) return;
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            JsonElement child = entry.getValue();
            String name = prettyName(entry.getKey());
            TierlistData candidate = child.isJsonObject() ? readTierlist(child.getAsJsonObject()) : null;
            if (candidate != null) {
                // Prefer the version with more tier values if duplicate wrapper paths
                // expose the same tierlist more than once.
                TierlistData previous = tierlists.get(name);
                if (previous == null || candidate.tiers().size() > previous.tiers().size()
                        || (candidate.tiers().size() == previous.tiers().size()
                        && candidate.peakTiers().size() > previous.peakTiers().size())) {
                    tierlists.put(name, candidate);
                }
            } else if (TIERLISTS.contains(name) && child.isJsonObject() && child.getAsJsonObject().has("error")) {
                (isNotFound(child.getAsJsonObject(), "error") ? absent : unavailable).add(name);
            } else {
                collectTierlists(child, tierlists, absent, unavailable);
            }
        }
    }

    private static JsonElement getFieldIgnoreCase(JsonObject object, String wanted) {
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(wanted)) return entry.getValue();
        }
        return null;
    }

    private static JsonElement firstObjectField(JsonObject object, String... keys) {
        for (String key : keys) {
            JsonElement value = getFieldIgnoreCase(object, key);
            if (value != null && value.isJsonObject()) return value;
        }
        return null;
    }

    private static String readNestedText(JsonElement element, String key, String defaultValue) {
        if (element.isJsonObject()) {
            JsonElement value = element.getAsJsonObject().get(key);
            if (value != null && value.isJsonPrimitive()) {
                String text = value.getAsString().trim();
                // Subtiers answers "??" for an unknown region while another tierlist may know it.
                if (!text.isEmpty() && !text.equalsIgnoreCase("null") && !text.equals("??")) return text;
            }
            for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
                String found = readNestedText(entry.getValue(), key, null);
                if (found != null) return found;
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                String found = readNestedText(child, key, null);
                if (found != null) return found;
            }
        }
        return defaultValue;
    }

    private static JsonElement findNestedValue(JsonElement element, String key) {
        if (element == null || element.isJsonNull()) return null;
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has(key) && !object.get(key).isJsonNull()) return object.get(key);
            for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
                JsonElement found = findNestedValue(entry.getValue(), key);
                if (found != null) return found;
            }
        } else if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                JsonElement found = findNestedValue(child, key);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static String readTotalPoints(JsonObject root) {
        String[] keys = {"points", "subpoints", "active_points"};
        java.math.BigDecimal total = java.math.BigDecimal.ZERO;
        boolean foundAny = false;
        for (String key : keys) {
            JsonElement value = findNestedValue(root, key);
            if (value == null || value.isJsonNull() || !value.isJsonPrimitive()) continue;
            try {
                String raw = value.getAsString().trim().replace(",", "");
                if (raw.isEmpty()) continue;
                total = total.add(new java.math.BigDecimal(raw));
                foundAny = true;
            } catch (NumberFormatException ignored) {
                // Ignore non-numeric point values rather than displaying a misleading total.
            }
        }
        return foundAny ? total.stripTrailingZeros().toPlainString() : "-";
    }

    private static Map<String, String> readStringMap(JsonObject object) {
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            if (entry.getValue() == null || entry.getValue().isJsonNull()
                    || !entry.getValue().isJsonPrimitive()) continue;
            String value = entry.getValue().getAsString().trim();
            if (value.isEmpty() || value.equalsIgnoreCase("UNRANKED")) continue;
            values.put(entry.getKey(), value);
        }
        return values;
    }

    /** Every tierlist of the API, as profiles name them; the lower-case name is the API path. */
    static final List<String> TIERLISTS = List.of("CISTiers", "ATiers", "MyTiers", "PvPHQ", "PvPTiers",
            "MCPvP", "Subtiers", "NovaTiers", "MCTiers");

    private static String prettyName(String raw) {
        for (String name : TIERLISTS) if (name.equalsIgnoreCase(raw)) return name;
        return raw;
    }
}
