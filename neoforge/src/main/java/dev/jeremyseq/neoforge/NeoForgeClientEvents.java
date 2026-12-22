package dev.jeremyseq.neoforge;

import dev.jeremyseq.DamageIndicators;
import dev.jeremyseq.config.ConfigScreen;
import dev.jeremyseq.damage_text.DamageTextRenderer;
import dev.jeremyseq.damage_text.HealthBarRenderer;
import dev.jeremyseq.overlays.DirectionalIndicatorImages;
import dev.jeremyseq.overlays.IndicatorOverlay;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

import java.util.function.Supplier;

@EventBusSubscriber(modid = DamageIndicators.MOD_ID, value = Dist.CLIENT)
public class NeoForgeClientEvents {

    public static void registerConfigScreen(ModContainer modContainer) {
        if (!ModList.get().isLoaded("cloth_config")) return;
        Supplier<IConfigScreenFactory> factory = () -> (container, modListScreen) -> ConfigScreen.create(modListScreen);
        modContainer.registerExtensionPoint(IConfigScreenFactory.class, factory);
    }

    @SubscribeEvent
    public static void onSubmitCustomGeometry(SubmitCustomGeometryEvent event) {
        Camera camera = Minecraft.getInstance().gameRenderer.mainCamera();
        DamageTextRenderer.render(event.getSubmitNodeCollector(), camera);
        HealthBarRenderer.render(event.getSubmitNodeCollector(), camera, event.getLevelRenderState().worldPartialTicks);
    }

    @EventBusSubscriber(modid = DamageIndicators.MOD_ID, value = Dist.CLIENT)
    public static class ModEventBus {
        @SubscribeEvent
        public static void registerOverlay(RegisterHudLayersEvent event) {
            event.registerAboveAll(
                    Identifier.fromNamespaceAndPath(DamageIndicators.MOD_ID, "damage_indicator"),
                    guiGraphics -> {
                        Window window = Minecraft.getInstance().getWindow();
                        IndicatorOverlay.render(guiGraphics, guiGraphics.deltaTracker().getGameTimeDeltaTicks(), window.getGuiScaledWidth(), window.getGuiScaledHeight());
                    }
            );
        }

        @SubscribeEvent
        public static void onAddReloadListeners(AddClientReloadListenersEvent event) {
            ResourceManagerReloadListener listener = DirectionalIndicatorImages::reload;
            event.addListener(
                    Identifier.fromNamespaceAndPath(DamageIndicators.MOD_ID, "directional_indicator_images"),
                    listener);
        }
    }
}