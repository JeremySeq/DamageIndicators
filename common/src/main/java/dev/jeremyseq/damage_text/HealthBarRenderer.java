package dev.jeremyseq.damage_text;

import dev.jeremyseq.config.DamageIndicatorsConfig;
import dev.jeremyseq.events.DamageHandler;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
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
        MINIMAL
    }

    private static HealthBarStyle getBarStyle() {
        String style = DamageIndicatorsConfig.INSTANCE.healthBarStyle;
        if (style == null) return HealthBarStyle.ROUNDED;
        return switch (style.toLowerCase().trim()) {
            case "flat" -> HealthBarStyle.FLAT;
            case "minimal" -> HealthBarStyle.MINIMAL;
            default -> HealthBarStyle.ROUNDED;
        };
    }

    private static final float TRAIL_DECAY_PER_SECOND = 2.5f;
    private static final float FADE_SPEED_PER_SECOND = 8.0f;
    private static final Map<Integer, Float> healthTrails = new HashMap<>();
    private static final Map<Integer, Float> barAlphas = new HashMap<>();
    private static long lastFrameTime = -1;

    public static void render(PoseStack poseStack, float partialTick) {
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
                targetedId = entityHitResult.getEntity().getId();
            }
            for (int entityId : DamageHandler.lastHealthForOtherEntities.keySet()) {
                boolean shouldShow = entityId == targetedId || DamageHandler.wasRecentlyDamagedByPlayer(entityId);
                float alpha = updateBarAlpha(entityId, shouldShow, deltaSeconds);
                if (alpha > 0.01f) {
                    renderHealthBar(poseStack, entityId, bufferSource, partialTick, alpha);
                }
            }
        } else {
            for (int entityId : DamageHandler.lastHealthForOtherEntities.keySet()) {
                float alpha = updateBarAlpha(entityId, true, deltaSeconds);
                if (alpha > 0.01f) {
                    renderHealthBar(poseStack, entityId, bufferSource, partialTick, alpha);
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

    private static void renderHealthBar(PoseStack poseStack, int entityId, MultiBufferSource.BufferSource bufferSource, float partialTick, float alpha) {
        assert Minecraft.getInstance().level != null;
        if (Minecraft.getInstance().options.hideGui) return;
        if (!DamageHandler.lastHealthForOtherEntities.containsKey(entityId)) {
            return;
        }
        if (!(Minecraft.getInstance().level.getEntity(entityId) instanceof LivingEntity entity)) {
            return;
        }
        if (!DamageHandler.lastHealthForOtherEntities.containsKey(entityId)) {
            return;
        }

        Vec3 entityPos = entity.getPosition(partialTick);
        float y = (float) (entityPos.y+entity.getBbHeight()+.4f);

        Minecraft mc = Minecraft.getInstance();
        EntityRenderDispatcher renderManager = mc.getEntityRenderDispatcher();
        Font fontRenderer = mc.font;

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

        // Apply transformations for better readability
        poseStack.mulPose(mc.getEntityRenderDispatcher().cameraOrientation());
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
        if (barStyle == HealthBarStyle.MINIMAL) {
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
            if (barStyle == HealthBarStyle.MINIMAL) {
                // for minimal, text above the bar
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
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);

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

        BufferUploader.drawWithShader(buffer.end());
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
        buffer.vertex(matrix, x, y, z).color(r, g, b, a).endVertex();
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
