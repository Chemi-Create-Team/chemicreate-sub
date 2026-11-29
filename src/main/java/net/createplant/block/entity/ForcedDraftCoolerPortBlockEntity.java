package net.createplant.block.entity;

import com.simibubi.create.api.equipment.goggles.IHaveGoggleInformation;
import java.util.List;
import net.createplant.block.ForcedDraftCoolerBlock;
import net.createplant.block.ForcedDraftCoolerPartBlock;
import net.createplant.block.ProcessPorts;
import net.createplant.registry.CEForcedDraftCooler;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

public final class ForcedDraftCoolerPortBlockEntity extends BlockEntity implements IHaveGoggleInformation {
    public ForcedDraftCoolerPortBlockEntity(BlockPos pos, BlockState state) { super(CEForcedDraftCooler.PORT_ENTITY.get(), pos, state); }

    public ForcedDraftCoolerBlockEntity slice() {
        BlockPos pos = ForcedDraftCoolerPartBlock.base(worldPosition, getBlockState());
        return !isRemoved() && level != null && level.hasChunkAt(pos) && level.getBlockEntity(pos) instanceof ForcedDraftCoolerBlockEntity slice ? slice : null;
    }
    public ProcessPorts.Kind role(Direction side) {
        var facing = getBlockState().getValue(ForcedDraftCoolerBlock.FACING);
        return switch (getBlockState().getValue(ForcedDraftCoolerBlock.SECTION)) {
            case FRONT -> side == facing ? ProcessPorts.Kind.INLET : null;
            case REAR -> side == facing.getOpposite() ? ProcessPorts.Kind.OUTLET : null;
            default -> null;
        };
    }
    public IFluidHandler port(Direction side) {
        var role = role(side);
        var slice = role == null ? null : slice();
        return slice == null ? null : slice.port(role == ProcessPorts.Kind.INLET);
    }
    @Override public boolean addToGoggleTooltip(List<Component> lines, boolean shift) {
        var slice = slice();
        if (slice == null) return false;
        var section = getBlockState().getValue(ForcedDraftCoolerBlock.SECTION);
        if (section == ForcedDraftCoolerBlock.Section.FRONT || section == ForcedDraftCoolerBlock.Section.REAR)
            lines.add(Component.translatable(ForcedDraftCoolerBlockEntity.KEY + (section == ForcedDraftCoolerBlock.Section.FRONT ? "inlet" : "outlet")));
        return slice.addToGoggleTooltip(lines, shift);
    }
}
