package org.demonz.dev.dzeconomy.adapter;

import org.demonz.dev.dzeconomy.adapter.impl.LegacyFeatureAdapter;
import org.demonz.dev.dzeconomy.adapter.impl.ModernFeatureAdapter;
import org.demonz.dev.dzeconomy.util.MinecraftVersion;

import java.util.logging.Logger;

public final class FeatureAdapterProvider {

    private static final Logger LOGGER = Logger.getLogger("DZEconomy");

    private FeatureAdapterProvider() {
        throw new UnsupportedOperationException("Utility class cannot be instantiated");
    }

    static FeatureAdapter detect() {
        MinecraftVersion version = MinecraftVersion.detect();
        if (version != null && version.isLegacyColorApi()) {
            LOGGER.info("Detected Minecraft " + version.getDisplayVersion()
                    + " - using legacy color/player adapter");
            return new LegacyFeatureAdapter();
        }
        if (version != null) {
            LOGGER.info("Detected Minecraft " + version.getDisplayVersion()
                    + " - using modern feature adapter");
        }
        return new ModernFeatureAdapter();
    }
}
