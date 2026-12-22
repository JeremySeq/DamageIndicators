package dev.jeremyseq.config;

import dev.jeremyseq.damage_text.HealthBarRenderer;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import me.shedaniel.clothconfig2.gui.ClothConfigScreen;
import me.shedaniel.clothconfig2.gui.widget.SearchFieldEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class ConfigScreen {

    public static final String AD_URL = "https://ads.jeremyseq.dev/main.json";

    private static void addBanner(ConfigCategory category) {
        category.addEntry(new AdBannerEntry());
    }

    public static Screen create(Screen parent) {
        AdBanner.fetchIfNeeded(AD_URL);
        DamageIndicatorsConfig cfg = DamageIndicatorsConfig.INSTANCE;

        ConfigBuilder builder = ConfigBuilder.create().setParentScreen(parent).setTitle(Component.literal("JeremySeq's Damage Indicators"));
        builder.setSavingRunnable(DamageIndicatorsConfig::save);

        // remove cloth config search bar
        builder.setAfterInitConsumer(screen -> {
            if (screen instanceof ClothConfigScreen cloth) {
                cloth.listWidget.children().removeIf(entry -> (Object) entry instanceof SearchFieldEntry);
            }
        });

        ConfigEntryBuilder eb = builder.entryBuilder();

        ConfigCategory directional = builder.getOrCreateCategory(Component.literal("Directional Indicator"));
        addBanner(directional);
        directional.addEntry(eb.startBooleanToggle(Component.literal("Enable directional indicator"), cfg.enableDirectionalIndicator)
                .setDefaultValue(true)
                .setSaveConsumer(v -> cfg.enableDirectionalIndicator = v)
                .build());
        directional.addEntry(eb.startStrField(Component.literal("Texture (0 or 1)"), cfg.directionalIndicatorTexture)
                .setDefaultValue("0")
                .setSaveConsumer(v -> cfg.directionalIndicatorTexture = v)
                .build());
        directional.addEntry(eb.startIntField(Component.literal("Distance from center"), cfg.directionalIndicatorDistance)
                .setDefaultValue(0)
                .setSaveConsumer(v -> cfg.directionalIndicatorDistance = v)
                .build());
        directional.addEntry(eb.startStrField(Component.literal("Color (hex)"), cfg.directionalIndicatorColor)
                .setDefaultValue("#CE0025")
                .setSaveConsumer(v -> cfg.directionalIndicatorColor = v)
                .build());
        directional.addEntry(eb.startIntSlider(Component.literal("Alpha"), cfg.directionalIndicatorAlpha, 0, 255)
                .setDefaultValue(255)
                .setSaveConsumer(v -> cfg.directionalIndicatorAlpha = v)
                .build());
        directional.addEntry(eb.startBooleanToggle(Component.literal("Fade out"), cfg.enableFadeOut)
                .setDefaultValue(true)
                .setSaveConsumer(v -> cfg.enableFadeOut = v)
                .build());
        directional.addEntry(eb.startIntField(Component.literal("Indicate time (ticks)"), cfg.indicateTime)
                .setDefaultValue(25)
                .setMin(1)
                .setSaveConsumer(v -> cfg.indicateTime = v)
                .build());

        ConfigCategory hitmarker = builder.getOrCreateCategory(Component.literal("Hit Marker"));
        addBanner(hitmarker);
        hitmarker.addEntry(eb.startBooleanToggle(Component.literal("Enable hit marker"), cfg.enableHitmarker)
                .setDefaultValue(true)
                .setSaveConsumer(v -> cfg.enableHitmarker = v)
                .build());
        hitmarker.addEntry(eb.startIntField(Component.literal("Duration (ticks)"), cfg.hitmarkerDuration)
                .setDefaultValue(5)
                .setMin(1)
                .setSaveConsumer(v -> cfg.hitmarkerDuration = v)
                .build());
        hitmarker.addEntry(eb.startIntField(Component.literal("Size"), cfg.hitmarkerSize)
                .setDefaultValue(10)
                .setMin(1)
                .setSaveConsumer(v -> cfg.hitmarkerSize = v)
                .build());
        hitmarker.addEntry(eb.startFloatField(Component.literal("Thickness"), cfg.hitmarkerThickness)
                .setDefaultValue(1.75f)
                .setMin(0.1f)
                .setSaveConsumer(v -> cfg.hitmarkerThickness = v)
                .build());
        hitmarker.addEntry(eb.startIntField(Component.literal("Gap"), cfg.hitmarkerGap)
                .setDefaultValue(3)
                .setMin(0)
                .setSaveConsumer(v -> cfg.hitmarkerGap = v)
                .build());
        hitmarker.addEntry(eb.startStrField(Component.literal("Color (hex)"), cfg.hitmarkerColor)
                .setDefaultValue("#FFFFFF")
                .setSaveConsumer(v -> cfg.hitmarkerColor = v)
                .build());
        hitmarker.addEntry(eb.startStrField(Component.literal("Crit color (hex)"), cfg.hitmarkerCritColor)
                .setDefaultValue("#FFFF00")
                .setSaveConsumer(v -> cfg.hitmarkerCritColor = v)
                .build());
        hitmarker.addEntry(eb.startStrField(Component.literal("Kill color (hex)"), cfg.hitmarkerKillColor)
                .setDefaultValue("#FF0000")
                .setSaveConsumer(v -> cfg.hitmarkerKillColor = v)
                .build());

        ConfigCategory damageText = builder.getOrCreateCategory(Component.literal("Damage Text"));
        addBanner(damageText);
        damageText.addEntry(eb.startBooleanToggle(Component.literal("Enable damage text"), cfg.enableDamageText)
                .setDefaultValue(true)
                .setSaveConsumer(v -> cfg.enableDamageText = v)
                .build());

        ConfigCategory healthBar = builder.getOrCreateCategory(Component.literal("Health Bar"));
        addBanner(healthBar);
        healthBar.addEntry(eb.startBooleanToggle(Component.literal("Enable health bar"), cfg.enableHealthBars)
                .setDefaultValue(false)
                .setSaveConsumer(v -> cfg.enableHealthBars = v)
                .build());
        healthBar.addEntry(eb.startBooleanToggle(Component.literal("Only show target"), cfg.onlyShowTargetHealthBar)
                .setDefaultValue(true)
                .setSaveConsumer(v -> cfg.onlyShowTargetHealthBar = v)
                .build());
        healthBar.addEntry(eb.startBooleanToggle(Component.literal("Show health values"), cfg.showHealthNumbers)
                .setDefaultValue(true)
                .setSaveConsumer(v -> cfg.showHealthNumbers = v)
                .build());
        HealthBarRenderer.HealthBarStyle currentStyle;
        try {
            currentStyle = HealthBarRenderer.HealthBarStyle.valueOf(String.valueOf(cfg.healthBarStyle).toUpperCase().trim());
        } catch (Exception e) {
            currentStyle = HealthBarRenderer.HealthBarStyle.ROUNDED;
        }
        healthBar.addEntry(eb.startEnumSelector(Component.literal("Style"), HealthBarRenderer.HealthBarStyle.class, currentStyle)
                .setDefaultValue(HealthBarRenderer.HealthBarStyle.ROUNDED)
                .setEnumNameProvider(v -> Component.literal(switch ((HealthBarRenderer.HealthBarStyle) v) {
                    case ROUNDED -> "Rounded";
                    case FLAT -> "Flat";
                    case MINIMAL -> "Minimal";
                    case HEARTS -> "Hearts";
                }))
                .setSaveConsumer(v -> cfg.healthBarStyle = v.name().toLowerCase())
                .build());

        ConfigCategory bloodOverlay = builder.getOrCreateCategory(Component.literal("Blood Overlay"));
        addBanner(bloodOverlay);
        bloodOverlay.addEntry(eb.startBooleanToggle(Component.literal("Enable blood overlay"), cfg.enableBloodOverlay)
                .setDefaultValue(false)
                .setSaveConsumer(v -> cfg.enableBloodOverlay = v)
                .build());

        return builder.build();
    }
}
