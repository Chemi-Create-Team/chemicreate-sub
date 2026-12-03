package net.createplant.block;

import net.createplant.block.entity.SmartControlPipeBlockEntity;
import net.createplant.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/** The flow regulator's pipe with a controlled opening; pairing is handled by {@link net.createplant.control.ControlLinking}. */
public class SmartControlPipeBlock extends FlowRegulatorBlock {
    public SmartControlPipeBlock(Properties properties) { super(properties); }
    @Override public Class<net.createplant.block.entity.FlowRegulatorBlockEntity> getBlockEntityClass() { return net.createplant.block.entity.FlowRegulatorBlockEntity.class; }
    @Override public BlockEntityType<? extends net.createplant.block.entity.FlowRegulatorBlockEntity> getBlockEntityType() { return CEHeating.SMART_PIPE_ENTITY.get(); }
    @Override public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,net.minecraft.world.level.BlockGetter level,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext context) { return HeatingShapes.smartControlPipe(state.getValue(AXIS)); }
    /** An empty hand toggles level and ratio on a valve that controls alone. */
    @Override protected InteractionResult useWithoutItem(BlockState state,Level level,BlockPos pos,Player player,BlockHitResult hit) {
        if (player.isShiftKeyDown() || !(level.getBlockEntity(pos) instanceof SmartControlPipeBlockEntity valve) || valve.link()!=SmartControlPipeBlockEntity.Link.LOCAL) return InteractionResult.PASS;
        if (!level.isClientSide) valve.toggleMode(player);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
