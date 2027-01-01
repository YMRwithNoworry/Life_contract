package org.alku.life_contract;
import net.neoforged.fml.common.EventBusSubscriber;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

@EventBusSubscriber(modid = Life_contract.MODID, bus = EventBusSubscriber.Bus.GAME)
public class PlayerDamageReduction {

    /** 其他非玩家来源伤害的倍率。 */
    public static final float NON_PLAYER_DAMAGE_MULTIPLIER = 0.4F;

    // 兼容仍加载 TaCZ 的整合包，拦截枪包弹丸和直接伤害类型。
    @SubscribeEvent
    public static void blockTaczDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        var direct = source.getDirectEntity();
        if (source.typeHolder().unwrapKey().filter(key -> "tacz".equals(key.location().getNamespace())).isPresent()
                || (direct != null && "tacz".equals(BuiltInRegistries.ENTITY_TYPE.getKey(direct.getType()).getNamespace()))) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingDamageEvent.Pre event) {
        if (event.getEntity().level().isClientSide) {
            return;
        }

        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        DamageSource source = event.getSource();

        if (source.getEntity() instanceof Player) {
            return;
        }

        event.setNewDamage(event.getNewDamage() * NON_PLAYER_DAMAGE_MULTIPLIER);
    }
}
