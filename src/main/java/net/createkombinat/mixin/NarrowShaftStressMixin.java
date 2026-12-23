package net.createkombinat.mixin;

import com.simibubi.create.content.kinetics.base.KineticBlockEntity;
import net.createkombinat.narrow.NarrowDrive;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = KineticBlockEntity.class, remap = false)
abstract class NarrowShaftStressMixin {
    @Shadow protected float lastStressApplied;

    @Inject(method = "calculateStressApplied", at = @At("RETURN"), cancellable = true)
    private void createKombinat$narrowLoad(CallbackInfoReturnable<Float> result) {
        int pumps = NarrowDrive.load((KineticBlockEntity)(Object)this);
        if (pumps == 0) return;
        lastStressApplied = result.getReturnValue() + 4f * pumps;
        result.setReturnValue(lastStressApplied);
    }
}
