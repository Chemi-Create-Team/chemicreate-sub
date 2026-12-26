package net.createkombinat.item;

import net.createkombinat.block.CoolingFanShroudBlock;
import net.createkombinat.block.CoolerRadiatorBlock;
import net.createkombinat.registry.CEProcessBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Places a cooling fan with its eight shrouds in one 3x3 action. */
public class ShroudedCoolingFanItem extends Item {
    public ShroudedCoolingFanItem(Properties properties) { super(properties); }
    @Override public InteractionResult useOn(UseOnContext use) {
        BlockPlaceContext context=new BlockPlaceContext(use);
        if (!context.canPlace()) return InteractionResult.FAIL;
        Level level=use.getLevel();
        var player=use.getPlayer();
        BlockPos hub=context.getClickedPos();
        var clicked=level.getBlockState(use.getClickedPos());
        if (use.getClickedFace()==Direction.UP && clicked.getBlock() instanceof CoolerRadiatorBlock
            && clicked.getValue(CoolerRadiatorBlock.BODY)) {
            hub=CoolerRadiatorBlock.layerCenter(use.getClickedPos(),clicked).above();
        }
        BlockState fan=CEProcessBlocks.COOLING_FAN.get().defaultBlockState();
        for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++) {
            BlockPos pos=hub.offset(dx,0,dz);
            if (!level.isInWorldBounds(pos) || !level.hasChunkAt(pos) || !level.getWorldBorder().isWithinBounds(pos) || !level.getBlockState(pos).canBeReplaced() || !level.isUnobstructed(fan,pos,player==null ? CollisionContext.empty() : CollisionContext.of(player))
                || player!=null && (!level.mayInteract(player,pos) || !player.mayUseItemAt(pos,use.getClickedFace(),use.getItemInHand()))) return InteractionResult.FAIL;
        }
        if (!level.isClientSide) {
            for (int dx=-1;dx<=1;dx++) for (int dz=-1;dz<=1;dz++)
                level.setBlock(hub.offset(dx,0,dz),dx==0 && dz==0 ? fan : CoolingFanShroudBlock.around(CEProcessBlocks.COOLING_FAN_SHROUD.get().defaultBlockState(),-dx,-dz),Block.UPDATE_ALL);
            SoundType sound=com.simibubi.create.AllBlocks.RAILWAY_CASING.getDefaultState().getSoundType(level,hub,player);
            level.playSound(null,hub,sound.getPlaceSound(),net.minecraft.sounds.SoundSource.BLOCKS,(sound.getVolume()+1)/2,sound.getPitch()*0.8f);
            if (player==null || !player.isCreative()) use.getItemInHand().shrink(1);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }
}
