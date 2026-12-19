package net.createkombinat.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.fluids.tank.FluidTankBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.createkombinat.CreateKombinat;
import net.createkombinat.block.*;
import net.createkombinat.block.entity.*;
import net.createkombinat.chemistry.ReactorModule;
import net.createkombinat.registry.*;
import net.createkombinat.thermal.*;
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

@GameTestHolder(CreateKombinat.MOD_ID)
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
    @GameTest(template="test_petrochemical",timeoutTicks=60)
    public static void everyCasingOfALongestExchangerIsMeasuredAsTheWhole(GameTestHelper h) {
        for (int length:new int[]{3,12}) {
            var first=h.absolutePos(new BlockPos(1,2,length==3 ? 1 : 3));
            var be=exchanger(h.getLevel(),first,Direction.EAST,length,ExchangerStructure.Kind.SHELL);
            h.assertTrue(be.members().size()==length,"The "+length+"-long exchanger formed: "+be.members().size());
            for (var member:be.members()) {
                var master=net.createkombinat.control.ProcessMeasurement.master(h.getLevel(),member);
                h.assertTrue(be.getBlockPos().equals(master),"Casing "+member.toShortString()+" of the "+length+"-long exchanger reads as "+master+", not its controller "+be.getBlockPos().toShortString());
            }
        }
        h.succeed();
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void anInstrumentLinkOnAHandBuiltLongestExchangerReadsIt(GameTestHelper h) {
        // Placed one casing at a time as a player does, nobody asks the structure to validate; a link on the side of the middle casing.
        var start=new BlockPos(1,2,2);
        for (int i=0;i<12;i++) h.setBlock(start.east(i),net.createkombinat.registry.CEHeating.FLUID_EXCHANGER.get().defaultBlockState().setValue(ThermalCasingBlock.FACING,Direction.EAST));
        var link=start.east(6).south();
        h.setBlock(link,net.createkombinat.registry.CEHeating.INSTRUMENT_LINK.get().defaultBlockState().setValue(net.createkombinat.block.InstrumentLinkBlock.FACING,Direction.SOUTH));
        ((net.createkombinat.block.entity.InstrumentLinkBlockEntity)h.getBlockEntity(link)).frequency(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CYAN_DYE),new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CLAY_BALL));
        h.runAfterDelay(60,()->{
            var lv=h.getLevel();
            var masters=new java.util.ArrayList<String>();
            for (int i=0;i<12;i++) masters.add(String.valueOf(net.createkombinat.control.ProcessMeasurement.master(lv,h.absolutePos(start.east(i)))));
            var state=h.getBlockState(link);
            h.assertTrue(state.getValue(net.createkombinat.block.InstrumentLinkBlock.LINKED),"The link reads the exchanger; masters along it: "+masters+" controller BE at start: "+h.getBlockEntity(start));
            h.succeed();
        });
    }

    @GameTest(template="test_petrochemical",timeoutTicks=200)
    public static void aLinkReadsALongestExchangerWhoseControllerEndedUpInTheMiddle(GameTestHelper h) {
        // A player starts in the middle and lays the rest on both sides, so the controller formed by the first two casings is no end.
        var start=new BlockPos(1,2,2);
        var casing=net.createkombinat.registry.CEHeating.FLUID_EXCHANGER.get().defaultBlockState().setValue(ThermalCasingBlock.FACING,Direction.EAST);
        h.setBlock(start.east(5),casing);h.setBlock(start.east(6),casing);
        for (int i=4;i>=0;i--) h.setBlock(start.east(i),casing);
        for (int i=7;i<12;i++) h.setBlock(start.east(i),casing);
        var link=start.east(3).south();
        h.setBlock(link,net.createkombinat.registry.CEHeating.INSTRUMENT_LINK.get().defaultBlockState().setValue(net.createkombinat.block.InstrumentLinkBlock.FACING,Direction.SOUTH));
        ((net.createkombinat.block.entity.InstrumentLinkBlockEntity)h.getBlockEntity(link)).frequency(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.CYAN_DYE),new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SLIME_BALL));
        h.runAfterDelay(60,()->{
            var masters=new java.util.ArrayList<String>();
            for (int i=0;i<12;i++) masters.add(String.valueOf(net.createkombinat.control.ProcessMeasurement.master(h.getLevel(),h.absolutePos(start.east(i)))));
            h.assertTrue(h.getBlockState(link).getValue(net.createkombinat.block.InstrumentLinkBlock.LINKED),"The link reads the exchanger; masters along it: "+masters+" controllers: "
                +java.util.stream.IntStream.range(0,12).filter(i->h.getBlockState(start.east(i)).is(net.createkombinat.registry.CEHeating.EXCHANGER_CONTROLLER.get())).boxed().toList());
            h.succeed();
        });
    }

    /** The tube side at the first or last end face. */
    public static net.neoforged.neoforge.fluids.capability.IFluidHandler tube(ReactorMachineBlockEntity be,int end) {
        Direction along=ExchangerStructure.along(be);int cells=be.exchanger().width*be.exchanger().width;
        return end==0 ? be.horizontalPort(be.members().getFirst(),along.getOpposite()) : be.horizontalPort(be.members().get(be.members().size()-cells),along);
    }
    /** The shell side on the top of the first end and the top of the last. */
    public static net.neoforged.neoforge.fluids.capability.IFluidHandler shell(ReactorMachineBlockEntity be,int end) {
        var kind=be.exchanger();int top=kind.width-1,cells=kind.width*kind.width;
        Direction side=ExchangerStructure.shellSide(be);
        return end==0 ? be.horizontalPort(be.members().get(top),side)
            : be.horizontalPort(be.members().get(be.members().size()-cells+top),side);
    }
}
