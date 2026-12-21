package dev.jeremyseq.damage_text;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.jeremyseq.config.DamageIndicatorsConfig;
import dev.jeremyseq.events.DamageHandler;
import com.mojang.math.Axis;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiSpriteManager;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.awt.*;
import java.util.HashMap;
import java.util.Map;

public class HealthBarRenderer {

    public enum HealthBarStyle {
        ROUNDED,
        FLAT,
        MINIMAL,
        HEARTS
    }

    private static HealthBarStyle getBarStyle() {
        String style = DamageIndicatorsConfig.INSTANCE.healthBarStyle;
        if (style == null) return HealthBarStyle.ROUNDED;
        return switch (style.toLowerCase().trim()) {
            case "flat" -> HealthBarStyle.FLAT;
            case "minimal" -> HealthBarStyle.MINIMAL;
            case "hearts" -> HealthBarStyle.HEARTS;
            default -> HealthBarStyle.ROUNDED;
        };
    }

    private static final ResourceLocation HEART_CONTAINER_SPRITE = ResourceLocation.withDefaultNamespace("hud/heart/container");
    private static final ResourceLocation HEART_CONTAINER_BLINKING_SPRITE = ResourceLocation.withDefaultNamespace("hud/heart/container_blinking");
    private static final ResourceLocation HEART_FULL_SPRITE = ResourceLocation.withDefaultNamespace("hud/heart/full");
    private static final ResourceLocation HEART_HALF_SPRITE = ResourceLocation.withDefaultNamespace("hud/heart/half");

    private static final float TRAIL_DECAY_PER_SECOND = 2.5f;
    private static final float FADE_SPEED_PER_SECOND = 8.0f;
    private static final Map<Integer, Float> healthTrails = new HashMap<>();
    private static final Map<Integer, Float> barAlphas = new HashMap<>();
    private static final Map<Integer, HeartAnimState> heartAnimStates = new HashMap<>();
    private static long lastFrameTime = -1;
    private static long heartTickTime = 0;
    private static float heartTickAccum = 0f;

    private static class HeartAnimState {
        float lastHealth;
        float displayHealth;
        long lastHealthTime;
        long healthBlinkTime;

        HeartAnimState(float health) {
            this.lastHealth = health;
            this.displayHealth = health;
            this.lastHealthTime = heartTickTime;
            this.healthBlinkTime = heartTickTime;
        }
    }

    public static void render(PoseStack poseStack, Camera camera, float partialTick) {
        if (!DamageIndicatorsConfig.INSTANCE.enableHealthBars) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }

        float deltaSeconds = updateHealthTrails();

        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        if (DamageIndicatorsConfig.INSTANCE.onlyShowTargetHealthBar) {
            int targetedId = -1;
            if (mc.hitResult instanceof EntityHitResult entityHitResult) {
                int id = entityHitResult.getEntity().getId();
                targetedId = entityHitResult.getEntity().getId();
            }
            for (int entityId : DamageHandler.lastHealthForOtherEntities.keySet()) {
                boolean shouldShow = entityId == targetedId || DamageHandler.wasRecentlyDamagedByPlayer(entityId);
                float alpha = updateBarAlpha(entityId, shouldShow, deltaSeconds);
                if (alpha > 0.01f) {
                    renderHealthBar(poseStack, entityId, bufferSource, camera, partialTick, alpha);
                }
            }
        } else {
            for (int entityId : DamageHandler.lastHealthForOtherEntities.keySet()) {
                float alpha = updateBarAlpha(entityId, true, deltaSeconds);
                if (alpha > 0.01f) {
                    renderHealthBar(poseStack, entityId, bufferSource, camera, partialTick, alpha);
                }
            }
        }

