package org.alku.life_contract.market;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.alku.life_contract.ContractEvents;
import org.alku.life_contract.client.SublimationShopUIHolder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 升华商店的兑换逻辑。
 */
public final class BulletShopService {
    private static final int PRICE = 30;
    private static final int QUANTITY = 5;
    public static final int SIGNAL_GUN_PRICE = 100;
    public static final int COOKED_BEEF_PRICE = 10;

    /** 羊毛：方便搭掩体/铺路，价格刻意压低。 */
    public static final int WOOL_PRICE = 2;
    public static final int WOOL_QUANTITY = 16;

    private BulletShopService() {
    }

    // ==================== 商品列表 ====================

    /** 契约模组自带的弹药（按模组 id + 命名规则筛选）。 */
    public static List<ItemStack> findContractAmmoStacks(net.minecraft.world.entity.player.Player player) {
        String contractMod = ContractEvents.getEffectiveContractMod(player);
        if (contractMod == null || contractMod.isBlank() || "tacz".equals(contractMod)) {
            return List.of();
        }

        return BuiltInRegistries.ITEM.entrySet().stream()
                .filter(entry -> entry.getKey().location().getNamespace().equals(contractMod))
                .filter(entry -> isAmmoPath(entry.getKey().location()))
                .map(entry -> new ItemStack(entry.getValue()))
                .sorted(Comparator.comparing(stack -> stack.getHoverName().getString()))
                .toList();
    }

    /** 羊毛：走原版 {@code #minecraft:wool} 标签，模组新增的羊毛也会一并出现在商店里。 */
    public static List<ItemStack> findWoolStacks() {
        List<ItemStack> stacks = new ArrayList<>();
        for (var holder : BuiltInRegistries.ITEM.getTagOrEmpty(ItemTags.WOOL)) {
            stacks.add(new ItemStack(holder.value()));
        }
        stacks.sort(Comparator.comparing(stack -> stack.getHoverName().getString()));
        return stacks;
    }

    // ==================== 兑换 ====================

    /** 单次最多买几份：防手滑，也避免一次把队伍经济清空。 */
    public static final int MAX_BUNDLES = 8;

    /** 兑换结果：{@code success} 决定界面反馈的颜色，{@code message} 直接显示给玩家。 */
    public record PurchaseResult(boolean success, Component message) {
    }

