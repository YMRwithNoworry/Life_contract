package org.alku.life_contract.airdrop.network;

import net.minecraft.world.phys.Vec3;

/**
 * 客户端追踪目标持有者，由 AirdropPayload 的网络处理器设置。
 */
public class AirdropTrackClientHandler {
    private static AirdropPayload target = AirdropPayload.clear();

    public static void setTarget(AirdropPayload payload) {
        target = payload;
    }

    public static AirdropPayload getTarget() {
        return target;
    }

    public static Vec3 getLineTarget() {
        return switch (target.mode()) {
            case WITH_LINE, DECOY -> target.position();
            default -> null;
        };
    }

    public static void clearTarget() {
        target = AirdropPayload.clear();
    }
}
