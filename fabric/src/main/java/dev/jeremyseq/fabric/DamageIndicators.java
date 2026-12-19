package dev.jeremyseq.fabric;

import dev.jeremyseq.config.AdBanner;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;

public final class DamageIndicators implements ModInitializer {
    @Override
    public void onInitialize() {
        // This code runs as soon as Minecraft is in a mod-load-ready state.
        // However, some things (like resources) may still be uninitialized.
        // Proceed with mild caution.

        // Run our common setup.

        AdBanner.modVersion = getModVersion();
        AdBanner.loader = "fabric";
    }

    private static String getModVersion() {
        return FabricLoader.getInstance()
                .getModContainer(dev.jeremyseq.DamageIndicators.MOD_ID)
                .map(container -> container.getMetadata().getVersion().getFriendlyString())
                .orElse("unknown");
    }
}
