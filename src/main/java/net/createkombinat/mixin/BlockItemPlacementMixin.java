package net.createkombinat.mixin;

import com.simibubi.create.AllBlocks;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.ProtrudingShapePlacement;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockItem.class)
abstract class BlockItemPlacementMixin {
    @Inject(method = "getPlaceSound(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/entity/player/Player;)Lnet/minecraft/sounds/SoundEvent;",
        at = @At("HEAD"), cancellable = true)
    private void createKombinat$placementSound(BlockState state, Level level, BlockPos pos, Player player,
                                               CallbackInfoReturnable<SoundEvent> result) {
        var id = BuiltInRegistries.BLOCK.getKey(state.getBlock());
        if (!id.getNamespace().equals(CreateKombinat.MOD_ID) || id.getPath().endsWith("_ore") || id.getPath().equals("instrument_link")) return;
        BlockState reference = switch (id.getPath()) {
            case "corrosion_resistant_tank" -> AllBlocks.FLUID_TANK.getDefaultState();
            case "stainless_steel_basin" -> AllBlocks.BASIN.getDefaultState();
            default -> AllBlocks.RAILWAY_CASING.getDefaultState();
        };
        result.setReturnValue(reference.getSoundType(level, pos, player).getPlaceSound());
    }

    @Inject(method = "canPlace", at = @At("RETURN"), cancellable = true)
    private void createKombinat$checkProtrudingShapes(BlockPlaceContext context, BlockState state, CallbackInfoReturnable<Boolean> result) {
        if (result.getReturnValue() && context.getPlayer() != null && ProtrudingShapePlacement.overlaps(context, state))
            result.setReturnValue(false);
    }
}
