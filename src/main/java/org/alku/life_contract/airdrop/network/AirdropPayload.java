package org.alku.life_contract.airdrop.network;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.alku.life_contract.Life_contract;

import java.util.List;

public record AirdropPayload(Mode mode, Vec3 position, List<Long> drops) implements CustomPacketPayload {
    public enum Mode { CLEAR, WITH_LINE, HUD_ONLY, DECOY }

    public static final Type<AirdropPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(Life_contract.MODID, "track"));

    public static final StreamCodec<FriendlyByteBuf, AirdropPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public AirdropPayload decode(FriendlyByteBuf buf) {
            Mode mode = buf.readEnum(Mode.class);
            return mode == Mode.CLEAR ? clear() : new AirdropPayload(mode, buf.readVec3(), buf.readList(b -> b.readLong()));
        }

        @Override
        public void encode(FriendlyByteBuf buf, AirdropPayload payload) {
            buf.writeEnum(payload.mode);
            if (payload.mode != Mode.CLEAR) {
                buf.writeVec3(payload.position);
                buf.writeCollection(payload.drops, (b, pos) -> b.writeLong(pos));
            }
        }
    };

    public static AirdropPayload clear() {
        return new AirdropPayload(Mode.CLEAR, Vec3.ZERO, List.of());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
