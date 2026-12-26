package net.createkombinat.mixin;

import net.createkombinat.client.GasCloudRenderer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SpellParticle;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SpellParticle.class)
public abstract class GasParticleMixin extends TextureSheetParticle implements GasCloudRenderer.Motion {
    @Unique private Vec3 kombinat$flow;
    @Unique private int kombinat$rise;
    @Unique private float kombinat$opacity;

    protected GasParticleMixin(ClientLevel level, double x, double y, double z) { super(level, x, y, z); }

    @Override public void kombinat$start(Vec3 flow, int rise, float opacity) {
        kombinat$flow = flow;
        kombinat$rise = rise;
        kombinat$opacity = opacity;
        gravity = 0;
        setLifetime(rise > 0 ? 200 : rise < 0 ? 32 : 23);
        setAlpha(opacity);
    }

    @Inject(method = "tick", at = @At("HEAD"))
    private void kombinat$drift(CallbackInfo ci) {
        if (kombinat$flow == null) return;
        if ((age & 15) == 15 && !GasCloudRenderer.visible(level, new Vec3(x, y, z))) {
            remove();
            return;
        }
        double thrust = Math.max(0, 1 - age / 16d);
        double drift = (1 - thrust) * (kombinat$rise > 0 ? .16 : .08 * kombinat$rise);
        setParticleSpeed(kombinat$flow.x * thrust, kombinat$flow.y * thrust + drift, kombinat$flow.z * thrust);
        setAlpha(kombinat$opacity * (1 - age / (float) lifetime));
    }
}
