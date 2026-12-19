package net.createkombinat.item;

import java.util.List;
import net.createkombinat.control.ControlPairing;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;

/** The instrument panel and the smart control pipe: held, they select what the new block will control, and placing links it. See {@link ControlPairing}. */
public class ControlPairingItem extends BlockItem {
    private final boolean panel;
    public ControlPairingItem(Block block,Properties properties,boolean panel) { super(block,properties);this.panel=panel; }
    /** True for the instrument panel, which also selects the valve. */
    public boolean panel() { return panel; }

    @Override public InteractionResult place(BlockPlaceContext context) {
        var selection=ControlPairing.read(context.getItemInHand());
        var result=super.place(context);
        if (result.consumesAction() && context.getPlayer()!=null && context.getLevel() instanceof ServerLevel level) {
            ControlPairing.placed(level,context.getClickedPos(),selection,context.getPlayer(),panel);
            ControlPairing.clear(context.getItemInHand());
        }
        return result;
    }
    /** Selecting changes the stack's data; that is not a reason to lower and raise the item. */
    @Override public boolean shouldCauseReequipAnimation(ItemStack oldStack,ItemStack newStack,boolean slotChanged) { return slotChanged || !ItemStack.isSameItem(oldStack,newStack); }

    @Override public void appendHoverText(ItemStack stack,TooltipContext context,List<Component> lines,net.minecraft.world.item.TooltipFlag flag) {
        if (!Screen.hasShiftDown()) {
            lines.add(Component.translatable("create.tooltip.holdForDescription",Component.translatable("create.tooltip.keyShift").withStyle(ChatFormatting.GRAY)).withStyle(ChatFormatting.DARK_GRAY));
            return;
        }
        for (int step=1;step<=(panel ? 4 : 2);step++) lines.add(Component.translatable(getDescriptionId()+".tooltip.step"+step).withStyle(ChatFormatting.GRAY));
    }
}
