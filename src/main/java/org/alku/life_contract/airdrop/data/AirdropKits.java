package org.alku.life_contract.airdrop.data;

import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.neoforged.fml.ModList;
import org.alku.life_contract.airdrop.Airdrop;

import java.util.List;
import java.util.Optional;

/** 每名玩家一行。枪内装弹与备用弹药分开计算，避免双人箱里只有第一把枪能用。 */
final class AirdropKits {
    private record Gear(String preferred, String alternative, Item fallback) {
        ItemStack create() {
            return BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(preferred))
                    .or(() -> BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(alternative)))
                    .orElse(fallback).getDefaultInstance();
        }
    }

    private static final Gear HELMET = new Gear("caerula_arbor:chitin_armor_helmet", "spd:salt_crystal_helmet", Items.IRON_HELMET);
    private static final Gear VEST = new Gear("phayriosisreborn:biometal_armor_chestplate", "spore:inf_chest", Items.IRON_CHESTPLATE);
    private static final Gear LEGS = new Gear("spd:salt_crystal_leggings", "spore:inf_pants", Items.IRON_LEGGINGS);
    private static final Gear BOOTS = new Gear("spore:inf_boots", "spd:salt_crystal_boots", Items.IRON_BOOTS);
    private static final Gear KNIFE = new Gear("spore:knife", "caerula_arbor:chitin_knife", Items.IRON_SWORD);
    private static final Gear RAPIER = new Gear("spore:rapier", "caerula_arbor:chitin_sword", Items.DIAMOND_SWORD);
    private static final Gear SWORD = new Gear("spd:grudge_forged_sword", "phayriosisreborn:biometal_sword", Items.IRON_SWORD);

    private static final Gear GREAT_SWORD = new Gear("spore:greatsword", "phayriosisreborn:biometal_greatsword", Items.DIAMOND_SWORD);
    private static final Gear AEGIR = new Gear("caerula_arbor:aegir_sword", "spore:saber", Items.DIAMOND_SWORD);
    private static final Gear CRIMSON_SABER = new Gear("phayriosisreborn:crimsonscale_saber", "spore:scythe", Items.IRON_SWORD);
    private static final Gear HALBERD = new Gear("spore:halberd", "phayriosisreborn:biometal_greatsword", Items.DIAMOND_AXE);
    private static final Gear GRUDGE_AXE = new Gear("spd:grudge_forged_axe", "caerula_arbor:chitin_axe", Items.IRON_AXE);
    private static final Gear THROWING_SPEAR = new Gear("spd:grudge_remains_spear", "spore:infected_spear", Items.TRIDENT);

    private record Loadout(String gun, int reserve, Gear... gear) {
        Loadout(Gear primary, Gear armor, Gear equipment) {
            this(null, 0, primary, armor, equipment);
        }
    }

    private static final List<List<Loadout>> KITS = List.of(
            // 单人：自动武器按射速配弹，精确射手和霰弹枪按单发威力限制备弹。
            List.of(new Loadout("m4a1", 60, HELMET, BOOTS)),
            List.of(new Loadout("m16a1", 40, LEGS, KNIFE)),
            List.of(new Loadout("hk_mp5a5", 90, VEST, BOOTS)),
            List.of(new Loadout("sks_tactical", 30, HELMET, KNIFE)),
            List.of(new Loadout("m870", 15, VEST, HELMET)),
            // 近战：强力副武器配低穿甲手枪。
            List.of(new Loadout("glock_17", 34, RAPIER, LEGS, BOOTS)),
            // 双人：每人一件防具，两把枪分别配弹，避免一次发放两套主力步枪。
            List.of(new Loadout("m16a1", 20, BOOTS), new Loadout("glock_17", 17, VEST)),
            List.of(new Loadout("hk_mp5a5", 30, HELMET), new Loadout("m1911", 14, LEGS)),
            List.of(new Loadout("m9a4", 34, VEST), new Loadout("glock_17", 17, BOOTS, SWORD)),
            // 单人近战：大剑重击、半血以上增伤的配剑、加速追击的军刀，副枪只给一匣备弹。
            List.of(new Loadout("glock_17", 17, GREAT_SWORD, BOOTS)),
            List.of(new Loadout("m1911", 7, AEGIR, HELMET)),
            List.of(new Loadout("m9a4", 17, CRIMSON_SABER, LEGS)),
            // 双人前排与后援：战戟配轻甲；一次性怨骸投矛另配可持续作战的斧头。
            List.of(new Loadout(HALBERD, HELMET, BOOTS), new Loadout("glock_17", 34, VEST)),
            List.of(new Loadout(GRUDGE_AXE, LEGS, THROWING_SPEAR), new Loadout("m1911", 14, BOOTS))
    );

    private AirdropKits() {}

    static int count() {
        return KITS.size();
    }

    static NonNullList<ItemStack> create(int index) {
        var items = NonNullList.withSize(27, ItemStack.EMPTY);
        var kit = KITS.get(index);
        boolean solo = kit.size() == 1;
        for (int i = 0; i < kit.size(); i++) {
            Loadout loadout = kit.get(i);
            int row = solo ? 9 : i * 18;
            int gearStart = row;
            if (loadout.gun() != null) {
                Weapon weapon = weaponFor(loadout);
                items.set(row, weapon.gun());
                int slot = row + 1;
                ItemStack reserve = weapon.reserve();
                gearStart = row + 7 - loadout.gear().length;
                while (!reserve.isEmpty() && slot < gearStart) {
                    items.set(slot++, reserve.split(Math.min(64, reserve.getMaxStackSize())));
                }
            }
            for (Gear gear : loadout.gear()) {
                items.set(gearStart++, gear.create());
            }
            items.set(row + 7, new ItemStack(Items.COOKED_BEEF, solo ? 8 : 4));
            items.set(row + 8, PotionContents.createItemStack(Items.POTION, Potions.HEALING));
        }
        return items;
    }

    private record Weapon(ItemStack gun, ItemStack reserve) {}

    private static Weapon weaponFor(Loadout loadout) {
        if (ModList.get().isLoaded("tacz")) {
            try {
                Weapon weapon = buildTaczWeapon(loadout);
                if (weapon != null) return weapon;
            } catch (ReflectiveOperationException | LinkageError e) {
                Airdrop.LOGGER.warn("Failed to build TaCZ airdrop weapon {}", loadout.gun(), e);
            }
        }
        return new Weapon(new ItemStack(Items.BOW), new ItemStack(Items.ARROW, 16));
    }

    // TaCZ 是可选模组。读取服务端当前枪包的口径、弹容与射击模式，按其 API 构造完整物品。
    private static Weapon buildTaczWeapon(Loadout loadout) throws ReflectiveOperationException {
        Class<?> api = Class.forName("com.tacz.guns.api.TimelessAPI");
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath("tacz", loadout.gun());
        Optional<?> index = (Optional<?>) api.getMethod("getCommonGunIndex", ResourceLocation.class).invoke(null, id);
        if (index.isEmpty()) return null;

        Object gunIndex = index.get();
        Object data = gunIndex.getClass().getMethod("getGunData").invoke(gunIndex);
        Class<?> type = data.getClass();
        ResourceLocation ammoId = (ResourceLocation) type.getMethod("getAmmoId").invoke(data);
        int capacity = (int) type.getMethod("getAmmoAmount").invoke(data);
        List<?> modes = (List<?>) type.getMethod("getFireModeSet").invoke(data);
        if (ammoId == null || capacity < 1 || modes.isEmpty()) return null;
        Optional<?> ammoIndex = (Optional<?>) api.getMethod("getCommonAmmoIndex", ResourceLocation.class).invoke(null, ammoId);
        if (ammoIndex.isEmpty()) return null;

        Class<?> guns = Class.forName("com.tacz.guns.api.item.builder.GunItemBuilder");
        Object builder = guns.getMethod("create").invoke(null);
        guns.getMethod("setId", ResourceLocation.class).invoke(builder, id);
        guns.getMethod("setFireMode", modes.getFirst().getClass()).invoke(builder, modes.getFirst());
        // 所选型号均为闭膛或手动枪机，膛内一发计入首匣总数。
        guns.getMethod("setAmmoInBarrel", boolean.class).invoke(builder, true);
        guns.getMethod("setAmmoCount", int.class).invoke(builder, capacity - 1);
        ItemStack gun = (ItemStack) guns.getMethod("build").invoke(builder);

        Class<?> ammo = Class.forName("com.tacz.guns.api.item.builder.AmmoItemBuilder");
        Object ammoBuilder = ammo.getMethod("create").invoke(null);
        ammo.getMethod("setId", ResourceLocation.class).invoke(ammoBuilder, ammoId);
        ItemStack cartridge = (ItemStack) ammo.getMethod("build").invoke(ammoBuilder);
        if (gun.isEmpty() || cartridge.isEmpty()) return null;
        return new Weapon(gun, cartridge.copyWithCount(loadout.reserve()));
    }
}
