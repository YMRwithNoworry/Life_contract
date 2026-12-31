package org.alku.life_contract.market;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.alku.life_contract.Life_contract;
import org.alku.life_contract.NetworkHandler;

@EventBusSubscriber(modid = Life_contract.MODID)
public final class SublimationAccount {
    private static final String KEY = "life_contract:sublimation";

    private SublimationAccount() {}

    // NeoForge 在重生时自动复制 PlayerPersisted。客户端仅保存本人的余额镜像。
    public static long balance(Player player) {
        return player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getLong(KEY);
    }

    public static void setBalance(Player player, long balance) {
        CompoundTag data = player.getPersistentData();
        CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
        persisted.putLong(KEY, balance);
        data.put(Player.PERSISTED_NBT_TAG, persisted);
    }

    public static void credit(ServerPlayer player, long amount) {
        if (amount <= 0) return;
        setBalance(player, Math.addExact(balance(player), amount));
        sync(player);
    }

    public static boolean spend(ServerPlayer player, long amount) {
        long current = balance(player);
        if (amount < 0 || amount > current) return false;
        if (amount > 0) {
            setBalance(player, current - amount);
            sync(player);
        }
        return true;
    }

    private static void sync(ServerPlayer player) {
        NetworkHandler.sendToPlayer(player, new BalancePayload(balance(player)));
    }

    public record BalancePayload(long amount) implements CustomPacketPayload {
        public static final Type<BalancePayload> TYPE = NetworkHandler.type("sublimation_balance");
        public static final StreamCodec<RegistryFriendlyByteBuf, BalancePayload> STREAM_CODEC =
                NetworkHandler.codec((buf, packet) -> buf.writeVarLong(packet.amount()),
                        buf -> new BalancePayload(buf.readVarLong()));

        @Override
        public Type<BalancePayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    public static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var inventory = player.getInventory();
        long legacy = 0;
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            if (stack.is(Life_contract.SUBLIMATION.get())) {
                legacy += stack.getCount();
                inventory.setItem(slot, ItemStack.EMPTY);
            }
        }
        if (legacy > 0) {
            inventory.setChanged();
            player.containerMenu.broadcastChanges();
            credit(player, legacy);
        } else {
            sync(player);
        }
    }

    @SubscribeEvent
    public static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    @SubscribeEvent
    public static void onDimensionChange(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) sync(player);
    }

    // 在原版尝试插入背包前入账，保留拾取延迟、专属掉落和其他模组的拾取限制。
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onPickup(ItemEntityPickupEvent.Pre event) {
        var item = event.getItemEntity();
        ItemStack stack = item.getItem();
        if (!stack.is(Life_contract.SUBLIMATION.get()) || !item.isAlive()
                || !(event.getPlayer() instanceof ServerPlayer player) || event.canPickup() == TriState.FALSE) return;
        if (event.canPickup() != TriState.TRUE && (item.hasPickUpDelay()
                || (item.getTarget() != null && !item.getTarget().equals(player.getUUID())))) return;

        event.setCanPickup(TriState.FALSE);
        int amount = stack.getCount();
        player.take(item, amount);
        item.discard();
        credit(player, amount);
        player.onItemPickup(item);
    }
}
