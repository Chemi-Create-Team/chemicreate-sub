package net.createkombinat.block;

import com.simibubi.create.content.kinetics.base.KineticBlock;
import com.simibubi.create.foundation.block.IBE;
import net.createkombinat.block.entity.CoolingFanBlockEntity;
import net.createkombinat.registry.CEProcessBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.*;

/** Center of a 3x3 fan cell on top of a radiator bank; driven from below through the formed radiator column and orients the eight shrouds around it. */
public class CoolingFanBlock extends KineticBlock implements IBE<CoolingFanBlockEntity> {
    private static final VoxelShape SHAPE = Shapes.or(box(4,0,4,12,2,5),box(4,0,11,12,2,12),box(4,0,5,5,2,11),box(11,0,5,12,2,11),box(6,2,6,10,6,10),box(0,7,0,16,8,16),box(4,6,4,12,11,12),
        box(0,.1,7.46,4,1.57,8.54),box(0,1.57,7.1,4,2,8.9),box(12,.1,7.46,16,1.57,8.54),box(12,1.57,7.1,16,2,8.9),
        box(7.46,.1,0,8.54,1.57,4),box(7.1,1.57,0,8.9,2,4),box(7.46,.1,12,8.54,1.57,16),box(7.1,1.57,12,8.9,2,16));
    public CoolingFanBlock(Properties properties) { super(properties); }
    @Override public Direction.Axis getRotationAxis(BlockState state) { return Direction.Axis.Y; }
    @Override public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) { return face==Direction.DOWN; }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) { return SHAPE; }
    @Override public void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        super.onPlace(state,level,pos,oldState,moving);
        if (!oldState.is(this)) orientShrouds(level,pos,true);
    }
    @Override public void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!next.is(this)) orientShrouds(level,pos,false);
        super.onRemove(state,level,pos,next,moving);
    }
    /** Whether the hub carries all eight oriented shrouds, i.e. it was placed as, or completed to, a shrouded fan. */
    public static boolean hasRing(Level level, BlockPos hub) {
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
            BlockState shroud=level.getBlockState(hub.offset(dx,0,dz));
            if ((dx!=0 || dz!=0) && !(shroud.getBlock() instanceof CoolingFanShroudBlock && shroud.getValue(CoolingFanShroudBlock.PART)!=CoolingFanShroudBlock.Part.NONE)) return false;
        }
        return level.getBlockState(hub).getBlock() instanceof CoolingFanBlock;
    }
    /** Removes the fan and its ring and returns one shrouded fan item to the player or the world. */
    public static void breakAssembly(Level level, BlockPos hub, Player player, boolean drop) {
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++)
            if (dx!=0 || dz!=0) level.destroyBlock(hub.offset(dx,0,dz),false);
        level.destroyBlock(hub,false);
        if (drop) Block.popResource(level,hub,new ItemStack(CEProcessBlocks.SHROUDED_COOLING_FAN.get()));
    }
    @Override public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (!level.isClientSide && hasRing(level,pos)) breakAssembly(level,pos,player,!player.isCreative() && player.hasCorrectToolForDrops(state));
        return super.playerWillDestroy(level,pos,state,player);
    }
    @Override public InteractionResult onSneakWrenched(BlockState state, UseOnContext context) {
        if (!hasRing(context.getLevel(),context.getClickedPos())) return super.onSneakWrenched(state,context);
        if (!context.getLevel().isClientSide) {
            Player player=context.getPlayer();
            breakAssembly(context.getLevel(),context.getClickedPos(),player,false);
            com.simibubi.create.content.equipment.wrench.IWrenchable.playRemoveSound(context.getLevel(), context.getClickedPos());
            if (player==null || !player.isCreative()) {
                ItemStack stack=new ItemStack(CEProcessBlocks.SHROUDED_COOLING_FAN.get());
                if (player!=null) player.getInventory().placeItemBackInInventory(stack); else Block.popResource(context.getLevel(),context.getClickedPos(),stack);
            }
        }
        return InteractionResult.SUCCESS;
    }
    private static void orientShrouds(Level level, BlockPos hub, boolean attach) {
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
            BlockPos pos=hub.offset(dx,0,dz);
            BlockState shroud=level.getBlockState(pos);
            if ((dx!=0 || dz!=0) && shroud.getBlock() instanceof CoolingFanShroudBlock)
                level.setBlock(pos,attach ? CoolingFanShroudBlock.around(shroud,-dx,-dz) : shroud.setValue(CoolingFanShroudBlock.PART,CoolingFanShroudBlock.Part.NONE),3);
        }
    }
    @Override public Class<CoolingFanBlockEntity> getBlockEntityClass() { return CoolingFanBlockEntity.class; }
    @Override public BlockEntityType<? extends CoolingFanBlockEntity> getBlockEntityType() { return CEProcessBlocks.COOLING_FAN_ENTITY.get(); }
}
