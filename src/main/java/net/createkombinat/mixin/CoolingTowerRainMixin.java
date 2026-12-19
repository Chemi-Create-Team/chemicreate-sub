package net.createkombinat.mixin;

import net.createkombinat.client.OpenTowerRain.SumpCollision;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.client.particle.WaterDropParticle;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The open cell is visually hollow but every casing block has a full collision cube. */
@Mixin(WaterDropParticle.class)
abstract class CoolingTowerRainMixin extends TextureSheetParticle implements SumpCollision {
    @Unique private boolean createKombinat$insideTower;
    @Unique private double createKombinat$waterY;

    protected CoolingTowerRainMixin(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @Override public void createKombinat$useSump(double waterY) {
        createKombinat$insideTower = true;
        createKombinat$waterY = waterY;
        hasPhysics = false; // Vanilla movement may pass through the casing to the basin.
    }

    @Inject(method = "tick", at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;containing(DDD)Lnet/minecraft/core/BlockPos;"), cancellable = true)
    private void createKombinat$testSumpAfterVanillaMovement(CallbackInfo ci) {
        if (!createKombinat$insideTower) return;
        if (y <= createKombinat$waterY) remove();
        ci.cancel(); // The remaining vanilla test would remove the drop inside any solid block.
    }
}
