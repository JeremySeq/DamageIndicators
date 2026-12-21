package dev.jeremyseq.config;

import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import dev.jeremyseq.DamageIndicators;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class DamageIndicatorsConfig {

    private static final Path CONFIG_PATH = Path.of("config", "jeremyseqsdamageindicators.toml");

    public static DamageIndicatorsConfig INSTANCE = new DamageIndicatorsConfig();

    public boolean enableDirectionalIndicator = true;
    public String directionalIndicatorTexture = "0";
    public int directionalIndicatorDistance = 0;
    public String directionalIndicatorColor = "#CE0025"; // hex RRGGBB
    public int directionalIndicatorAlpha = 255; // 0-255, kept separate from color since fade-out already modifies this
    public boolean enableFadeOut = true;
    public int indicateTime = 25;
    public boolean enableHitmarker = true;
    public int hitmarkerDuration = 5;
    public int hitmarkerSize = 10;
    public float hitmarkerThickness = 1.75f;
    public int hitmarkerGap = 3;
    public String hitmarkerColor = "#FFFFFF";
    public String hitmarkerCritColor = "#FFFF00";
    public String hitmarkerKillColor = "#FF0000";
    public boolean enableDamageText = true;
    public boolean enableHealthBars = true;
    public boolean onlyShowTargetHealthBar = true;
    public boolean showHealthNumbers = true;
    public String healthBarStyle = "rounded";
    public boolean enableBloodOverlay = false;

    private static long lastModifiedTime = 0;

    public Color getDirectionalIndicatorColor() {
        try {
            Color base = Color.decode(directionalIndicatorColor);
            return new Color(base.getRed(), base.getGreen(), base.getBlue(), directionalIndicatorAlpha);
        } catch (NumberFormatException e) {
            DamageIndicators.LOGGER.warn("Invalid directional_indicator.color hex value, using default");
            return new Color(206, 0, 37, directionalIndicatorAlpha);
        }
    }

    private static Color parseHex(String hex, Color fallback, String keyName) {
        try {
            return Color.decode(hex);
        } catch (NumberFormatException e) {
            DamageIndicators.LOGGER.warn("Invalid {} hex value, using default", keyName);
            return fallback;
        }
    }

    public Color getHitmarkerColor() {
        return parseHex(hitmarkerColor, Color.WHITE, "hitmarker.color");
    }

    public Color getHitmarkerCritColor() {
        return parseHex(hitmarkerCritColor, Color.YELLOW, "hitmarker.crit_color");
    }

    public Color getHitmarkerKillColor() {
        return parseHex(hitmarkerKillColor, Color.RED, "hitmarker.kill_color");
    }

    public static void load() {
        load(true);
    }

    private static void load(boolean rewrite) {
        if (Files.exists(CONFIG_PATH)) {
            CommentedFileConfig config = CommentedFileConfig.builder(CONFIG_PATH).preserveInsertionOrder().build();
            config.load();

            DamageIndicatorsConfig defaults = new DamageIndicatorsConfig();

            INSTANCE.enableDirectionalIndicator = config.getOrElse("directional_indicator.enable", defaults.enableDirectionalIndicator);
            INSTANCE.directionalIndicatorTexture = config.getOrElse("directional_indicator.texture", defaults.directionalIndicatorTexture);
            INSTANCE.directionalIndicatorDistance = config.getIntOrElse("directional_indicator.distance", defaults.directionalIndicatorDistance);
            INSTANCE.directionalIndicatorColor = config.getOrElse("directional_indicator.color", defaults.directionalIndicatorColor);
            INSTANCE.directionalIndicatorAlpha = config.getIntOrElse("directional_indicator.alpha", defaults.directionalIndicatorAlpha);
            INSTANCE.enableFadeOut = config.getOrElse("directional_indicator.fade_out", defaults.enableFadeOut);
            INSTANCE.indicateTime = config.getIntOrElse("directional_indicator.indicate_time", defaults.indicateTime);

            INSTANCE.enableHitmarker = config.getOrElse("hitmarker.enable", defaults.enableHitmarker);
            INSTANCE.hitmarkerDuration = config.getIntOrElse("hitmarker.duration", defaults.hitmarkerDuration);
            INSTANCE.hitmarkerSize = config.getIntOrElse("hitmarker.size", defaults.hitmarkerSize);
            INSTANCE.hitmarkerThickness = config.<Number>getOrElse("hitmarker.thickness", defaults.hitmarkerThickness).floatValue();
            INSTANCE.hitmarkerGap = config.getIntOrElse("hitmarker.gap", defaults.hitmarkerGap);
            INSTANCE.hitmarkerColor = config.getOrElse("hitmarker.color", defaults.hitmarkerColor);
            INSTANCE.hitmarkerCritColor = config.getOrElse("hitmarker.crit_color", defaults.hitmarkerCritColor);
            INSTANCE.hitmarkerKillColor = config.getOrElse("hitmarker.kill_color", defaults.hitmarkerKillColor);

            INSTANCE.enableDamageText = config.getOrElse("damage_text.enable", defaults.enableDamageText);

            INSTANCE.enableHealthBars = config.getOrElse("health_bar.enable", defaults.enableHealthBars);
            INSTANCE.onlyShowTargetHealthBar = config.getOrElse("health_bar.only_show_target", defaults.onlyShowTargetHealthBar);
            INSTANCE.showHealthNumbers = config.getOrElse("health_bar.show_health_numbers", defaults.showHealthNumbers);
            INSTANCE.healthBarStyle = config.getOrElse("health_bar.style", defaults.healthBarStyle);

            INSTANCE.enableBloodOverlay = config.getOrElse("blood_overlay.enable", defaults.enableBloodOverlay);

            config.close();
        }

        // Always rewrite as a fresh file, so key order always matches writeWithComments() exactly,
        // regardless of what order an old file on disk had.
        if (rewrite) {
            save();
        }

        try {
            lastModifiedTime = Files.getLastModifiedTime(CONFIG_PATH).toMillis();
        } catch (IOException ignored) {}
    }

    public static void save() {
        // Delete first so CommentedFileConfig starts from empty rather than merging with old key order.
        try {
            Files.deleteIfExists(CONFIG_PATH);
        } catch (IOException e) {
            DamageIndicators.LOGGER.error("Failed to clear old config before rewrite", e);
        }

        CommentedFileConfig config = CommentedFileConfig.builder(CONFIG_PATH).preserveInsertionOrder().build();
        writeWithComments(config);
        config.close();
    }

    private static void writeWithComments(CommentedFileConfig config) {
        // directional indicator

        config.setComment("directional_indicator", " arrow that shows where incoming damage came from");

        config.set("directional_indicator.enable", INSTANCE.enableDirectionalIndicator);
        config.setComment("directional_indicator.enable", " enables the directional damage indicator");

        config.set("directional_indicator.texture", INSTANCE.directionalIndicatorTexture);
        config.setComment("directional_indicator.texture", " which indicator texture to use (0 or 1)");

        config.set("directional_indicator.distance", INSTANCE.directionalIndicatorDistance);
        config.setComment("directional_indicator.distance", " distance from the center of the screen that the indicator appears");

        config.set("directional_indicator.color", INSTANCE.directionalIndicatorColor);
        config.setComment("directional_indicator.color", " hex color code, e.g. #CE0025");

        config.set("directional_indicator.alpha", INSTANCE.directionalIndicatorAlpha);
        config.setComment("directional_indicator.alpha", " opacity, 0-255");

        config.set("directional_indicator.fade_out", INSTANCE.enableFadeOut);
        config.setComment("directional_indicator.fade_out", " fade out the damage indicator over time");

        config.set("directional_indicator.indicate_time", INSTANCE.indicateTime);
        config.setComment("directional_indicator.indicate_time", " time for damage indicator to show (in ticks)");

        // hitmarker

        config.setComment("hitmarker", " a brief X shown when you hit another entity");

        config.set("hitmarker.enable", INSTANCE.enableHitmarker);
        config.setComment("hitmarker.enable", " enables the hit marker");

        config.set("hitmarker.duration", INSTANCE.hitmarkerDuration);
        config.setComment("hitmarker.duration", " time for the hit marker to show (in ticks)");

        config.set("hitmarker.size", INSTANCE.hitmarkerSize);
        config.setComment("hitmarker.size", " length of the hit marker lines");

        config.set("hitmarker.thickness", INSTANCE.hitmarkerThickness);
        config.setComment("hitmarker.thickness", " thickness of the hit marker lines");

        config.set("hitmarker.gap", INSTANCE.hitmarkerGap);
        config.setComment("hitmarker.gap", " gap of the hitmarker lines");

        config.set("hitmarker.color", INSTANCE.hitmarkerColor);
        config.setComment("hitmarker.color", " hex color of the hit marker for a normal hit, e.g. #FFFFFF");

        config.set("hitmarker.crit_color", INSTANCE.hitmarkerCritColor);
        config.setComment("hitmarker.crit_color", " hex color of the hit marker for a critical hit, e.g. #FFFF00");

        config.set("hitmarker.kill_color", INSTANCE.hitmarkerKillColor);
        config.setComment("hitmarker.kill_color", " hex color of the hit marker when the hit kills the entity, e.g. #FF0000");

        // damage text

        config.setComment("damage_text", " floating text that shows the amount of damage done to an entity");

        config.set("damage_text.enable", INSTANCE.enableDamageText);
        config.setComment("damage_text.enable", " enables damage text");

        // health bar

        config.setComment("health_bar", " a text health bar for entities");

        config.set("health_bar.enable", INSTANCE.enableHealthBars);
        config.setComment("health_bar.enable", " enables health bar");

        config.set("health_bar.only_show_target", INSTANCE.onlyShowTargetHealthBar);
        config.setComment("health_bar.only_show_target", " only show health bar for entities the player is directly looking at (if false, shows health bar for all nearby entities)");

        config.set("health_bar.show_health_numbers", INSTANCE.showHealthNumbers);
        config.setComment("health_bar.show_health_numbers", " show health numbers on the health bar (e.g. 14 / 20)");

        config.set("health_bar.style", INSTANCE.healthBarStyle);
        config.setComment("health_bar.style", " health bar style: \"rounded\", \"flat\", \"minimal\", or \"hearts\"");

        // blood overlay

        config.setComment("blood_overlay", " an overlay of red outlining your screen when you take damage");

        config.set("blood_overlay.enable", INSTANCE.enableBloodOverlay);
        config.setComment("blood_overlay.enable", " enables blood overlay");


        config.save();
    }

    public static void reloadIfChanged() {
        try {
            long currentModified = Files.getLastModifiedTime(CONFIG_PATH).toMillis();
            if (currentModified != lastModifiedTime) {
                load(false);
                DamageIndicators.LOGGER.info("JeremySeq's Damage Indicators config reloaded");
            }
        } catch (IOException ignored) {}
    }
}