    /**
     * 按商品 id 兑换。
     * <p>
     * 只信 id：价格、数量、发放内容全部由 {@link ShopCatalog} 查表得到，
     * 客户端既改不了价格，也不会因为界面与服务端不同步而发错东西。
     *
     * @param bundles 买几份（1 ~ {@link #MAX_BUNDLES}）；右键快速购买就是传 5
     */
    public static PurchaseResult purchase(ServerPlayer player, String productId, int bundles) {
        if (!(player.containerMenu instanceof ModularUIContainerMenu menu)
                || !(menu.uiHolder instanceof SublimationShopUIHolder shop) || !shop.isStillValid(player)) {
            return new PurchaseResult(false, Component.translatable("gui.life_contract.shop.invalid_item"));
        }
        ShopProduct product = shop.productById(productId);
        if (product == null || !ShopCatalog.canPurchase(product.template())
                || (product.id().startsWith("ammo.contract.")
                && !BuiltInRegistries.ITEM.getKey(product.template().getItem()).getNamespace()
                        .equals(ContractEvents.getEffectiveContractMod(player)))) {
            return new PurchaseResult(false, Component.translatable("gui.life_contract.shop.invalid_item"));
        }

        int count = Mth.clamp(bundles, 1, MAX_BUNDLES);
        ItemStack template = product.template();
        int totalPrice = product.price() * count;
        int totalQuantity = product.quantity() * count;

        // 先算背包空间，再看钱：两边都不够时优先提示"背包满"，那是玩家能立刻解决的问题
        if (freeSpaceFor(player, template) < totalQuantity) {
            return new PurchaseResult(false, Component.translatable("gui.life_contract.shop.inventory_full"));
        }

        long balance = SublimationAccount.balance(player);
        if (balance < totalPrice) {
            return new PurchaseResult(false, Component.translatable(
                    "gui.life_contract.shop.not_enough_detail", totalPrice, balance));
        }

        var ingredients = product.ingredients();
        if (product.isCraft() && ingredients.isEmpty()) {
            return new PurchaseResult(false, Component.translatable("gui.life_contract.shop.invalid_item"));
        }
        for (var entry : ingredients.entrySet()) {
            int needed = entry.getValue() * count - ShopProduct.available(player, entry.getKey());
            if (needed > 0) {
                return new PurchaseResult(false, Component.translatable("gui.life_contract.shop.missing",
                        entry.getKey().getDescription(), needed));
            }
        }
        if (!SublimationAccount.spend(player, totalPrice)) {
            return new PurchaseResult(false, Component.translatable("gui.life_contract.shop.not_enough", totalPrice));
        }
        var inventory = player.getInventory();
        List<ItemStack> before = new ArrayList<>(inventory.getContainerSize());
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            before.add(inventory.getItem(slot).copy());
        }
        ingredients.forEach((item, quantity) -> {
            int remaining = quantity * count;
            for (ItemStack stack : player.getInventory().items) {
                if (!stack.is(item)) continue;
                int used = Math.min(stack.getCount(), remaining);
                stack.shrink(used);
                remaining -= used;
                if (remaining == 0) break;
            }
        });
        give(player, template, totalQuantity);
        // 商店菜单不含背包槽。直接同步背包索引，连同合成消耗的材料和副手一起更新。
        for (int slot = 0; slot < before.size(); slot++) {
            ItemStack current = inventory.getItem(slot);
            if (!ItemStack.matches(before.get(slot), current)) {
                player.connection.send(new ClientboundContainerSetSlotPacket(
                        ClientboundContainerSetSlotPacket.PLAYER_INVENTORY, 0, slot, current));
            }
        }
        return new PurchaseResult(true, Component.translatable("gui.life_contract.shop.purchased",
                template.getHoverName(), totalQuantity, totalPrice));
    }

    public static int getAmmoPrice() {
        return PRICE;
    }

    public static int getAmmoQuantity() {
        return QUANTITY;
    }

    // ==================== 工具方法 ====================

    private static boolean isAmmoPath(ResourceLocation id) {
        String path = id.getPath().toLowerCase(Locale.ROOT);
        return path.contains("bullet") || path.contains("ammo") || path.contains("round")
                || path.contains("cartridge") || path.contains("shell") || path.contains("shot");
    }

    /** 背包还能装下多少个该物品（空槽按整组算，已有同类堆叠按剩余空间算）。 */
    private static int freeSpaceFor(ServerPlayer player, ItemStack template) {
        int max = Math.max(1, template.getMaxStackSize());
        int free = 0;
        for (ItemStack slot : player.getInventory().items) {
            if (slot.isEmpty()) {
                free += max;
            } else if (ItemStack.isSameItemSameComponents(slot, template)) {
                free += Math.max(0, Math.min(slot.getMaxStackSize(), max) - slot.getCount());
            }
        }
        return free;
    }

    /** 发放奖励：超出单组上限就拆成多组；背包塞不下时掉在脚下，绝不凭空吞掉。 */
    private static void give(ServerPlayer player, ItemStack template, int total) {
        int remaining = total;
        int max = Math.max(1, template.getMaxStackSize());
        while (remaining > 0) {
            int chunk = Math.min(remaining, max);
            ItemStack stack = template.copyWithCount(chunk);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
            remaining -= chunk;
        }
        player.getInventory().setChanged();
        player.inventoryMenu.broadcastChanges();
        player.containerMenu.broadcastChanges();
    }
}
