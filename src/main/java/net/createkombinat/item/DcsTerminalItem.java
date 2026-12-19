package net.createkombinat.item;

import net.createkombinat.block.DcsTerminalBlock;
import net.createkombinat.block.entity.DcsTerminalBlockEntity;
import net.createkombinat.registry.CEWorldFluids;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/** The DCS terminal item: placed on the front of a terminal it fills the clicked empty slot, else it places a new terminal whose first slot is under the click. It carries a plant network like the transmitter. */
public class DcsTerminalItem extends PlantNetworkItem {
    public DcsTerminalItem(Block block,Properties properties) { super(block,properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var copied=copyNetwork(context);
        if (copied!=null) return copied;
        var level=context.getLevel();
        var pos=context.getClickedPos();
        var state=level.getBlockState(pos);
        if (state.getBlock() instanceof DcsTerminalBlock && context.getClickedFace()==DcsTerminalBlock.front(state) && level.getBlockEntity(pos) instanceof DcsTerminalBlockEntity terminal) {
            var stack=context.getItemInHand();
            if (!terminal.addSlot(DcsTerminalBlock.slotAt(state,pos,context.getClickLocation()),stack.get(CEWorldFluids.PLANT_NETWORK_ID.get()))) return InteractionResult.FAIL;
            if (context.getPlayer()==null || !context.getPlayer().hasInfiniteMaterials()) stack.shrink(1);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useOn(context);
    }

    /** The first slot is the one under the click, as seen on the new terminal's front. */
    @Override public InteractionResult place(BlockPlaceContext context) {
        var network=context.getItemInHand().get(CEWorldFluids.PLANT_NETWORK_ID.get());
        var result=super.place(context);
        var level=context.getLevel();
        var pos=context.getClickedPos();
        if (result.consumesAction() && level.getBlockEntity(pos) instanceof DcsTerminalBlockEntity terminal) terminal.addSlot(DcsTerminalBlock.slotAt(level.getBlockState(pos),pos,context.getClickLocation()),network);
        return result;
    }
}
