package org.alku.life_contract.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import xaero.hud.minimap.info.InfoDisplay;

@Mixin(value = InfoDisplay.class, remap = false)
public abstract class XaeroInfoMixin {
    @Shadow public abstract String getId();

    @Unique
    private boolean lifeContract$isPosition() {
        return switch (getId()) {
            case "coords", "overworld_coords", "chunk_coords" -> true;
            default -> false;
        };
    }

    @Inject(method = {"getEffectiveState", "getState"}, at = @At("HEAD"), cancellable = true)
    private void lifeContract$hideCoordinates(CallbackInfoReturnable<Object> result) {
        if (lifeContract$isPosition()) result.setReturnValue(false);
    }

    @Inject(method = "createWidget", at = @At("RETURN"))
    private void lifeContract$lockCoordinates(CallbackInfoReturnable<AbstractWidget> result) {
        if (lifeContract$isPosition() && result.getReturnValue() != null) result.getReturnValue().active = false;
    }
}
