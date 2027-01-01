package org.alku.life_contract.mixin;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class LifeContractMixinPlugin implements IMixinConfigPlugin {
    private static final String ULTIMINE_MIXIN = "org.alku.life_contract.mixin.FTBUltimineMixin";
    private static final String BORDER_WEAVER_MIXIN = "org.alku.life_contract.mixin.BorderWeaverEventHandlerMixin";

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.startsWith("org.alku.life_contract.mixin.Xaero")) {
            // 只查字节码，避免在 Mixin 准备阶段提前加载目标类。
            var provider = org.spongepowered.asm.service.MixinService.getService().getBytecodeProvider();
            try {
                provider.getClassNode("xaero.hud.minimap.module.MinimapSession", false);
                provider.getClassNode(targetClassName, false);
                return true;
            } catch (ClassNotFoundException | java.io.IOException ignored) {
                return false;
            }
        }
        if (!ULTIMINE_MIXIN.equals(mixinClassName)
                && !BORDER_WEAVER_MIXIN.equals(mixinClassName)) {
            return true;
        }
        try {
            Class.forName(targetClassName, false, LifeContractMixinPlugin.class.getClassLoader());
            return true;
        } catch (LinkageError | ClassNotFoundException ignored) {
            return false;
        }
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
