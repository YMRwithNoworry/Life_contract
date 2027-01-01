package org.alku.life_contract.events;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import org.alku.life_contract.NetworkHandler;

import java.util.ArrayList;
import java.util.List;

/**
 * 把游戏事件状态同步到客户端：事件 HUD 与安全气泡渲染都依赖它。
 */
public record EventSyncPayload(boolean gameActive,
                               boolean purificationRiftActive, int safeBubbleRemaining, List<Bubble> bubbles,
                               Bounty bounty)
        implements CustomPacketPayload {

    public record Bounty(String name, int seconds, ResourceLocation dimension, BlockPos position) {}

    /** 安全气泡的客户端数据：坐标、半径与配色索引。 */
    public record Bubble(int x, int y, int z, float radius, int colorIndex) {
    }

    public static final Type<EventSyncPayload> TYPE = NetworkHandler.type("event_status");
    public static final StreamCodec<RegistryFriendlyByteBuf, EventSyncPayload> STREAM_CODEC =
            NetworkHandler.codec((buffer, payload) -> payload.encode(buffer), EventSyncPayload::new);

    public EventSyncPayload(FriendlyByteBuf buffer) {
        this(
                buffer.readBoolean(),
                buffer.readBoolean(),
                buffer.readVarInt(),
                readBubbles(buffer),
                readBounty(buffer));
    }

    private static Bounty readBounty(FriendlyByteBuf buffer) {
        buffer.readBoolean(); // 协议 v3 保留位
        return buffer.readNullable(buf -> new Bounty(buf.readUtf(32), buf.readVarInt(),
                buf.readResourceLocation(), buf.readBlockPos()));
    }

    private static List<Bubble> readBubbles(FriendlyByteBuf buffer) {
        int count = buffer.readVarInt();
        List<Bubble> bubbles = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            bubbles.add(new Bubble(
                    buffer.readInt(), buffer.readInt(), buffer.readInt(),
                    buffer.readFloat(), buffer.readVarInt()));
        }
        return bubbles;
    }

    public void encode(FriendlyByteBuf buffer) {
        buffer.writeBoolean(gameActive);
        buffer.writeBoolean(purificationRiftActive);
        buffer.writeVarInt(safeBubbleRemaining);

        buffer.writeVarInt(bubbles.size());
        for (Bubble bubble : bubbles) {
            buffer.writeInt(bubble.x());
            buffer.writeInt(bubble.y());
            buffer.writeInt(bubble.z());
            buffer.writeFloat(bubble.radius());
            buffer.writeVarInt(bubble.colorIndex());
        }

        buffer.writeBoolean(false); // 协议 v3 保留位
        buffer.writeNullable(bounty, (buf, target) -> {
            buf.writeUtf(target.name(), 32);
            buf.writeVarInt(target.seconds());
            buf.writeResourceLocation(target.dimension());
            buf.writeBlockPos(target.position());
        });
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
