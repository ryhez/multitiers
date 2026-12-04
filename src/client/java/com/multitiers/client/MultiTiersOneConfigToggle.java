package com.multitiers.client;

import org.polyfrost.oneconfig.api.toggle.v1.ModToggle;

/**
 * On/off switch on the MultiTiers card in OneConfig / OneClient's mod menu; it turns tier tags on or off.
 * Loaded only through the "oneconfig:toggle" entrypoint, so the mod runs fine without OneConfig.
 * The card itself and its config screen come from the "modmenu" entrypoint, which OneConfig reads too.
 */
public final class MultiTiersOneConfigToggle implements ModToggle {
    @Override
    public boolean isEnabled() {
        return MultiTiersConfig.get().tierTaggerEnabled;
    }

    @Override
    public void setEnabled(boolean enabled) {
        MultiTiersConfig config = MultiTiersConfig.get();
        config.tierTaggerEnabled = enabled;
        config.save();
    }
}
