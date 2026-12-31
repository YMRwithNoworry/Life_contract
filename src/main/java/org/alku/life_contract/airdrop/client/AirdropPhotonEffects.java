package org.alku.life_contract.airdrop.client;

import com.lowdragmc.lowdraglib2.math.GradientColor;
import com.lowdragmc.photon.client.fx.EntityEffectExecutor;
import com.lowdragmc.photon.client.fx.FX;
import com.lowdragmc.photon.client.gameobject.emitter.data.ValueSpace;
import com.lowdragmc.photon.client.gameobject.emitter.data.material.TextureMaterial;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.NumberFunction3;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.RandomConstant;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.color.Gradient;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.Curve;
import com.lowdragmc.photon.client.gameobject.emitter.data.number.curve.ECBCurves;
import com.lowdragmc.photon.client.gameobject.emitter.data.shape.Dot;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleConfig;
import com.lowdragmc.photon.client.gameobject.emitter.particle.ParticleEmitter;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import org.alku.life_contract.Life_contract;
import org.alku.life_contract.airdrop.entity.AirdropEntity;

@EventBusSubscriber(modid = Life_contract.MODID, value = Dist.CLIENT)
public final class AirdropPhotonEffects {
    private static final FX RED_SMOKE = createRedSmoke();

    private AirdropPhotonEffects() {
    }

    @SubscribeEvent
    public static void onEntityTick(EntityTickEvent.Post event) {
        Entity entity = event.getEntity();
        if (!(entity instanceof AirdropEntity) || !entity.level().isClientSide || !entity.isAlive()) {
            return;
        }

        var activeEffects = EntityEffectExecutor.CACHE.get(entity);
        if (activeEffects != null && activeEffects.stream().anyMatch(effect -> effect.getFx() == RED_SMOKE)) {
            return;
        }

        var effect = new EntityEffectExecutor(RED_SMOKE, entity.level(), entity,
                EntityEffectExecutor.AutoRotate.NONE);
        effect.setAllowMulti(false);
        effect.setForcedDeath(true);
        effect.setOffset(new org.joml.Vector3f(0.0F, 0.9F, 0.0F));
        effect.start();
    }

    private static FX createRedSmoke() {
        FX fx = new FX();
        fx.setFxLocation(ResourceLocation.fromNamespaceAndPath(
                Life_contract.MODID, "airdrop_red_smoke"));

        // At 5.5 blocks per second the plume rises about 38 blocks above a landed crate.
        ParticleEmitter plume = smokeLayer("airdrop_red_smoke", 140, 0.45F, 4.8F,
                new GradientColor(0xDFFF3116, 0xFFFF101C, 0xEDFF0826, 0xBFFF1435, 0x00FF4650));
        plume.config.velocityOverLifetime.setLinear(new NumberFunction3(
                new RandomConstant(-0.25F, 0.65F), NumberFunction.constant(5.5F),
                new RandomConstant(-0.45F, 0.45F)));
        fx.getFxData().objects().add(plume);

        ParticleEmitter core = smokeLayer("airdrop_flare", 36, 0.6F, 1.8F,
                new GradientColor(0xFFFFAE42, 0xFFFF5416, 0xEFFF2610, 0x00FF1714));
        core.config.velocityOverLifetime.setLinear(new NumberFunction3(0F, 3.6F, 0F));
        fx.getFxData().objects().add(core);
        return fx;
    }

    private static ParticleEmitter smokeLayer(String name, int lifetime, float rate, float radius,
                                              GradientColor colors) {
        ParticleEmitter smoke = new ParticleEmitter();
        smoke.setName(name);
        ParticleConfig config = smoke.config;
        config.setLooping(true);
        config.setDuration(40);
        config.setPrewarm(Math.min(80, lifetime));
        config.setMaxParticles((int) Math.ceil(rate * lifetime) + 4);
        config.emission.setEmissionRate(NumberFunction.constant(rate));
        config.setStartLifetime(NumberFunction.constant(lifetime));
        config.setSimulationSpace(ParticleConfig.Space.World);
        config.shape.setShape(new Dot());
        config.setStartSpeed(NumberFunction.ZERO);
        config.velocityOverLifetime.setEnable(true);
        config.velocityOverLifetime.setSpace(ValueSpace.World);

        // Keep the source narrow so players can still see the crate at eye level.
        config.setStartSize(new NumberFunction3(1F, 1F, 1F));
        Curve growth = new Curve(0F, radius, 0.65F, radius, "Age", "Radius",
                new ECBCurves(0F, 0F, 0.18F, 0.48F, 0.65F, 0.7F, 1F, 1F));
        config.sizeOverLifetime.setEnable(true);
        config.sizeOverLifetime.setSize(new NumberFunction3(growth, growth, growth));
        config.setStartRotation(new NumberFunction3(NumberFunction.ZERO, NumberFunction.ZERO,
                new RandomConstant(0F, 360F)));
        config.rotationOverLifetime.setEnable(true);
        config.rotationOverLifetime.setRoll(new RandomConstant(-45F, 45F));
        config.colorOverLifetime.setEnable(true);
        config.colorOverLifetime.setColor(new Gradient(colors));
        config.lights.setEnable(true);
        config.lights.setBlockLight(NumberFunction.constant(15));

        TextureMaterial texture = new TextureMaterial(ResourceLocation.fromNamespaceAndPath(
                Life_contract.MODID, "textures/particle/airdrop_smoke.png"));
        texture.setDiscardThreshold(0.005F);
        config.renderer.getMaterials().getFirst().setMaterial(texture).setCull(false).setDepthMask(false);
        config.renderer.getCull().setEnable(false);
        return smoke;
    }
}
