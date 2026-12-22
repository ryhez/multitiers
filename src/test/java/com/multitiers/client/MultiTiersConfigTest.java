package com.multitiers.client;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.Gson;
import org.junit.jupiter.api.Test;

class MultiTiersConfigTest {
    private static MultiTiersConfig load(String json) {
        MultiTiersConfig config = new Gson().fromJson(json, MultiTiersConfig.class);
        config.normalize();
        return config;
    }

    @Test
    void oldSingleModeIsMigratedOnceSoAutoSticks() {
        MultiTiersConfig config = load("{\"leftTierlist\":\"MCTiers\",\"leftMode\":\"SWORD\"}");
        assertEquals("SWORD", config.leftModes.get("MCTiers"));
        config.leftModes.remove("MCTiers"); // the user picks AUTO
        config.normalize(); // runs on every save
        assertFalse(config.leftModes.containsKey("MCTiers"));
    }

    @Test
    void oldTabAndChatSwitchesBecomeDisplayChoices() {
        MultiTiersConfig config = load("{\"configVersion\":3,\"showTierInTab\":false,\"showTierInChat\":true}");
        assertEquals("off", config.tabDisplay);
        assertEquals("icon", config.chatDisplay);
    }

    @Test
    void interfaceStyleIsModernUntilChanged() {
        assertTrue(load("{\"configVersion\":4}").modernUi, "old file without the field");
        MultiTiersConfig config = load("{}");
        config.modernUi = false;
        assertFalse(load(new Gson().toJson(config)).modernUi);
    }

    @Test
    void renamesCisTiersAndReplacesUnknownValues() {
        MultiTiersConfig config = load("""
                {"configVersion":4,"leftModes":{"CisTiers":"AXE"},"leftPriorityOrder":["CisTiers"],
                 "displayedTier":null,"retiredVisual":"other"}
                """);
        assertEquals("AXE", config.leftModes.get("CISTiers"));
        assertEquals("CISTiers", config.leftPriorityOrder.get(0));
        assertEquals(MultiTiersConfig.defaultTierlists().size(), config.leftPriorityOrder.size());
        assertEquals("adaptive_highest", config.displayedTier);
        assertEquals("classic", config.retiredVisual);
    }
}
