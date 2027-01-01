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
            // ModLauncher 不支持读取未转换字节码。只检查资源，避免提前加载 Mixin 目标。
            ClassLoader loader = LifeContractMixinPlugin.class.getClassLoader();
            return loader.getResource("xaero/hud/minimap/module/MinimapSession.class") != null
                    && loader.getResource(targetClassName.replace('.', '/') + ".class") != null;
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
