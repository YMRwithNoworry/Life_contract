package org.alku.life_contract.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Shadow;
import xaero.lib.common.config.option.ConfigOption;
import xaero.lib.client.config.option.ui.ConfigOptionScreenEntry;

@Mixin(value = ConfigOptionScreenEntry.class, remap = false)
public abstract class XaeroOptionMixin {
    @Shadow @Final private ConfigOption<?> option;

    @Inject(method = "createWidget", at = @At("RETURN"))
    private void lifeContract$lock(CallbackInfoReturnable<AbstractWidget> result) {
        switch (option.getId()) {
            case "tracked_players_on_minimap", "tracked_players_in_world", "entity_radar_categories",
                    "radar_main_entity", "radar_main_dot_size", "minimap_arrow_scale",
                    "minimap_arrow_color", "minimap_arrow_opacity" -> {
                if (result.getReturnValue() != null) result.getReturnValue().active = false;
            }
        }
    }
}
