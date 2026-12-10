package net.createplant.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createplant.CreatePlant;
import net.createplant.block.*;
import net.createplant.block.entity.*;
import net.createplant.chemistry.ReactorModule;
import net.createplant.registry.*;
import net.createplant.thermal.*;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.*;
import static net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction.*;

@GameTestHolder(CreatePlant.MOD_ID)
@PrefixGameTestTemplate(false)
public class ThermalControlGameTests {
    /** A shell-and-tube exchanger at least two slices long running to the right of {@code front}. */
    public static ReactorMachineBlockEntity build(net.minecraft.world.level.Level level,BlockPos base,Direction front,int length) {
        return exchanger(level,base,front.getClockWise(),Math.max(2,length),ExchangerStructure.Kind.SHELL);
    }
    /** Places a run of exchanger casings lying along {@code along}, as a player would; its controller is then at {@code first}. */
    public static ReactorMachineBlockEntity exchanger(net.minecraft.world.level.Level level,BlockPos first,Direction along,int length,ExchangerStructure.Kind kind) {
        for (int index=0;index<length;index++) for (int across=0;across<kind.width;across++) for (int up=0;up<kind.width;up++)
            level.setBlock(along.getAxis().isVertical() ? first.relative(along,index) : first.relative(along,index).relative(along.getClockWise(),across).above(up),
                kind.casing().defaultBlockState().setValue(ThermalCasingBlock.FACING,along.getAxis().isVertical() ? Direction.NORTH : along),3);
        var be=(ReactorMachineBlockEntity)level.getBlockEntity(first);
        be.validateStructure();return be;
    }
    /** The tube side (a jacketed pipe's core) at the first or last end face. */
    public static net.neoforged.neoforge.fluids.capability.IFluidHandler tube(ReactorMachineBlockEntity be,int end) {
        Direction along=ExchangerStructure.along(be);int cells=be.exchanger().width*be.exchanger().width;
        return end==0 ? be.horizontalPort(be.members().getFirst(),along.getOpposite()) : be.horizontalPort(be.members().get(be.members().size()-cells),along);
    }
    /** The shell side (a jacketed pipe's jacket) on the top of the first end, and the top (the jacket: bottom) of the last. */
    public static net.neoforged.neoforge.fluids.capability.IFluidHandler shell(ReactorMachineBlockEntity be,int end) {
        var kind=be.exchanger();int top=kind.width-1,cells=kind.width*kind.width;
        Direction side=ExchangerStructure.shellSide(be);
        return end==0 ? be.horizontalPort(be.members().get(top),side)
            : be.horizontalPort(be.members().get(be.members().size()-cells+top),kind==ExchangerStructure.Kind.JACKET ? Direction.DOWN : side);
    }
}
