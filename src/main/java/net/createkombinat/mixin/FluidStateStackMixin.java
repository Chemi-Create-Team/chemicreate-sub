package net.createkombinat.mixin;

import net.createkombinat.thermal.FluidIdentity;
import net.minecraft.core.component.PatchedDataComponentMap;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.LegacyIdMigration;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value=FluidStack.class,remap=false)
public class FluidStateStackMixin {
    @ModifyVariable(method="parse", at=@At("HEAD"), argsOnly=true)
    private static Tag createKombinat$migrateGas(Tag tag) {
        return tag instanceof CompoundTag compound ? createKombinat$migrateGasTag(compound) : tag;
    }

    @ModifyVariable(method="parseOptional", at=@At("HEAD"), argsOnly=true)
    private static CompoundTag createKombinat$migrateGasTag(CompoundTag tag) {
        String id = tag.getString("id");
        int separator = id.indexOf(':');
        if (separator < 0) return tag;
        String namespace = id.substring(0, separator);
        String path = id.substring(separator + 1);
        if ((!namespace.equals(CreateKombinat.MOD_ID) && !namespace.equals(LegacyIdMigration.OLD_ID)
            && !namespace.equals("create_heavy_indusstry")) || (!path.equals("water_gas") && !path.equals("flowing_water_gas"))) return tag;
        var migrated = tag.copy();
        migrated.putString("id", CreateKombinat.MOD_ID + ":gas_mixture");
        int amount = tag.getInt("amount");
        if (amount > 0) {
            var contents = migrated.getCompound("components");
            var volumes = new CompoundTag();
            volumes.putInt(CreateKombinat.MOD_ID + ":carbon_monoxide", amount / 2 + amount % 2);
            if (amount / 2 > 0) volumes.putInt(CreateKombinat.MOD_ID + ":hydrogen_gas", amount / 2);
            contents.put(CreateKombinat.MOD_ID + ":mixture_contents", volumes);
            migrated.put("components", contents);
        }
        return migrated;
    }

    @Inject(method="<init>(Lnet/minecraft/world/level/material/Fluid;ILnet/minecraft/core/component/PatchedDataComponentMap;)V",at=@At("RETURN"))
    private void createKombinat$migrate(Fluid registered,int amount,PatchedDataComponentMap components,CallbackInfo ci) {
        var stack=(FluidStack)(Object)this;
        FluidIdentity.migrate(stack);
    }
}
