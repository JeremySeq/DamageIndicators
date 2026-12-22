package dev.jeremyseq.neoforge;

import dev.jeremyseq.config.AdBanner;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;

@Mod(dev.jeremyseq.DamageIndicators.MOD_ID)
public final class DamageIndicators {
    public DamageIndicators(IEventBus modBus, ModContainer modContainer) {
        if (FMLEnvironment.getDist() == Dist.DEDICATED_SERVER) return;
        dev.jeremyseq.DamageIndicators.init();
        NeoForgeClientEvents.registerConfigScreen(modContainer);
        AdBanner.modVersion = getModVersion();
        AdBanner.loader = "neoforge";
    }

    private static String getModVersion() {
        return ModList.get()
                .getModContainerById(dev.jeremyseq.DamageIndicators.MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("unknown");
    }
}