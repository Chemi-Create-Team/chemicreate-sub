package net.createkombinat.item;

import java.util.Map;
import net.createkombinat.block.BatteryChemistry;
import net.createkombinat.block.BatteryTerminalBlock;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;

public class BatteryBlockItem extends BlockItem {
    private final boolean filled;

    public BatteryBlockItem(BatteryTerminalBlock block, Properties properties, boolean filled) {
        super(block, properties);
        this.filled = filled;
    }

    @Override public void registerBlocks(Map<Block, Item> map, Item item) {
        if (filled) super.registerBlocks(map, item);
    }

    @Override public String getDescriptionId() {
        return filled ? super.getDescriptionId() : "item.create_kombinat.empty_lead_acid_battery";
    }

    private void load(BatteryTerminalBlockEntity bank, int index, ItemStack stack) {
        var data = stack.get(DataComponents.BLOCK_ENTITY_DATA);
        bank.loadCell(index, data == null ? new CompoundTag() : data.copyTag());
        if (data == null && filled) {
            var chemistry = ((BatteryTerminalBlock) getBlock()).chemistry();
            bank.electrolyte(index).fill(new FluidStack(chemistry.electrolyte(), BatteryChemistry.ELECTROLYTE_PER_BANK), FluidAction.EXECUTE);
        }
    }

    @Override protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, Player player, ItemStack stack, BlockState state) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof BatteryTerminalBlockEntity bank) {
            load(bank, 0, stack);
            return true;
        }
        return false;
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        Level level = context.getLevel();
        BlockPos pos = context.getClickedPos();
        BlockState state = level.getBlockState(pos);
        if (!state.is(getBlock()) || state.getValue(BatteryTerminalBlock.DOUBLE)) return super.useOn(context);
        var positiveSide = state.getValue(BatteryTerminalBlock.FACING).getCounterClockWise();
        var hit = context.getClickLocation().subtract(pos.getCenter());
        boolean reversed = hit.x * positiveSide.getStepX() + hit.z * positiveSide.getStepZ() > 0;
        BlockState doubled = state.setValue(BatteryTerminalBlock.DOUBLE, true).setValue(BatteryTerminalBlock.SECOND_REVERSED, reversed);
        Player player = context.getPlayer();
        if (player != null && !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        if (!level.isUnobstructed(doubled, pos, CollisionContext.empty())) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof BatteryTerminalBlockEntity bank)) return InteractionResult.FAIL;
        if (!level.setBlock(pos, doubled, Block.UPDATE_ALL)) return InteractionResult.FAIL;
        load(bank, 1, context.getItemInHand());
        if (level instanceof ServerLevel server) ((BatteryTerminalBlock) getBlock()).ensureNodesExist(server, pos, doubled);
        level.invalidateCapabilities(pos);
        context.getItemInHand().consume(1, player);
        return InteractionResult.CONSUME;
    }
}
