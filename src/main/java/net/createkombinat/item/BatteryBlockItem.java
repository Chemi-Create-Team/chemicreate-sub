package net.createkombinat.item;

import com.george_vi.electroenergetics.content.accumulator.AccumulatorBlock;
import com.george_vi.electroenergetics.foundation.nodes.InWorldNode;
import com.george_vi.electroenergetics.simulation.infrastructure.InfrastructureSavedData;
import java.util.Map;
import net.createkombinat.block.BatteryChemistry;
import net.createkombinat.block.BatteryTerminalBlock;
import net.createkombinat.block.entity.BatteryTerminalBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.Vec3;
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
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        BlockState state = level.getBlockState(pos);
        if (!state.is(getBlock()) || state.getValue(BatteryTerminalBlock.DOUBLE)) return super.useOn(context);
        Direction mount = state.getValue(BatteryTerminalBlock.MOUNT);
        Direction facing = state.getValue(BatteryTerminalBlock.FACING);
        boolean roll = facing.getAxis() == Direction.Axis.X;
        boolean flip = state.getValue(BatteryTerminalBlock.FLIP) ^ (facing == Direction.SOUTH || facing == Direction.EAST);
        Vec3 hit = context.getClickLocation().subtract(Vec3.atLowerCornerOf(pos));
        boolean insertFirst = AccumulatorBlock.clickedOnFirst(roll, mount, hit) ^ roll;
        boolean newFlip = AccumulatorBlock.clickedOnFirst(!roll, mount, hit);
        BlockState doubled = state.setValue(BatteryTerminalBlock.DOUBLE, true)
            .setValue(BatteryTerminalBlock.FACING, roll ? Direction.WEST : Direction.NORTH)
            .setValue(BatteryTerminalBlock.FLIP, insertFirst ? newFlip : flip)
            .setValue(BatteryTerminalBlock.SECOND_REVERSED, newFlip != flip);
        Player player = context.getPlayer();
        if (player != null && !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        if (!level.isUnobstructed(doubled, pos, CollisionContext.empty())) return InteractionResult.FAIL;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(level.getBlockEntity(pos) instanceof BatteryTerminalBlockEntity bank)) return InteractionResult.FAIL;
        if (!level.setBlock(pos, doubled, Block.UPDATE_ALL)) return InteractionResult.FAIL;
        if (level instanceof ServerLevel server) {
            ((BatteryTerminalBlock) getBlock()).ensureNodesExist(server, pos, doubled);
            if (insertFirst) {
                var wiring = InfrastructureSavedData.load(server);
                wiring.migrateConnections(new InWorldNode(0, pos), new InWorldNode(2, pos));
                wiring.migrateConnections(new InWorldNode(1, pos), new InWorldNode(3, pos));
                bank.loadCell(1, bank.saveCell(0));
            }
        }
        load(bank, insertFirst ? 0 : 1, context.getItemInHand());
        level.invalidateCapabilities(pos);
        var sound = doubled.getSoundType(level, pos, player);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * .8f);
        level.gameEvent(GameEvent.BLOCK_PLACE, pos, GameEvent.Context.of(player, doubled));
        context.getItemInHand().consume(1, player);
        return InteractionResult.CONSUME;
    }
}
