package net.createkombinat.mixin;

import net.createkombinat.item.ColumnStoreyItem;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MultiPlayerGameMode.class)
abstract class ColumnPlacementHitMixin {
    // Use the same face for local prediction and the outgoing use-item packet.
    @ModifyVariable(method = "useItemOn", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private BlockHitResult kombinat$columnHit(BlockHitResult hit, LocalPlayer player, InteractionHand hand, BlockHitResult original) {
        return player.getItemInHand(hand).getItem() instanceof ColumnStoreyItem item
            ? item.placementHit(player.level(), hit) : hit;
    }
}
