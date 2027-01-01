package org.alku.life_contract.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.lib.common.config.option.ConfigOption;
import xaero.lib.client.config.ClientConfigManager;

@Mixin(value = ClientConfigManager.class, remap = false)
public abstract class XaeroConfigMixin {
    // 防止快捷键、导入的配置和切换配置档重新启用玩家追踪。
    @Inject(method = "getEffective(Lxaero/lib/common/config/option/ConfigOption;)Ljava/lang/Object;",
            at = @At("HEAD"), cancellable = true)
    private void lifeContract$enforce(ConfigOption<?> option, CallbackInfoReturnable<Object> result) {
        switch (option.getId()) {
            case "tracked_players_on_minimap", "tracked_players_in_world" -> result.setReturnValue(false);
            // 固定为箭头模式，由小地图渲染器拦截箭头，避免回退为头像或圆点。
            case "radar_main_entity" -> result.setReturnValue(2);
        }
    }
}
