package dev.jeremyseq.damage_text;

import dev.jeremyseq.config.DamageIndicatorsConfig;
import dev.jeremyseq.events.DamageHandler;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.awt.*;

public class HealthBarRenderer {

    public static void render(PoseStack poseStack, float partialTick) {
        if (!DamageIndicatorsConfig.INSTANCE.enableHealthBars) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }

        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        if (DamageIndicatorsConfig.INSTANCE.onlyShowTargetHealthBar) {
            if (mc.hitResult instanceof EntityHitResult entityHitResult) {
                int id = entityHitResult.getEntity().getId();
                renderHealthBar(poseStack, id, bufferSource, partialTick);
            }
        } else {
            for (int entityId : DamageHandler.lastHealthForOtherEntities.keySet()) {
                renderHealthBar(poseStack, entityId, bufferSource, partialTick);
            }
        }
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

    private static void renderHealthBar(PoseStack poseStack, int entityId, MultiBufferSource.BufferSource bufferSource, float partialTick) {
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
                y, (float) entityPos.z, 20d)) {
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
        String damage = String.valueOf(Math.round(DamageHandler.lastHealthForOtherEntities.get(entityId)));
        String maxHealth = String.valueOf((int) Math.ceil(entity.getMaxHealth()));

        String text = damage + " / " + maxHealth;

        // handle color
        int color = new Color(255, 255, 255).getRGB();

        int textWidth = fontRenderer.width(text);
        int textHeight = fontRenderer.lineHeight;

        // render the text
        fontRenderer.drawInBatch(text, -textWidth/2f, -textHeight/2f, color, false, poseStack.last().pose(), bufferSource, displayMode, 0, 15728880);

        poseStack.popPose();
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
