package org.alku.life_contract.items;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import org.alku.life_contract.ContractEvents;
import org.alku.life_contract.Life_contract;
import org.alku.life_contract.accessory.AccessoryEffects;
import org.alku.life_contract.events.GameEventManager;
import org.alku.life_contract.follower.FollowerEvents;
import org.alku.life_contract.market.SublimationAccount;
import org.alku.life_contract.market.SublimationRewards;
import org.alku.life_contract.mutation.MutationCombatEvents;
import org.alku.life_contract.mutation.MutationService;

import java.util.List;
import java.util.Random;
import java.util.UUID;

@EventBusSubscriber(modid = Life_contract.MODID)
public final class SublimationDropHandler {

    private static final Random RANDOM = new Random();

    private SublimationDropHandler() {}

    /** 本局是否已经发过"首杀"奖励。 */
    private static boolean firstBloodClaimed;

    /** 每局开始时由 {@code GameEventManager.startGame} 调用。 */
    public static void resetFirstBlood() {
        firstBloodClaimed = false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPlayerKilled(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer victim)) return;
        Entity attacker = event.getSource().getEntity();
        long balance = SublimationAccount.balance(victim);
        if (attacker instanceof Mob mob && balance > 0) {
            shareWithFaction(victim, mob, balance);
            return;
        }
        if (!(attacker instanceof ServerPlayer killer) || killer == victim) return;

        // 向下取整，先除后乘以免大额余额溢出。
        long transfer = balance / 5 * 4 + balance % 5 * 4 / 5;
        if (transfer > 0 && SublimationAccount.spend(victim, transfer)) {
            receive(killer, transfer);
        }

        if (!GameEventManager.isGameActive()) return;
        if (!firstBloodClaimed) {
            firstBloodClaimed = true;
            SublimationRewards.awardFirstBlood(killer);
        } else {
            SublimationRewards.awardPlayerKill(killer);
        }
    }

    private static void shareWithFaction(ServerPlayer victim, Mob mob, long balance) {
        String mod = BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).getNamespace();
        // 普通宠物与守卫也可能有主人，只有感染阵营的生物参与结算。
        if (!FollowerEvents.isContractAlly(mob)
                && ContractEvents.findPlayerForContractMod(victim.server, mod) == null) return;
        UUID team = MutationCombatEvents.resolveTeam(mob);
        if (team == null) return;
        List<ServerPlayer> members = victim.server.getPlayerList().getPlayers().stream()
                .filter(player -> player != victim && !player.hasDisconnected() && !player.isSpectator())
                .filter(player -> team.equals(MutationService.teamId(player)))
                .toList();
        if (members.isEmpty() || !SublimationAccount.spend(victim, balance)) return;

        long share = balance / members.size();
        long remainder = balance % members.size();
        int start = RANDOM.nextInt(members.size());
        for (int i = 0; i < members.size(); i++) {
            long amount = share + (i < remainder ? 1 : 0);
            if (amount > 0) receive(members.get((start + i) % members.size()), amount);
        }
    }

    private static void receive(ServerPlayer player, long amount) {
        SublimationAccount.credit(player, amount);
        player.sendSystemMessage(Component.translatable("gui.life_contract.shop.reward",
                Component.translatable("gui.life_contract.shop.reason.transfer"), amount));
    }

    @SubscribeEvent
    public static void onLivingDrops(LivingDropsEvent event) {
        if (event.getEntity().level().isClientSide || event.getEntity() instanceof Player) return;

        ItemEntity drop = new ItemEntity(
                event.getEntity().level(),
                event.getEntity().getX(),
                event.getEntity().getY(),
                event.getEntity().getZ(),
                new ItemStack(Life_contract.SUBLIMATION.get(), dropCount(event))
        );
        event.getDrops().add(drop);
    }

    /** 基础掉落 1 个；击杀者的饰品可能提供额外掉落（SUBLIMATION_PERCENT）。 */
    private static int dropCount(LivingDropsEvent event) {
        Player killer = resolveKiller(event);
        if (killer == null) {
            return 1;
        }

        double bonus = AccessoryEffects.sublimationBonus(killer);
        if (bonus <= 0.0D) {
            return 1;
        }

        int count = 1 + (int) Math.floor(bonus);
        if (RANDOM.nextDouble() < bonus - Math.floor(bonus)) {
            count++;
        }
        return count;
    }

    private static Player resolveKiller(LivingDropsEvent event) {
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof Player player) {
            return player;
        }
        LivingEntity victim = event.getEntity();
        return victim.getKillCredit() instanceof Player credit ? credit : null;
    }
}
