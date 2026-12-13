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

    public record TierlistData(Map<String, String> tiers, Map<String, String> peakTiers) {}
    public record PlayerData(String username, String uuid, String region, String country, String points,
                             Map<String, TierlistData> tierlists) {}

    public record TierlistResult(String name, TierlistData data) {}

    /** Fetches one tierlist independently. A missing tierlist (HTTP 404) is not fatal. */
    public static TierlistResult fetchTierlist(String nickname, String slug, String displayName) throws Exception {
        String safeName = nickname == null ? "" : nickname.trim();
        if (!isValidNickname(safeName)) throw new IllegalArgumentException("Invalid Minecraft username.");
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + slug + "/" + safeName))
                .timeout(Duration.ofSeconds(18))
                .header("Accept", "application/json")
                .GET().build();
        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 404) return null;
        if (response.statusCode() < 200 || response.statusCode() >= 300)
            throw new IllegalStateException(displayName + " API returned HTTP " + response.statusCode() + ".");
        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
        if (root.has("success") && root.get("success").isJsonPrimitive()
                && !root.get("success").getAsBoolean()) return null;

        JsonElement dataElement = root.has("data") ? root.get("data") : root;
        if (!dataElement.isJsonObject()) return null;
        JsonObject data = dataElement.getAsJsonObject();
        // "tiers" has every tier, retired ones (RLT2) included; "active_tiers" leaves them out.
        JsonElement tiersElement = firstObjectField(data, "tiers", "active_tiers");
        JsonElement peaksElement = firstObjectField(data,
                "peak_tiers", "peakTiers", "peak_rating", "peakRating", "peaks");
        Map<String, String> tiers = tiersElement != null && tiersElement.isJsonObject()
                ? readStringMap(tiersElement.getAsJsonObject()) : new LinkedHashMap<>();
        Map<String, String> peaks = peaksElement != null
                ? readStringMap(peaksElement.getAsJsonObject()) : new LinkedHashMap<>();
        if (tiers.isEmpty() && peaks.isEmpty()) return null;
        return new TierlistResult(displayName, new TierlistData(tiers, peaks));
    }

    public static PlayerData mergeProfiles(PlayerData base, PlayerData update) {
        if (base == null) return update;
        if (update == null) return base;
        Map<String, TierlistData> merged = new LinkedHashMap<>(base.tierlists());
        for (Map.Entry<String, TierlistData> entry : update.tierlists().entrySet()) {
            TierlistData old = merged.get(entry.getKey());
            TierlistData next = entry.getValue();
            if (old == null) merged.put(entry.getKey(), next);
            else {
                Map<String, String> tiers = new LinkedHashMap<>(old.tiers());
                tiers.putAll(next.tiers());
                Map<String, String> peaks = new LinkedHashMap<>(old.peakTiers());
                peaks.putAll(next.peakTiers());
                merged.put(entry.getKey(), new TierlistData(tiers, peaks));
            }
        }
        return new PlayerData(
                !update.username().isBlank() ? update.username() : base.username(),
                !"Unknown".equals(update.uuid()) ? update.uuid() : base.uuid(),
                !"Hidden".equals(update.region()) ? update.region() : base.region(),
                !"Hidden".equals(update.country()) ? update.country() : base.country(),
                !"-".equals(update.points()) ? update.points() : base.points(),
                merged);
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

    public static PlayerData fetchPlayer(String nickname) throws Exception {
        String safeName = nickname == null ? "" : nickname.trim();
        if (!isValidNickname(safeName)) {
            throw new IllegalArgumentException("Player does not exist: usernames may contain only letters, numbers, and underscores (1–16 characters).");
        }

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(BASE_URL + safeName))
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() == 404) throw new NoSuchElementException("Player not found.");
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Ashfall API returned HTTP " + response.statusCode() + ".");
        }

        JsonObject root = JsonParser.parseString(response.body()).getAsJsonObject();
        if (root.has("success") && root.get("success").isJsonPrimitive() && !root.get("success").getAsBoolean()) {
            throw new NoSuchElementException("Player not found.");
        }

        String username = root.has("username") && !root.get("username").isJsonNull()
                ? root.get("username").getAsString() : safeName;
        String uuid = root.has("uuid") && !root.get("uuid").isJsonNull()
                ? root.get("uuid").getAsString() : "Unknown";

        Map<String, TierlistData> tierlists = new LinkedHashMap<>();

        // Ashfall's response may wrap tierlists in one or more objects (for example
        // data.tierlists.MCTiers). Walk the full JSON tree instead of checking only
        // the immediate children of root.data, which silently missed nested tierlists.
        collectTierlists(root, tierlists);

        // Ashfall has returned these profile fields at different nesting levels over time.
        String region = readNestedText(root, "region", "Hidden");
        String country = readNestedText(root, "country", "Hidden");
        String points = readTotalPoints(root);

        if (tierlists.isEmpty()) {
            throw new IllegalStateException("Ashfall returned a player profile, but no supported tierlist objects were found.");
        }
        return new PlayerData(username, uuid, region, country, points, tierlists);
    }

    private static void collectTierlists(JsonElement element, Map<String, TierlistData> tierlists) {
        if (element == null || element.isJsonNull()) return;
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) collectTierlists(child, tierlists);
            return;
        }
        if (!element.isJsonObject()) return;

        JsonObject object = element.getAsJsonObject();
        collectNamedChildren(object, tierlists);
    }

    private static void collectNamedChildren(JsonObject object, Map<String, TierlistData> tierlists) {
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            JsonElement child = entry.getValue();
            if (child == null || !child.isJsonObject()) {
                collectTierlists(child, tierlists);
                continue;
            }

            JsonObject section = child.getAsJsonObject();
            JsonElement tiersElement = firstObjectField(section, "tiers", "active_tiers");
            if (tiersElement != null && tiersElement.isJsonObject()) {
                Map<String, String> tiers = readStringMap(tiersElement.getAsJsonObject());
                JsonElement peaksElement = firstObjectField(section,
                        "peak_tiers", "peakTiers", "peak_rating", "peakRating", "peaks");
                Map<String, String> peaks = peaksElement == null
                        ? new LinkedHashMap<>()
                        : readStringMap(peaksElement.getAsJsonObject());
                String name = prettyName(entry.getKey());
                if (!tiers.isEmpty() || !peaks.isEmpty()) {
                    TierlistData candidate = new TierlistData(tiers, peaks);
                    // Prefer the version with more tier values if duplicate wrapper paths
                    // expose the same tierlist more than once.
                    TierlistData previous = tierlists.get(name);
                    if (previous == null || candidate.tiers().size() > previous.tiers().size()
                            || (candidate.tiers().size() == previous.tiers().size()
                            && candidate.peakTiers().size() > previous.peakTiers().size())) {
                        tierlists.put(name, candidate);
                    }
                }
            } else {
                collectTierlists(child, tierlists);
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

    private static String readNestedText(JsonObject root, String key, String defaultValue) {
        JsonElement value = findNestedValue(root, key);
        if (value == null || value.isJsonNull() || !value.isJsonPrimitive()) return defaultValue;
        String text = value.getAsString().trim();
        return text.isEmpty() || text.equalsIgnoreCase("null") ? defaultValue : text;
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

    private static String prettyName(String raw) {
        return switch (raw.toLowerCase(Locale.ROOT)) {
            case "cistiers" -> "CISTiers";
            case "atiers" -> "ATiers";
            case "mytiers" -> "MyTiers";
            case "pvphq" -> "PvPHQ";
            case "pvptiers" -> "PvPTiers";
            case "mcpvp" -> "MCPvP";
            case "subtiers" -> "Subtiers";
            case "novatiers" -> "NovaTiers";
            case "mctiers" -> "MCTiers";
            default -> raw;
        };
    }
}
