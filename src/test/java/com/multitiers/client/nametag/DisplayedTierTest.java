package com.multitiers.client.nametag;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import com.multitiers.client.AshfallApi.PlayerData;
import com.multitiers.client.AshfallApi.TierlistData;
import com.multitiers.client.MultiTiersConfig;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DisplayedTierTest {
    private static final PlayerData PLAYER = new PlayerData("Tester", "Unknown", "Hidden", "Hidden", "-", Map.of(
            "MCTiers", new TierlistData(Map.of("axe", "LT4", "uhc", "HT3"), Map.of("axe", "LT2")),
            "PvPTiers", new TierlistData(Map.of("sword", "LT1"), Map.of())));
    private MultiTiersConfig config;

    @BeforeEach
    void useDefaultConfig() throws Exception {
        config = new Gson().fromJson("{}", MultiTiersConfig.class);
        config.normalize();
        // Tier colors are read from the shared config, which otherwise loads from the game folder.
        var instance = MultiTiersConfig.class.getDeclaredField("INSTANCE");
        instance.setAccessible(true);
        instance.set(null, config);
    }

    private String shown(String policy, String mode, Predicate<TierNametagDecorator.TierDisplay> allowed) {
        config.displayedTier = policy;
        var display = TierNametagDecorator.findByPriority(PLAYER, List.of("MCTiers", "PvPTiers"),
                Map.of("MCTiers", mode, "PvPTiers", mode), Map.of(), config, allowed);
        return display == null ? null : display.tierlist() + " " + display.tier() + (display.peak() ? "^" : "");
    }

    @Test
    void eachPolicyPicksItsTier() {
        assertEquals("PvPTiers LT1", shown("selected", "sword", d -> true));
        assertNull(shown("selected", "mace", d -> true));
        assertEquals("MCTiers HT3", shown("adaptive_highest", "sword", d -> true));
        assertEquals("PvPTiers LT1", shown("absolute_highest", "axe", d -> true));
    }

    @Test
    void peakIsMarkedOnlyWhenHigher() {
        assertEquals("MCTiers LT4", shown("selected", "axe", d -> true));
        config.showPeakTierInNametag = true;
        assertEquals("MCTiers LT2^", shown("selected", "axe", d -> true));
        assertEquals("MCTiers HT3", shown("selected", "uhc", d -> true));
    }

    @Test
    void skippedTierFallsToTheNextChoice() {
        assertEquals("MCTiers LT4", shown("adaptive_highest", "uhc", d -> !d.tier().equals("HT3")));
    }

    @Test
    void chatFindsAWholeNameAfterALongerWord() {
        var names = ChatMessageDecorator.Names.of(List.of("Other", "Tester", ".Steve", "Steve"));
        assertEquals(new ChatMessageDecorator.Found(8, "Tester"), ChatMessageDecorator.findFirst("Tester2 tester: hi Other", names));
        assertNull(ChatMessageDecorator.findFirst("Tester2: hi", names));
        // A Bedrock name wins over the Java player with the same letters.
        assertEquals(new ChatMessageDecorator.Found(1, ".Steve"), ChatMessageDecorator.findFirst("<.Steve> hi", names));
        assertEquals(new ChatMessageDecorator.Found(1, "Steve"), ChatMessageDecorator.findFirst("<Steve", names));
    }

    @Test
    void labelsFindEveryWholeName() {
        var names = Map.of("steve", "Steve", "steve_2", "Steve_2");
        assertEquals(List.of(new NametagTextDecorator.Match(1, 8, "Steve_2"), new NametagTextDecorator.Match(10, 15, "Steve")),
                NametagTextDecorator.findNames("[STEVE_2] steve xSteve", names));
    }
}
