package org.alku.life_contract.client;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import org.alku.life_contract.Life_contract;
import org.alku.life_contract.airdrop.network.AirdropPayload;
import org.alku.life_contract.airdrop.network.AirdropTrackClientHandler;

@EventBusSubscriber(modid = Life_contract.MODID, value = Dist.CLIENT, bus = EventBusSubscriber.Bus.MOD)
public final class AirdropHUD {
    private static final int LEFT = 6;
    private static final int HEIGHT = 18;

    private AirdropHUD() {}

    @SubscribeEvent
    public static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR,
                ResourceLocation.fromNamespaceAndPath(Life_contract.MODID, "airdrop_navigation"),
                AirdropHUD::render);
    }

    private static void render(GuiGraphics graphics, DeltaTracker tracker) {
        Minecraft mc = Minecraft.getInstance();
        var target = AirdropTrackClientHandler.getTarget();
        if (mc.player == null || mc.options.hideGui || target.mode() == AirdropPayload.Mode.CLEAR) return;

        float partial = tracker.getGameTimeDeltaPartialTick(false);
        var player = mc.player.getPosition(partial);
        double dx = target.position().x - player.x;
        double dz = target.position().z - player.z;
        long distance = Math.round(Math.hypot(dx, dz));
        boolean decoy = target.mode() == AirdropPayload.Mode.DECOY;
        int accent = decoy ? 0xFFE89AFF : 0xFFFFC343;
        Component label = Component.translatable(decoy ? "hud.life_contract.decoy" : "hud.life_contract.airdrop");
        Component range = Component.translatable("hud.life_contract.distance", distance);
        int rangeX = 24 + mc.font.width(label) + 6;
        int width = rangeX + mc.font.width(range) + 6;

        // 生命条上缘距底部 19 像素，聊天栏下缘距底部 40 像素。
        // 窄屏时缩放至快捷栏左侧，避开中心的生命和护甲图标。
        float scale = Math.min(1.0F, (graphics.guiWidth() / 2 - 94 - LEFT) / (float) width);
        if (scale <= 0) return;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(LEFT, graphics.guiHeight() - 22 - HEIGHT * scale, 0);
        pose.scale(scale, scale, 1);
        graphics.fill(0, 0, width, HEIGHT, 0xCA101418);
        graphics.fill(0, 0, 2, HEIGHT, accent);
        graphics.drawString(mc.font, label, 24, 5, accent, true);
        graphics.drawString(mc.font, range, rangeX, 5, 0xFFFFFFFF, true);
        if (distance == 0) {
            // 已站在落点时，方向无意义。
            graphics.fill(10, 6, 16, 12, accent);
        } else {
            graphics.flush();
            float angle = BorderStatusHUD.arrowAngle(mc, partial, (float) dx, (float) dz);
            BorderStatusHUD.drawArrow(graphics, 13, 9, 5.2F, angle, accent);
        }
        pose.popPose();
    }
}
