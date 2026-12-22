package dev.jeremyseq.events;

import dev.jeremyseq.CritTracker;
import dev.jeremyseq.config.DamageIndicatorsConfig;
import dev.jeremyseq.damage_text.DamageTextHandler;
import dev.jeremyseq.overlays.IndicatorOverlay;
import net.minecraft.client.Minecraft;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class DamageHandler {

    private static final long RECENT_HIT_DURATION_MS = 6000;

    private static float lastHealth = -1;
    public static final HashMap<Integer, Float> lastHealthForOtherEntities = new HashMap<>();
    public static final HashMap<Integer, Long> recentlyDamagedByPlayer = new HashMap<>();

    public static boolean wasRecentlyDamagedByPlayer(int entityId) {
        Long time = recentlyDamagedByPlayer.get(entityId);
        if (time == null) return false;
        if (System.currentTimeMillis() - time > RECENT_HIT_DURATION_MS) {
            recentlyDamagedByPlayer.remove(entityId);
            return false;
        }
        return true;
    }

    public static void register() {
        ClientTickHandler.register(DamageHandler::onClientTick);
    }

    private static void onClientTick() {
        if (Minecraft.getInstance().player == null) return;
        Player player = Minecraft.getInstance().player;

        // directional indicator
        if (DamageIndicatorsConfig.INSTANCE.enableDirectionalIndicator) {
            float currentHealth = player.getHealth();
            boolean tookDamage = lastHealth != -1 && currentHealth < lastHealth;
            lastHealth = currentHealth;

            if (player.getLastDamageSource() != null && player.getLastDamageSource().getSourcePosition() != null) {
                Vec3 damageSource = player.getLastDamageSource().getSourcePosition();
                if (tookDamage) {
                    IndicatorOverlay.triggerOverlay(damageSource);
                }
            }
        }

        AABB aabb = new AABB(
                player.getX() - 50, player.getY() - 50, player.getZ() - 50,
                player.getX() + 50, player.getY() + 50, player.getZ() + 50
        );

        List<Entity> nearbyEntities = player.level().getEntities(player, aabb);
        Set<Integer> inRangeEntityIds = new HashSet<>();

        for (Entity entity : nearbyEntities) {
            if (entity instanceof LivingEntity livingEntity) {
                inRangeEntityIds.add(livingEntity.getId());
                if (lastHealthForOtherEntities.containsKey(livingEntity.getId())) {
                    if (livingEntity.getHealth() < lastHealthForOtherEntities.get(livingEntity.getId())) {
                        DamageSource source = livingEntity.getLastDamageSource();
                        boolean playerHit = source != null && source.getEntity() != null && source.getEntity().getId() == player.getId();

                        if (playerHit) {
                            recentlyDamagedByPlayer.put(livingEntity.getId(), System.currentTimeMillis());
                            boolean wasKill = !livingEntity.isAlive();
                            boolean wasCrit = CritTracker.lastAttackWasCrit;
                            IndicatorOverlay.triggerHitmarker(wasKill, wasCrit);
                        }

                        if (DamageIndicatorsConfig.INSTANCE.enableDamageText) {
                            if (DamageTextHandler.SELF_DAMAGE_TEXT || entity.getId() != Minecraft.getInstance().player.getId()) {
                                double x = entity.getX();
                                double y = entity.getY() + entity.getEyeHeight();
                                double z = entity.getZ();
                                float damage = lastHealthForOtherEntities.get(livingEntity.getId()) - livingEntity.getHealth();

                                DamageTextHandler.damageTexts.add(new DamageTextHandler.DamageText(x, y, z, damage, source));
                            }
                        }
                    }
                }
                lastHealthForOtherEntities.put(livingEntity.getId(), livingEntity.getHealth());
            }
        }

        lastHealthForOtherEntities.keySet().removeIf(id -> !inRangeEntityIds.contains(id));
        recentlyDamagedByPlayer.keySet().removeIf(id -> !inRangeEntityIds.contains(id));
    }
}