package net.createkombinat.block;

import com.simibubi.create.content.fluids.pipes.AxisPipeBlock;
import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.block.entity.SmartControlPipeBlockEntity;
import net.createkombinat.registry.CEHeating;
import net.minecraft.core.BlockPos;
import net.minecraft.world.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

/** A pipe with a controlled opening; pairing is handled by {@link net.createkombinat.control.ControlPairing}. */
public class SmartControlPipeBlock extends AxisPipeBlock implements IBE<SmartControlPipeBlockEntity> {
    public SmartControlPipeBlock(Properties properties) { super(properties); }
    @Override public Class<SmartControlPipeBlockEntity> getBlockEntityClass() { return SmartControlPipeBlockEntity.class; }
    @Override public BlockEntityType<? extends SmartControlPipeBlockEntity> getBlockEntityType() { return CEHeating.SMART_PIPE_ENTITY.get(); }
    @Override protected ItemInteractionResult useItemOn(ItemStack stack,BlockState state,Level level,BlockPos pos,net.minecraft.world.entity.player.Player player,InteractionHand hand,BlockHitResult hit) { return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION; }
    @Override public ItemStack getCloneItemStack(BlockState state,net.minecraft.world.phys.HitResult target,LevelReader level,BlockPos pos,net.minecraft.world.entity.player.Player player) { return new ItemStack(this); }
    @Override public net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,net.minecraft.world.level.BlockGetter level,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext context) { return HeatingShapes.smartControlPipe(state.getValue(AXIS)); }
    /** A plain wrench click toggles level and ratio on a valve that controls alone. */
    @Override public InteractionResult onWrenched(BlockState state,UseOnContext context) {
        var level=context.getLevel();
        if (!(level.getBlockEntity(context.getClickedPos()) instanceof SmartControlPipeBlockEntity valve) || valve.link()!=SmartControlPipeBlockEntity.Link.LOCAL || context.getPlayer()==null) return InteractionResult.PASS;
        if (!level.isClientSide) valve.toggleMode(context.getPlayer());
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
