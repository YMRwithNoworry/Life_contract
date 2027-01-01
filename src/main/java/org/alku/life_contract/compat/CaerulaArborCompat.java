package org.alku.life_contract.compat;

import net.minecraft.world.entity.player.Player;
import net.neoforged.fml.ModList;
import org.alku.life_contract.Life_contract;

import java.lang.reflect.Method;

/** 海嗣自行处理护盾、扣命与濒死保护。这里只读取它公开的 LP 接口。 */
public final class CaerulaArborCompat {
    private static final Method GET_LIFE_POINT = findLifePointReader();
    private static boolean reportedFailure;

    private CaerulaArborCompat() {}

    private static Method findLifePointReader() {
        if (!ModList.get().isLoaded("caerula_arbor")) return null;
        try {
            return Class.forName("net.mcreator.caerulaarbor.CaerulaUtil$PlayerData")
                    .getMethod("getLifePoint", Player.class);
        } catch (ReflectiveOperationException | LinkageError e) {
            Life_contract.LOGGER.warn("无法加载海嗣目标生命接口，已停用 LP 显示和低生命饰品条件", e);
            return null;
        }
    }

    /** -1 表示当前无法读取目标生命。 */
    public static int getLifePoints(Player player) {
        if (GET_LIFE_POINT == null) return -1;
        try {
            return (int) GET_LIFE_POINT.invoke(null, player);
        } catch (ReflectiveOperationException | LinkageError e) {
            if (!reportedFailure) {
                reportedFailure = true;
                Life_contract.LOGGER.warn("读取海嗣目标生命失败", e);
            }
            return -1;
        }
    }
}
