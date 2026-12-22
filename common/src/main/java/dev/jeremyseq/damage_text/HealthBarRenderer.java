package dev.jeremyseq.damage_text;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.jeremyseq.config.DamageIndicatorsConfig;
import dev.jeremyseq.events.DamageHandler;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;

public class HealthBarRenderer {

    private static final int FULL_BRIGHT = 0xF000F0;

    public static void render(SubmitNodeCollector collector, Camera camera, float partialTick) {
        if (!DamageIndicatorsConfig.INSTANCE.enableHealthBars) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) {
            return;
        }

        if (DamageIndicatorsConfig.INSTANCE.onlyShowTargetHealthBar) {
            if (mc.hitResult instanceof EntityHitResult entityHitResult) {
                int id = entityHitResult.getEntity().getId();
                renderHealthBar(collector, id, camera, partialTick);
            }
        } else {
            for (int entityId : new ArrayList<>(DamageHandler.lastHealthForOtherEntities.keySet())) {
                renderHealthBar(collector, entityId, camera, partialTick);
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

    private static void renderHealthBar(SubmitNodeCollector collector, int entityId, Camera camera, float partialTick) {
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
                y, (float) entityPos.z, 20d)) {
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

        String current = String.valueOf(Math.round(health));
        String maxHealth = String.valueOf((int) Math.ceil(entity.getMaxHealth()));
        String text = current + " / " + maxHealth;

        float textWidth = font.width(text);
        float textHeight = font.lineHeight;

        collector.submitText(
                poseStack,
                -textWidth / 2f,
                -textHeight / 2f,
                Component.literal(text).getVisualOrderText(),
                false,
                Font.DisplayMode.SEE_THROUGH,
                FULL_BRIGHT,
                0xFFFFFFFF,
                0,
                0
        );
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
