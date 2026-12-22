package dev.jeremyseq.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import dev.jeremyseq.DamageIndicators;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.ExternalTextureProvider;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public class AdBanner {
    // used for user-agent
    public static volatile String modVersion = "unknown";
    public static volatile String loader = "unknown";

    public static volatile String imageUrl;
    public static volatile String linkUrl;
    public static volatile String altText;
    public static volatile String title;
    public static volatile String tooltip;
    public static volatile boolean enabled = true;
    public static volatile int height = 40; // banner height reserved in the config screen
    public static volatile boolean loaded = false;
    public static volatile int texWidth = 0;
    public static volatile int texHeight = 0;
    public static volatile Identifier texture;

    private static volatile boolean started = false;

    public static void fetchIfNeeded(String endpointUrl) {
        if (endpointUrl == null || endpointUrl.isEmpty() || started) return;
        started = true;
        Thread t = new Thread(() -> fetch(endpointUrl), "damageindicators-ad-banner");
        t.setDaemon(true);
        t.start();
    }

    private static void fetch(String endpointUrl) {
        try {
            String json = readString(endpointUrl);
            JsonObject obj = JsonParser.parseString(json).getAsJsonObject();
            enabled = !obj.has("enabled") || obj.get("enabled").isJsonNull() || obj.get("enabled").getAsBoolean();
            try {
                int h = getInt(obj, "height", 40);
                height = Math.max(20, Math.min(80, h));
            } catch (Exception ignored) {}
            imageUrl = getString(obj, "image");
            linkUrl = getString(obj, "link");
            altText = getString(obj, "alt");
            title = getString(obj, "title");
            tooltip = getString(obj, "tooltip");
            if (!enabled || imageUrl == null || imageUrl.isEmpty()) return;

            byte[] imageBytes = readBytes(imageUrl);
            NativeImage img = NativeImage.read(new ByteArrayInputStream(imageBytes));
            Minecraft.getInstance().execute(() -> {
                try {
                    Identifier id = Identifier.fromNamespaceAndPath(DamageIndicators.MOD_ID, "ad_banner");
                    TextureResources resources = TextureResources.from2dImage(() -> "damageindicators_ad_banner", img);
                    Minecraft.getInstance().getTextureManager().registerProvider(id, new ExternalTextureProvider(resources));
                    texture = id;
                    texWidth = img.getWidth();
                    texHeight = img.getHeight();
                    loaded = true;
                } catch (Exception e) {
                    img.close();
                    DamageIndicators.LOGGER.warn("Failed to register ad banner texture", e);
                }
            });
        } catch (Exception e) {
            DamageIndicators.LOGGER.warn("Failed to fetch ad banner", e);
        }
    }

    private static String getString(JsonObject obj, String key) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsString() : null;
    }

    private static int getInt(JsonObject obj, String key, int fallback) {
        return obj.has(key) && !obj.get(key).isJsonNull() ? obj.get(key).getAsInt() : fallback;
    }

    private static String readString(String urlStr) throws Exception {
        return new String(readBytes(urlStr), StandardCharsets.UTF_8);
    }

    private static byte[] readBytes(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setRequestMethod("GET");
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        String minecraftVersion = SharedConstants.getCurrentVersion().name();
        conn.setRequestProperty("User-Agent", "DamageIndicators/" + modVersion + " Minecraft/" + loader + "-" + minecraftVersion);

        try (InputStream in = conn.getInputStream()) {
            return in.readAllBytes();
        } finally {
            conn.disconnect();
        }
    }
}
