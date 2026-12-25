package net.createkombinat.block;

import com.simibubi.create.content.kinetics.mechanicalArm.ArmBlockEntity;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPoint;
import com.simibubi.create.content.kinetics.mechanicalArm.ArmInteractionPointType;
import net.createkombinat.registry.CEReduction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.items.IItemHandler;

public final class ReductionArmPointType extends ArmInteractionPointType {
    @Override public boolean canCreatePoint(Level level, BlockPos pos, BlockState state) {
        return state.is(CEReduction.FURNACE.get());
    }

    @Override public ArmInteractionPoint createPoint(Level level, BlockPos pos, BlockState state) {
        return new ArmInteractionPoint(this, level, pos, state) {
            @Override protected Vec3 getInteractionPositionVector() {
                return Vec3.atCenterOf(pos).relative(cachedState.getValue(ReductionFurnaceBlock.FACING), .5);
            }

            @Override protected Direction getInteractionDirection() {
                return cachedState.getValue(ReductionFurnaceBlock.FACING).getOpposite();
            }

            @Override protected IItemHandler getHandler(ArmBlockEntity arm) {
                return level.getCapability(Capabilities.ItemHandler.BLOCK, pos, cachedState.getValue(ReductionFurnaceBlock.FACING));
            }
        };
    }
}
