package net.createplant.item;

import java.util.List;
import net.createplant.block.DcsTerminalBlock;
import net.createplant.block.entity.DcsTerminalBlockEntity;
import net.createplant.block.entity.FieldTransmitterBlockEntity;
import net.createplant.registry.CEWorldFluids;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;

/** The field transmitter: sneak-using it on a placed transmitter or terminal slot copies that plant network into the stack, so the next ones placed join it. */
public class FieldTransmitterItem extends BlockItem {
    public FieldTransmitterItem(Block block,Properties properties) { super(block,properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var copied=copyNetwork(context);
        return copied!=null ? copied : super.useOn(context);
    }

    /** Sneak-using a stack on a placed transmitter, or on a filled terminal slot, copies its plant network into the stack; null when nothing was copied. */
    public static InteractionResult copyNetwork(UseOnContext context) {
        var player=context.getPlayer();
        var level=context.getLevel();
        if (player==null || !player.isShiftKeyDown()) return null;
        var pos=context.getClickedPos();
        java.util.UUID id=null;
        String name=null;
        if (level.getBlockEntity(pos) instanceof FieldTransmitterBlockEntity transmitter) { id=transmitter.network();name=transmitter.networkName(); }
        else if (level.getBlockEntity(pos) instanceof DcsTerminalBlockEntity terminal && context.getClickedFace()==DcsTerminalBlock.front(level.getBlockState(pos))) {
            var slot=terminal.slots[DcsTerminalBlock.slotAt(level.getBlockState(pos),pos,context.getClickLocation())];
            if (slot.present) { id=slot.network;name=slot.name; }
        }
        if (id==null) return null;
        context.getItemInHand().set(CEWorldFluids.PLANT_NETWORK_ID.get(),id);
        player.displayClientMessage(Component.translatable("dcs.create_refinery_n_reactors.transmitter.copied",name),true);
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        var id=stack.get(CEWorldFluids.PLANT_NETWORK_ID.get());
        lines.add((id==null ? Component.translatable("dcs.create_refinery_n_reactors.transmitter.tooltip.new") : Component.translatable("dcs.create_refinery_n_reactors.transmitter.tooltip.network",id.toString().substring(0,8))).withStyle(ChatFormatting.GRAY));
    }
}
