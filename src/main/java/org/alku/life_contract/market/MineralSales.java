package org.alku.life_contract.market;

import com.lowdragmc.lowdraglib2.gui.holder.ModularUIContainerMenu;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.Tags;
import org.alku.life_contract.client.SublimationShopUIHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class MineralSales {
    private static final int SALE_PRICE_MULTIPLIER = 16;

    private MineralSales() {}

    // 部分模组未标记通用矿物标签，只补充明确的矿物，不把工具或技能水晶当材料。
    private static final Set<String> EXTRA_MINERALS = Set.of(
            "spd:salt_crystal", "spd:lightning_salt_crystal", "caerula_arbor:ocean_crystal",
            "caerula_arbor:moist_crystal_item", "phayriosisreborn:raw_plutonium",
            "phayriosisreborn:raw_plutonium_239", "phayriosisreborn:plutonium_239ingot");

    public record Offer(int slot, ResourceLocation id, int count, int price) {
        public ItemStack icon() {
            return BuiltInRegistries.ITEM.get(id).getDefaultInstance();
        }
    }

    public static List<Offer> offers(Player player) {
        var items = player.getInventory().items;
        List<Offer> offers = new ArrayList<>();
        for (int slot = 0; slot < items.size(); slot++) {
            ItemStack stack = items.get(slot);
            int price = unitPrice(stack);
            if (price > 0) {
                offers.add(new Offer(slot, BuiltInRegistries.ITEM.getKey(stack.getItem()), stack.getCount(), price));
            }
        }
        return offers;
    }

    static boolean isMineral(ItemStack stack) {
        return stack.is(Items.GLOWSTONE_DUST) || basePrice(stack) > 0;
    }

    private static int unitPrice(ItemStack stack) {
        if (stack.isEmpty() || stack.isDamageableItem() || !stack.getComponentsPatch().isEmpty()) return 0;
        return basePrice(stack) * SALE_PRICE_MULTIPLIER;
    }

    private static int basePrice(ItemStack stack) {
        if (stack.is(Items.NETHERITE_INGOT)) return 32;
        if (stack.is(Items.ANCIENT_DEBRIS) || stack.is(Items.NETHERITE_SCRAP)) return 8;
        if (stack.is(Items.DIAMOND) || stack.is(Tags.Items.ORES_DIAMOND)) return 8;
        if (stack.is(Items.EMERALD) || stack.is(Tags.Items.ORES_EMERALD)) return 4;
        if (stack.is(Items.GOLD_INGOT) || stack.is(Items.RAW_GOLD) || stack.is(Tags.Items.ORES_GOLD)) return 2;
        if (stack.is(Items.COAL) || stack.is(Items.REDSTONE) || stack.is(Items.LAPIS_LAZULI)
                || stack.is(Items.QUARTZ) || stack.is(Items.AMETHYST_SHARD)) return 1;
        if (stack.is(Tags.Items.ORES) || stack.is(Tags.Items.RAW_MATERIALS) || stack.is(Tags.Items.INGOTS)) return 1;
        if (stack.is(Tags.Items.GEMS)) return 2;

        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        String path = id.getPath();
        if (EXTRA_MINERALS.contains(id.toString()) || path.endsWith("_ore") || path.endsWith("_ingot")) return 1;
        return path.endsWith("_gem") ? 2 : 0;
    }

    public static ShopFeedbackPayload sell(ServerPlayer player, MineralSalePayload request) {
        var inventory = player.getInventory();
        int slot = request.slot();
        if (!(player.containerMenu instanceof ModularUIContainerMenu menu)
                || menu.containerId != request.menuId()
                || !(menu.uiHolder instanceof SublimationShopUIHolder shop) || !shop.isStillValid(player)
                || slot < 0 || slot >= inventory.items.size()) {
            return failure();
        }
        ItemStack stack = inventory.items.get(slot);
        int price = unitPrice(stack);
        if (price <= 0 || price != request.expectedPrice()
                || !BuiltInRegistries.ITEM.getKey(stack.getItem()).equals(request.itemId())
                || stack.getCount() != request.expectedCount()) {
            return failure();
        }
        int quantity = request.wholeStack() ? stack.getCount() : 1;
        long income = (long) price * quantity;
        if (SublimationAccount.balance(player) > Long.MAX_VALUE - income) return failure();

        Component name = stack.getHoverName();
        stack.shrink(quantity);
        inventory.setChanged();
        player.connection.send(new ClientboundContainerSetSlotPacket(
                ClientboundContainerSetSlotPacket.PLAYER_INVENTORY, 0, slot, inventory.getItem(slot)));
        player.inventoryMenu.broadcastChanges();
        SublimationAccount.credit(player, income);
        Component result = Component.translatable("gui.life_contract.shop.sold", name, quantity, income);
        player.sendSystemMessage(result);
        return new ShopFeedbackPayload(true, result.getString(160));
    }

    private static ShopFeedbackPayload failure() {
        return new ShopFeedbackPayload(false, Component.translatable("gui.life_contract.shop.sale_failed").getString());
    }
}