        // clean up fade state for entities no longer tracked
        barAlphas.keySet().removeIf(id -> !DamageHandler.lastHealthForOtherEntities.containsKey(id));
    }

    private static float updateHealthTrails() {
        long now = System.currentTimeMillis();
        float deltaSeconds = lastFrameTime < 0 ? 0f : Math.min(0.1f, (now - lastFrameTime) / 1000f);
        lastFrameTime = now;
        heartTickAccum += deltaSeconds;
        while (heartTickAccum >= 0.05f) {
            heartTickTime++;
            heartTickAccum -= 0.05f;
        }

        heartAnimStates.keySet().removeIf(id -> !DamageHandler.lastHealthForOtherEntities.containsKey(id));

        healthTrails.keySet().removeIf(id -> !DamageHandler.lastHealthForOtherEntities.containsKey(id));

        Level level = Minecraft.getInstance().level;
        for (Map.Entry<Integer, Float> entry : DamageHandler.lastHealthForOtherEntities.entrySet()) {
            int entityId = entry.getKey();
            float health = entry.getValue();
            Float previousTrail = healthTrails.get(entityId);
            float trail;
            if (previousTrail == null || health >= previousTrail) {
                trail = health;
            } else {
                float maxHealth = 1f;
                if (level != null && level.getEntity(entityId) instanceof LivingEntity livingEntity) {
                    maxHealth = livingEntity.getMaxHealth();
                }
                float decay = maxHealth * TRAIL_DECAY_PER_SECOND * deltaSeconds;
                trail = Math.max(health, previousTrail - decay);
            }
            healthTrails.put(entityId, trail);

            // heart-style damage/regen animation state (mirrors vanilla PlayerTabOverlay/Gui logic)
            HeartAnimState hs = heartAnimStates.get(entityId);
            if (hs == null) {
                hs = new HeartAnimState(health);
                heartAnimStates.put(entityId, hs);
            } else {
                if (health < hs.lastHealth) {
                    hs.lastHealthTime = heartTickTime;
                    hs.healthBlinkTime = heartTickTime + 20; // damage blink
                } else if (health > hs.lastHealth) {
                    hs.lastHealthTime = heartTickTime;
                    hs.healthBlinkTime = heartTickTime + 10; // regen blink
                }
                // catch up displayed health after the delay (same as vanilla)
                if (heartTickTime - hs.lastHealthTime > 10) {
                    hs.displayHealth = health;
                    hs.lastHealth = health;
                    hs.lastHealthTime = heartTickTime;
                }
                if (health != hs.lastHealth) {
                    hs.lastHealth = health;
                }
            }
        }
        return deltaSeconds;
    }

    private static float updateBarAlpha(int entityId, boolean shouldShow, float deltaSeconds) {
        float current = barAlphas.getOrDefault(entityId, 0f);
        float target = shouldShow ? 1f : 0f;
        if (current < target) {
            current = Math.min(target, current + FADE_SPEED_PER_SECOND * deltaSeconds);
        } else if (current > target) {
            current = Math.max(target, current - FADE_SPEED_PER_SECOND * deltaSeconds);
        }
        if (current <= 0.01f && !shouldShow) {
            barAlphas.remove(entityId);
            return 0f;
        }
        barAlphas.put(entityId, current);
        return current;
    }

    private static boolean hasLineOfSight(LivingEntity player, Level level, float x, float y, float z, double distance) {
        Vec3 vec3 = new Vec3(x, y, z);
        Vec3 vec31 = new Vec3(player.getX(), player.getEyeY(), player.getZ());
        if (vec31.distanceTo(vec3) > distance) {
            return false;
        } else {
            return level.clip(new ClipContext(vec3, vec31, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, player)).getType() == HitResult.Type.MISS;
        }
    }

    private static void renderHealthBar(PoseStack poseStack, int entityId, MultiBufferSource.BufferSource bufferSource, Camera camera, float partialTick, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        if (Minecraft.getInstance().options.hideGui) return;
        EntityRenderDispatcher renderManager = mc.getEntityRenderDispatcher();
        Font fontRenderer = mc.font;
        assert Minecraft.getInstance().level != null;
        if (!(Minecraft.getInstance().level.getEntity(entityId) instanceof LivingEntity entity)) {
            return;
        }
        if (!DamageHandler.lastHealthForOtherEntities.containsKey(entityId)) {
            return;
        }

        Vec3 entityPos = entity.getPosition(partialTick);
        float y = (float) (entityPos.y+entity.getBbHeight()+.4f);

        assert mc.player != null;
        if (!hasLineOfSight(mc.player, mc.player.level(), (float) entityPos.x,
                y, (float) entityPos.z, 50d)) {
            return;
        }

        poseStack.pushPose();

        // Translate to the position of the damage text
        poseStack.translate(entityPos.x - renderManager.camera.getPosition().x, y - renderManager.camera.getPosition().y, entityPos.z - renderManager.camera.getPosition().z);

        if (isNametagShowing(Minecraft.getInstance(), entity))  {
            poseStack.translate(0, .3, 0);
        }

        poseStack.mulPose(camera.rotation());
        poseStack.mulPose(Axis.YP.rotationDegrees(180f));
        poseStack.scale(-0.025F, -0.025F, 0.025F);

        Font.DisplayMode displayMode = Font.DisplayMode.SEE_THROUGH;
        float health = DamageHandler.lastHealthForOtherEntities.get(entityId);
        String damage = String.valueOf(Math.round(health));
        String maxHealth = String.valueOf((int) Math.ceil(entity.getMaxHealth()));

        String text = damage + " / " + maxHealth;

        // handle color
        int color = new Color(1.0f, 1.0f, 1.0f, Math.max(0.04f, alpha)).getRGB();

        int textWidth = fontRenderer.width(text);
        int textHeight = fontRenderer.lineHeight;

        int barWidth = Math.max(80, textWidth + 6);
        int barHeight = textHeight - 1;
        float left = -barWidth / 2f;
        float top = -barHeight / 2f - 1;
        float maxHealthValue = entity.getMaxHealth();
        float healthRatio = maxHealthValue > 0 ? Math.max(0f, Math.min(1f, health / maxHealthValue)) : 0f;
        float trailHealth = healthTrails.getOrDefault(entityId, health);
        float trailRatio = maxHealthValue > 0 ? Math.max(0f, Math.min(1f, trailHealth / maxHealthValue)) : 0f;

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, alpha);

        // border, background, damage trail, and health fill
        float innerWidth = barWidth - 2;
        HealthBarStyle barStyle = getBarStyle();
        if (barStyle == HealthBarStyle.HEARTS) {
            float heartHeight = 9f;
            top = -heartHeight / 2f;
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            HeartAnimState hs = heartAnimStates.get(entityId);
            drawHearts(poseStack, 0f, top, health, maxHealthValue, alpha, hs);
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
        } else if (barStyle == HealthBarStyle.MINIMAL) {
            // slim, no border, flat colors
            drawRoundedRect(poseStack, left, top + 1, barWidth, 3f, 0f, 0f, -0.01f, 0xC0101010, 0xC0101010);
            if (trailRatio > healthRatio) {
                drawRoundedRect(poseStack, left, top + 1, barWidth * trailRatio, 3f, 0f, 0f, -0.02f, 0xFFFFD54F, 0xFFFFD54F);
            }
            if (healthRatio > 0) {
                drawRoundedRect(poseStack, left, top + 1, barWidth * healthRatio, 3f, 0f, 0f, -0.03f, 0xFFE53935, 0xFFE53935);
            }
        } else if (barStyle == HealthBarStyle.FLAT) {
            // rectangular, solid border, no corner rounding
            drawRoundedRect(poseStack, left - 1, top - 1, barWidth + 2, barHeight + 2, 0f, 0f, 0.0f, 0xFF000000, 0xFF000000);
            drawRoundedRect(poseStack, left, top, barWidth, barHeight, 0f, 0f, -0.01f, 0xFF2A2A2A, 0xFF2A2A2A);
            if (trailRatio > healthRatio) {
                drawRoundedRect(poseStack, left + 1, top + 1, innerWidth * trailRatio, barHeight - 2, 0f, 0f, -0.02f, 0xFFFFD54F, 0xFFFFD54F);
            }
            if (healthRatio > 0) {
                float fillWidth = innerWidth * healthRatio;
                drawRoundedRect(poseStack, left + 1, top + 1, fillWidth, barHeight - 2, 0f, 0f, -0.03f, 0xFFE53935, 0xFFE53935);
            }
        } else {
            // rounded corners with gradient shading
            drawRoundedRect(poseStack, left - 1, top - 1, barWidth + 2, barHeight + 2, 4f, 4f, 0.0f, 0xFF000000, 0xFF000000);
            drawRoundedRect(poseStack, left, top, barWidth, barHeight, 3f, 3f, -0.01f, 0xF0252525, 0xF00B0B0B);
            if (trailRatio > healthRatio) {
                drawRoundedRect(poseStack, left + 1, top + 1, innerWidth * trailRatio, barHeight - 2, 2f, 2f, -0.02f, 0xFFFFE082, 0xFFF9A825);
            }
            if (healthRatio > 0) {
                float fillWidth = innerWidth * healthRatio;
                float rightRadius = trailRatio > healthRatio ? 0f : 2f;
                drawRoundedRect(poseStack, left + 1, top + 1, fillWidth, barHeight - 2, 2f, rightRadius, -0.03f, 0xFFFF5555, 0xFFB71C1C);
            }
        }
        RenderSystem.enableCull();
        RenderSystem.disableBlend();

        // render text
        if (DamageIndicatorsConfig.INSTANCE.showHealthNumbers) {
            float textY = -textHeight / 2f;
            if (barStyle == HealthBarStyle.MINIMAL || barStyle == HealthBarStyle.HEARTS) {
                // place text above the bar/hearts
                textY = top - textHeight - 1;
            }
            poseStack.pushPose();
            poseStack.translate(0, 0, -0.04f);
            fontRenderer.drawInBatch(text, -textWidth/2f, textY, color, false, poseStack.last().pose(), bufferSource, displayMode, 0, 15728880);
            bufferSource.endBatch();
            poseStack.popPose();
        }

        poseStack.popPose();
    }

    private static void drawHearts(PoseStack poseStack, float centerX, float topY, float health, float maxHealth, float alpha, HeartAnimState hs) {
        GuiSpriteManager guiSprites = Minecraft.getInstance().getGuiSprites();
        TextureAtlasSprite containerSprite = guiSprites.getSprite(HEART_CONTAINER_SPRITE);
        TextureAtlasSprite containerBlinkingSprite = guiSprites.getSprite(HEART_CONTAINER_BLINKING_SPRITE);
        TextureAtlasSprite fullSprite = guiSprites.getSprite(HEART_FULL_SPRITE);
        TextureAtlasSprite halfSprite = guiSprites.getSprite(HEART_HALF_SPRITE);
        RenderSystem.setShaderTexture(0, containerSprite.atlasLocation());

        int heartCount = Math.max(1, (int) Math.ceil(maxHealth / 2.0f));
        int heartsPerRow = 10;
        int rows = (int) Math.ceil(heartCount / (float) heartsPerRow);
        float heartSize = 9f;
        float spacing = 8f; // vanilla hearts overlap by 1px
        float rowSpacing = 9f;

        boolean blinking = hs != null && hs.healthBlinkTime > heartTickTime && (hs.healthBlinkTime - heartTickTime) / 3L % 2L == 1L;
        float displayHealth = hs != null ? hs.displayHealth : health;
        int regen = -1;
        if (hs != null && health > hs.displayHealth) {
            // regen wave effect (like vanilla): highlights hearts in a sweeping wave
            regen = (int) (heartTickTime % (heartCount + 5));
        }

        for (int row = 0; row < rows; row++) {
            int rowStart = row * heartsPerRow;
            int rowCount = Math.min(heartsPerRow, heartCount - rowStart);
            float rowWidth = (rowCount - 1) * spacing + heartSize;
            float xStart = centerX - rowWidth / 2f;
            // stack rows upward so topY stays the bottom row's top
            float y = topY - (rows - 1 - row) * rowSpacing;

            for (int i = 0; i < rowCount; i++) {
                int heartIndex = rowStart + i;
                int value = heartIndex * 2;
                float x = xStart + i * spacing;

                // damage wobble/jiggle (vanilla-ish): hearts jiggle when low health
                float yOffset = 0f;
                if (health <= 4f) {
                    yOffset = ((heartTickTime + heartIndex) % 2 == 0) ? -1f : 0f;
                }
                // regen wave bounce
                if (regen == heartIndex && health > 0) {
                    yOffset -= 2f;
                }

                // container (blinking outline like vanilla when damaged/regening)
                blitHeart(poseStack, x, y + yOffset, heartSize, -0.01f, blinking ? containerBlinkingSprite : containerSprite, 1f, 1f, 1f, alpha);

                // current health
                if (value < (int) Math.ceil(health)) {
                    boolean half = value + 1 == (int) Math.ceil(health);
                    blitHeart(poseStack, x, y + yOffset, heartSize, -0.03f, half ? halfSprite : fullSprite, 1f, 1f, 1f, alpha);
                } else if (blinking && value < (int) Math.ceil(displayHealth)) {
                    // recently lost health shown during damage blink window
                    boolean half = value + 1 == (int) Math.ceil(displayHealth);
                    blitHeart(poseStack, x, y + yOffset, heartSize, -0.02f, half ? halfSprite : fullSprite, 1f, 1f, 1f, alpha);
                }
            }
        }
    }

    private static void blitHeart(PoseStack poseStack, float x, float y, float size, float z, TextureAtlasSprite sprite,
                                  float r, float g, float b, float a) {
        Matrix4f matrix = poseStack.last().pose();
        float u0 = sprite.getU0();
        float v0 = sprite.getV0();
        float u1 = sprite.getU1();
        float v1 = sprite.getV1();

        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        buffer.addVertex(matrix, x, y + size, z).setUv(u0, v1).setColor(r, g, b, a);
        buffer.addVertex(matrix, x + size, y + size, z).setUv(u1, v1).setColor(r, g, b, a);
        buffer.addVertex(matrix, x + size, y, z).setUv(u1, v0).setColor(r, g, b, a);
        buffer.addVertex(matrix, x, y, z).setUv(u0, v0).setColor(r, g, b, a);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void drawRoundedRect(PoseStack poseStack, float x, float y, float width, float height,
                                        float leftRadius, float rightRadius, float z, int topColor, int bottomColor) {
        if (width <= 0 || height <= 0) {
            return;
        }
        Matrix4f matrix = poseStack.last().pose();
        float maxRadius = Math.min(width, height) / 2f;
        float lr = Math.min(leftRadius, maxRadius);
        float rr = Math.min(rightRadius, maxRadius);
        if (lr + rr > width) {
            float scale = width / (lr + rr);
            lr *= scale;
            rr *= scale;
        }
        BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

        // body
        addRect(buffer, matrix, x + lr, y, width - lr - rr, height, z, y, height, topColor, bottomColor);
        if (lr > 0) {
            addRect(buffer, matrix, x, y + lr, lr, height - 2 * lr, z, y, height, topColor, bottomColor);
        }
        if (rr > 0) {
            addRect(buffer, matrix, x + width - rr, y + rr, rr, height - 2 * rr, z, y, height, topColor, bottomColor);
        }

        // rounded corners
        if (lr > 0) {
            addCorner(buffer, matrix, x + lr, y + lr, lr, Math.PI, Math.PI * 1.5, z, y, height, topColor, bottomColor);
            addCorner(buffer, matrix, x + lr, y + height - lr, lr, Math.PI * 0.5, Math.PI, z, y, height, topColor, bottomColor);
        }
        if (rr > 0) {
            addCorner(buffer, matrix, x + width - rr, y + rr, rr, Math.PI * 1.5, Math.PI * 2, z, y, height, topColor, bottomColor);
            addCorner(buffer, matrix, x + width - rr, y + height - rr, rr, 0, Math.PI * 0.5, z, y, height, topColor, bottomColor);
        }

        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void addRect(BufferBuilder buffer, Matrix4f matrix, float x, float y, float width, float height,
                                float z, float top, float totalHeight, int topColor, int bottomColor) {
        addVertex(buffer, matrix, x, y, z, top, totalHeight, topColor, bottomColor);
        addVertex(buffer, matrix, x + width, y, z, top, totalHeight, topColor, bottomColor);
        addVertex(buffer, matrix, x + width, y + height, z, top, totalHeight, topColor, bottomColor);
        addVertex(buffer, matrix, x, y, z, top, totalHeight, topColor, bottomColor);
        addVertex(buffer, matrix, x + width, y + height, z, top, totalHeight, topColor, bottomColor);
        addVertex(buffer, matrix, x, y + height, z, top, totalHeight, topColor, bottomColor);
    }

    private static void addCorner(BufferBuilder buffer, Matrix4f matrix, float cx, float cy, float radius,
                                  double startAngle, double endAngle, float z, float top, float totalHeight,
                                  int topColor, int bottomColor) {
        int segments = 6;
        for (int i = 0; i < segments; i++) {
            double a0 = startAngle + (endAngle - startAngle) * i / segments;
            double a1 = startAngle + (endAngle - startAngle) * (i + 1) / segments;
            addVertex(buffer, matrix, cx, cy, z, top, totalHeight, topColor, bottomColor);
            addVertex(buffer, matrix, cx + (float) Math.cos(a0) * radius, cy + (float) Math.sin(a0) * radius, z, top, totalHeight, topColor, bottomColor);
            addVertex(buffer, matrix, cx + (float) Math.cos(a1) * radius, cy + (float) Math.sin(a1) * radius, z, top, totalHeight, topColor, bottomColor);
        }
    }

    private static void addVertex(BufferBuilder buffer, Matrix4f matrix, float x, float y, float z,
                                  float top, float totalHeight, int topColor, int bottomColor) {
        float t = totalHeight > 0 ? Math.max(0f, Math.min(1f, (y - top) / totalHeight)) : 0f;
        float a = lerp(((topColor >> 24) & 255) / 255.0F, ((bottomColor >> 24) & 255) / 255.0F, t);
        float r = lerp(((topColor >> 16) & 255) / 255.0F, ((bottomColor >> 16) & 255) / 255.0F, t);
        float g = lerp(((topColor >> 8) & 255) / 255.0F, ((bottomColor >> 8) & 255) / 255.0F, t);
        float b = lerp((topColor & 255) / 255.0F, (bottomColor & 255) / 255.0F, t);
        buffer.addVertex(matrix, x, y, z).setColor(r, g, b, a);
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    private static boolean isNametagShowing(Minecraft mc, LivingEntity entity) {
        if (mc.options.hideGui) return false;
        if (entity == mc.getCameraEntity()) return false;
        assert mc.player != null;
        if (entity.isInvisibleTo(mc.player)) return false;
        if (entity.isVehicle()) return false;

        double maxDist = entity.isDiscrete() ? 32.0 : 64.0;
        if (mc.player.distanceToSqr(entity) >= maxDist * maxDist) return false;

        if (entity instanceof Player) return true;
        return entity.hasCustomName() && (entity.isCustomNameVisible() || entity == mc.crosshairPickEntity);
    }

}
