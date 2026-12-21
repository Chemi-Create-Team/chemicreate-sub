package net.createkombinat.mixin;

import net.createkombinat.CreateKombinat;
import net.createkombinat.registry.CEBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(BlockEntity.class)
abstract class ClarifierWallLoadMixin {
    @ModifyVariable(method = "loadStatic", at = @At("HEAD"), argsOnly = true)
    private static CompoundTag createKombinat$loadClarifierWallAsTank(CompoundTag tag, BlockPos pos, BlockState state) {
        if (!state.is(CEBlocks.TANK_CASING.get())) return tag;
        var savedType = ResourceLocation.tryParse(tag.getString("id"));
        if (savedType == null || !savedType.getPath().equals("wet_process_part")
            || !(savedType.getNamespace().equals(CreateKombinat.MOD_ID) || savedType.getNamespace().equals("create_heavy_indusstry"))) return tag;

        // The lining shared its saved type with the live ports, so only casing states can use the replacement.
        var migrated = tag.copy();
        migrated.putString("id", CreateKombinat.location("tank_casing").toString());
        migrated.remove("Controller");
        return migrated;
    }
}
