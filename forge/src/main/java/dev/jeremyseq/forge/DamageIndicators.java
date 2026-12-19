package dev.jeremyseq.forge;

import dev.jeremyseq.config.AdBanner;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;

@Mod(dev.jeremyseq.DamageIndicators.MOD_ID)
public final class DamageIndicators {
    public DamageIndicators(FMLJavaModLoadingContext context) {
        if (FMLEnvironment.dist == Dist.DEDICATED_SERVER) return;
        dev.jeremyseq.DamageIndicators.init();
        ForgeClientEvents.registerConfigScreen(context);
        AdBanner.modVersion = getModVersion();
        AdBanner.loader = "forge";
    }

    private static String getModVersion() {
        return ModList.get()
                .getModContainerById(dev.jeremyseq.DamageIndicators.MOD_ID)
                .map(container -> container.getModInfo().getVersion().toString())
                .orElse("unknown");
    }
}
