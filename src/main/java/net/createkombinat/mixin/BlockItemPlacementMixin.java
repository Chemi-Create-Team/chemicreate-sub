package net.createkombinat.mixin;

import net.createkombinat.block.ProtrudingShapePlacement;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class BlockItemPlacementMixin {
    @Inject(method = "canPlace", at = @At("RETURN"), cancellable = true)
    private void createKombinat$checkProtrudingShapes(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValue() && context.getPlayer() != null && ProtrudingShapePlacement.overlaps(context, state))
            result.setReturnValue(false);
    }
}
