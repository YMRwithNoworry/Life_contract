package org.alku.life_contract.mixin;

import net.minecraft.client.gui.GuiGraphics;
import org.alku.life_contract.client.XaeroBorderOverlayRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import xaero.common.graphics.CustomVertexConsumers;
import xaero.common.minimap.MinimapProcessor;
import xaero.common.minimap.render.MinimapRenderer;
import xaero.hud.minimap.module.MinimapSession;

@Mixin(value = MinimapRenderer.class, remap = false)
public abstract class XaeroMinimapRendererMixin {
    @Inject(method = "drawArrow", at = @At("HEAD"), cancellable = true)
    private void lifeContract$hidePlayerArrow(CallbackInfo ci) {
        ci.cancel();
    }

    // 在 Xaero 完成放大居中和缩放之后使用实际绘制原点。
    @Inject(method = "renderMinimap", at = @At("TAIL"))
    private void lifeContract$renderBorder(MinimapSession session, GuiGraphics graphics, MinimapProcessor processor,
                                           int x, int y, int screenWidth, int screenHeight, double screenScale,
                                           int configuredWidth, float partialTick, CustomVertexConsumers consumers,
                                           CallbackInfo ci) {
        XaeroBorderOverlayRenderer.render(processor, graphics, x, y, screenScale, partialTick);
    }
}
