package org.alku.life_contract.events;

import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.alku.life_contract.Life_contract;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

final class ScavengerBounty {
    private static final int DURATION_TICKS = 5 * 60 * 20;
    private static final int EFFECT_TICKS = 40;
    private static final double HEALTH_REWARD = 10.0;
    private static final ResourceLocation REWARD_ID =
            ResourceLocation.fromNamespaceAndPath(Life_contract.MODID, "bounty_health");

    final UUID targetId;
    private int ticksLeft = DURATION_TICKS;
    private final Map<Holder<MobEffect>, MobEffectInstance> applied = new HashMap<>();

    ScavengerBounty(ServerPlayer target) {
        targetId = target.getUUID();
        maintainEffects(target);
        target.sendSystemMessage(Component.literal("§c[清道夫悬赏] §f你的位置已公开！坚持 5 分钟，你将持续获得速度 II 和抗性提升 I。"));
    }

    boolean tick(ServerPlayer target, boolean paused) {
        if (!paused && --ticksLeft == 0) return false;
        maintainEffects(target);
        return true;
    }

    EventSyncPayload.Bounty snapshot(ServerPlayer target) {
        return new EventSyncPayload.Bounty(target.getGameProfile().getName(), (ticksLeft + 19) / 20,
                target.level().dimension().location(), target.blockPosition());
    }

    private void maintainEffects(ServerPlayer target) {
        refresh(target, MobEffects.GLOWING, 0);
        refresh(target, MobEffects.MOVEMENT_SPEED, 1);
        refresh(target, MobEffects.DAMAGE_RESISTANCE, 0);
    }

    private void refresh(ServerPlayer target, Holder<MobEffect> effect, int amplifier) {
        MobEffectInstance current = target.getEffect(effect);
        if (current != null && current.getAmplifier() >= amplifier) {
            if (current.getAmplifier() > amplifier || current.getDuration() > 10 || current.isInfiniteDuration()) return;
        }
        var instance = new MobEffectInstance(effect, Math.min(EFFECT_TICKS, ticksLeft), amplifier, false, false, true);
        // 覆盖低等级药水时让短效增益自然到期，保留原版保存的低等级效果。
        if (target.addEffect(instance) && current == null) applied.put(effect, instance);
    }

    void clearEffects(ServerPlayer target) {
        // 避免清掉其他来源的长效药水或浴血重生的抗性 IV。
        applied.forEach((effect, instance) -> {
            if (instance != null && target.getEffect(effect) == instance && !instance.isInfiniteDuration()
                    && instance.getDuration() <= EFFECT_TICKS && !instance.isVisible()
                    && instance.getAmplifier() == (effect.equals(MobEffects.MOVEMENT_SPEED) ? 1 : 0)) {
                target.removeEffect(effect);
            }
        });
    }

    static void reward(ServerPlayer killer) {
        var health = killer.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) return;
        AttributeModifier previous = health.getModifier(REWARD_ID);
        double total = HEALTH_REWARD;
        if (previous != null) {
            total += previous.amount();
            health.removeModifier(REWARD_ID);
        }
        health.addPermanentModifier(new AttributeModifier(REWARD_ID, total, AttributeModifier.Operation.ADD_VALUE));
    }

    static void copyReward(ServerPlayer original, ServerPlayer replacement) {
        var oldHealth = original.getAttribute(Attributes.MAX_HEALTH);
        var newHealth = replacement.getAttribute(Attributes.MAX_HEALTH);
        if (oldHealth == null || newHealth == null) return;
        var modifier = oldHealth.getModifier(REWARD_ID);
        if (modifier != null && !newHealth.hasModifier(REWARD_ID)) newHealth.addPermanentModifier(modifier);
    }
}
