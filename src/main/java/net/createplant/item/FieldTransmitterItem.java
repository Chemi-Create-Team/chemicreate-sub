package net.createplant.item;

import java.util.List;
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

/** The field transmitter: sneak-using it on a placed transmitter copies that transmitter's plant network into the stack, so the next ones placed join it. */
public class FieldTransmitterItem extends BlockItem {
    public FieldTransmitterItem(Block block,Properties properties) { super(block,properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var player=context.getPlayer();
        var level=context.getLevel();
        if (player!=null && player.isShiftKeyDown() && level.getBlockEntity(context.getClickedPos()) instanceof FieldTransmitterBlockEntity transmitter && transmitter.network()!=null) {
            context.getItemInHand().set(CEWorldFluids.PLANT_NETWORK_ID.get(),transmitter.network());
            player.displayClientMessage(Component.translatable("dcs.create_refinery_n_reactors.transmitter.copied",transmitter.networkName()),true);
            return InteractionResult.sidedSuccess(level.isClientSide);
        }
        return super.useOn(context);
    }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,TooltipFlag flag) {
        var id=stack.get(CEWorldFluids.PLANT_NETWORK_ID.get());
        lines.add((id==null ? Component.translatable("dcs.create_refinery_n_reactors.transmitter.tooltip.new") : Component.translatable("dcs.create_refinery_n_reactors.transmitter.tooltip.network",id.toString().substring(0,8))).withStyle(ChatFormatting.GRAY));
    }
}
