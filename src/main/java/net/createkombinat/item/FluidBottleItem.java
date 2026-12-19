package net.createkombinat.item;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public final class FluidBottleItem extends Item {
    public FluidBottleItem(Properties properties) { super(properties); }
    @Override public Component getName(ItemStack stack) {
        var fluid=FluidBottleHandler.contents(stack);
        return fluid.isEmpty() ? super.getName(stack) : Component.translatable(getDescriptionId()+".filled",fluid.getHoverName());
    }
}
