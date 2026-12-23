package net.createkombinat.client;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;
import net.createmod.catnip.levelWrappers.WrappedClientLevel;
import net.createmod.catnip.platform.CatnipClientServices;
import net.createmod.ponder.api.level.PonderLevel;
import net.createkombinat.block.entity.RadiatorBlockEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.ParticleStatus;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.world.phys.Vec3;

/** All 16 outlets of an open cell share the measured flow, including sub-particle trickle rates. */
public final class OpenTowerRain {
    private static final double[] HEADER = {-9 / 16d, 1 / 16d, 15 / 16d, 25 / 16d};
    private static final double NOZZLE_Y = 38.69 / 16;
    private static final Map<RadiatorBlockEntity, OpenTowerRain> EMITTERS = new WeakHashMap<>();
    private double carry;
    private int outlet;
    private WeakReference<ClientLevel> ponderWorld;

    /** Implemented on the vanilla rain particle so its collision floor can be the modeled sump. */
    public interface SumpCollision {
        void createKombinat$useSump(double waterY);
    }

    static void tick(RadiatorBlockEntity tower) {
        var mc = Minecraft.getInstance();
        if (tower.getLevel() != mc.level || mc.level == null) return;
        var camera = mc.gameRenderer.getMainCamera();
        if (!camera.isInitialized() || camera.getPosition().distanceToSqr(Vec3.atCenterOf(tower.getBlockPos()).add(0, 1, 0)) > 32 * 32) return;
        emit(tower, mc.level, null);
    }

    /** Called once per demonstration tick while the Ponder process pump is running. */
    public static void emitPonderTick(PonderLevel scene, BlockPos controller) {
        if (scene.getBlockEntity(controller) instanceof RadiatorBlockEntity tower && tower.openSprayFlowMbPerTick() > 0)
            emit(tower, null, scene);
    }

    private static void emit(RadiatorBlockEntity tower, ClientLevel world, PonderLevel scene) {
        var setting = Minecraft.getInstance().options.particles().get();
        if (setting == ParticleStatus.MINIMAL) return;
        var emitter = EMITTERS.computeIfAbsent(tower, ignored -> new OpenTowerRain());
        double flow = tower.openSprayFlowMbPerTick();
        double rate = 48 * flow / (40 + flow);
        emitter.carry += setting == ParticleStatus.DECREASED ? rate * .5 : rate;
        int count = (int) emitter.carry;
        emitter.carry -= count;
        if (count == 0) return;

        var pos = tower.getBlockPos();
        var random = tower.getLevel().random;
        double surface = pos.getY() + WetTowerModel.SCALE * (4.55 + 2.1 * tower.sprayWaterAmount() / tower.sprayWaterCapacity()) / 16;
        double nozzle = pos.getY() + WetTowerModel.SCALE * NOZZLE_Y;
        if (scene != null) {
            world = emitter.ponderWorld == null ? null : emitter.ponderWorld.get();
            if (world == null) {
                world = WrappedClientLevel.of(scene);
                emitter.ponderWorld = new WeakReference<>(world);
            }
        }
        for (int i = 0; i < count; i++) {
            int outlet = emitter.outlet;
            emitter.outlet = (outlet + 7) & 15; // Visit all 16 outlets before repeating, even at very low flow.
            double x = pos.getX() + .5 + (HEADER[outlet & 3] - .5) * WetTowerModel.SCALE + (random.nextDouble() - .5) * .065;
            double z = pos.getZ() + .5 + (HEADER[outlet >> 2] - .5) * WetTowerModel.SCALE + (random.nextDouble() - .5) * .065;
            Particle drop = CatnipClientServices.CLIENT_HOOKS.createParticleFromData(ParticleTypes.RAIN, world, x, nozzle, z, 0, 0, 0);
            if (drop == null) continue;
            drop.setParticleSpeed((random.nextDouble() - .5) * .055, -.035 - random.nextDouble() * .08, (random.nextDouble() - .5) * .055);
            if (drop instanceof SumpCollision collision) collision.createKombinat$useSump(surface);
            if (scene == null) Minecraft.getInstance().particleEngine.add(drop);
            else scene.addParticle(drop);
        }
    }
}
