package dev.jeremyseq.config;

import com.mojang.blaze3d.systems.RenderSystem;
import me.shedaniel.clothconfig2.api.AbstractConfigListEntry;
import me.shedaniel.clothconfig2.api.Tooltip;
import me.shedaniel.math.Point;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.NotNull;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Cloth config list entry that renders advertisement banner
 */
public class AdBannerEntry extends AbstractConfigListEntry<Object> {
    private int drawX, drawY, drawW, drawH;

    public AdBannerEntry() {
        super(Component.literal("Ad Banner"), false);
    }

    @Override
    public int getItemHeight() {
        return AdBanner.enabled ? AdBanner.height + 6 : 0;
    }

    @Override
    public void render(GuiGraphics g, int index, int top, int left, int width, int height,
                       int mouseX, int mouseY, boolean isSelected, float delta) {
        if (!AdBanner.enabled || (AdBanner.texture == null && (AdBanner.linkUrl == null || AdBanner.linkUrl.isEmpty()))) {
            return;
        }

        int h = Math.min(AdBanner.height, Math.max(12, height - 8));
        int w;
        if (AdBanner.loaded && AdBanner.texture != null && AdBanner.texHeight > 0) {
            w = Math.max(40, (int) ((float) AdBanner.texWidth * h / AdBanner.texHeight));
        } else {
            String label = firstNonEmpty(AdBanner.title, AdBanner.altText, "Ad");
            w = Math.max(60, Minecraft.getInstance().font.width(label) + 10);
        }
        w = Math.min(w, Math.max(40, width - 8));

        drawX = left + (width - w) / 2;
        drawY = top + 2;
        drawW = w;
        drawH = h;

        boolean hovered = isMouseInside(mouseX, mouseY, top, left, width, height);

        if (AdBanner.loaded && AdBanner.texture != null) {
            RenderSystem.enableBlend();
            RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
            g.blit(AdBanner.texture, drawX, drawY, 0, 0, drawW, drawH, drawW, drawH);
        } else {
            String label = firstNonEmpty(AdBanner.title, AdBanner.altText, "Ad");
            g.drawString(Minecraft.getInstance().font, label,
                    drawX + 4, drawY + (drawH - Minecraft.getInstance().font.lineHeight) / 2,
                    hovered ? 0xFFFFAA : 0xFFFFFF, true);
        }

        if (hovered) {
            g.renderOutline(drawX - 1, drawY - 1, drawW + 2, drawH + 2, 0xFFFFFFFF);
            String tip = firstNonEmpty(AdBanner.tooltip, AdBanner.altText, AdBanner.title, "Open link");
            addTooltip(Tooltip.of(new Point(mouseX, mouseY), Component.literal(tip)));
        }
    }

    @Override
    public boolean isMouseInside(int mouseX, int mouseY, int top, int left, int width, int height) {
        return mouseX >= drawX && mouseX < drawX + drawW && mouseY >= drawY && mouseY < drawY + drawH;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (AdBanner.enabled && button == 0 && AdBanner.linkUrl != null && !AdBanner.linkUrl.isEmpty()
                && isMouseInside((int) mouseX, (int) mouseY, 0, 0, 0, 0)) {
            String url = AdBanner.linkUrl;
            Screen returnTo = Minecraft.getInstance().screen;
            Minecraft.getInstance().setScreen(new ConfirmLinkScreen(open -> {
                if (open) Util.getPlatform().openUri(url);
                Minecraft.getInstance().setScreen(returnTo);
            }, url, true));
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public Object getValue() {
        return null;
    }

    @Override
    public Optional<Object> getDefaultValue() {
        return Optional.empty();
    }

    @Override
    public @NotNull List<? extends GuiEventListener> children() {
        return Collections.emptyList();
    }

    @Override
    public List<? extends NarratableEntry> narratables() {
        return Collections.emptyList();
    }

    private static String firstNonEmpty(String... values) {
        for (String v : values) {
            if (v != null && !v.isEmpty()) return v;
        }
        return "";
    }
}
