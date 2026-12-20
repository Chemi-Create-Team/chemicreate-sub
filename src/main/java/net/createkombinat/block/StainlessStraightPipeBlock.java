package net.createkombinat.block;

import com.simibubi.create.content.equipment.wrench.IWrenchable;
import com.simibubi.create.content.fluids.FluidTransportBehaviour;
import com.simibubi.create.content.fluids.pipes.FluidPipeBlock;
import com.simibubi.create.content.fluids.pipes.StraightPipeBlockEntity;
import com.simibubi.create.content.schematics.requirement.ItemRequirement;
import net.createkombinat.registry.CETransport;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * An opaque stainless pipe that only ever connects along its own axis, so lines laid side by side never join.
 * Wrenching selects between axes with reachable neighbours.
 */
public class StainlessStraightPipeBlock extends StainlessGlassPipeBlock {
    public StainlessStraightPipeBlock(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onWrenched(BlockState state, UseOnContext context) {
        if (tryRemoveBracket(context))
            return InteractionResult.SUCCESS;
        Level world = context.getLevel();
        if (!world.isClientSide) {
            BlockPos pos = context.getClickedPos();
            var choices = java.util.EnumSet.noneOf(Direction.Axis.class);
            for (Direction side : Direction.values()) {
                BlockPos neighbour = pos.relative(side);
                if (world.hasChunkAt(neighbour) && FluidPipeBlock.canConnectTo(world, neighbour, world.getBlockState(neighbour), side))
                    choices.add(side.getAxis());
            }
            if (choices.size() < 2)
                return InteractionResult.SUCCESS;

            Direction.Axis current = state.getValue(AXIS);
            Direction.Axis next = choices.stream().filter(axis -> axis.compareTo(current) > 0)
                .findFirst().orElse(choices.iterator().next());
            FluidTransportBehaviour.cacheFlows(world, pos);
            world.setBlockAndUpdate(pos, state.setValue(AXIS, next));
            FluidTransportBehaviour.loadFlows(world, pos);
            IWrenchable.playRotateSound(world, pos);
        }
        return InteractionResult.SUCCESS;
    }

    /** No casing: the pipe stays a straight pipe. */
    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hitResult) {
        return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, LevelReader level, BlockPos pos, Player player) {
        return new ItemStack(CETransport.STAINLESS_STRAIGHT_PIPE.get());
    }

    @Override
    public ItemRequirement getRequiredItems(BlockState state, BlockEntity be) {
        return ItemRequirement.of(state, be);
    }

    @Override
    public BlockEntityType<? extends StraightPipeBlockEntity> getBlockEntityType() {
        return CETransport.STAINLESS_STRAIGHT_PIPE_ENTITY.get();
    }
}
