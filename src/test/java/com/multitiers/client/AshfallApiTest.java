package com.multitiers.client;

import static org.junit.jupiter.api.Assertions.*;

import com.multitiers.client.AshfallApi.FetchedPlayer;
import com.multitiers.client.AshfallApi.PlayerData;
import com.multitiers.client.AshfallApi.TierlistData;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AshfallApiTest {
    private static TierlistData tiers(String mode, String tier) {
        return new TierlistData(Map.of(mode, tier), Map.of());
    }

    private static PlayerData player(Map<String, TierlistData> tierlists) {
        return new PlayerData("Tester", "Unknown", "Hidden", "Hidden", "-", tierlists);
    }

    @Test
    void readsRetiredTiersFromBothPlacesTheApiPutsThem() {
        PlayerData data = AshfallApi.parsePlayer("""
                {"username":"Tester","tierlists":{
                  "MCTiers":{"tiers":{"sword":"RLT2","axe":"LT3"},"active_tiers":{"axe":"LT3"},"region":"EU"},
                  "Subtiers":{"tiers":{"bow":"HT4"},"retired_tiers":{"speed":"RLT2","bow":"RLT1"},"region":"??"}}}
                """, "tester").data();
        assertEquals("Tester", data.username());
        assertEquals(Map.of("sword", "RLT2", "axe", "LT3"), data.tierlists().get("MCTiers").tiers());
        assertEquals(Map.of("bow", "HT4", "speed", "RLT2"), data.tierlists().get("Subtiers").tiers());
    }

    @Test
    void unknownRegionDoesNotHideAKnownOne() {
        PlayerData data = AshfallApi.parsePlayer("""
                {"Subtiers":{"tiers":{"bow":"HT4"},"region":"??"},"MCTiers":{"tiers":{"axe":"LT3"},"region":"EU"}}
                """, "tester").data();
        assertEquals("EU", data.region());
    }

    @Test
    void tellsAbsentTierlistsFromOnesThatFailed() {
        FetchedPlayer fetched = AshfallApi.parsePlayer("""
                {"MCTiers":{"error":"Player not found in MCTiers"},
                 "PvPHQ":{"error":"Player not found in PvPHQ","error_code":404},
                 "ATiers":{"error":"Request timed out"},
                 "MyTiers":{"tiers":{}}}
                """, "Tester");
        assertEquals(Set.of("ATiers"), fetched.unavailable());
        assertTrue(fetched.data().tierlists().isEmpty());
    }

    @Test
    void unknownPlayerIsAnEmptyProfileAndOtherFailuresThrow() {
        FetchedPlayer missing = AshfallApi.parsePlayer("{\"success\":false,\"message\":\"Player not found\"}", "Tester");
        assertTrue(missing.data().tierlists().isEmpty());
        assertTrue(missing.unavailable().isEmpty());
        assertThrows(IllegalStateException.class,
                () -> AshfallApi.parsePlayer("{\"success\":false,\"message\":\"Internal error\"}", "Tester"));
        assertThrows(IllegalStateException.class, () -> AshfallApi.parsePlayer("{}", "Tester"));
    }

    @Test
    void mergeKeepsOldTiersOnlyForTierlistsThatFailed() {
        PlayerData old = player(Map.of("MCTiers", tiers("axe", "LT3"), "ATiers", tiers("uhc", "HT4"), "PvPHQ", tiers("smp", "LT5")));
        FetchedPlayer fetched = new FetchedPlayer(player(Map.of("MCTiers", tiers("sword", "LT2"))), Set.of("ATiers"));
        assertEquals(Map.of("MCTiers", tiers("sword", "LT2"), "ATiers", tiers("uhc", "HT4")),
                AshfallApi.mergeProfiles(old, fetched).tierlists());
    }

    @Test
    void sanitizeRenamesOldTierlistsAndFillsGaps() {
        Map<String, TierlistData> saved = new LinkedHashMap<>();
        saved.put("CisTiers", tiers("axe", "LT3"));
        saved.put("CISTiers", tiers("axe", "LT2"));
        Map<String, String> withNull = new HashMap<>();
        withNull.put("uhc", null);
        saved.put("ATiers", new TierlistData(withNull, null));
        saved.put("MyTiers", null);
        PlayerData clean = AshfallApi.sanitize(new PlayerData(null, null, null, null, null, saved), "tester");
        assertEquals("tester", clean.username());
        assertEquals("Hidden", clean.region());
        assertEquals(Map.of("CISTiers", tiers("axe", "LT2"), "ATiers", new TierlistData(Map.of(), Map.of())), clean.tierlists());
    }
}
