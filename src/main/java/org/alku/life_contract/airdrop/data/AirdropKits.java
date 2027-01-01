package org.alku.life_contract.airdrop.data;

import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;

import java.util.List;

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

    private static final Gear CHITIN_SWORD = new Gear("caerula_arbor:chitin_sword", "spd:grudge_forged_sword", Items.IRON_SWORD);
    private static final Gear CHITIN_SHIELD = new Gear("caerula_arbor:chitin_shield", "spore:shield", Items.SHIELD);
    private static final Gear BIO_AXE = new Gear("phayriosisreborn:biometal_axe", "spd:grudge_forged_axe", Items.IRON_AXE);
    private static final Gear BIO_GREATSWORD = new Gear("phayriosisreborn:biometal_greatsword", "spore:greatsword", Items.DIAMOND_SWORD);
    private static final Gear SICKLE = new Gear("spd:bloodthirst_sickle", "spore:sickle", Items.IRON_SWORD);
    private static final Gear MAUL = new Gear("spore:maul", "phayriosisreborn:biometal_greatsword", Items.DIAMOND_AXE);
    private static final Gear CLEAVER = new Gear("spore:cleaver", "caerula_arbor:chitin_axe", Items.IRON_AXE);
    private static final Gear SALT_VEST = new Gear("spd:salt_crystal_chestplate", "caerula_arbor:chitin_armor_chestplate", Items.IRON_CHESTPLATE);
    private static final Gear BIO_BOOTS = new Gear("phayriosisreborn:biometal_armor_boots", "spd:salt_crystal_boots", Items.IRON_BOOTS);

    private static final Gear BOW = new Gear("spore:infected_bow", "spore:infected_crossbow", Items.BOW);
    private static final Gear CROSSBOW = new Gear("spore:infected_crossbow", "spore:infected_bow", Items.CROSSBOW);
    private static final Gear BOOMERANG = new Gear("spore:boomerang", "spd:grudge_remains_spear", Items.TRIDENT);
    private static final Gear SCYTHE = new Gear("spore:scythe", "spd:bloodthirst_sickle", Items.DIAMOND_SWORD);
    private static final Gear BIO_SWORD = new Gear("phayriosisreborn:biometal_sword", "spore:saber", Items.IRON_SWORD);
    private static final Gear CHITIN_AXE = new Gear("caerula_arbor:chitin_axe", "spore:cleaver", Items.IRON_AXE);

    private record Loadout(Gear weapon, Gear... equipment) {}

    private static final List<List<Loadout>> KITS = List.of(
            // 单人重武器：只搭配一件护甲，不再额外配盾。
            List.of(new Loadout(GREAT_SWORD, LEGS)),
            List.of(new Loadout(BIO_GREATSWORD, HELMET)),
            List.of(new Loadout(HALBERD, BIO_BOOTS)),
            List.of(new Loadout(MAUL, HELMET)),
            List.of(new Loadout(SCYTHE, LEGS)),
            List.of(new Loadout(AEGIR, BOOTS)),
            List.of(new Loadout(CRIMSON_SABER, HELMET)),
            // 单人近战：轻武器以护甲、盾牌或投掷武器弥补攻击距离。
            List.of(new Loadout(RAPIER, LEGS, BOOTS)),
            List.of(new Loadout(CHITIN_SWORD, CHITIN_SHIELD, VEST)),
            List.of(new Loadout(BIO_SWORD, SALT_VEST, BIO_BOOTS)),
            List.of(new Loadout(SWORD, HELMET, CHITIN_SHIELD)),
            List.of(new Loadout(GRUDGE_AXE, LEGS, THROWING_SPEAR)),
            List.of(new Loadout(CHITIN_AXE, SALT_VEST, CHITIN_SHIELD)),
            List.of(new Loadout(BIO_AXE, HELMET, BOOMERANG)),
            List.of(new Loadout(SICKLE, VEST)),
            List.of(new Loadout(CLEAVER, BOOTS, THROWING_SPEAR)),
            List.of(new Loadout(KNIFE, VEST, LEGS, BOOMERANG)),
            // 单人射手：携带近战副武器时减少防护。
            List.of(new Loadout(BOW, VEST)),
            List.of(new Loadout(BOW, KNIFE, BOOTS)),
            List.of(new Loadout(CROSSBOW, LEGS)),
            List.of(new Loadout(CROSSBOW, KNIFE, HELMET)),

            // 双人：每人一件护甲，重武器搭配轻装队友。
            List.of(new Loadout(HALBERD, BOOTS), new Loadout(CHITIN_SWORD, HELMET)),
            List.of(new Loadout(MAUL, HELMET), new Loadout(KNIFE, SALT_VEST)),
            List.of(new Loadout(BIO_GREATSWORD, BOOTS), new Loadout(CHITIN_AXE, HELMET)),
            List.of(new Loadout(AEGIR, HELMET), new Loadout(BIO_SWORD, BOOTS)),
            List.of(new Loadout(SICKLE, BOOTS), new Loadout(GRUDGE_AXE, HELMET)),
            List.of(new Loadout(CLEAVER, LEGS), new Loadout(KNIFE, HELMET, BOOMERANG)),
            List.of(new Loadout(RAPIER, HELMET), new Loadout(SWORD, BOOTS)),
            // 双人远近配合：每箱最多一把弓弩，投矛手始终有常规武器。
            List.of(new Loadout(CHITIN_SWORD, LEGS), new Loadout(BOW, BOOTS)),
            List.of(new Loadout(BIO_AXE, HELMET), new Loadout(CROSSBOW, BOOTS)),
            List.of(new Loadout(BIO_SWORD, HELMET), new Loadout(BOW, BIO_BOOTS)),
            List.of(new Loadout(SWORD, BOOTS), new Loadout(CROSSBOW, HELMET)),
            List.of(new Loadout(CHITIN_AXE, HELMET), new Loadout(KNIFE, VEST, THROWING_SPEAR)),
            List.of(new Loadout(GRUDGE_AXE, BOOTS), new Loadout(CHITIN_SWORD, LEGS, THROWING_SPEAR))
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
            int slot = row;
            items.set(slot++, loadout.weapon().create());
            if (loadout.weapon() == BOW || loadout.weapon() == CROSSBOW) {
                items.set(slot++, new ItemStack(Items.ARROW, solo ? 24 : 12));
            }
            for (Gear gear : loadout.equipment()) {
                items.set(slot++, gear.create());
            }
            items.set(row + 7, new ItemStack(Items.COOKED_BEEF, solo ? 8 : 4));
            items.set(row + 8, PotionContents.createItemStack(Items.POTION, Potions.HEALING));
        }
        return items;
    }
}
