package org.alku.life_contract.events;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import org.alku.life_contract.Life_contract;

final class TeamBalance {
    private static final ResourceLocation BONUS = ResourceLocation.fromNamespaceAndPath(
            Life_contract.MODID, "team_balance");

    private TeamBalance() {}

    static int teamCount(int players, int mods, int configuredLimit) {
        int limit = Math.min(players, Math.min(mods, configuredLimit));
        // 尽量每队至少两人。无法平分时，两队的相对人数差最小。
        for (int count = Math.min(limit, players / 2); count > 2; count--) {
            if (players % count == 0) return count;
        }
        return Math.min(limit, 2);
    }

    static double factor(int size, int largest) {
        return Math.min(2.0, (largest - size) / (double) size);
    }

    static void apply(ServerPlayer player, double factor) {
        float oldMax = player.getMaxHealth();
        update(player.getAttribute(Attributes.MAX_HEALTH), 0.20 * factor);
        update(player.getAttribute(Attributes.ATTACK_DAMAGE), 0.12 * factor);
        update(player.getAttribute(Attributes.MOVEMENT_SPEED), 0.06 * factor);

        // 满血时补齐新增生命，受伤时避免人数变化产生额外治疗。
        float newMax = player.getMaxHealth();
        if (oldMax != newMax && (player.getHealth() >= oldMax || player.getHealth() > newMax)) {
            player.setHealth(newMax);
        }
    }

    private static void update(AttributeInstance attribute, double amount) {
        if (attribute == null) return;
        AttributeModifier current = attribute.getModifier(BONUS);
        if (amount == 0) {
            if (current != null) attribute.removeModifier(BONUS);
        } else if (current == null || current.amount() != amount) {
            attribute.addOrUpdateTransientModifier(new AttributeModifier(
                    BONUS, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
    }
}
