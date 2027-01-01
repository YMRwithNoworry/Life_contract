package org.alku.life_contract;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

public final class DisabledItems {
    private DisabledItems() {}

    public static boolean containsTacz(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if ("tacz".equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace())) return true;
        var container = stack.get(DataComponents.CONTAINER);
        if (container != null && container.stream().anyMatch(DisabledItems::containsTacz)) return true;
        var bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) {
            for (ItemStack content : bundle.items()) {
                if (containsTacz(content)) return true;
            }
        }
        return false;
    }
}
