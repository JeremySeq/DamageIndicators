package dev.jeremyseq.damage_text;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.jeremyseq.config.DamageIndicatorsConfig;
import dev.jeremyseq.events.DamageHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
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

    private static final int FULL_BRIGHT = 0xF000F0;
    private static final float TRAIL_DECAY_PER_SECOND = 2.5f;
    private static final float FADE_SPEED_PER_SECOND = 8.0f;
    private static final Map<Integer, Float> healthTrails = new HashMap<>();
    private static final Map<Integer, Float> barAlphas = new HashMap<>();
    private static long lastFrameTime = -1;

    public static void render(SubmitNodeCollector collector, Camera camera, float partialTick) {
        if (!DamageIndicatorsConfig.INSTANCE.enableHealthBars) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        float deltaSeconds = updateHealthTrails();

        if (DamageIndicatorsConfig.INSTANCE.onlyShowTargetHealthBar) {
            int targetedId = -1;
            if (mc.hitResult instanceof EntityHitResult entityHitResult) {
                targetedId = entityHitResult.getEntity().getId();
            }
            for (int entityId : new ArrayList<>(DamageHandler.lastHealthForOtherEntities.keySet())) {
                boolean shouldShow = entityId == targetedId || DamageHandler.wasRecentlyDamagedByPlayer(entityId);
                float alpha = updateBarAlpha(entityId, shouldShow, deltaSeconds);
                if (alpha > 0.01f) {
                    renderHealthBar(collector, entityId, camera, partialTick, alpha);
                }
            }
        } else {
            for (int entityId : new ArrayList<>(DamageHandler.lastHealthForOtherEntities.keySet())) {
                float alpha = updateBarAlpha(entityId, true, deltaSeconds);
                if (alpha > 0.01f) {
                    renderHealthBar(collector, entityId, camera, partialTick, alpha);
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

    private static void renderHealthBar(SubmitNodeCollector collector, int entityId, Camera camera, float partialTick, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.hud.isHidden()) return;
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!(mc.level.getEntity(entityId) instanceof LivingEntity entity)) {
            return;
        }
        Float health = DamageHandler.lastHealthForOtherEntities.get(entityId);
        if (health == null) {
            return;
        }

        Vec3 entityPos = entity.getPosition(partialTick);
        float y = (float) (entityPos.y+entity.getBbHeight()+.4f);

        assert mc.player != null;
        if (!hasLineOfSight(mc.player, mc.player.level(), (float) entityPos.x,
                y, (float) entityPos.z, 50d)) {
            return;
        }

        Font font = mc.font;
        Vec3 camPos = camera.position();

        PoseStack poseStack = new PoseStack();

        // translate to just above the entity
        poseStack.translate(
                (float) (entityPos.x - camPos.x),
                (float) (y - camPos.y),
                (float) (entityPos.z - camPos.z));

        if (isNametagShowing(Minecraft.getInstance(), entity))  {
            poseStack.translate(0, .3, 0);
        }

        // face the player
        poseStack.rotate(camera.rotation());
        poseStack.rotate(Axis.YP.rotationDegrees(180f));
        poseStack.scale(-0.025F, -0.025F, 0.025F);

        Font.DisplayMode displayMode = Font.DisplayMode.SEE_THROUGH;
        String current = String.valueOf(Math.round(health));
        String maxHealth = String.valueOf((int) Math.ceil(entity.getMaxHealth()));
        String text = current + " / " + maxHealth;

        // handle color
        int textAlpha = Math.round(Math.max(0.04f, alpha) * 255f);
        int color = (textAlpha << 24) | 0xFFFFFF;

        float textWidth = font.width(text);
        float textHeight = font.lineHeight;

        int barWidth = Math.max(80, (int) textWidth + 6);
        int barHeight = (int) textHeight - 1;
        float left = -barWidth / 2f;
        float top = -barHeight / 2f - 1;
        float maxHealthValue = entity.getMaxHealth();
        float healthRatio = maxHealthValue > 0 ? Math.max(0f, Math.min(1f, health / maxHealthValue)) : 0f;
        float trailHealth = healthTrails.getOrDefault(entityId, health);
        float trailRatio = maxHealthValue > 0 ? Math.max(0f, Math.min(1f, trailHealth / maxHealthValue)) : 0f;

        // border, background, damage trail, and health fill
        float innerWidth = barWidth - 2;
        HealthBarStyle barStyle = getBarStyle();
        if (barStyle == HealthBarStyle.MINIMAL) {
            // slim, no border, flat colors
            drawRoundedRect(collector, poseStack, left, top + 1, barWidth, 3f, 0f, 0f, -0.01f, alpha, 0xC0101010, 0xC0101010);
            if (trailRatio > healthRatio) {
                drawRoundedRect(collector, poseStack, left, top + 1, barWidth * trailRatio, 3f, 0f, 0f, -0.02f, alpha, 0xFFFFD54F, 0xFFFFD54F);
            }
            if (healthRatio > 0) {
                drawRoundedRect(collector, poseStack, left, top + 1, barWidth * healthRatio, 3f, 0f, 0f, -0.03f, alpha, 0xFFE53935, 0xFFE53935);
            }
        } else if (barStyle == HealthBarStyle.FLAT) {
            // rectangular, solid border, no corner rounding
            drawRoundedRect(collector, poseStack, left - 1, top - 1, barWidth + 2, barHeight + 2, 0f, 0f, 0.0f, alpha, 0xFF000000, 0xFF000000);
            drawRoundedRect(collector, poseStack, left, top, barWidth, barHeight, 0f, 0f, -0.01f, alpha, 0xFF2A2A2A, 0xFF2A2A2A);
            if (trailRatio > healthRatio) {
                drawRoundedRect(collector, poseStack, left + 1, top + 1, innerWidth * trailRatio, barHeight - 2, 0f, 0f, -0.02f, alpha, 0xFFFFD54F, 0xFFFFD54F);
            }
            if (healthRatio > 0) {
                float fillWidth = innerWidth * healthRatio;
                drawRoundedRect(collector, poseStack, left + 1, top + 1, fillWidth, barHeight - 2, 0f, 0f, -0.03f, alpha, 0xFFE53935, 0xFFE53935);
            }
        } else {
            // rounded corners with gradient shading
            drawRoundedRect(collector, poseStack, left - 1, top - 1, barWidth + 2, barHeight + 2, 4f, 4f, 0.0f, alpha, 0xFF000000, 0xFF000000);
            drawRoundedRect(collector, poseStack, left, top, barWidth, barHeight, 3f, 3f, -0.01f, alpha, 0xF0252525, 0xF00B0B0B);
            if (trailRatio > healthRatio) {
                drawRoundedRect(collector, poseStack, left + 1, top + 1, innerWidth * trailRatio, barHeight - 2, 2f, 2f, -0.02f, alpha, 0xFFFFE082, 0xFFF9A825);
            }
            if (healthRatio > 0) {
                float fillWidth = innerWidth * healthRatio;
                float rightRadius = trailRatio > healthRatio ? 0f : 2f;
                drawRoundedRect(collector, poseStack, left + 1, top + 1, fillWidth, barHeight - 2, 2f, rightRadius, -0.03f, alpha, 0xFFFF5555, 0xFFB71C1C);
            }
        }

        // render text
        if (DamageIndicatorsConfig.INSTANCE.showHealthNumbers) {
            float textY = -textHeight / 2f;
            if (barStyle == HealthBarStyle.MINIMAL) {
                // for minimal, text above the bar
                textY = top - textHeight - 1;
            }
            poseStack.pushPose();
            poseStack.translate(0, 0, -0.04f);
            collector.submitText(
                    poseStack,
                    -textWidth / 2f,
                    textY,
                    Component.literal(text).getVisualOrderText(),
                    false,
                    displayMode,
                    FULL_BRIGHT,
                    color,
                    0,
                    0
            );
            poseStack.popPose();
        }
    }

    private static void drawRoundedRect(SubmitNodeCollector collector, PoseStack poseStack,
                                        float x, float y, float width, float height,
                                        float leftRadius, float rightRadius, float z, float alpha,
                                        int topColor, int bottomColor) {
        if (width <= 0 || height <= 0) {
            return;
        }
        float maxRadius = Math.min(width, height) / 2f;
        float lr = Math.min(leftRadius, maxRadius);
        float rr = Math.min(rightRadius, maxRadius);
        if (lr + rr > width) {
            float scale = width / (lr + rr);
            lr *= scale;
            rr *= scale;
        }
        final float finalLr = lr;
        final float finalRr = rr;

        collector.submitCustomGeometry(poseStack, RenderTypes.debugTriangleFan(), (pose, buffer) -> {
            // center of the fan
            addVertex(buffer, pose, x + width / 2f, y + height / 2f, z, y, height, alpha, topColor, bottomColor);

            // top-left corner
            if (finalLr > 0) {
                addCorner(buffer, pose, x + finalLr, y + finalLr, finalLr, Math.PI, Math.PI * 1.5, z, y, height, alpha, topColor, bottomColor);
            } else {
                addVertex(buffer, pose, x, y, z, y, height, alpha, topColor, bottomColor);
            }
            // top-right corner
            if (finalRr > 0) {
                addCorner(buffer, pose, x + width - finalRr, y + finalRr, finalRr, Math.PI * 1.5, Math.PI * 2, z, y, height, alpha, topColor, bottomColor);
            } else {
                addVertex(buffer, pose, x + width, y, z, y, height, alpha, topColor, bottomColor);
            }
            // bottom-right corner
            if (finalRr > 0) {
                addCorner(buffer, pose, x + width - finalRr, y + height - finalRr, finalRr, 0, Math.PI * 0.5, z, y, height, alpha, topColor, bottomColor);
            } else {
                addVertex(buffer, pose, x + width, y + height, z, y, height, alpha, topColor, bottomColor);
            }
            // bottom-left corner
            if (finalLr > 0) {
                addCorner(buffer, pose, x + finalLr, y + height - finalLr, finalLr, Math.PI * 0.5, Math.PI, z, y, height, alpha, topColor, bottomColor);
            } else {
                addVertex(buffer, pose, x, y + height, z, y, height, alpha, topColor, bottomColor);
            }
            // close the fan
            if (finalLr > 0) {
                addVertex(buffer, pose, x, y + finalLr, z, y, height, alpha, topColor, bottomColor);
            } else {
                addVertex(buffer, pose, x, y, z, y, height, alpha, topColor, bottomColor);
            }
        });
    }

    private static void addCorner(VertexConsumer buffer, PoseStack.Pose pose, float cx, float cy, float radius,
                                  double startAngle, double endAngle, float z, float top, float totalHeight,
                                  float alpha, int topColor, int bottomColor) {
        int segments = 6;
        for (int i = 0; i <= segments; i++) {
            double a = startAngle + (endAngle - startAngle) * i / segments;
            addVertex(buffer, pose, cx + (float) Math.cos(a) * radius, cy + (float) Math.sin(a) * radius, z,
                    top, totalHeight, alpha, topColor, bottomColor);
        }
    }

    private static void addVertex(VertexConsumer buffer, PoseStack.Pose pose, float x, float y, float z,
                                  float top, float totalHeight, float alpha, int topColor, int bottomColor) {
        float t = totalHeight > 0 ? Math.max(0f, Math.min(1f, (y - top) / totalHeight)) : 0f;
        float a = lerp(((topColor >> 24) & 255) / 255.0F, ((bottomColor >> 24) & 255) / 255.0F, t) * alpha;
        float r = lerp(((topColor >> 16) & 255) / 255.0F, ((bottomColor >> 16) & 255) / 255.0F, t);
        float g = lerp(((topColor >> 8) & 255) / 255.0F, ((bottomColor >> 8) & 255) / 255.0F, t);
        float b = lerp((topColor & 255) / 255.0F, (bottomColor & 255) / 255.0F, t);
        buffer.addVertex(pose, x, y, z).setColor(r, g, b, a);
    }

    private static float lerp(float from, float to, float t) {
        return from + (to - from) * t;
    }

    private static boolean isNametagShowing(Minecraft mc, LivingEntity entity) {
        if (mc.gui.hud.isHidden()) return false;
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
