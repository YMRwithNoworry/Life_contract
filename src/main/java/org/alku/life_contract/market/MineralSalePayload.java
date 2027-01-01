package org.alku.life_contract.market;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.alku.life_contract.NetworkHandler;

public record MineralSalePayload(int menuId, int slot, ResourceLocation itemId, int expectedCount,
                                 int expectedPrice, boolean wholeStack) implements CustomPacketPayload {
    public static final Type<MineralSalePayload> TYPE = NetworkHandler.type("mineral_sale");
    public static final StreamCodec<RegistryFriendlyByteBuf, MineralSalePayload> STREAM_CODEC =
            NetworkHandler.codec((buffer, request) -> {
                buffer.writeVarInt(request.menuId());
                buffer.writeVarInt(request.slot());
                buffer.writeResourceLocation(request.itemId());
                buffer.writeVarInt(request.expectedCount());
                buffer.writeVarInt(request.expectedPrice());
                buffer.writeBoolean(request.wholeStack());
            }, buffer -> new MineralSalePayload(buffer.readVarInt(), buffer.readVarInt(),
                    buffer.readResourceLocation(), buffer.readVarInt(), buffer.readVarInt(), buffer.readBoolean()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void handle(MineralSalePayload request, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                NetworkHandler.sendToPlayer(player, MineralSales.sell(player, request));
            }
        });
    }
}
