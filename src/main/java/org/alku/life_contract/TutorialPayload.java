package org.alku.life_contract;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.alku.life_contract.client.TutorialScreen;

/** 服务端请求打开教程，客户端在完成或主动跳过时回执。 */
public record TutorialPayload() implements CustomPacketPayload {
    private static final String SEEN = "life_contract:tutorial_seen";
    public static final TutorialPayload INSTANCE = new TutorialPayload();
    public static final Type<TutorialPayload> TYPE = NetworkHandler.type("tutorial");
    public static final StreamCodec<RegistryFriendlyByteBuf, TutorialPayload> STREAM_CODEC = StreamCodec.unit(INSTANCE);

    @Override
    public Type<TutorialPayload> type() {
        return TYPE;
    }

    public static void offerFirstVisit(ServerPlayer player) {
        if (!player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG).getBoolean(SEEN)) {
            open(player);
        }
    }

    public static void open(ServerPlayer player) {
        NetworkHandler.sendToPlayer(player, INSTANCE);
    }

    public static void handle(TutorialPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                CompoundTag data = player.getPersistentData();
                CompoundTag persisted = data.getCompound(Player.PERSISTED_NBT_TAG);
                persisted.putBoolean(SEEN, true);
                data.put(Player.PERSISTED_NBT_TAG, persisted);
            } else {
                TutorialScreen.requestOpen();
            }
        });
    }
}
